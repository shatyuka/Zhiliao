package com.shatyuka.zhiliao.hooks;

import android.view.View;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class NavRes implements IHook {
    static Class<?> BottomNav;
    static Class<?> BottomNavBgViewExploreA;
    static Class<?> FeedConfigManager;

    static Field BottomNavBgViewExploreA_right;
    static Field BottomNavBgViewExploreA_center;

    @Override
    public String getName() {
        return "导航栏样式";
    }

    private static void log(String msg) {
        try {
            XposedBridge.log("[Zhiliao][NavRes] " + msg);
        } catch (Throwable ignored) {
            System.err.println("[Zhiliao][NavRes] " + msg);
        }
    }

    /** A field may only be used as a View when it is a non-static View-typed field. */
    private static Field viewFieldOrNull(Class<?> clazz, String name) {
        try {
            Field field = clazz.getDeclaredField(name);
            if (Modifier.isStatic(field.getModifiers()) || !View.class.isAssignableFrom(field.getType())) {
                log("BottomNavBgViewExploreA." + name + " is " + field.getType().getName()
                        + (Modifier.isStatic(field.getModifiers()) ? " static" : "")
                        + ", not a View field; refusing to bind it as a View");
                return null;
            }
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException ignored) {
            return null;
        }
    }

    /**
     * Resolve the (right, center) View pair of BottomNavBgViewExploreA.
     *
     * <p>Legacy 8.x declares View fields a/b/c and the hook used b (source)
     * and c (target). 11.20.0 declares View fields j/k/l plus a static
     * {@code int[][] m}; the old l/m fallback would bind m as a View and
     * crash with ClassCastException. So: (1) try the legacy names b/c,
     * requiring both to be non-static View fields; (2) try l/m under the
     * same type check (rejects 11.20.0's m); (3) fall back to all non-static
     * View fields sorted by name, taking the last two — the same
     * skip-the-first offset the legacy b/c mapping used (11.20.0: k/l).
     * The right/center correspondence cannot be proven statically, so the
     * chosen field names are logged and the runtime callback re-checks
     * {@code instanceof View} before any cast. Fewer than two View fields
     * disables only the nipple branch.
     */
    private static void resolveBgViewFields(Class<?> clazz) {
        BottomNavBgViewExploreA_right = null;
        BottomNavBgViewExploreA_center = null;

        Field right = viewFieldOrNull(clazz, "b");
        Field center = viewFieldOrNull(clazz, "c");
        if (right != null && center != null) {
            BottomNavBgViewExploreA_right = right;
            BottomNavBgViewExploreA_center = center;
            return;
        }
        right = viewFieldOrNull(clazz, "l");
        center = viewFieldOrNull(clazz, "m");
        if (right != null && center != null) {
            BottomNavBgViewExploreA_right = right;
            BottomNavBgViewExploreA_center = center;
            return;
        }

        List<Field> views = new ArrayList<>();
        for (Field field : clazz.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && View.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                views.add(field);
            }
        }
        Collections.sort(views, (a, b) -> a.getName().compareTo(b.getName()));
        if (views.size() < 2) {
            log("BottomNavBgViewExploreA has only " + views.size()
                    + " non-static View field(s); nipple branch disabled");
            return;
        }
        BottomNavBgViewExploreA_right = views.get(views.size() - 2);
        BottomNavBgViewExploreA_center = views.get(views.size() - 1);
        log("nipple View fields resolved by type: right=" + BottomNavBgViewExploreA_right.getName()
                + " center=" + BottomNavBgViewExploreA_center.getName()
                + " (all View fields: " + fieldNames(views) + ")");
    }

    private static String fieldNames(List<Field> fields) {
        StringBuilder sb = new StringBuilder();
        for (Field field : fields) {
            if (sb.length() > 0) sb.append(',');
            sb.append(field.getName());
        }
        return sb.toString();
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        try {
            BottomNav = classLoader.loadClass("com.zhihu.android.bottomnav.a");
            if (BottomNav.getDeclaredField("a").getType() != boolean.class)
                throw new ClassNotFoundException("com.zhihu.android.bottomnav.BottomNav");
        } catch (Throwable e) {
            try {
                BottomNav = classLoader.loadClass("com.zhihu.android.bottomnav.b");
                if (BottomNav.getDeclaredField("a").getType() != boolean.class)
                    throw new ClassNotFoundException("com.zhihu.android.bottomnav.BottomNav");
            } catch (Throwable e2) {
                BottomNav = classLoader.loadClass("com.zhihu.android.bottomnav.e");
                if (BottomNav.getDeclaredField("a").getType() != boolean.class)
                    throw new ClassNotFoundException("com.zhihu.android.bottomnav.BottomNav");
            }
        }
        try {
            BottomNavBgViewExploreA = classLoader.loadClass("com.zhihu.android.bottomnav.core.explore.BottomNavBgViewExploreA");
            resolveBgViewFields(BottomNavBgViewExploreA);
        } catch (ClassNotFoundException | LinkageError e) {
            BottomNavBgViewExploreA = null;
            BottomNavBgViewExploreA_right = null;
            BottomNavBgViewExploreA_center = null;
            log("BottomNavBgViewExploreA not found, nipple branch disabled: " + e.getMessage());
        }
        // FeedConfigManager: structural predicate (String,String,long,long,T,T).
        // In 11.20.0 this is com.zhihu.android.r0 (public ctor
        // (String,String,long,long,s0,s0)); the probe window plus the
        // jar-entry fallback in TargetResolver cover it. The predicate is
        // type-based, not name-based, so a single obfuscated name is never
        // the only path.
        try {
            FeedConfigManager = Helper.findClass(classLoader, "com.zhihu.android.", 0, 2,
                    (Class<?> FeedConfigManager) -> {
                        // getConstructors() 返回顺序未定义：遍历所有公开构造器，
                        // 任一满足 (String,String,long,long,T,T) 即命中（11.20 r0
                        // 为 (String,String,long,long,s0,s0)）。逐个 try/catch，
                        // 避免其他类的构造器访问触发 LinkageError 中断扫描。
                        try {
                            for (java.lang.reflect.Constructor<?> constructor : FeedConfigManager.getConstructors()) {
                                try {
                                    Class<?>[] types = constructor.getParameterTypes();
                                    if (types.length == 6 && types[0] == String.class && types[1] == String.class
                                            && types[2] == long.class && types[3] == long.class
                                            && types[4] == types[5]) {
                                        return true;
                                    }
                                } catch (Throwable ignored) {
                                    // 单个构造器不可访问时跳过，继续下一个。
                                }
                            }
                        } catch (Throwable ignored) {
                            // getConstructors() 本身抛 LinkageError 等：该类不命中。
                        }
                        return false;
                    });
        } catch (Throwable e) {
            FeedConfigManager = null;
            log("FeedConfigManager lookup failed, nav-res branch degraded: " + e);
        }
        if (FeedConfigManager == null) {
            log("FeedConfigManager not resolved, nav-res constructor hook disabled");
        }
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_navres", false)) {
            XposedHelpers.findAndHookMethod(BottomNav, "b", XC_MethodReplacement.returnConstant(null));
            if (FeedConfigManager != null) {
                XposedBridge.hookAllConstructors(FeedConfigManager, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        param.args[3] = 0;
                    }
                });
            }
        }

        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_nipple", false)) {
            if (BottomNavBgViewExploreA != null
                    && BottomNavBgViewExploreA_right != null
                    && BottomNavBgViewExploreA_center != null) {
                try {
                    XposedHelpers.findAndHookMethod(BottomNavBgViewExploreA, "setBackground", boolean.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                            Object rightObj = BottomNavBgViewExploreA_right.get(param.thisObject);
                            Object centerObj = BottomNavBgViewExploreA_center.get(param.thisObject);
                            // Never cast a non-View value: a mis-bound field
                            // (e.g. a static int[][]) must degrade, not crash.
                            if (rightObj instanceof View && centerObj instanceof View) {
                                ((View) centerObj).setBackground(((View) rightObj).getBackground());
                            }
                        }
                    });
                } catch (Throwable e) {
                    log("setBackground hook failed, nipple branch disabled: " + e);
                }
            } else {
                log("nipple branch disabled: BottomNavBgViewExploreA View fields unresolved");
            }
        }
    }
}
