package com.shatyuka.zhiliao.hooks;

import android.view.View;
import android.view.ViewGroup;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class RedDot implements IHook {
    static Class<?> FeedsTabsFragment;
    static Class<?> NotiMsgModel;
    static Class<?> ViewModel;

    static Method FeedsTabsFragment_onUnReadCountLoaded;
    static Method NotiMsgModel_getUnreadCount;
    static Method ZHMainTabLayout_updateBadges;
    static Method BottomNavMenuItemView_setUnreadCount;
    static Method BottomNavMenuItemViewForIconOnly_setUnreadCount;
    static Method BaseBottomNavMenuItemView_setNavBadge;
    static Method NotiUnreadCountKt_hasUnread;
    static Method IconWithDotAndCountView_setUnreadCount;
    static Method CountDotView_setUnreadCount;
    static Method BaseFeedFollowAvatarViewHolder_setUnreadTipVisibility;
    static Method RevisitView_getCanShowRedDot;

    @Override
    public String getName() {
        return "不显示小红点";
    }

    private static void log(String msg) {
        try {
            XposedBridge.log("[Zhiliao][RedDot] " + msg);
        } catch (Throwable ignored) {
            System.err.println("[Zhiliao][RedDot] " + msg);
        }
    }

    /** First declared method named {@code name} in the class hierarchy, or null. */
    private static Method findMethodByName(Class<?> clazz, String name) {
        for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method method : c.getDeclaredMethods()) {
                if (method.getName().equals(name)) {
                    return method;
                }
            }
        }
        return null;
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        try {
            FeedsTabsFragment = classLoader.loadClass("com.zhihu.android.app.feed.ui.fragment.FeedsTabsFragment");
            FeedsTabsFragment_onUnReadCountLoaded = findMethodByName(FeedsTabsFragment, "onUnReadCountLoaded");
            if (FeedsTabsFragment_onUnReadCountLoaded == null) {
                log("FeedsTabsFragment.onUnReadCountLoaded missing (11.20.0+), skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("FeedsTabsFragment not found: " + e.getMessage());
        }
        try {
            NotiMsgModel = classLoader.loadClass("com.zhihu.android.notification.model.viewmodel.NotiMsgModel");
            NotiMsgModel_getUnreadCount = findMethodByName(NotiMsgModel, "getUnreadCount");
            if (NotiMsgModel_getUnreadCount == null) {
                log("NotiMsgModel.getUnreadCount missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("NotiMsgModel not found: " + e.getMessage());
        }
        try {
            ViewModel = classLoader.loadClass("com.zhihu.android.app.feed.ui.fragment.help.tabhelp.model.ViewModel");
        } catch (ClassNotFoundException ignored) {
            log("help.tabhelp ViewModel not found, skipping that target");
        }

        // Legacy-only target: ZHMainTabLayout.d() (updateBadges). Gone in
        // 11.20.0 (class has only resetStyle()). Kept as a fallback for
        // older versions where the name still hits.
        try {
            Class<?> ZHMainTabLayout = classLoader.loadClass("com.zhihu.android.app.ui.widget.ZHMainTabLayout");
            ZHMainTabLayout_updateBadges = ZHMainTabLayout.getDeclaredMethod("d");
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            log("ZHMainTabLayout.d() missing, skipping that target");
        }

        // Legacy-only target: NotiUnreadCountKt.hasUnread(int). Gone in
        // 11.20.0 (only MAX_UNREAD_COUNT remains).
        try {
            Class<?> NotiUnreadCountKt = classLoader.loadClass("com.zhihu.android.notification.model.NotiUnreadCountKt");
            NotiUnreadCountKt_hasUnread = NotiUnreadCountKt.getMethod("hasUnread", int.class);
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            log("NotiUnreadCountKt.hasUnread(int) missing, skipping that target");
        }

        // Valid in 11.20.0: BottomNavMenuItemView.c(int) and
        // BottomNavMenuItemViewForIconOnly.c(int) — the unique (int)
        // declared method of each class. Resolved per class so a single
        // missing class cannot fail the whole hook.
        try {
            Class<?> BottomNavMenuItemView = classLoader.loadClass("com.zhihu.android.bottomnav.core.BottomNavMenuItemView");
            BottomNavMenuItemView_setUnreadCount = Helper.getMethodByParameterTypes(BottomNavMenuItemView, int.class);
            if (BottomNavMenuItemView_setUnreadCount == null) {
                log("BottomNavMenuItemView (int) method missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("BottomNavMenuItemView not found: " + e.getMessage());
        }
        try {
            Class<?> BottomNavMenuItemViewForIconOnly = classLoader.loadClass("com.zhihu.android.bottomnav.core.BottomNavMenuItemViewForIconOnly");
            BottomNavMenuItemViewForIconOnly_setUnreadCount = Helper.getMethodByParameterTypes(BottomNavMenuItemViewForIconOnly, int.class);
            if (BottomNavMenuItemViewForIconOnly_setUnreadCount == null) {
                log("BottomNavMenuItemViewForIconOnly (int) method missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("BottomNavMenuItemViewForIconOnly not found: " + e.getMessage());
        }

        try {
            Class<?> BaseBottomNavMenuItemView = classLoader.loadClass("com.zhihu.android.bottomnav.core.BaseBottomNavMenuItemView");
            Class<?> NavBadge = classLoader.loadClass("com.zhihu.android.bottomnav.api.model.NavBadge");
            BaseBottomNavMenuItemView_setNavBadge = Helper.getMethodByParameterTypes(BaseBottomNavMenuItemView, NavBadge);
            if (BaseBottomNavMenuItemView_setNavBadge == null) {
                log("BaseBottomNavMenuItemView (NavBadge) method missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("BaseBottomNavMenuItemView/NavBadge not found: " + e.getMessage());
        }

        // Valid in 11.20.0: IconWithDotAndCountView.r1(int, boolean, int).
        try {
            Class<?> IconWithDotAndCountView = classLoader.loadClass("com.zhihu.android.community_base.view.icon.IconWithDotAndCountView");
            IconWithDotAndCountView_setUnreadCount = Helper.getMethodByParameterTypes(IconWithDotAndCountView, int.class, boolean.class, int.class);
            if (IconWithDotAndCountView_setUnreadCount == null) {
                log("IconWithDotAndCountView (int,boolean,int) method missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("IconWithDotAndCountView not found: " + e.getMessage());
        }

        // Valid in 11.20.0: CountDotView.h(int, boolean).
        try {
            Class<?> CountDotView = classLoader.loadClass("com.zhihu.android.notification.widget.CountDotView");
            CountDotView_setUnreadCount = Helper.getMethodByParameterTypes(CountDotView, int.class, boolean.class);
            if (CountDotView_setUnreadCount == null) {
                log("CountDotView (int,boolean) method missing, skipping that target");
            }
        } catch (ClassNotFoundException e) {
            log("CountDotView not found: " + e.getMessage());
        }

        // recentlyviewed fallback (11.20.0): the moments.* holder is gone,
        // the recentlyviewed.* holder carries R1(View, boolean).
        Class<?> BaseFeedFollowAvatarViewHolder = null;
        try {
            BaseFeedFollowAvatarViewHolder = classLoader.loadClass("com.zhihu.android.moments.viewholders.BaseFeedFollowAvatarViewHolder");
        } catch (ClassNotFoundException ignored) {
            try {
                BaseFeedFollowAvatarViewHolder = classLoader.loadClass("com.zhihu.android.recentlyviewed.ui.viewholder.BaseFeedFollowAvatarViewHolder");
            } catch (ClassNotFoundException ignored2) {
                log("BaseFeedFollowAvatarViewHolder not found in moments.* or recentlyviewed.*, skipping that target");
            }
        }
        if (BaseFeedFollowAvatarViewHolder != null) {
            BaseFeedFollowAvatarViewHolder_setUnreadTipVisibility = Helper.getMethodByParameterTypes(BaseFeedFollowAvatarViewHolder, View.class, boolean.class);
            if (BaseFeedFollowAvatarViewHolder_setUnreadTipVisibility == null) {
                log("BaseFeedFollowAvatarViewHolder (View,boolean) method missing, skipping that target");
            }
        }

        // RevisitView.getCanShowRedDot: absent from every fixture jar
        // (including 11.20.0). Kept only as a name-based fallback.
        try {
            Class<?> RevisitView = classLoader.loadClass("com.zhihu.android.app.feed.ui2.tab.RevisitView");
            RevisitView_getCanShowRedDot = RevisitView.getDeclaredMethod("getCanShowRedDot");
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            log("RevisitView.getCanShowRedDot missing, skipping that target");
        }
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_reddot", false)) {
            if (FeedsTabsFragment_onUnReadCountLoaded != null) {
                XposedBridge.hookMethod(FeedsTabsFragment_onUnReadCountLoaded, XC_MethodReplacement.returnConstant(null));
            }
            if (BaseFeedFollowAvatarViewHolder_setUnreadTipVisibility != null)
                XposedBridge.hookMethod(BaseFeedFollowAvatarViewHolder_setUnreadTipVisibility, XC_MethodReplacement.returnConstant(null));
            if (ZHMainTabLayout_updateBadges != null)
                XposedBridge.hookMethod(ZHMainTabLayout_updateBadges, XC_MethodReplacement.returnConstant(null));
            if (BottomNavMenuItemView_setUnreadCount != null)
                XposedBridge.hookMethod(BottomNavMenuItemView_setUnreadCount, XC_MethodReplacement.returnConstant(null));
            if (BottomNavMenuItemViewForIconOnly_setUnreadCount != null)
                XposedBridge.hookMethod(BottomNavMenuItemViewForIconOnly_setUnreadCount, XC_MethodReplacement.returnConstant(null));
            if (BaseBottomNavMenuItemView_setNavBadge != null)
                XposedBridge.hookMethod(BaseBottomNavMenuItemView_setNavBadge, XC_MethodReplacement.returnConstant(null));
            if (NotiMsgModel_getUnreadCount != null)
                XposedBridge.hookMethod(NotiMsgModel_getUnreadCount, XC_MethodReplacement.returnConstant(0));
            if (NotiUnreadCountKt_hasUnread != null)
                XposedBridge.hookMethod(NotiUnreadCountKt_hasUnread, XC_MethodReplacement.returnConstant(false));
            if (IconWithDotAndCountView_setUnreadCount != null)
                XposedBridge.hookMethod(IconWithDotAndCountView_setUnreadCount, XC_MethodReplacement.returnConstant(null));
            if (CountDotView_setUnreadCount != null)
                XposedBridge.hookMethod(CountDotView_setUnreadCount, new XC_MethodReplacement() {
                    @Override
                    protected Object replaceHookedMethod(MethodHookParam param) {
                        View obj = (View) param.thisObject;
                        obj.setVisibility(View.GONE);
                        return null;
                    }
                });
            if (ViewModel != null) {
                // 6.39.1 has no ViewModel(View) constructor; findAndHookConstructor
                // throws NoSuchMethodError for it, so guard instead of aborting.
                try {
                    ViewModel.getDeclaredConstructor(View.class);
                    XposedHelpers.findAndHookConstructor(ViewModel, View.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                ViewGroup view = (ViewGroup) param.args[0];
                                if (view.getChildCount() == 2) { // red_parent
                                    view.setVisibility(View.GONE);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } catch (NoSuchMethodException e) {
                    log("ViewModel(View) constructor missing, skipping that target");
                }
            }
            if (RevisitView_getCanShowRedDot != null)
                XposedBridge.hookMethod(RevisitView_getCanShowRedDot, XC_MethodReplacement.returnConstant(false));
        }
    }
}
