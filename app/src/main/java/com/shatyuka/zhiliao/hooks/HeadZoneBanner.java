package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.util.ArrayList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class HeadZoneBanner implements IHook {
    static Class<?> feedsHotListFragment2;
    static Class<?> rankFeedList;

    static Field head_zone;
    static Field headZones;

    @Override
    public String getName() {
        return "隐藏热榜顶部置顶";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        rankFeedList = classLoader.loadClass("com.zhihu.android.api.model.RankFeedList");
        // 11.20.0 同时有 head_zone（ZHObject）与 headZones（List<ZHObject>），宿主优先消费
        // headZones；旧版只有 head_zone。两个都按名解析，存在即可，至少一个。
        try {
            head_zone = rankFeedList.getDeclaredField("head_zone");
            head_zone.setAccessible(true);
        } catch (NoSuchFieldException e) {
            head_zone = null;
        }
        try {
            headZones = rankFeedList.getDeclaredField("headZones");
            headZones.setAccessible(true);
        } catch (NoSuchFieldException e) {
            headZones = null;
        }
        if (head_zone == null && headZones == null) {
            throw new NoSuchFieldException("RankFeedList.head_zone/headZones");
        }
        try {
            feedsHotListFragment2 = classLoader.loadClass("com.zhihu.android.app.feed.ui.fragment.FeedsHotListFragment2");
        } catch (ClassNotFoundException e) {
            feedsHotListFragment2 = null;
        }
    }

    @Override
    public void hook() throws Throwable {
        if (feedsHotListFragment2 == null) {
            return;
        }
        XposedBridge.hookAllMethods(feedsHotListFragment2, "postRefreshSucceed", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) throws IllegalAccessException {
                if (!Helper.prefs.getBoolean("switch_mainswitch", false)
                        || param.args.length == 0 || rankFeedList == null
                        || !rankFeedList.isInstance(param.args[0])) {
                    return;
                }
                if (head_zone != null) {
                    head_zone.set(param.args[0], null);
                }
                if (headZones != null) {
                    // 每次回调新建可变空表：Collections.emptyList() 不可变，
                    // 宿主后续 add() 会抛 UnsupportedOperationException。
                    headZones.set(param.args[0], new ArrayList<>());
                }
            }
        });
    }
}
