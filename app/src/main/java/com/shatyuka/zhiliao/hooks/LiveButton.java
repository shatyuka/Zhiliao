package com.shatyuka.zhiliao.hooks;

import android.widget.FrameLayout;

import com.shatyuka.zhiliao.Helper;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class LiveButton implements IHook {
    static Class<?> FeedsTabsTopEntranceManager;

    /** Recomputed on every init(): true when FeedsTabsFragment no longer
     *  carries the mEntranceManger field this hook depends on. */
    static boolean unsupported;

    @Override
    public String getName() {
        return "移除直播按钮";
    }

    private static void log(String msg) {
        try {
            XposedBridge.log("[Zhiliao][LiveButton] " + msg);
        } catch (Throwable ignored) {
            System.err.println("[Zhiliao][LiveButton] " + msg);
        }
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        unsupported = false;
        try {
            FeedsTabsTopEntranceManager = classLoader.loadClass("com.zhihu.android.app.feed.ui.fragment.FeedsTabsFragment")
                    .getDeclaredField("mEntranceManger").getType();
        } catch (Throwable e) {
            // 11.20.0: FeedsTabsFragment has no mEntranceManger field and
            // no equivalent entrance-manager field. The live-button
            // entrance no longer exists in this shape, so disable the
            // hook explicitly instead of failing init; legacy versions
            // (6.x-8.x) still resolve the field and keep the behavior.
            FeedsTabsTopEntranceManager = null;
            unsupported = true;
            log("disabled: FeedsTabsFragment.mEntranceManger not found (" + e
                    + "); live-button entrance has no 11.20.0 counterpart");
        }
    }

    @Override
    public void hook() throws Throwable {
        if (unsupported || FeedsTabsTopEntranceManager == null) {
            log("hook() skipped: live-button removal disabled for this host version");
            return;
        }
        XposedBridge.hookAllConstructors(FeedsTabsTopEntranceManager, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_livebutton", false)) {
                    param.args[0] = new FrameLayout(((FrameLayout) param.args[0]).getContext());
                }
            }
        });
    }
}
