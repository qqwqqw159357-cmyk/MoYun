package de.robv.android.xposed;

import java.lang.reflect.Member;

/**
 * Compile-only stub. Replaced by LSPosed at runtime.
 */
public abstract class XC_MethodHook {

    public XC_MethodHook() {
    }

    public XC_MethodHook(int priority) {
    }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
    }

    public class Unhook implements IXUnhook {
        @Override
        public void unhook() {
        }

        public Member getHookedMethod() {
            return null;
        }
    }

    public interface IXUnhook {
        void unhook();
    }

    public static class MethodHookParam extends de.robv.android.xposed.callbacks.Callback.Param {
        public Member method;
        public Object thisObject;
        public Object[] args;

        private Object result = null;
        private Throwable throwable = null;

        public Object getResult() {
            return result;
        }

        public void setResult(Object result) {
            this.result = result;
            this.throwable = null;
        }

        public Throwable getThrowable() {
            return throwable;
        }

        public void setThrowable(Throwable throwable) {
            this.throwable = throwable;
            this.result = null;
        }

        public boolean hasThrowable() {
            return throwable != null;
        }

        public Object getResultOrThrowable() throws Throwable {
            if (throwable != null) {
                throw throwable;
            }
            return result;
        }
    }
}
