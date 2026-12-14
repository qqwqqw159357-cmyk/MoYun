package com.moyun.ink;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * 配置桥：把本模块的配置以只读方式暴露给被 hook 的宿主进程。
 *
 * 只暴露配置项，不接受写入，不返回任何设备标识。
 */
public final class ConfigProvider extends ContentProvider {

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        SharedPreferences p;
        try {
            p = Config.prefs(getContext());
        } catch (Throwable t) {
            return null;
        }
        String[] c = Config.defaults();
        String[] cols = {
                "api_base", "api_key", "model", "temperature",
                "auto_send", "button_x", "button_y", "style_hint",
                "guard_enabled", "max_messages", "remote_url",
                "providers_json", "selected_provider"
        };
        Object[] vals = {
                p.getString(Config.KEY_API_BASE, c[0]),
                p.getString(Config.KEY_API_KEY, c[1]),
                p.getString(Config.KEY_MODEL, c[2]),
                p.getString(Config.KEY_TEMPERATURE, c[3]),
                String.valueOf(p.getBoolean(Config.KEY_AUTO_SEND, false)),
                p.getString(Config.KEY_BUTTON_X, ""),
                p.getString(Config.KEY_BUTTON_Y, ""),
                p.getString(Config.KEY_STYLE_HINT, ""),
                String.valueOf(p.getBoolean(Config.KEY_GUARD, true)),
                p.getString(Config.KEY_MAX_MSG, c[9]),
                p.getString(Config.KEY_REMOTE_URL, ""),
                p.getString(Config.KEY_PROVIDERS, "[]"),
                p.getString(Config.KEY_SELECTED_PROVIDER, "")
        };
        MatrixCursor cur = new MatrixCursor(cols, 1);
        cur.addRow(vals);
        return cur;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd." + BuildConfig.PKG + ".config";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
