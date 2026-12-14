package com.moyun.ink;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 会话界面钩子。
 *
 * 只 hook 一个点：Activity 生命周期。消息读取完全靠遍历 View 树（纯读），
 * 不碰宿主的网络、数据库、消息收发链路。
 */
public final class ChatUi {

    private ChatUi() {
    }

    public static void install(ClassLoader cl) {
        hookActivityLifecycle(cl);
    }

    private static void hookActivityLifecycle(ClassLoader cl) {
        try {
            Class<?> activityClass = XposedHelpers.findClass("android.app.Activity", cl);
            XposedBridge.hookAllMethods(activityClass, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object thiz = param.thisObject;
                    if (!(thiz instanceof Activity)) {
                        return;
                    }
                    try {
                        if (CoreModule.notifyPending
                                && "com.tencent.mm.ui.LauncherUI".equals(((Activity) thiz).getClass().getName())) {
                            CoreModule.notifyPending = false;
                            Tip.show((Activity) thiz, "墨韵已启用");
                        }
                        Controller.onResume((Activity) thiz);
                    } catch (Throwable t) {
                        Logx.w("onResume 处理失败: " + t);
                    }
                }
            });
            XposedBridge.hookAllMethods(activityClass, "onPause", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object thiz = param.thisObject;
                    if (!(thiz instanceof Activity)) {
                        return;
                    }
                    try {
                        Controller.onPause((Activity) thiz);
                    } catch (Throwable t) {
                        Logx.w("onPause 处理失败: " + t);
                    }
                }
            });
            XposedBridge.hookAllMethods(activityClass, "onDestroy", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object thiz = param.thisObject;
                    if (!(thiz instanceof Activity)) {
                        return;
                    }
                    try {
                        Controller.onDestroy((Activity) thiz);
                    } catch (Throwable t) {
                        Logx.w("onDestroy 处理失败: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            Logx.w("Activity 钩子失败: " + t);
        }
    }

    /** 不做额外初始化，保留扩展点。 */
    @SuppressWarnings("unused")
    private static void noop(Application app, Bundle b) {
    }

    @SuppressWarnings("unused")
    private static Method unused(Method m) {
        return m;
    }
}
