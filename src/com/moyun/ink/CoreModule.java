package com.moyun.ink;

import android.os.Looper;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * 墨韵 模块入口。
 *
 * 在宿主进程加载时：
 *  1. 读配置
 *  2. 可选安装防护层
 *  3. 安装会话界面钩子
 *  4. 弹出"已启用"提示（用户可直观确认 hook 生效）
 */
public class CoreModule implements IXposedHookLoadPackage {

    private static volatile boolean installed = false;

    /** 加载成功后置位，由首个 Activity onResume 消费并弹提示。 */
    public static volatile boolean notifyPending = false;

    @Override
    public void handleLoadPackage(LoadPackageParam lp) throws Throwable {
        if (lp == null || lp.classLoader == null) {
            return;
        }
        if (!BuildConfig.TARGET.equals(lp.packageName)) {
            return;
        }
        synchronized (CoreModule.class) {
            if (installed) {
                return;
            }
            installed = true;
        }
        Logx.i("模块加载于 " + lp.processName);
        // 延迟到首个 Activity 就绪时再提示（SystemContext 无法弹 Toast）
        notifyPending = true;
        try {
            Guard.install(lp.classLoader);
        } catch (Throwable t) {
            Logx.e("防护层安装失败", t);
        }
        try {
            ChatUi.install(lp.classLoader);
        } catch (Throwable t) {
            Logx.e("会话界面安装失败", t);
        }
    }

    /** 在宿主主线程弹提示的功能已迁移到 ChatUi 的首个 Activity 时机。 */

    @SuppressWarnings("unused")
    private static XC_MethodHook noop() {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
            }
        };
    }

    @SuppressWarnings("unused")
    private static Class<?> probe(ClassLoader cl, String name) {
        return XposedHelpers.findClassIfExists(name, cl);
    }
}
