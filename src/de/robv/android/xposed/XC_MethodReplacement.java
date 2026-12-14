package de.robv.android.xposed;

import de.robv.android.xposed.XC_MethodHook.MethodHookParam;

/**
 * Compile-only stub. Replaced by LSPosed at runtime.
 */
public abstract class XC_MethodReplacement extends XC_MethodHook {

    protected XC_MethodReplacement() {
    }

    protected XC_MethodReplacement(int priority) {
        super(priority);
    }

    protected abstract Object replaceHookedMethod(MethodHookParam param) throws Throwable;

    @Override
    protected final void beforeHookedMethod(MethodHookParam param) throws Throwable {
        param.setResult(replaceHookedMethod(param));
    }
}
