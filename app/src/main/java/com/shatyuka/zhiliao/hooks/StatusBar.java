package com.shatyuka.zhiliao.hooks;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.view.View;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class StatusBar implements IHook {
    static Class<?> CombinedDrawable;
    static Class<?> StatusBarDrawable;
    static Class<?> ThemeChangedEvent;

    static Method setColor;

    static Field CombinedDrawable_statusBarDrawable;

    @Override
    public String getName() {
        return "状态栏沉浸";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        // 窗口 0,2 覆盖 a..az（含 11.20.0 的 o0，索引 15）；TargetResolver 在
        // URLClassLoader 夹具上还会按 jar 条目兜底扫描整个 base.util. 前缀。
        Helper.findClass(classLoader, "com.zhihu.android.base.util.", 0, 2,
                (Class<?> StatusBarUtil) -> {
                    String className = StatusBarUtil.getName();
                    Class<?> combinedDrawable = classLoader.loadClass(className + "$a");
                    Class<?> statusBarDrawable = classLoader.loadClass(className + "$b");
                    if (!LayerDrawable.class.isAssignableFrom(combinedDrawable) || !Drawable.class.isAssignableFrom(statusBarDrawable))
                        return false;
                    // o0$a 中 j 是通用 Drawable，k 才是 o0$b；按类型校验才不会绑错接收者。
                    if (Helper.findFieldByType(combinedDrawable, statusBarDrawable) == null)
                        return false;
                    CombinedDrawable = combinedDrawable;
                    StatusBarDrawable = statusBarDrawable;
                    return true;
                });
        if (CombinedDrawable == null)
            throw new ClassNotFoundException("com.zhihu.android.base.util.StatusBarUtil$CombinedDrawable");

        try {
            ThemeChangedEvent = classLoader.loadClass("com.zhihu.android.app.event.ThemeChangedEvent");
        } catch (ClassNotFoundException e) {
            ThemeChangedEvent = null;
        }

        setColor = findSetColor(StatusBarDrawable);
        if (setColor == null)
            throw new NoSuchMethodException(StatusBarDrawable.getName() + ".setColor(int)");

        // 按类型定位（11.20.0 为 k）；旧名 b/j 仅作 fallback 且必须类型与 StatusBarDrawable 一致。
        CombinedDrawable_statusBarDrawable = Helper.findFieldByType(CombinedDrawable, StatusBarDrawable);
        if (CombinedDrawable_statusBarDrawable == null) {
            for (String name : new String[]{"b", "j"}) {
                try {
                    Field field = CombinedDrawable.getDeclaredField(name);
                    if (field.getType() == StatusBarDrawable) {
                        field.setAccessible(true);
                        CombinedDrawable_statusBarDrawable = field;
                        break;
                    }
                } catch (NoSuchFieldException ignore) {
                }
            }
        }
        if (CombinedDrawable_statusBarDrawable == null)
            throw new NoSuchFieldException(CombinedDrawable.getName() + ".statusBarDrawable");
    }

    @Override
    public void hook() throws Throwable {
        if (StatusBarDrawable == null || setColor == null)
            return;
        XposedHelpers.findAndHookConstructor(StatusBarDrawable, int.class, int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_statusbar", false))
                    param.args[0] = getStatusbarColor();
            }
        });
        XposedBridge.hookMethod(setColor, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_statusbar", false))
                    param.args[0] = getStatusbarColor();
            }
        });
        if (Helper.AnswerPagerFragment != null) {
            XposedHelpers.findAndHookMethod(Helper.AnswerPagerFragment, "onViewCreated", View.class, Bundle.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_statusbar", false)
                            && param.args.length > 0 && param.args[0] instanceof View)
                        ((View) param.args[0]).setBackgroundColor(getStatusbarColor());
                }
            });
        }

        if (ThemeChangedEvent != null && CombinedDrawable_statusBarDrawable != null) {
            XposedHelpers.findAndHookConstructor(ThemeChangedEvent, int.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                    if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_statusbar", false)) {
                        if (Helper.settingsView != null) {
                            Object background = ((View) Helper.settingsView).getBackground();
                            if (CombinedDrawable.isInstance(background)) {
                                Object statusBarDrawable = CombinedDrawable_statusBarDrawable.get(background);
                                if (statusBarDrawable != null)
                                    setColor.invoke(statusBarDrawable, 0);
                            }
                        }
                    }
                }
            });
        }
    }

    // setColor 不写死混淆名：找唯一（或优先名 a）void(int) 方法。
    static Method findSetColor(Class<?> statusBarDrawable) {
        Method fallback = null;
        for (Method method : statusBarDrawable.getDeclaredMethods()) {
            if (method.getParameterTypes().length != 1
                    || method.getParameterTypes()[0] != int.class
                    || method.getReturnType() != void.class) {
                continue;
            }
            if (method.getName().equals("a")) {
                method.setAccessible(true);
                return method;
            }
            if (fallback == null) {
                fallback = method;
            }
        }
        if (fallback != null) {
            fallback.setAccessible(true);
        }
        return fallback;
    }

    static int getStatusbarColor() {
        if (Helper.getDarkMode())
            return 0xFF121212;
        else
            return 0xFFFFFFFF;
    }
}
