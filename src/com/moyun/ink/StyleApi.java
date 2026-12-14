package com.moyun.ink;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 调用用户自配的接口（OpenAI 兼容的 chat/completions 形态）。
 *
 * 设计要点：
 *  - 不带任何第三方依赖，直接 HttpURLConnection
 *  - 只发对话文本与风格要求，不发任何设备信息
 *  - 输出格式要求为严格 JSON 数组，解析失败时做宽松兜底
 */
public final class StyleApi {

    /** 连接超时（快失败，便于尽早提示）。 */
    private static final int CONNECT_TIMEOUT = 15000;
    /** 读取超时（推理模型响应慢，需要留足时间）。 */
    private static final int READ_TIMEOUT = 120000;

    private StyleApi() {
    }

    public static List<String> generate(android.content.Context ctx, String[] cfg, List<Msg> msgs) {
        String base = trimSlash(Config.apiBase(cfg));
        String key = Config.apiKey(cfg);
        String model = Config.model(cfg);
        if (base.isEmpty()) {
            throw new IllegalStateException("未配置接口地址");
        }
        String body = buildRequest(model, cfg, msgs);
        String resp = post(base + "/chat/completions", key, body);
        String content = extractContent(resp);
        return parseCandidates(content);
    }

    /**
     * 朋友圈文案：根据要点生成几条可直接发布的朋友圈文案。
     * 语气自然、像本人手写，不堆砌标签和表情。
     */
    public static List<String> generateMoment(android.content.Context ctx, String[] cfg,
                                              String topic) {
        String base = trimSlash(Config.apiBase(cfg));
        String key = Config.apiKey(cfg);
        String model = Config.model(cfg);
        if (base.isEmpty()) {
            throw new IllegalStateException("未配置接口地址");
        }
        try {
            JSONObject root = new JSONObject();
            root.put("model", model);
            root.put("temperature", Math.max(0.9f, Config.temperature(cfg)));
            JSONArray messages = new JSONArray();

            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", momentPrompt(cfg));
            messages.put(sys);

            JSONObject user = new JSONObject();
            user.put("role", "user");
            user.put("content", "我想发一条朋友圈，内容要点：" + topic
                    + "\n请写 3 条不同风格的朋友圈文案。");
            messages.put(user);

            root.put("messages", messages);
            root.put("stream", false);
            String resp = post(base + "/chat/completions", key, root.toString());
            return parseCandidates(extractContent(resp));
        } catch (Throwable t) {
            if (t instanceof IllegalStateException) {
                throw (IllegalStateException) t;
            }
            throw new IllegalStateException("构造朋友圈请求失败", t);
        }
    }

    private static String momentPrompt(String[] cfg) {
        String hint = Config.styleHint(cfg);
        StringBuilder sb = new StringBuilder();
        sb.append("你在帮我写朋友圈文案。要求：");
        sb.append("\n1. 语气自然，像我自己随手写的，不要广告腔，不要鸡汤模板。");
        sb.append("\n2. 长短交替：一条凝练，一条稍长带细节，一条口语随意。");
        sb.append("\n3. 不要堆砌话题标签，表情最多一个，能不用就不用。");
        sb.append("\n4. 只输出一个 JSON 数组，恰好 3 个元素，每个元素是一条完整文案。");
        sb.append("\n5. 不要解释，不要加前后缀，不要用 Markdown 代码块。");
        if (hint != null && !hint.trim().isEmpty()) {
            sb.append("\n\n我的表达习惯：").append(hint.trim());
        }
        return sb.toString();
    }

    /**
     * 把一条草稿扩写得更完整：保持我的口吻，补足信息与语气。
     * 返回 3 条更丰满的版本。
     */
    public static List<String> expand(android.content.Context ctx, String[] cfg,
                                      List<Msg> msgs, String draft) {
        String base = trimSlash(Config.apiBase(cfg));
        String key = Config.apiKey(cfg);
        String model = Config.model(cfg);
        if (base.isEmpty()) {
            throw new IllegalStateException("未配置接口地址");
        }
        String body = buildExpand(model, cfg, msgs, draft);
        String resp = post(base + "/chat/completions", key, body);
        String content = extractContent(resp);
        return parseCandidates(content);
    }

    static String buildExpand(String model, String[] cfg, List<Msg> msgs, String draft) {
        try {
            JSONObject root = new JSONObject();
            root.put("model", model);
            root.put("temperature", Config.temperature(cfg));
            JSONArray messages = new JSONArray();

            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", expandPrompt(cfg));
            messages.put(sys);

            JSONObject user = new JSONObject();
            user.put("role", "user");
            user.put("content", userPrompt(msgs)
                    + "\n\n我打算这样说：「" + draft + "」\n"
                    + "请把它扩写得更完整、更自然，仍然像我自己说的话。");
            messages.put(user);

            root.put("messages", messages);
            root.put("stream", false);
            return root.toString();
        } catch (Throwable t) {
            throw new IllegalStateException("构造扩写请求失败", t);
        }
    }

    private static String expandPrompt(String[] cfg) {
        String hint = Config.styleHint(cfg);
        StringBuilder sb = new StringBuilder();
        sb.append("你在帮我完善一条聊天回复。我会给你一段草稿和聊天背景，")
                .append("请保留我的原意与口吻，把它写得更完整自然：补上必要的信息、")
                .append("更通顺的衔接和恰当的收尾，但不要变成书面语，不要过度展开。");
        sb.append("\n\n硬性要求：");
        sb.append("\n1. 只输出一个 JSON 数组，恰好 3 个元素，每个元素是一条可以直接发送的回复。");
        sb.append("\n2. 三条在详略上略有差别：一条贴近原草稿，一条稍作补充，一条更完整。");
        sb.append("\n3. 必须保持我平时的用词、句长和标点习惯。");
        sb.append("\n4. 不要解释，不要加前后缀，不要用 Markdown 代码块。");
        if (hint != null && !hint.trim().isEmpty()) {
            sb.append("\n\n补充说明：").append(hint.trim());
        }
        return sb.toString();
    }

    // ------------------------------------------------------------- request

    static String buildRequest(String model, String[] cfg, List<Msg> msgs) {
        try {
            JSONObject root = new JSONObject();
            root.put("model", model);
            root.put("temperature", Config.temperature(cfg));
            JSONArray messages = new JSONArray();

            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", systemPrompt(cfg));
            messages.put(sys);

            JSONObject user = new JSONObject();
            user.put("role", "user");
            user.put("content", userPrompt(msgs));
            messages.put(user);

            root.put("messages", messages);
            root.put("stream", false);
            return root.toString();
        } catch (Throwable t) {
            throw new IllegalStateException("构造请求失败", t);
        }
    }

    private static String systemPrompt(String[] cfg) {
        String hint = Config.styleHint(cfg);
        StringBuilder sb = new StringBuilder();
        sb.append("你在帮我起草聊天回复。请先从我过往的发言里归纳我的说话习惯，")
                .append("包括用词口癖、句子长短、标点习惯、语气轻重、是否用表情或语气词、")
                .append("是否会分多条发送。然后用完全一致的口吻回复对方最新的一条消息。");
        sb.append("\n\n硬性要求：");
        sb.append("\n1. 只输出一个 JSON 数组，恰好 3 个元素，每个元素是一条可以直接发送的回复文本。");
        sb.append("\n2. 三条回复彼此要有差异：一条最稳妥自然，一条更短更随意，一条信息量更多。");
        sb.append("\n3. 不要解释，不要加任何前后缀，不要用 Markdown 代码块。");
        sb.append("\n4. 不要模仿对方的风格，只模仿我的风格。");
        sb.append("\n5. 每条长度贴近我平时的习惯，宁短勿长，别写成书面语。");
        if (hint != null && !hint.trim().isEmpty()) {
            sb.append("\n\n补充说明：").append(hint.trim());
        }
        return sb.toString();
    }

    private static String userPrompt(List<Msg> msgs) {
        StringBuilder sb = new StringBuilder("以下是聊天记录（按时间先后）：\n");
        int n = msgs.size();
        for (int i = 0; i < n; i++) {
            Msg m = msgs.get(i);
            String who = m.who == Msg.ME ? "我" : (m.who == Msg.OTHER ? "对方" : "未知");
            boolean last = i == n - 1;
            sb.append(who).append("：").append(m.text);
            if (last) {
                sb.append("    ← 需要回复的是这一条");
            }
            sb.append('\n');
        }
        sb.append("\n请按 JSON 数组输出 3 条回复。");
        return sb.toString();
    }

    // ------------------------------------------------------------- network

    private static String post(String url, String key, String body) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(CONNECT_TIMEOUT);
            conn.setReadTimeout(READ_TIMEOUT);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            // 关键：禁用连接复用。复用已半关闭的 socket 会导致第二次请求必失败
            conn.setRequestProperty("Connection", "close");
            conn.setUseCaches(false);
            if (key != null && !key.trim().isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + key.trim());
            }
            byte[] data = body.getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length", String.valueOf(data.length));
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "okhttp/4.9.0");
            OutputStream os = conn.getOutputStream();
            os.write(data);
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            Logx.i("接口响应码=" + code + " 地址=" + url);
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String text = read(is);
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + " " + brief(text));
            }
            try {
                conn.disconnect();
            } catch (Throwable ignore) {
            }
            return text;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException("请求失败：" + t, t);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String read(InputStream is) {
        if (is == null) {
            return "";
        }
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = is.read(buf)) > 0) {
                bos.write(buf, 0, r);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        } finally {
            try {
                is.close();
            } catch (Throwable ignore) {
            }
        }
    }

    private static String brief(String s) {
        if (s == null) {
            return "";
        }
        s = s.replace('\n', ' ').trim();
        return s.length() > 180 ? s.substring(0, 180) + "..." : s;
    }

    private static String trimSlash(String s) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    // ------------------------------------------------------------- response

    /** 兼容 OpenAI 形态与常见的简单形态。 */
    static String extractContent(String resp) {
        try {
            JSONObject root = new JSONObject(resp);
            JSONArray choices = root.optJSONArray("choices");
            if (choices != null && choices.length() > 0) {
                JSONObject c0 = choices.getJSONObject(0);
                JSONObject msg = c0.optJSONObject("message");
                if (msg != null) {
                    Object content = msg.opt("content");
                    if (content instanceof String) {
                        return (String) content;
                    }
                    if (content instanceof JSONArray) {
                        JSONArray arr = (JSONArray) content;
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject part = arr.optJSONObject(i);
                            if (part != null && part.optString("text") != null) {
                                sb.append(part.optString("text"));
                            }
                        }
                        return sb.toString();
                    }
                }
                String text = c0.optString("text", null);
                if (text != null) {
                    return text;
                }
            }
            String direct = root.optString("content", null);
            if (direct != null && !direct.isEmpty()) {
                return direct;
            }
        } catch (Throwable ignore) {
        }
        return resp == null ? "" : resp;
    }

    /** 解析候选列表：优先严格 JSON 数组，其次容错抽取。 */
    static List<String> parseCandidates(String content) {
        List<String> out = new ArrayList<>();
        if (content == null) {
            return out;
        }
        String s = content.trim();
        int lb = s.indexOf('[');
        int rb = s.lastIndexOf(']');
        if (lb >= 0 && rb > lb) {
            String arr = s.substring(lb, rb + 1);
            try {
                JSONArray a = new JSONArray(arr);
                for (int i = 0; i < a.length(); i++) {
                    String v = a.optString(i, "");
                    v = clean(v);
                    if (!v.isEmpty()) {
                        out.add(v);
                    }
                }
            } catch (Throwable ignore) {
            }
        }
        if (out.isEmpty()) {
            // 兜底：按行/编号拆
            String[] lines = s.split("\\r?\\n");
            for (String line : lines) {
                String v = line.trim();
                v = v.replaceFirst("^([-*•]|\\d+[.、)])\\s*", "").trim();
                v = clean(v);
                if (v.isEmpty() || v.startsWith("[") || v.startsWith("]")) {
                    continue;
                }
                out.add(v);
            }
        }
        while (out.size() > 3) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    private static String clean(String v) {
        if (v == null) {
            return "";
        }
        v = v.trim();
        if (v.startsWith("```")) {
            v = v.replace("```json", "").replace("```", "").trim();
        }
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            v = v.substring(1, v.length() - 1);
        }
        return v.trim();
    }
}
