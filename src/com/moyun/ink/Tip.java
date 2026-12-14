package com.moyun.ink;

import android.os.Handler;
import android.os.Looper;

/** 轻量提示。可在无 Activity 的 hook 早期时机使用（内部取系统上下文）。 */
public final class Tip {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Tip() {
    }

    public static void show(final android.content.Context ctx, final String msg) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.Context c = ctx != null ? ctx : systemContext();
                    if (c == null) {
                        return;
                    }
                    android.widget.Toast.makeText(c, msg,
                            android.widget.Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Logx.w("提示失败: " + t);
                }
            }
        });
    }

    /** 反射获取 systemContext，供 hook 早期无 Activity 时弹提示。 */
    private static android.content.Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) {
                return null;
            }
            return (android.content.Context) at.getMethod("getSystemContext").invoke(thread);
        } catch (Throwable t) {
            return null;
        }
    }
}
