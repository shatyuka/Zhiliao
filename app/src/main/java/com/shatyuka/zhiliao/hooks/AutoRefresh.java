package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class AutoRefresh implements IHook {
    static Method returnTopOrRefresh;
    static Method returnTopAndRefresh;
    static Method tryRefresh;
    static Method fetchFeed;
    static Method ui2_refresh;
    static Method ui2_refreshWithType;
    static Method ui2_postRefreshSucceed;

    static Field Params_nextUrl;

    boolean refreshSucceed;

    @Override
    public String getName() {
        return "禁止自动刷新";
    }

    private static void log(String msg) {
        try {
            XposedBridge.log("[Zhiliao][AutoRefresh] " + msg);
        } catch (Throwable ignored) {
            System.err.println("[Zhiliao][AutoRefresh] " + msg);
        }
    }

    /**
     * Resolve a BaseTabChildFragment entry by its stable name first, then
     * by the legacy obfuscated single-letter name. Each entry resolves
     * independently so one missing entry never masks the other.
     */
    private static Method resolveBooleanMethod(Class<?> clazz, String named, String obfuscated) {
        try {
            return clazz.getMethod(named, boolean.class);
        } catch (NoSuchMethodException ignored) {
            try {
                return clazz.getMethod(obfuscated, boolean.class);
            } catch (NoSuchMethodException ignored2) {
                return null;
            }
        }
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        try {
            Class<?> BaseTabChildFragment = classLoader.loadClass("com.zhihu.android.app.feed.ui.fragment.BaseTabChildFragment");
            // Valid in 11.20.0: public int returnTopOrRefresh(boolean).
            // returnTopAndRefresh(boolean) is gone in 11.20.0.
            returnTopOrRefresh = resolveBooleanMethod(BaseTabChildFragment, "returnTopOrRefresh", "a");
            if (returnTopOrRefresh == null) {
                log("BaseTabChildFragment.returnTopOrRefresh(boolean) missing, skipping that target");
            } else if (returnTopOrRefresh.getReturnType() != int.class
                    && returnTopOrRefresh.getReturnType() != Integer.class) {
                log("returnTopOrRefresh return type is " + returnTopOrRefresh.getReturnType().getName()
                        + " (expected int); hook will block by result instead of returning 1");
            }
            returnTopAndRefresh = resolveBooleanMethod(BaseTabChildFragment, "returnTopAndRefresh", "b");
            if (returnTopAndRefresh == null) {
                log("BaseTabChildFragment.returnTopAndRefresh(boolean) missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("BaseTabChildFragment not found: " + e.getMessage());
        }

        try {
            Class<?> FeedAutoRefreshManager = classLoader.loadClass("com.zhihu.android.app.feed.util.FeedAutoRefreshManager");
            findTryRefreshMethod(FeedAutoRefreshManager);
        } catch (Throwable e) {
            try {
                Helper.findClass(classLoader, "com.zhihu.android.app.feed.util.", 0, 1, this::findTryRefreshMethod);
            } catch (Throwable e2) {
                log("FeedAutoRefreshManager lookup failed: " + e2);
            }
        }
        // Valid in 11.20.0: FeedAutoRefreshManager.E(long, int, dy1.l, hc0.m)
        // satisfies the structural predicate (void, 4 params, long, int,
        // interface, abstract class).
        if (tryRefresh == null) {
            log("FeedAutoRefreshManager tryRefresh not resolved, skipping that target");
        }

        // Legacy fetchFeed source: com.zhihu.android.app.feed.ui2.feed.a.*
        // The package has 0 classes in 11.20.0, so this stays null there
        // and is skipped; a resolution failure must not abort init.
        try {
            Helper.findClass(classLoader, "com.zhihu.android.app.feed.ui2.feed.a.", 0, 1,
                    (Class<?> clazz) -> {
                        if (clazz.getDeclaredField("c").getType() == AtomicBoolean.class) {
                            Class<?> FeedRemoteDataSource = clazz.getDeclaredField("a").getType();
                            Method[] methods = FeedRemoteDataSource.getMethods();
                            for (Method method : methods) {
                                if ((method.getParameterCount() == 2 && method.getParameterTypes()[1] != Object.class) ||
                                        (method.getParameterCount() == 3 && method.getParameterTypes()[2] == boolean.class)) {
                                    Class<?> FeedParams = method.getParameterTypes()[0];
                                    Params_nextUrl = FeedParams.getDeclaredField("f");
                                    Params_nextUrl.setAccessible(true);
                                    fetchFeed = method;
                                    return true;
                                }
                            }
                        }
                        return false;
                    });
        } catch (Throwable e) {
            log("ui2.feed.a.* fetchFeed lookup failed: " + e);
        }
        if (fetchFeed == null) {
            log("fetchFeed not resolved (ui2.feed.a.* empty in 11.20.0), skipping that target");
        }

        try {
            Class<?> FeedFragment = classLoader.loadClass("com.zhihu.android.app.feed.ui2.feed.FeedFragment");
            try {
                ui2_refresh = FeedFragment.getDeclaredMethod("refresh", boolean.class);
            } catch (NoSuchMethodException ignored) {
                log("FeedFragment.refresh(boolean) missing, skipping that target");
            }
            Method[] methods = FeedFragment.getMethods();
            for (Method method : methods) {
                if (method.getName().equals("a") && method.getParameterCount() == 2 && method.getParameterTypes()[0] == boolean.class) {
                    ui2_refreshWithType = method;
                    break;
                }
            }
            // 11.20.0 exposes sb(boolean, hc0.m) / vl(boolean, hc0.m) in
            // place of the old a(boolean, refreshType). Their semantics
            // are not statically proven, so they are deliberately NOT
            // hooked: hooking an unproven refresh entry could break
            // manual refresh. Only the legacy a(boolean, X) name is used.
            if (ui2_refreshWithType == null) {
                for (Method method : methods) {
                    if ((method.getName().equals("sb") || method.getName().equals("vl"))
                            && method.getParameterCount() == 2 && method.getParameterTypes()[0] == boolean.class) {
                        log("FeedFragment." + method.getName() + "(boolean, "
                                + method.getParameterTypes()[1].getName()
                                + ") present but semantics unproven, not hooked");
                        break;
                    }
                }
            }
            try {
                Class<?> ZHObjectList = classLoader.loadClass("com.zhihu.android.api.model.ZHObjectList");
                ui2_postRefreshSucceed = FeedFragment.getDeclaredMethod("postRefreshSucceed", ZHObjectList);
            } catch (Throwable e) {
                // ZHObjectList missing or no postRefreshSucceed overload:
                // degrade this target only, keep ui2_refresh.
                log("FeedFragment.postRefreshSucceed(ZHObjectList) missing, skipping that target: " + e);
            }
        } catch (ClassNotFoundException e) {
            log("FeedFragment not found: " + e.getMessage());
        }
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_autorefresh", false)) {
            if (returnTopOrRefresh != null) {
                XposedBridge.hookMethod(returnTopOrRefresh, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if ((boolean) param.args[0]) {
                            // 11.20.0 / legacy: returns int, 1 = already at
                            // top, suppresses the refresh. Non-int returns
                            // fall back to blocking by result.
                            if (returnTopOrRefresh.getReturnType() == int.class
                                    || returnTopOrRefresh.getReturnType() == Integer.class) {
                                param.setResult(1);
                            } else {
                                param.setResult(null);
                            }
                        }
                    }
                });
            }
            if (returnTopAndRefresh != null) {
                XposedBridge.hookMethod(returnTopAndRefresh, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(null);
                    }
                });
            }
            if (tryRefresh != null) {
                XposedBridge.hookMethod(tryRefresh, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.setResult(null);
                    }
                });
            }
            if (fetchFeed != null) {
                XposedBridge.hookMethod(fetchFeed, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        if (Params_nextUrl == null || param.args.length == 0 || param.args[0] == null) {
                            return;
                        }
                        String nextUrl = (String) Params_nextUrl.get(param.args[0]);
                        if (nextUrl == null) {
                            param.setResult(null);
                        }
                    }
                });
            }
            if (ui2_refresh != null) {
                XposedBridge.hookMethod(ui2_refresh, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.args[0] = true;
                    }
                });
            }
            if (ui2_refreshWithType != null) {
                XposedBridge.hookMethod(ui2_refreshWithType, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        refreshSucceed = false;
                    }
                });
            }
            if (ui2_postRefreshSucceed != null) {
                XposedBridge.hookMethod(ui2_postRefreshSucceed, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                        if (refreshSucceed) {
                            param.setResult(null);
                        } else {
                            refreshSucceed = true;
                        }
                    }
                });
            }
        }
    }

    private boolean findTryRefreshMethod(Class<?> clazz) {
        Method[] methods = clazz.getDeclaredMethods();
        for (Method method : methods) {
            if (method.getReturnType() == void.class && method.getParameterCount() == 4 &&
                    method.getParameterTypes()[0] == long.class &&
                    method.getParameterTypes()[1] == int.class &&
                    (method.getParameterTypes()[2].getModifiers() & Modifier.INTERFACE) != 0 &&
                    (method.getParameterTypes()[3].getModifiers() & Modifier.ABSTRACT) != 0
            ) {
                tryRefresh = method;
                return true;
            }
        }
        return false;
    }
}
