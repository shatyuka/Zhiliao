package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class FullScreen implements IHook {
    static Class<?> ClearScreenHelper_lambda;
    static Method ClearScreenToolBarView_enterClearScreen;
    static Method UnifyClearScreenToolBarView_enterClearScreen;
    static Method MixClearScreenToolBarView_enterClearScreen;
    static Method AnswerClearScreenToolBarView_enterClearScreen;

    @Override
    public String getName() {
        return "禁止进入全屏模式";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        // 11.20.0 旧匿名类 d$c 已不存在，改钩具名 void 无参 enterClearScreen()
        // （只拦进入，不碰 exitClearScreen），存在哪些钩哪些，单类找不到不抛。
        MixClearScreenToolBarView_enterClearScreen = findEnterClearScreen(classLoader,
                "com.zhihu.android.mix.mixshort.clearscreen.ClearScreenToolBarView");
        AnswerClearScreenToolBarView_enterClearScreen = findEnterClearScreen(classLoader,
                "com.zhihu.android.answer.module.mixshort.clearscreen.AnswerClearScreenToolBarView");
        ClearScreenToolBarView_enterClearScreen = findEnterClearScreen(classLoader,
                "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.ClearScreenToolBarView");
        UnifyClearScreenToolBarView_enterClearScreen = findEnterClearScreen(classLoader,
                "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.UnifyClearScreenToolBarView");
        // 旧版本匿名类 fallback。
        ClearScreenHelper_lambda = loadClassOrNull(classLoader,
                "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.d$c");
        if (ClearScreenToolBarView_enterClearScreen == null && UnifyClearScreenToolBarView_enterClearScreen == null
                && MixClearScreenToolBarView_enterClearScreen == null && AnswerClearScreenToolBarView_enterClearScreen == null
                && ClearScreenHelper_lambda == null) {
            // 旧版本（如 6.x–8.4）这些类都不存在，原有行为是 no-op；显式降级日志，不抛错。
            safeLog("no enterClearScreen target and no legacy d$c resolved; fullscreen hook degraded to no-op");
        }
    }

    @Override
    public void hook() throws Throwable {
        XC_MethodHook blockEnterClearScreen = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_fullscreen", false)) {
                    // before 阶段 setResult 会跳过原方法执行。
                    param.setResult(null);
                }
            }
        };
        Method[] targets = {
                ClearScreenToolBarView_enterClearScreen,
                UnifyClearScreenToolBarView_enterClearScreen,
                MixClearScreenToolBarView_enterClearScreen,
                AnswerClearScreenToolBarView_enterClearScreen
        };
        for (Method target : targets) {
            if (target != null) {
                XposedBridge.hookMethod(target, blockEnterClearScreen);
            }
        }
        if (ClearScreenHelper_lambda != null) {
            XposedHelpers.findAndHookMethod(ClearScreenHelper_lambda, "invoke", blockEnterClearScreen);
        }
    }

    // 与其他 hook 相同的日志防护：单元测试下 XposedBridge.log 在 stub
    // android.jar 会抛 RuntimeException("Stub!")，回退 System.err。
    private static void safeLog(String msg) {
        try {
            XposedBridge.log("[Zhiliao][FullScreen] " + msg);
        } catch (Throwable ignored) {
            System.err.println("[Zhiliao][FullScreen] " + msg);
        }
    }

    // 沿继承链找声明的 void 无参 enterClearScreen（子类如 Unify/Answer 会覆写，
    // 父类声明也算命中）；找不到返回 null 而非抛异常。
    private static Method findEnterClearScreen(ClassLoader classLoader, String className) {
        Class<?> clazz = loadClassOrNull(classLoader, className);
        if (clazz == null) {
            return null;
        }
        for (Class<?> current = clazz; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod("enterClearScreen");
                if (method.getParameterTypes().length == 0 && method.getReturnType() == void.class) {
                    method.setAccessible(true);
                    return method;
                }
            } catch (NoSuchMethodException ignore) {
            }
        }
        try {
            Method method = clazz.getMethod("enterClearScreen");
            if (method.getParameterTypes().length == 0 && method.getReturnType() == void.class) {
                return method;
            }
        } catch (NoSuchMethodException ignore) {
        }
        return null;
    }

    static Class<?> loadClassOrNull(ClassLoader classLoader, String name) {
        try {
            return classLoader.loadClass(name);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
