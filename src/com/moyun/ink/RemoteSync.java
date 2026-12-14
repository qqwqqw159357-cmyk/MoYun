package com.moyun.ink;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 远端配置拉取。
 *
 * 期望的远端 JSON（全部字段可选）：
 * {
 *   "api_base": "https://.../v1",
 *   "api_key": "sk-...",
 *   "model": "gpt-4o-mini",
 *   "temperature": 0.8,
 *   "style_hint": "...",
 *   "remote_url": "可选，允许服务端下发新地址"
 * }
 */
public final class RemoteSync {

    private static final int TIMEOUT = 15000;

    private RemoteSync() {
    }

    /**
     * 拉取远端配置。
     * 返回长度 6 的数组：api_base / api_key / model / temperature / style_hint / remote_url。
     * 拉取或解析失败返回 null（调用方保持现有配置）。
     */
    public static String[] fetch(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(TIMEOUT);
            conn.setReadTimeout(TIMEOUT);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Cache-Control", "no-cache");

            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : null;
            if (is == null) {
                return null;
            }
            String body = read(is);
            if (body == null || body.isEmpty()) {
                return null;
            }
            JSONObject root = new JSONObject(body.trim());
            // 允许 {"config": {...}} 或直接平铺字段
            JSONObject cfg = root.optJSONObject("config");
            if (cfg == null) {
                cfg = root;
            }
            return new String[]{
                    cfg.optString("api_base", null),
                    cfg.optString("api_key", null),
                    cfg.optString("model", null),
                    cfg.has("temperature") ? String.valueOf(cfg.optDouble("temperature", 0.8d)) : null,
                    cfg.optString("style_hint", null),
                    cfg.optString("remote_url", null)
            };
        } catch (Throwable t) {
            Logx.w("远端请求异常: " + t);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String read(InputStream is) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = is.read(buf)) > 0) {
                bos.write(buf, 0, r);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                is.close();
            } catch (Throwable ignore) {
            }
        }
    }
}
