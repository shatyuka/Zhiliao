package com.shatyuka.zhiliao.hooks;

import android.content.Context;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * 11.20.0 (42010) 变化：
 * <ul>
 *   <li>列表清理只走 {@code data}：11.20 的 {@code FeedList} 自身不声明
 *       {@code data}，仍通过继承自 {@code ZHObjectList} 的
 *       {@code public List<T> data} 承载条目（{@code getField("data")}
 *       解析到继承字段，声明类是 {@code ZHObjectList}）；泛型擦除不限制
 *       运行时元素，实际可为 {@code FeedAdvert}/{@code ListAd} 等
 *       {@code ZHObject} 子类，故按运行时类型 {@code FeedAdvert.isInstance}
 *       删除。{@code templates} 是 {@code List<ZHTemplateBeanModel>}
 *       （gaiax 样式包装：字段 {@code id}/{@code v}/
 *       {@code zhTemplate}），不是广告模型，绝不能按 {@code FeedAdvert}
 *       过滤——恒空且误导，已移除该死分支。旧版本 {@code data} 逻辑
 *       完整保留；{@code data} 缺失时仅打日志并安全空跑。</li>
 *   <li>{@code MorphAdHelper} 旧的 {@code resolve(Context,FeedAdvert,boolean,Boolean)}
 *       已改为 {@code resolveCommonAdParam(Context,FeedAdvert,boolean,boolean)}；
 *       {@code resolve(Context,ListAd,Boolean)} 仍存在。改按参数/返回类型结构
 *       解析这三种签名，缺失只打日志、不得让 init 失败。</li>
 *   <li>新增 ad_card 顶部焦点广告栏拦截：{@code AdCardViewInterfaceImpl}
 *       的 {@code void getAdCardView(回调接口, int)}，仅 {@code cardType == 1}
 *       时 {@code setResult(null)}。类/方法缺失只降级。</li>
 * </ul>
 */
public class FeedAd implements IHook {
    static Class<?> BasePagingFragment;
    static Class<?> FeedAdvert;
    static Class<?> ListAd;
    static Class<?> Advert;
    static Class<?> Ad;

    static Field FeedList_data;

    static Method resolveFeedAdParam;
    static Method resolveListAdParam;
    static Method Advert_isSlidingWindow;
    static Method Ad_isFloatAdCard;
    /** ad_card 模块的视图入口：void 方法 + (回调接口, int 卡片类型)。 */
    static Method adCardView;

    @Override
    public String getName() {
        return "去信息流广告";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        BasePagingFragment = classLoader.loadClass("com.zhihu.android.app.ui.fragment.paging.BasePagingFragment");
        try {
            FeedAdvert = classLoader.loadClass("com.zhihu.android.api.model.FeedAdvert");
            ListAd = classLoader.loadClass("com.zhihu.android.api.model.ListAd");
            Advert = classLoader.loadClass("com.zhihu.android.api.model.Advert");
            Ad = classLoader.loadClass("com.zhihu.android.api.model.Ad");
        } catch (ClassNotFoundException e) {
            FeedAdvert = classLoader.loadClass("com.zhihu.android.adbase.model.FeedAdvert");
            ListAd = classLoader.loadClass("com.zhihu.android.adbase.model.ListAd");
            Advert = classLoader.loadClass("com.zhihu.android.adbase.model.Advert");
            Ad = classLoader.loadClass("com.zhihu.android.adbase.model.Ad");
        }

        // FeedList.data: 旧版本声明字段 / 11.20 仅继承自 ZHObjectList
        // （public List<T> data，getField 可解析继承字段）。不存在则不启用。
        try {
            FeedList_data = classLoader.loadClass("com.zhihu.android.api.model.FeedList").getField("data");
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            FeedList_data = null;
        }
        if (FeedList_data == null) {
            safeLog("[Zhiliao][去信息流广告] FeedList 没有 data 字段（连 ZHObjectList 继承字段都没有），列表清理降级为仅 resolve/AdCard 拦截");
        }

        // 名字也收紧：8.49 还有 resolveForFeedRequestAdvance(Context,FeedAdvert,boolean,boolean)
        // 同形方法，语义不是广告参数解析，绝不能误钩。只认 resolve（旧）/
        // resolveCommonAdParam（11.20）两个名字 + 参数/返回结构。
        resolveFeedAdParam = findMorphAdMethod(
                method -> ("resolve".equals(method.getName()) || "resolveCommonAdParam".equals(method.getName()))
                        && method.getParameterTypes().length == 4 && method.getParameterTypes()[0] == Context.class
                        && method.getParameterTypes()[1] == FeedAdvert
                        && method.getParameterTypes()[2] == boolean.class
                        && (method.getParameterTypes()[3] == boolean.class || method.getParameterTypes()[3] == Boolean.class));
        if (resolveFeedAdParam == null) {
            safeLog("[Zhiliao][去信息流广告] MorphAdHelper 里没有 resolve/resolveCommonAdParam(Context,FeedAdvert,boolean,boolean|Boolean)，该条不装");
        }
        resolveListAdParam = findMorphAdMethod(method ->
                "resolve".equals(method.getName())
                        && method.getParameterTypes().length == 3 && method.getParameterTypes()[0] == Context.class
                        && method.getParameterTypes()[1] == ListAd && method.getParameterTypes()[2] == Boolean.class);
        if (resolveListAdParam == null) {
            safeLog("[Zhiliao][去信息流广告] MorphAdHelper 里没有 resolve(Context,ListAd,Boolean)，该条不装");
        }

        Advert_isSlidingWindow = findBooleanMethod(Advert, "isSlidingWindow");
        if (Advert_isSlidingWindow == null) {
            safeLog("[Zhiliao][去信息流广告] Advert 里没有 isSlidingWindow()，该条不装");
        }
        Ad_isFloatAdCard = findBooleanMethod(Ad, "isFloatAdCard");
        if (Ad_isFloatAdCard == null) {
            safeLog("[Zhiliao][去信息流广告] Ad 里没有 isFloatAdCard()，该条不装");
        }

        adCardView = findAdCardView(classLoader);
        if (adCardView == null) {
            safeLog("[Zhiliao][去信息流广告] 没有找到 ad_card 的 getAdCardView(回调,int)，顶部广告栏会漏");
        }
    }

    /** 在 MorphAdHelper 中按谓词找 boolean 返回的方法；MorphAdHelper 缺失返回 null。 */
    private interface MethodPredicate {
        boolean test(Method method);
    }

    private static Method findMorphAdMethod(MethodPredicate predicate) {
        if (Helper.MorphAdHelper == null) {
            return null;
        }
        for (Method method : Helper.MorphAdHelper.getDeclaredMethods()) {
            if (method.getReturnType() != boolean.class) {
                continue;
            }
            if (predicate.test(method)) {
                return method;
            }
        }
        return null;
    }

    private static Method findBooleanMethod(Class<?> clazz, String name) {
        if (clazz == null) {
            return null;
        }
        try {
            Method method = clazz.getMethod(name);
            return method.getReturnType() == boolean.class ? method : null;
        } catch (NoSuchMethodException | LinkageError e) {
            return null;
        }
    }

    private static Method findAdCardView(ClassLoader classLoader) {
        Class<?> adCardImpl;
        try {
            adCardImpl = classLoader.loadClass("com.zhihu.android.ad_card.AdCardViewInterfaceImpl");
        } catch (ClassNotFoundException e) {
            return null;
        }
        Method fallback = null;
        for (Method method : adCardImpl.getDeclaredMethods()) {
            Class<?>[] types = method.getParameterTypes();
            if (method.getReturnType() != void.class || types.length != 2
                    || types[1] != int.class || !types[0].isInterface()) {
                continue;
            }
            if ("getAdCardView".equals(method.getName())) {
                return method;
            }
            if (fallback == null) {
                fallback = method;
            }
        }
        return fallback;
    }

    static void safeLog(String message) {
        try {
            XposedBridge.log(message);
        } catch (Throwable t) {
            System.err.println(message);
        }
    }

    private static boolean enabled() {
        return Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_feedad", true);
    }

    private static void removeFeedAdverts(List<?> list) {
        if (list == null || list.isEmpty() || FeedAdvert == null) {
            return;
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            if (FeedAdvert.isInstance(list.get(i))) {
                list.remove(i);
            }
        }
    }

    // 包级可见：便于反射行为探针/同包测试直接调用；不做 public API。
    // 只清理继承自 ZHObjectList 的 data；templates（ZHTemplateBeanModel）
    // 不是广告模型，不处理。保守只删运行时 FeedAdvert（isInstance 含子类），
    // 不按父类 ListAd 删除，避免误删；data 为空或非 List 时直接返回。
    static void removeFromFeedListObject(Object feedList) {
        if (feedList == null || FeedList_data == null) {
            return;
        }
        // 声明类可能是 FeedList 自身（旧版本）或 ZHObjectList（11.20 继承）；
        // 任一情形下 isInstance 判定都正确，实例不是该类型时不读字段。
        if (!FeedList_data.getDeclaringClass().isInstance(feedList)) {
            return;
        }
        try {
            Object data = FeedList_data.get(feedList);
            if (data instanceof List) {
                removeFeedAdverts((List<?>) data);
            }
        } catch (IllegalAccessException | RuntimeException e) {
            safeLog("[Zhiliao][去信息流广告] 读取 FeedList.data 失败，列表清理跳过："
                    + e.getClass().getSimpleName());
        }
    }

    @Override
    public void hook() throws Throwable {
        XposedBridge.hookAllMethods(BasePagingFragment, "postRefreshSucceed", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
                if (!enabled() || param.args.length == 0) {
                    return;
                }
                removeFromFeedListObject(param.args[0]);
            }
        });
        XposedHelpers.findAndHookMethod(BasePagingFragment, "insertDataRangeToList", int.class, List.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!enabled() || param.args.length < 2) {
                    return;
                }
                if (param.args[1] instanceof List) {
                    removeFeedAdverts((List<?>) param.args[1]);
                }
            }
        });
        if (resolveFeedAdParam != null) {
            XposedBridge.hookMethod(resolveFeedAdParam, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        param.setResult(false);
                    }
                }
            });
        }
        if (resolveListAdParam != null) {
            XposedBridge.hookMethod(resolveListAdParam, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        param.setResult(false);
                    }
                }
            });
        }
        if (Advert_isSlidingWindow != null) {
            XposedBridge.hookMethod(Advert_isSlidingWindow, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        param.setResult(false);
                    }
                }
            });
        }
        if (Ad_isFloatAdCard != null) {
            XposedBridge.hookMethod(Ad_isFloatAdCard, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        param.setResult(false);
                    }
                }
            });
        }
        if (adCardView != null) {
            XposedBridge.hookMethod(adCardView, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!enabled() || param.args.length < 2) {
                        return;
                    }
                    // 只拦焦点图那一种（cardType == 1），其他卡片类型放行。
                    if (!(param.args[1] instanceof Integer) || (Integer) param.args[1] != 1) {
                        return;
                    }
                    param.setResult(null);
                }
            });
        }
    }
}
