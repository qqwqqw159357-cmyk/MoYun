package com.moyun.ink;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型提供商管理：多提供商（名称/地址/密钥/模型列表），可选一个当前使用。
 *
 * 存储为 SharedPreferences 里的 JSON 数组，经 ConfigProvider 透传给宿主进程。
 * 兼容旧配置：首次使用时把 api_base/api_key/model 迁移为第一个提供商。
 */
public final class Providers {

    /** 一个提供商。 */
    public static final class Item {
        public String id = "";
        public String name = "";
        public String base = "";
        public String key = "";
        public List<String> models = new ArrayList<String>();
        public int cur = 0; // 当前使用的模型下标

        public String model() {
            if (models != null && cur >= 0 && cur < models.size()) {
                return models.get(cur);
            }
            return models != null && !models.isEmpty() ? models.get(0) : "";
        }
    }

    private Providers() {
    }

    // ------------------------------------------------------------ 序列化

    public static JSONArray toJson(List<Item> list) {
        JSONArray arr = new JSONArray();
        if (list == null) {
            return arr;
        }
        for (int i = 0; i < list.size(); i++) {
            Item it = list.get(i);
            try {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("name", it.name);
                o.put("base", it.base);
                o.put("key", it.key);
                o.put("cur", it.cur);
                JSONArray ms = new JSONArray();
                if (it.models != null) {
                    for (int j = 0; j < it.models.size(); j++) {
                        ms.put(it.models.get(j));
                    }
                }
                o.put("models", ms);
                arr.put(o);
            } catch (Throwable ignore) {
            }
        }
        return arr;
    }

    public static List<Item> fromJson(String json) {
        List<Item> out = new ArrayList<Item>();
        if (json == null || json.trim().isEmpty()) {
            return out;
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Item it = new Item();
                it.id = o.optString("id", "");
                it.name = o.optString("name", "");
                it.base = o.optString("base", "");
                it.key = o.optString("key", "");
                it.cur = o.optInt("cur", 0);
                JSONArray ms = o.optJSONArray("models");
                if (ms != null) {
                    for (int j = 0; j < ms.length(); j++) {
                        String m = ms.optString(j, "");
                        if (!m.isEmpty()) {
                            it.models.add(m);
                        }
                    }
                }
                if (!it.base.isEmpty()) {
                    out.add(it);
                }
            }
        } catch (Throwable ignore) {
        }
        return out;
    }

    public static Item find(List<Item> list, String id) {
        if (list == null || id == null || id.isEmpty()) {
            return null;
        }
        for (int i = 0; i < list.size(); i++) {
            if (id.equals(list.get(i).id)) {
                return list.get(i);
            }
        }
        return null;
    }

    // ------------------------------------------------------------ 模块端存储

    public static List<Item> load(Context ctx) {
        try {
            return fromJson(Config.prefs(ctx).getString(Config.KEY_PROVIDERS, "[]"));
        } catch (Throwable t) {
            return new ArrayList<Item>();
        }
    }

    public static void save(Context ctx, List<Item> list, String selectedId) {
        try {
            Config.prefs(ctx).edit()
                    .putString(Config.KEY_PROVIDERS, toJson(list).toString())
                    .putString(Config.KEY_SELECTED_PROVIDER, selectedId == null ? "" : selectedId)
                    .apply();
        } catch (Throwable t) {
            Logx.w("保存提供商失败: " + t);
        }
    }

    public static String selected(Context ctx) {
        try {
            return Config.prefs(ctx).getString(Config.KEY_SELECTED_PROVIDER, "");
        } catch (Throwable t) {
            return "";
        }
    }

    /** 当前使用的提供商；未选择时返回 null。 */
    public static Item active(Context ctx) {
        return find(load(ctx), selected(ctx));
    }

    /** 生成一个本地唯一 id。 */
    public static String newId() {
        return Long.toHexString(System.currentTimeMillis()) + "-"
                + Long.toHexString((long) (Math.random() * 0x7FFFFFFFL));
    }

    /**
     * 旧单配置迁移：providers 为空且填过接口地址时，转为第一个提供商并选中。
     * 只在模块进程（配置界面）调用。
     */
    public static void migrateIfNeeded(Context ctx) {
        try {
            SharedPreferences p = Config.prefs(ctx);
            String json = p.getString(Config.KEY_PROVIDERS, "");
            if (json != null && !json.trim().isEmpty()) {
                return;
            }
            String base = p.getString(Config.KEY_API_BASE, "");
            if (base == null || base.trim().isEmpty()) {
                return;
            }
            Item it = new Item();
            it.id = newId();
            it.name = "默认";
            it.base = base.trim();
            it.key = p.getString(Config.KEY_API_KEY, "");
            it.models = new ArrayList<String>();
            it.models.add(p.getString(Config.KEY_MODEL, "gpt-4o-mini"));
            it.cur = 0;
            List<Item> list = new ArrayList<Item>();
            list.add(it);
            save(ctx, list, it.id);
            Logx.i("已迁移旧接口配置为提供商「默认」");
        } catch (Throwable t) {
            Logx.w("提供商迁移失败: " + t);
        }
    }
}
