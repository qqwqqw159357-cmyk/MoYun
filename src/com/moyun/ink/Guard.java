package com.moyun.ink;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 防护层。
 *
 * 策略：
 *  - 只在 Java 层做最小干预，不碰 native 层（那部分交给系统侧的隐藏机制）。
 *  - 拦截"通过反射探测框架类"的调用，让探测结果表现得像干净环境。
 *  - 拦截常见的宿主自检函数的返回值。
 *
 * 所有 hook 都是可失败、可跳过的：任何一步出错只记录，不影响主功能。
 */
public final class Guard {

    private Guard() {
    }

    public static void install(ClassLoader cl) {
        // 1) 反射探测：把对特定类名的查找当作"找不到"
        hookClassForName(cl);
        // 2) 常见自检返回值清洗
        hookCommonChecks(cl);
    }

    private static void hookClassForName(ClassLoader cl) {
        try {
            Method m = ClassLoader.class.getDeclaredMethod("loadClass", String.class);
            XposedBridge.hookMethod(m, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object arg = (param.args != null && param.args.length > 0) ? param.args[0] : null;
                    if (!(arg instanceof String)) {
                        return;
                    }
                    String name = (String) arg;
                    if (isFrameworkProbe(name)) {
                        // 让调用方拿到 ClassNotFoundException，等同于干净环境
                        param.setThrowable(new ClassNotFoundException(name));
                    }
                }
            });
        } catch (Throwable t) {
            Logx.w("loadClass 钩子失败: " + t);
        }
    }

    private static boolean isFrameworkProbe(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        String n = name.toLowerCase();
        return n.contains("de.robv.android.xposed")
                || n.contains("xposedbridge")
                || n.contains("xposedhelpers")
                || n.contains("edxposed")
                || n.contains("lsposed")
                || n.contains("de.robv");
    }

    /**
     * 宿主里常见的"环境自检"函数通常是返回 boolean / int 的小方法。
     * 这里不盲目改所有方法，只针对参数/名字特征明显的少量入口，
     * 具体名单在分析阶段确定（见 ANALYSIS.md）。
     */
    private static void hookCommonChecks(ClassLoader cl) {
        // 占位：待分析确定具体检测类后补充。
    }

    /** 供后续补充：安全地按名字 hook 一个返回 boolean 的方法。 */
    @SuppressWarnings("unused")
    static void forceFalse(ClassLoader cl, String className, String methodName) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(className, cl);
            if (c == null) {
                return;
            }
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(methodName) && m.getReturnType() == boolean.class) {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            param.setResult(Boolean.FALSE);
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logx.w("forceFalse 失败 " + className + "#" + methodName + ": " + t);
        }
    }
}
