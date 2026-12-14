package de.robv.android.xposed.callbacks;

/**
 * Compile-only stub. Replaced by LSPosed at runtime.
 * 注意：刻意不实现 Comparable 泛型，避免生成 Signature 属性。
 */
public abstract class Callback {

    protected final int priority;

    protected Callback() {
        this(0);
    }

    protected Callback(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }

    public abstract void call(Param param) throws Throwable;

    public static class Param {
        public Object getObjectExtra(String key) {
            return null;
        }

        public void setObjectExtra(String key, Object value) {
        }
    }
}
