package de.robv.android.xposed.callbacks;

import android.content.pm.ApplicationInfo;

/**
 * Compile-only stub. Replaced by LSPosed at runtime.
 */
public class XC_LoadPackage extends Callback {

    @Override
    public void call(Param param) throws Throwable {
    }

    public static class LoadPackageParam extends Param {
        public String packageName;
        public String processName;
        public ClassLoader classLoader;
        public ApplicationInfo appInfo;
        public boolean isFirstApplication;
    }
}
