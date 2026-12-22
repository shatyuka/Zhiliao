package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 11.20.0 (42010) 变化：
 * <ul>
 *   <li>sdk.launchad 的管理器已混淆为 {@code e}（字段 {@code b: okhttp3.OkHttpClient$Builder}，
 *       方法 {@code a(int,long,long,String) -> String}）。旧谓词只查固定字段名 {@code c}，
 *       且 {@code p} 也带 okhttp3 字段——改用「任意 okhttp3.* 字段 AND
 *       (int,long,long,String)->String 方法」双谓词结构定位，不写死 {@code e}。</li>
 *   <li>{@code isShowLaunchAd} 的实现类已混淆为 {@code app.util.t7}，实现
 *       {@code com.zhihu.android.ad.LaunchAdInterface}——优先按接口 assignable 结构定位，
 *       保留旧「方法名 isShowLaunchAd」探测为 fallback。</li>
 *   <li>新增可选的联投开屏拦截（AdCombineWatcher#checkData、
 *       AdLaunchStatus#isShowCombineAd/getSoSoCombineAdShow、
 *       AdSoSoServer#existAdFeedSoSoData，方法名未混淆）与唤醒开屏
 *       {@code showLaunchAd(String)}；目标缺失只跳过该条并打日志，不拖垮主链路。
 *       不做 context/database 缓存清理。</li>
 * </ul>
 */
public class LaunchAd implements IHook {
    static Class<?> AdNetworkManager;

    static Method isShowLaunchAd;
    static Method requestLaunchAd;
    static Method showLaunchAd;

    static Method combineCheckData;
    static Method isShowCombineAd;
    static Method isSoSoCombineAd;
    static Method existAdSoSoData;

    private static final String COMBINE_WATCHER = "com.zhihu.android.app.ui.fragment.ad.combine.AdCombineWatcher";
    private static final String AD_LAUNCH_STATUS = "com.zhihu.android.ad.launch.AdLaunchStatus";
    private static final String AD_SOSO_SERVER = "com.zhihu.android.ad.launch.AdSoSoServer";

    @Override
    public String getName() {
        return "去启动页广告";
    }

    @Override
    public void init(final ClassLoader classLoader) throws Throwable {
        AdNetworkManager = Helper.findClass(classLoader, "com.zhihu.android.sdk.launchad.",
                (Class<?> clazz) -> hasOkHttpField(clazz) && hasRequestLaunchAdSignature(clazz));
        if (AdNetworkManager == null) {
            throw new ClassNotFoundException("com.zhihu.android.sdk.launchad.AdNetworkManager");
        }
        requestLaunchAd = findRequestLaunchAd(AdNetworkManager);
        if (requestLaunchAd == null) {
            throw new NoSuchMethodException("com.zhihu.android.sdk.launchad.AdNetworkManager.requestLaunchAd(int,long,long,String)");
        }

        isShowLaunchAd = resolveIsShowLaunchAd(classLoader);
        if (isShowLaunchAd == null) {
            throw new NoSuchMethodException("com.zhihu.android.app.util.LaunchAdHelper.isShowLaunchAd()");
        }
        Class<?> launchAdHelper = isShowLaunchAd.getDeclaringClass();
        showLaunchAd = findShowLaunchAd(launchAdHelper);

        combineCheckData = resolveCombineCheckData(classLoader);
        isShowCombineAd = resolveStatusMethod(classLoader, AD_LAUNCH_STATUS, "isShowCombineAd");
        isSoSoCombineAd = resolveStatusMethod(classLoader, AD_LAUNCH_STATUS, "getSoSoCombineAdShow");
        existAdSoSoData = resolveStatusMethod(classLoader, AD_SOSO_SERVER, "existAdFeedSoSoData");
    }

    private static boolean hasOkHttpField(Class<?> clazz) {
        for (Field field : clazz.getDeclaredFields()) {
            if (field.getType().getName().startsWith("okhttp3.")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRequestLaunchAdSignature(Class<?> clazz) {
        return findRequestLaunchAd(clazz) != null;
    }

    /** 按签名 (int,long,long,String) -> String 定位，不依赖混淆后的方法名。 */
    private static Method findRequestLaunchAd(Class<?> clazz) {
        if (clazz == null) {
            return null;
        }
        for (Method method : clazz.getDeclaredMethods()) {
            if (method.getReturnType() == String.class
                    && Arrays.equals(method.getParameterTypes(),
                    new Class<?>[]{int.class, long.class, long.class, String.class})) {
                return method;
            }
        }
        return null;
    }

    private static Method resolveIsShowLaunchAd(ClassLoader classLoader) throws Throwable {
        Class<?> launchAdInterface = null;
        try {
            launchAdInterface = classLoader.loadClass("com.zhihu.android.ad.LaunchAdInterface");
        } catch (ClassNotFoundException ignored) {
            // 接口缺失时走旧方法名探测。
        }
        if (launchAdInterface != null) {
            final Class<?> iface = launchAdInterface;
            final Method[] found = new Method[1];
            Helper.findClass(classLoader, "com.zhihu.android.app.util.", 1, 10,
                    (Class<?> clazz) -> {
                        if (!iface.isAssignableFrom(clazz) || clazz == iface) {
                            return false;
                        }
                        Method method = findIsShowLaunchAd(clazz);
                        if (method != null) {
                            found[0] = method;
                            return true;
                        }
                        return false;
                    });
            if (found[0] != null) {
                return found[0];
            }
        }
        // 旧版本 fallback：只按方法名探测（返回 boolean）。
        final Method[] found = new Method[1];
        Helper.findClass(classLoader, "com.zhihu.android.app.util.", 1, 10,
                (Class<?> clazz) -> {
                    Method method = findIsShowLaunchAd(clazz);
                    if (method != null) {
                        found[0] = method;
                        return true;
                    }
                    return false;
                });
        return found[0];
    }

    private static Method findIsShowLaunchAd(Class<?> clazz) {
        try {
            Method method = clazz.getMethod("isShowLaunchAd");
            return method.getReturnType() == boolean.class ? method : null;
        } catch (NoSuchMethodException | LinkageError e) {
            return null;
        }
    }

    private static Method findShowLaunchAd(Class<?> helper) {
        try {
            return helper.getMethod("showLaunchAd", String.class);
        } catch (NoSuchMethodException e) {
            safeLog("[Zhiliao][去启动页广告] 没找到 showLaunchAd(String)，唤醒开屏这条不装");
            return null;
        }
    }

    /** 联投开屏数据闸门：类与方法名未混淆，缺失说明该版本没有这条链路，只跳过。 */
    private static Method resolveCombineCheckData(ClassLoader classLoader) {
        Class<?> watcher;
        try {
            watcher = classLoader.loadClass(COMBINE_WATCHER);
        } catch (ClassNotFoundException e) {
            return null;
        }
        for (Method method : watcher.getDeclaredMethods()) {
            if ("checkData".equals(method.getName()) && method.getParameterTypes().length == 0
                    && method.getReturnType() == boolean.class) {
                return method;
            }
        }
        safeLog("[Zhiliao][去启动页广告] " + COMBINE_WATCHER + " 里没有 checkData()，联投开屏这条不装");
        return null;
    }

    private static Method resolveStatusMethod(ClassLoader classLoader, String className, String methodName) {
        try {
            Method method = classLoader.loadClass(className).getMethod(methodName);
            if (method.getReturnType() != boolean.class) {
                safeLog("[Zhiliao][去启动页广告] " + className + "#" + methodName + " 返回类型不是 boolean，联投开屏这条不装");
                return null;
            }
            return method;
        } catch (ClassNotFoundException e) {
            return null;
        } catch (NoSuchMethodException | LinkageError e) {
            safeLog("[Zhiliao][去启动页广告] " + className + "#" + methodName + " 解析失败: " + e);
            return null;
        }
    }

    private static boolean enabled() {
        return Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_launchad", true);
    }

    /**
     * XposedBridge.log 在单元测试的 mockable android.jar 上会抛
     * RuntimeException；降级为 System.err，保证 init 不被日志拖垮。
     */
    static void safeLog(String message) {
        try {
            XposedBridge.log(message);
        } catch (Throwable t) {
            System.err.println(message);
        }
    }

    @Override
    public void hook() throws Throwable {
        if (isShowLaunchAd != null) {
            XposedBridge.hookMethod(isShowLaunchAd, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled())
                        param.setResult(false);
                }
            });
        }
        if (requestLaunchAd != null) {
            XposedBridge.hookMethod(requestLaunchAd, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        param.setResult("");
                    }
                }
            });
        }
        // 唤醒开屏（推送 / 外链拉起时弹的那支）不看 isShowLaunchAd。
        if (showLaunchAd != null) {
            XposedBridge.hookMethod(showLaunchAd, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled())
                        param.setResult(null);
                }
            });
        }
        if (combineCheckData != null) {
            XposedBridge.hookMethod(combineCheckData, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled())
                        param.setResult(false);
                }
            });
        }
        for (Method flag : new Method[]{isShowCombineAd, isSoSoCombineAd, existAdSoSoData}) {
            if (flag == null) {
                continue;
            }
            XposedBridge.hookMethod(flag, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled())
                        param.setResult(false);
                }
            });
        }
    }
}
