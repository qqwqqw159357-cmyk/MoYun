package com.moyun.ink;

/** 统一日志出口。避免与 android.util.Log 名称冲突，且不写入敏感内容。 */
public final class Logx {

    public static final String TAG = "Moyun";

    private Logx() {
    }

    public static void i(String msg) {
        android.util.Log.i(TAG, msg);
    }

    public static void w(String msg) {
        android.util.Log.w(TAG, msg);
    }

    public static void e(String msg, Throwable t) {
        android.util.Log.e(TAG, msg, t);
    }
}
