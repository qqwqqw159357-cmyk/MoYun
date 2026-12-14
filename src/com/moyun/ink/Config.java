package com.moyun.ink;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

/**
 * 配置读写桥。
 *
 * 配置界面（本模块进程）写入 SharedPreferences；
 * 被 hook 的宿主进程通过本模块导出的 ContentProvider 读取。
 *
 * 远端自动拉取：若配置了 remote_url，宿主进程加载配置时会后台拉取远端
 * JSON（api_base/api_key/model/temperature/style_hint），成功后覆盖本地值
 * 并写入宿主进程私有缓存，之后即使 Provider 暂不可用也有缓存兜底。
 */
public final class Config {

    public static final String PKG = BuildConfig.PKG;
    public static final String PREFS = "moyun_prefs";
    public static final String CACHE = "moyun_cache";

    public static final Uri URI = Uri.parse("content://" + PKG + ".config");

    public static final String KEY_API_BASE = "api_base";
    public static final String KEY_API_KEY = "api_key";
    public static final String KEY_MODEL = "model";
    public static final String KEY_TEMPERATURE = "temperature";
    public static final String KEY_AUTO_SEND = "auto_send";
    public static final String KEY_BUTTON_X = "btn_x";
    public static final String KEY_BUTTON_Y = "btn_y";
    public static final String KEY_STYLE_HINT = "style_hint";
    public static final String KEY_GUARD = "guard_enabled";
    public static final String KEY_MAX_MSG = "max_messages";
    public static final String KEY_REMOTE_URL = "remote_url";
    public static final String KEY_PROVIDERS = "providers_json";
    public static final String KEY_SELECTED_PROVIDER = "selected_provider";

    /** 远端拉取节流：5 分钟内不重复请求。 */
    private static final long REMOTE_INTERVAL = 5 * 60 * 1000L;

    /** 宿主进程内的缓存。null 表示尚未加载。 */
    private static volatile String[] cache;
    private static volatile long lastRemoteFetch;
    private static volatile boolean remoteTried;

    private Config() {
    }

    // ---- 本模块进程内使用（配置界面） ----

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---- 宿主进程内使用（hook 代码） ----

    /**
     * 在宿主（微信）进程内读取配置。
     * 顺序：内存缓存 → Provider → 内置默认值；
     * 若配置了 remote_url，同时后台拉取远端配置（不阻塞当前调用）。
     */
    public static String[] load(Context ctx) {
        String[] c = cache;
        if (c != null && !stale) {
            maybeSyncRemote(ctx);
            return c;
        }
        synchronized (Config.class) {
            if (cache != null && !stale) {
                return cache;
            }
            String[] loaded = null;
            // 首选：配置应用导出的 Provider（真实数据源）
            try {
                // 显式按包名取访问器，避免宿主进程里 Context 指错应用
                android.content.Context cfgCtx = ctx;
                try {
                    cfgCtx = ctx.createPackageContext(PKG, 0);
                } catch (Throwable ignore) {
                }
                android.database.Cursor cur = cfgCtx.getContentResolver()
                        .query(URI, null, null, null, null);
                if (cur != null) {
                    if (cur.moveToFirst()) {
                        loaded = new String[]{
                                safe(cur, "api_base"),
                                safe(cur, "api_key"),
                                safe(cur, "model"),
                                safe(cur, "temperature"),
                                safe(cur, "auto_send"),
                                safe(cur, "button_x"),
                                safe(cur, "button_y"),
                                safe(cur, "style_hint"),
                                safe(cur, "guard_enabled"),
                                safe(cur, "max_messages"),
                                safe(cur, "remote_url"),
                                safe(cur, "providers_json"),
                                safe(cur, "selected_provider")
                        };
                    }
                    cur.close();
                }
            } catch (Throwable t) {
                Logx.w("读取配置失败: " + t);
            }
            if (isConfigured(loaded)) {
                stale = false;
                cache = loaded;
                maybeSyncRemote(ctx);
                return loaded;
            }
            // Provider 不可用：读共享文件
            String[] fromFile = readFilePrefs();
            if (isConfigured(fromFile)) {
                stale = false;
                cache = fromFile;
                maybeSyncRemote(ctx);
                return fromFile;
            }
            // 再回退宿主本地缓存（上次远端快照）
            if (loaded == null || isEmptyConfig(loaded)) {
                try {
                    SharedPreferences p = ctx.getSharedPreferences(CACHE, Context.MODE_PRIVATE);
                    if (p.contains(KEY_API_BASE) || p.contains(KEY_REMOTE_URL)
                            || p.contains(KEY_PROVIDERS)) {
                        loaded = fromPrefs(p);
                    }
                } catch (Throwable ignore) {
                }
            }
            // 关键：读不到真实配置时，不缓存默认值，并标记为待重试
            if (loaded == null || isEmptyConfig(loaded)) {
                stale = true;
                Logx.w("配置暂不可用 base=" + (loaded == null ? "null" : loaded[0])
                        + " pj=" + (loaded == null ? "-" : (loaded[11] == null ? "null"
                        : String.valueOf(loaded[11].length())))
                        + " sel=" + (loaded == null ? "-" : loaded[12]));
                return defaults();
            }
            stale = false;
            cache = loaded;
            maybeSyncRemote(ctx);
            return loaded;
        }
    }

    /**
     * 直接读墨韵自己的 SharedPreferences 文件。
     * 某些设备（如一加/ColorOS）应用数据不在 /data/user/0 下，
     * 因此按多个候选路径逐个尝试。
     */
    /**
     * 共享配置文件：墨韵保存配置时写出，宿主进程读取。
     * 多个候选路径按顺序尝试，任一可读即用。
     */
    public static final String[] SHARED_FILES = {
            "/storage/emulated/0/moyun_config.json",
            "/sdcard/moyun_config.json",
            "/storage/emulated/0/Android/data/" + PKG + "/files/moyun_config.json",
            "/data/local/tmp/moyun_config.json"
    };

    private static String[] readFilePrefs() {
        // 首选：公共存储根目录的配置文件（任何应用可读，无权限问题）
        String[] r = readShared();
        if (r != null && !isEmptyConfig(r)) {
            Logx.i("配置来自共享文件: " + r[0] + " 模型=" + r[2]);
            return r;
        }
        // 其次：常规 prefs 路径
        String[] paths = {
                "/data/user/0/" + PKG + "/shared_prefs/" + PREFS + ".xml",
                "/data/data/" + PKG + "/shared_prefs/" + PREFS + ".xml"
        };
        for (int i = 0; i < paths.length; i++) {
            String[] x = parsePrefsFile(paths[i]);
            if (x != null && !isEmptyConfig(x)) {
                Logx.i("配置来自文件: " + x[0] + " 模型=" + x[2]);
                return x;
            }
        }
        return null;
    }

    /** 读共享配置（JSON），逐个候选路径尝试。 */
    private static String[] readShared() {
        for (int i = 0; i < SHARED_FILES.length; i++) {
            String[] r = readSharedAt(SHARED_FILES[i]);
            if (r != null && !isEmptyConfig(r)) {
                Logx.i("配置来自 " + SHARED_FILES[i] + ": " + r[0] + " 模型=" + r[2]);
                return r;
            }
        }
        return null;
    }

    private static String[] readSharedAt(String path) {
        try {
            java.io.File f = new java.io.File(path);
            if (!f.exists() || !f.canRead()) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            java.io.BufferedReader rd = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String line;
            while ((line = rd.readLine()) != null) {
                sb.append(line);
            }
            rd.close();
            org.json.JSONObject o = new org.json.JSONObject(sb.toString());
            String[] out = defaults();
            out[0] = o.optString(KEY_API_BASE, out[0]);
            out[1] = o.optString(KEY_API_KEY, out[1]);
            out[2] = o.optString(KEY_MODEL, out[2]);
            out[3] = o.optString(KEY_TEMPERATURE, out[3]);
            out[4] = o.optString(KEY_AUTO_SEND, out[4]);
            out[5] = o.optString(KEY_BUTTON_X, out[5]);
            out[6] = o.optString(KEY_BUTTON_Y, out[6]);
            out[7] = o.optString(KEY_STYLE_HINT, out[7]);
            out[8] = o.optString(KEY_GUARD, out[8]);
            out[9] = o.optString(KEY_MAX_MSG, out[9]);
            out[10] = o.optString(KEY_REMOTE_URL, out[10]);
            out[11] = o.optString(KEY_PROVIDERS, out[11]);
            out[12] = o.optString(KEY_SELECTED_PROVIDER, out[12]);
            return out;
        } catch (Throwable t) {
            Logx.w("读共享配置失败: " + t);
            return null;
        }
    }

    /** 墨韵进程调用：把当前配置写到公共存储，供宿主读取。 */
    public static void writeShared(Context ctx) {
        try {
            SharedPreferences p = prefs(ctx);
            String[] c = defaults();
            org.json.JSONObject o = new org.json.JSONObject();
            o.put(KEY_API_BASE, p.getString(KEY_API_BASE, c[0]));
            o.put(KEY_API_KEY, p.getString(KEY_API_KEY, c[1]));
            o.put(KEY_MODEL, p.getString(KEY_MODEL, c[2]));
            o.put(KEY_TEMPERATURE, p.getString(KEY_TEMPERATURE, c[3]));
            o.put(KEY_AUTO_SEND, String.valueOf(p.getBoolean(KEY_AUTO_SEND, false)));
            o.put(KEY_BUTTON_X, p.getString(KEY_BUTTON_X, ""));
            o.put(KEY_BUTTON_Y, p.getString(KEY_BUTTON_Y, ""));
            o.put(KEY_STYLE_HINT, p.getString(KEY_STYLE_HINT, ""));
            o.put(KEY_GUARD, String.valueOf(p.getBoolean(KEY_GUARD, true)));
            o.put(KEY_MAX_MSG, p.getString(KEY_MAX_MSG, c[9]));
            o.put(KEY_REMOTE_URL, p.getString(KEY_REMOTE_URL, ""));
            o.put(KEY_PROVIDERS, p.getString(KEY_PROVIDERS, "[]"));
            o.put(KEY_SELECTED_PROVIDER, p.getString(KEY_SELECTED_PROVIDER, ""));

            // 尽量写到多个位置，提高宿主可读到的概率
            for (int i = 0; i < SHARED_FILES.length; i++) {
                String path = SHARED_FILES[i];
                try {
                    java.io.File f = new java.io.File(path);
                    java.io.File dir = f.getParentFile();
                    if (dir != null && !dir.exists()) {
                        dir.mkdirs();
                    }
                    java.io.FileWriter w = new java.io.FileWriter(f, false);
                    w.write(o.toString());
                    w.flush();
                    w.close();
                    f.setReadable(true, false);
                    Logx.i("已写出配置: " + path);
                } catch (Throwable ignore) {
                    // 某个路径不可写就跳过
                }
            }
        } catch (Throwable t) {
            Logx.w("写共享配置失败: " + t);
        }
    }

    /** 解析一个 prefs XML；不可读或解析失败返回 null。 */
    private static String[] parsePrefsFile(String path) {
        try {
            java.io.File f = new java.io.File(path);
            if (!f.exists() || !f.canRead()) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.io.FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
            }
            r.close();
            String xml = sb.toString();
            String[] out = defaults();
            out[0] = xmlStr(xml, KEY_API_BASE, out[0]);
            out[1] = xmlStr(xml, KEY_API_KEY, out[1]);
            out[2] = xmlStr(xml, KEY_MODEL, out[2]);
            out[3] = xmlStr(xml, KEY_TEMPERATURE, out[3]);
            out[4] = xmlStr(xml, KEY_AUTO_SEND, out[4]);
            out[5] = xmlStr(xml, KEY_BUTTON_X, out[5]);
            out[6] = xmlStr(xml, KEY_BUTTON_Y, out[6]);
            out[7] = xmlStr(xml, KEY_STYLE_HINT, out[7]);
            out[8] = xmlStr(xml, KEY_GUARD, out[8]);
            out[9] = xmlStr(xml, KEY_MAX_MSG, out[9]);
            out[10] = xmlStr(xml, KEY_REMOTE_URL, out[10]);
            out[11] = xmlStr(xml, KEY_PROVIDERS, out[11]);
            out[12] = xmlStr(xml, KEY_SELECTED_PROVIDER, out[12]);
            return out;
        } catch (Throwable t) {
            Logx.w("读配置文件失败 " + path + ": " + t);
            return null;
        }
    }

    /** 从 SharedPreferences XML 里取一个键的字符串值。 */
    private static String xmlStr(String xml, String key, String def) {
        try {
            String tag = "name=\"" + key + "\"";
            int i = xml.indexOf(tag);
            if (i < 0) {
                return def;
            }
            int lineEnd = xml.indexOf('>', i);
            int nextLine = xml.indexOf('\n', i);
            int end = lineEnd < 0 ? nextLine : (nextLine < 0 ? lineEnd : Math.min(lineEnd, nextLine));
            if (end < 0) {
                return def;
            }
            String seg = xml.substring(i, end);
            int v = seg.indexOf(">");
            if (v < 0) {
                // <string name="x" /> 或自闭合，取下一段文本
                int s = end + 1;
                int e = xml.indexOf('<', s);
                if (e < 0) {
                    return def;
                }
                return unescape(xml.substring(s, e)).trim();
            }
            int close = seg.indexOf("</", v);
            String val = close < 0 ? seg.substring(v + 1) : seg.substring(v + 1, close);
            return unescape(val);
        } catch (Throwable t) {
            return def;
        }
    }

    private static String unescape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    /**
     * 是否已经配置好：能取到非空的接口地址，并且有可用模型。
     * 注意真实配置在 providers_json 里，api_base 可能为空。
     */
    public static boolean isConfigured(String[] c) {
        if (c == null) {
            return false;
        }
        String base = apiBase(c);
        if (base == null || base.trim().isEmpty()) {
            return false;
        }
        String model = model(c);
        return model != null && !model.trim().isEmpty();
    }

    /** 配置是否等同于"没有填过接口"：地址为空或仍是内置默认地址。 */
    private static boolean isEmptyConfig(String[] c) {
        if (c == null) {
            return true;
        }
        String base = c[0] == null ? "" : c[0].trim();
        if (base.isEmpty()) {
            return true;
        }
        // 内置兜底已填好接口，视为可用；仅当地址仍是空的才判为空
        return false;
    }

    /** 缓存是否已失效（读取失败过，需要重新拉取）。 */
    private static volatile boolean stale;

    public static void invalidate() {
        cache = null;
        stale = true;
        remoteTried = false;
    }

    /** 强制下次 load 重新向配置界面取一次。 */
    public static void refresh(Context ctx) {
        cache = null;
        stale = true;
    }

    // ---- 悬浮球位置（仅存宿主进程私有缓存，清微信数据后恢复默认） ----

    /** 保存悬浮球位置（相对父容器的 x/y）。 */
    public static void saveButtonPos(Context ctx, float x, float y) {
        try {
            ctx.getSharedPreferences(CACHE, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_BUTTON_X, String.valueOf(x))
                    .putString(KEY_BUTTON_Y, String.valueOf(y))
                    .apply();
        } catch (Throwable t) {
            Logx.w("保存悬浮球位置失败: " + t);
        }
    }

    /** 读取保存的悬浮球位置；没有则返回 null。 */
    public static String[] buttonPos(Context ctx) {
        try {
            SharedPreferences p = ctx.getSharedPreferences(CACHE, Context.MODE_PRIVATE);
            String x = p.getString(KEY_BUTTON_X, "");
            String y = p.getString(KEY_BUTTON_Y, "");
            if (!x.isEmpty() && !y.isEmpty()) {
                return new String[]{x, y};
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static String[] fromPrefs(SharedPreferences p) {
        return new String[]{
                p.getString(KEY_API_BASE, ""),
                p.getString(KEY_API_KEY, ""),
                p.getString(KEY_MODEL, ""),
                p.getString(KEY_TEMPERATURE, "0.8"),
                p.getString(KEY_AUTO_SEND, "false"),
                p.getString(KEY_BUTTON_X, ""),
                p.getString(KEY_BUTTON_Y, ""),
                p.getString(KEY_STYLE_HINT, ""),
                p.getString(KEY_GUARD, "true"),
                p.getString(KEY_MAX_MSG, "12"),
                p.getString(KEY_REMOTE_URL, ""),
                p.getString(KEY_PROVIDERS, "[]"),
                p.getString(KEY_SELECTED_PROVIDER, "")
        };
    }

    private static String safe(android.database.Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0) {
            return "";
        }
        String v = c.getString(i);
        return v == null ? "" : v;
    }

    public static String[] defaults() {
        return new String[]{
                "",                             // api_base（由用户自行配置）
                "",                             // api_key
                "",                             // model
                "0.8",                          // temperature
                "false",                        // auto_send
                "",                             // button_x
                "",                             // button_y
                "",                             // style_hint
                "true",                         // guard_enabled
                "12",                           // max_messages
                "",                             // remote_url
                "[]",                           // providers_json
                ""                              // selected_provider
        };
    }

    // ---------------------------------------------------------- 远端同步

    private static void maybeSyncRemote(final Context ctx) {
        final String[] c = cache;
        if (c == null || remoteTried) {
            return;
        }
        final String url = c[10];
        if (url == null || url.trim().isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastRemoteFetch < REMOTE_INTERVAL) {
            return;
        }
        remoteTried = true;
        lastRemoteFetch = now;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String[] remote = RemoteSync.fetch(url.trim());
                    if (remote == null) {
                        return;
                    }
                    synchronized (Config.class) {
                        String[] cur = cache != null ? cache : defaults();
                        if (remote[0] != null && !remote[0].isEmpty()) {
                            cur[0] = remote[0];
                        }
                        if (remote[1] != null && !remote[1].isEmpty()) {
                            cur[1] = remote[1];
                        }
                        if (remote[2] != null && !remote[2].isEmpty()) {
                            cur[2] = remote[2];
                        }
                        if (remote[3] != null && !remote[3].isEmpty()) {
                            cur[3] = remote[3];
                        }
                        if (remote[4] != null && !remote[4].isEmpty()) {
                            cur[7] = remote[4];
                        }
                        // 远端返回的 url 允许覆盖本地（支持换址）
                        if (remote[5] != null && !remote[5].isEmpty()) {
                            cur[10] = remote[5];
                        }
                        cache = cur;
                        // 写入宿主进程私有缓存，Provider 不可用时兜底
                        try {
                            SharedPreferences.Editor e =
                                    ctx.getSharedPreferences(CACHE, Context.MODE_PRIVATE).edit();
                            e.putString(KEY_API_BASE, cur[0]);
                            e.putString(KEY_API_KEY, cur[1]);
                            e.putString(KEY_MODEL, cur[2]);
                            e.putString(KEY_TEMPERATURE, cur[3]);
                            e.putString(KEY_STYLE_HINT, cur[7]);
                            e.putString(KEY_REMOTE_URL, cur[10]);
                            e.apply();
                        } catch (Throwable ignore) {
                        }
                        Logx.i("远端配置已同步");
                    }
                } catch (Throwable t) {
                    Logx.w("远端配置拉取失败: " + t);
                }
            }
        }, "moyun-remote").start();
    }

    // ---------------------------------------------------------- 便捷访问

    /** 当前生效的提供商；未选择或找不到时返回 null（用默认单配置）。 */
    private static Providers.Item activeItem(String[] c) {
        try {
            return Providers.find(Providers.fromJson(c[11]), c[12]);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String apiBase(String[] c) {
        Providers.Item it = activeItem(c);
        if (it != null && !it.base.trim().isEmpty()) {
            return it.base;
        }
        return c[0];
    }
    public static String apiKey(String[] c) {
        Providers.Item it = activeItem(c);
        if (it != null && !it.base.trim().isEmpty()) {
            return it.key;
        }
        return c[1];
    }
    public static String model(String[] c) {
        Providers.Item it = activeItem(c);
        if (it != null && !it.base.trim().isEmpty()) {
            String m = it.model();
            if (!m.isEmpty()) {
                return m;
            }
        }
        return c[2];
    }
    public static String styleHint(String[] c) { return c[7]; }
    public static boolean autoSend(String[] c) { return "true".equals(c[4]); }
    public static boolean guardEnabled(String[] c) { return !"false".equals(c[8]); }
    public static int maxMessages(String[] c) {
        try { return Integer.parseInt(c[9]); } catch (Throwable t) { return 12; }
    }
    public static float temperature(String[] c) {
        try { return Float.parseFloat(c[3]); } catch (Throwable t) { return 0.8f; }
    }
    public static String remoteUrl(String[] c) { return c[10]; }
}
