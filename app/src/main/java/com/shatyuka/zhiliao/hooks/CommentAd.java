package com.shatyuka.zhiliao.hooks;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 11.20.0 (42010) 变化：
 * <ul>
 *   <li>{@code MorphAdHelper} 已无 {@code resolveCommentAdParam}（7 个方法
 *       里没有）。改按签名 {@code (Context, CommentListAd, Boolean) -> boolean}
 *       在 MorphAdHelper 内结构定位，方法名不写死；缺失时不让 init 失败。</li>
 *   <li>不盲钩通用 {@code resolve(Context, ListAd, Boolean)}：{@code CommentListAd}
 *       是 {@code FeedAdvert} 的子类、{@code FeedAdvert} 又是 {@code ListAd}
 *       子类，通用 resolve 同样服务信息流/回答广告，钩它会与 FeedAd/AnswerListAd
 *       的语义冲突。改为找评论广告 ViewHolder 的绑定方法：
 *       非抽象 {@code RecyclerView.ViewHolder} 子类中唯一一个实例
 *       {@code void bind(CommentListAd)} 方法（11.20 为
 *       {@code CommentDynamicAdViewHolderV70#J1}，类名未混淆；
 *       8.49 为同名类 {@code #a}）。</li>
 *   <li>两条路径都缺失时：init 显式打日志声明降级（不抛异常、不空 catch
 *       吞错），hook() 安全空跑；旧版本行为（resolveCommentAdParam）
 *       完整保留。</li>
 * </ul>
 */
public class CommentAd implements IHook {
    static Class<?> CommentListAd;
    static Class<?> ViewHolder;
    static Method resolveCommentAdParam;
    static Method bindCommentAd;
    static Field itemView;

    /** 降级标记：init 显式声明「本版本无可用评论广告拦截目标」。 */
    static boolean degraded;

    private static final String[] LEGACY_MODELS = {
            "com.zhihu.android.api.model.CommentListAd",
            "com.zhihu.android.adbase.model.CommentListAd",
    };
    private static final String[] LEGACY_HOLDERS = {
            "com.zhihu.android.comment.holder.CommentDynamicAdViewHolderV70",
            "com.zhihu.android.comment.holder.BaseCommentDynamicAdViewHolder",
    };

    @Override
    public String getName() {
        return "去评论广告";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        CommentListAd = null;
        ViewHolder = null;
        resolveCommentAdParam = null;
        bindCommentAd = null;
        itemView = null;
        degraded = false;

        try {
            ViewHolder = classLoader.loadClass("androidx.recyclerview.widget.RecyclerView$ViewHolder");
            itemView = ViewHolder.getField("itemView");
        } catch (ClassNotFoundException | NoSuchFieldException | LinkageError e) {
            safeLog("[Zhiliao][去评论广告] RecyclerView.ViewHolder/itemView 解析失败，ViewHolder 绑定路径不可用: " + e);
            ViewHolder = null;
            itemView = null;
        }

        CommentListAd = loadLegacyModel(classLoader);
        if (CommentListAd == null) {
            degraded = true;
            safeLog("[Zhiliao][去评论广告] 未找到 CommentListAd 模型，本版本降级：评论广告不拦截");
            return;
        }

        if (Helper.MorphAdHelper != null) {
            resolveCommentAdParam = findResolveCommentAdParam(Helper.MorphAdHelper);
        }

        if (resolveCommentAdParam == null && ViewHolder != null) {
            Class<?> holder = loadLegacyHolder(classLoader);
            if (holder != null) {
                bindCommentAd = findBindMethod(holder);
                if (bindCommentAd == null) {
                    safeLog("[Zhiliao][去评论广告] " + holder.getName() + " 里没有唯一实例 void bind(CommentListAd) 方法，ViewHolder 路径不装");
                }
            }
        }

        if (resolveCommentAdParam == null && bindCommentAd == null) {
            degraded = true;
            safeLog("[Zhiliao][去评论广告] MorphAdHelper 无 resolveCommentAdParam 且未找到评论广告 ViewHolder 绑定方法，"
                    + "本版本降级：评论广告不拦截（不钩通用 resolve，避免与 FeedAd/AnswerListAd 冲突）");
        }
    }

    private static Class<?> loadLegacyModel(ClassLoader classLoader) {
        for (String name : LEGACY_MODELS) {
            try {
                Class<?> clazz = classLoader.loadClass(name);
                // 必须是 FeedAdvert 的具体子类（CommentListAd 继承 FeedAdvert），
                // 避免同名顶替类被当成评论广告模型。
                if (clazz != null && !Modifier.isAbstract(clazz.getModifiers())
                        && isSubclassOf(clazz, "FeedAdvert")) {
                    return clazz;
                }
            } catch (ClassNotFoundException | LinkageError e) {
                // 候选包逐个尝试。
            }
        }
        return null;
    }

    /** 沿已加载超类链找 simpleName（CommentListAd 继承 FeedAdvert）。 */
    private static boolean isSubclassOf(Class<?> clazz, String simpleName) {
        for (Class<?> current = clazz.getSuperclass(); current != null && current != Object.class; current = current.getSuperclass()) {
            if (simpleName.equals(current.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    /** 按签名 (Context, CommentListAd, Boolean) -> boolean 在 MorphAdHelper 内找，方法名不写死。 */
    private static Method findResolveCommentAdParam(Class<?> morphAdHelper) {
        for (Method method : morphAdHelper.getDeclaredMethods()) {
            if (method.getReturnType() == boolean.class
                    && Arrays.equals(method.getParameterTypes(),
                    new Class<?>[]{Context.class, CommentListAd, Boolean.class})) {
                return method;
            }
        }
        return null;
    }

    private static Class<?> loadLegacyHolder(ClassLoader classLoader) {
        for (String name : LEGACY_HOLDERS) {
            try {
                Class<?> clazz = classLoader.loadClass(name);
                if (looksLikeAdViewHolder(clazz)) {
                    return clazz;
                }
            } catch (ClassNotFoundException | LinkageError e) {
                // 候选逐个尝试。
            }
        }
        return null;
    }

    /** 广告 ViewHolder：ViewHolder 的非抽象具体子类，且有唯一实例 void(CommentListAd) 绑定方法。 */
    private static boolean looksLikeAdViewHolder(Class<?> clazz) {
        if (clazz == null || ViewHolder == null || clazz == ViewHolder
                || Modifier.isAbstract(clazz.getModifiers())
                || !ViewHolder.isAssignableFrom(clazz)) {
            return false;
        }
        return findBindMethod(clazz) != null;
    }

    /** 绑定方法：实例方法、返回 void、参数恰好是 CommentListAd、且唯一；不唯一宁可不挂。 */
    private static Method findBindMethod(Class<?> holder) {
        Method result = null;
        for (Method method : holder.getDeclaredMethods()) {
            int modifiers = method.getModifiers();
            if (Modifier.isStatic(modifiers) || Modifier.isAbstract(modifiers)
                    || method.isBridge() || method.isSynthetic()
                    || method.getReturnType() != void.class
                    || !Arrays.equals(method.getParameterTypes(), new Class<?>[]{CommentListAd})) {
                continue;
            }
            if (result != null) {
                return null;
            }
            result = method;
        }
        if (result != null) {
            result.setAccessible(true);
        }
        return result;
    }

    private static boolean enabled() {
        return Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_commentad", true);
    }

    static void safeLog(String message) {
        try {
            XposedBridge.log(message);
        } catch (Throwable t) {
            System.err.println(message);
        }
    }

    @Override
    public void hook() throws Throwable {
        if (resolveCommentAdParam != null) {
            XposedBridge.hookMethod(resolveCommentAdParam, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        param.setResult(false);
                    }
                }
            });
        }
        if (bindCommentAd != null && ViewHolder != null && itemView != null) {
            XposedBridge.hookMethod(bindCommentAd, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                    if (!enabled() || param.thisObject == null || !ViewHolder.isInstance(param.thisObject)) {
                        return;
                    }
                    Object value = itemView.get(param.thisObject);
                    if (!(value instanceof View)) {
                        return;
                    }
                    View view = (View) value;
                    view.setVisibility(View.GONE);
                    ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
                    if (layoutParams != null) {
                        layoutParams.height = 0;
                        view.setLayoutParams(layoutParams);
                    }
                    param.setResult(null);
                }
            });
        }
        // degraded 时两条路径都为空：安全空跑，不抛异常、不伪造成功。
    }
}
