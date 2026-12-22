package com.shatyuka.zhiliao;

import com.shatyuka.zhiliao.hooks.AnswerAd;
import com.shatyuka.zhiliao.hooks.AnswerListAd;
import com.shatyuka.zhiliao.hooks.Article;
import com.shatyuka.zhiliao.hooks.AutoRefresh;
import com.shatyuka.zhiliao.hooks.Cleaner;
import com.shatyuka.zhiliao.hooks.ColorMode;
import com.shatyuka.zhiliao.hooks.CommentAd;
import com.shatyuka.zhiliao.hooks.CustomFilter;
import com.shatyuka.zhiliao.hooks.ExternLink;
import com.shatyuka.zhiliao.hooks.FeedAd;
import com.shatyuka.zhiliao.hooks.FeedTopHotBanner;
import com.shatyuka.zhiliao.hooks.FollowButton;
import com.shatyuka.zhiliao.hooks.FullScreen;
import com.shatyuka.zhiliao.hooks.HeadZoneBanner;
import com.shatyuka.zhiliao.hooks.Horizontal;
import com.shatyuka.zhiliao.hooks.HotBanner;
import com.shatyuka.zhiliao.hooks.IHook;
import com.shatyuka.zhiliao.hooks.LaunchAd;
import com.shatyuka.zhiliao.hooks.LiveButton;
import com.shatyuka.zhiliao.hooks.MineHybridView;
import com.shatyuka.zhiliao.hooks.NavButton;
import com.shatyuka.zhiliao.hooks.NavRes;
import com.shatyuka.zhiliao.hooks.NextAnswer;
import com.shatyuka.zhiliao.hooks.RedDot;
import com.shatyuka.zhiliao.hooks.SearchAd;
import com.shatyuka.zhiliao.hooks.ShareAd;
import com.shatyuka.zhiliao.hooks.StatusBar;
import com.shatyuka.zhiliao.hooks.Tag;
import com.shatyuka.zhiliao.hooks.ThirdPartyLogin;
import com.shatyuka.zhiliao.hooks.VIPBanner;
import com.shatyuka.zhiliao.hooks.WebView;
import com.shatyuka.zhiliao.hooks.ZhihuPreference;

import org.junit.Assert;
import org.junit.Test;
import org.junit.Assume;

import java.io.IOException;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedList;
import java.util.List;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.content.SharedPreferences;
import android.webkit.WebResourceResponse;
import android.webkit.WebResourceRequest;

import org.xmlpull.v1.XmlPullParser;

public class HookTest {
    static class PackageInfo {
        String name;
        int versionCode;
        ClassLoader classLoader;
    }

    static LinkedList<PackageInfo> packageInfos = new LinkedList<>();

    static {
        System.out.println((new File("")).getAbsolutePath());
        File path = new File("test");
        File[] files = path.listFiles();
        if (files != null) {
            for (File file : files) {
                String fileName = file.getName();
                int index1 = fileName.lastIndexOf(".");
                int index2 = fileName.lastIndexOf(" ");
                if (!"jar".equalsIgnoreCase(fileName.substring(index1 + 1)))
                    continue;
                try {
                    PackageInfo packageInfo = new PackageInfo();
                    packageInfo.name = fileName.substring(0, index2);
                    packageInfo.versionCode = Integer.parseInt(fileName.substring(index2 + 1, index1));
                    packageInfo.classLoader = new URLClassLoader(new URL[]{file.toURI().toURL()});
                    packageInfos.add(packageInfo);
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public static void resetState(Class<? extends IHook> clazz) throws IllegalAccessException {
        Field[] fields = clazz.getDeclaredFields();
        for (Field field : fields) {
            int modifiers = field.getModifiers();
            if (!Modifier.isStatic(modifiers) || Modifier.isFinal(modifiers)) {
                continue;
            }
            Class<?> type = field.getType();
            field.setAccessible(true);
            if (type == Class.class || type == Method.class || type == Field.class
                    || type == Constructor.class || type == String.class) {
                field.set(null, null);
            } else if (type == boolean.class) {
                field.setBoolean(null, false);
            } else if (type == byte.class) {
                field.setByte(null, (byte) 0);
            } else if (type == short.class) {
                field.setShort(null, (short) 0);
            } else if (type == char.class) {
                field.setChar(null, '\0');
            } else if (type == int.class) {
                field.setInt(null, 0);
            } else if (type == long.class) {
                field.setLong(null, 0L);
            } else if (type == float.class) {
                field.setFloat(null, 0f);
            } else if (type == double.class) {
                field.setDouble(null, 0d);
            } else if (Collection.class.isAssignableFrom(type)) {
                // Clear, never null out: e.g. SearchAd.converts is initialized
                // once and init() clears it; nulling it would NPE there.
                Object value = field.get(null);
                if (value instanceof Collection) {
                    ((Collection<?>) value).clear();
                }
            }
        }
    }

    /** @noinspection RedundantSuppression*/
    @SuppressWarnings("deprecation")
    void checkHook(IHook hook) {
        for (PackageInfo packageInfo : packageInfos) {
            try {
                resetState(hook.getClass());
                Helper.packageInfo = new android.content.pm.PackageInfo();
                Helper.packageInfo.versionCode = packageInfo.versionCode;
                Helper.versionCode = packageInfo.versionCode;
                Helper.initSharedClasses(packageInfo.classLoader);
                hook.init(packageInfo.classLoader);
            } catch (Throwable e) {
                throw new AssertionError(hook.getName() + ", " + packageInfo.name, e);
            }
        }
    }

    @Test
    public void zhihuPreferenceTest() {
        checkHook(new ZhihuPreference());
    }

    @Test
    public void launchAdTest() {
        checkHook(new LaunchAd());
    }

    @Test
    public void customFilterTest() {
        checkHook(new CustomFilter());
    }

    @Test
    public void feedAdTest() {
        checkHook(new FeedAd());
    }

    @Test
    public void answerListAdTest() {
        checkHook(new AnswerListAd());
    }

    @Test
    public void answerAdTest() {
        checkHook(new AnswerAd());
    }

    @Test
    public void shareAdTest() {
        checkHook(new ShareAd());
    }

    @Test
    public void liveButtonTest() {
        checkHook(new LiveButton());
    }

    @Test
    public void horizontalTest() {
        checkHook(new Horizontal());
    }

    @Test
    public void nextAnswerTest() {
        checkHook(new NextAnswer());
    }

    @Test
    public void redDotTest() {
        checkHook(new RedDot());
    }

    @Test
    public void externLinkTest() {
        checkHook(new ExternLink());
    }

    @Test
    public void vipBannerTest() {
        checkHook(new VIPBanner());
    }

    @Test
    public void navButtonTest() {
        checkHook(new NavButton());
    }

    @Test
    public void hotBannerTest() {
        checkHook(new HotBanner());
    }

    @Test
    public void articleTest() {
        checkHook(new Article());
    }

    @Test
    public void tagTest() {
        checkHook(new Tag());
    }

    @Test
    public void searchAdTest() {
        checkHook(new SearchAd());
    }

    @Test
    public void statusBarTest() {
        checkHook(new StatusBar());
    }

    @Test
    public void thirdPartyLoginTest() {
        checkHook(new ThirdPartyLogin());
    }

    @Test
    public void autoRefreshTest() {
        checkHook(new AutoRefresh());
    }

    @Test
    public void navResTest() {
        checkHook(new NavRes());
    }

    @Test
    public void feedTopHotBannerTest() {
        checkHook(new FeedTopHotBanner());
    }

    @Test
    public void headZoneBannerTest() {
        checkHook(new HeadZoneBanner());
    }

    @Test
    public void mineHybridViewTest() {
        checkHook(new MineHybridView());
    }

    @Test
    public void followButtonTest() {
        checkHook(new FollowButton());
    }

    @Test
    public void fullScreen() {
        checkHook(new FullScreen());
    }

    @Test
    public void commentAdTest() {
        checkHook(new CommentAd());
    }

    @Test
    public void colorModeTest() {
        checkHook(new ColorMode());
    }

    @Test
    public void webViewTest() {
        checkHook(new WebView());
    }

    @Test
    public void cleanerTest() {
        // Cleaner.init() reads Helper.prefs before doing anything; in the
        // plain-JVM harness prefs is null unless installed. Install a
        // false-returning stub so init() takes its (version-independent)
        // early-return path instead of NPE-ing on the harness, then
        // restore whatever was there before.
        SharedPreferences previous = Helper.prefs;
        Helper.prefs = falsePrefs();
        try {
            checkHook(new Cleaner());
            // init() alone would pass vacuously; pin the version-independent
            // pieces Cleaner actually ships with. regex_cache is
            // package-private in com.shatyuka.zhiliao.hooks, so read it
            // reflectively like the other resolved-target assertions.
            java.util.regex.Pattern regexCache =
                    (java.util.regex.Pattern) assertStaticNotNull(Cleaner.class, "regex_cache");
            Assert.assertNotNull("Cleaner.regex_cache", regexCache);
            Assert.assertTrue(regexCache.matcher("2026-01-02").find());
            Assert.assertTrue(regexCache.matcher("0123456789abcdef0123456789abcdef").find());
            Assert.assertFalse(regexCache.matcher("not-a-cache-name").find());
            Assert.assertEquals("0 B", Cleaner.humanReadableByteCount(0));
            Assert.assertEquals("1023 B", Cleaner.humanReadableByteCount(1023));
        } finally {
            Helper.prefs = previous;
        }
    }

    // ------------------------------------------------------------------
    // Latest-fixture (versionCode >= 40408, i.e. Zhihu 11.4.0+) target
    // resolution: init() not throwing is not enough -- a hook whose
    // targets silently degrade to null would still pass checkHook().
    // These tests reset each hook's resolved state, run init() on the
    // newest fixture only, and assert the resolved statics are real.
    // ------------------------------------------------------------------

    static PackageInfo latestPackageInfo() {
        PackageInfo best = null;
        for (PackageInfo info : packageInfos) {
            if (info.versionCode >= 40408 && (best == null || info.versionCode > best.versionCode)) {
                best = info;
            }
        }
        return best;
    }

    /** All fixtures with versionCode >= minVersionCode, ascending by versionCode. */
    static List<PackageInfo> fixturesAtLeast(int minVersionCode) {
        List<PackageInfo> result = new ArrayList<>();
        for (PackageInfo info : packageInfos) {
            if (info.versionCode >= minVersionCode) {
                result.add(info);
            }
        }
        Collections.sort(result, (a, b) -> Integer.compare(a.versionCode, b.versionCode));
        return result;
    }

    static PackageInfo packageInfoByVersionCode(int versionCode) {
        for (PackageInfo info : packageInfos) {
            if (info.versionCode == versionCode) {
                return info;
            }
        }
        return null;
    }

    /**
     * Resolution-test reset: resetState() already clears every non-final
     * static (Class/Method/Field/Constructor/String, primitives, and
     * Collection clear-in-place), so a previous jar cannot leak into the
     * next assertion. Kept as a separate entry point for resolution tests
     * to make that guarantee explicit at call sites.
     */
    static void resetStaticState(Class<? extends IHook> clazz) throws IllegalAccessException {
        resetState(clazz);
    }

    static void assertMethodParams(String label, Method method, Class<?>... expected) {
        Assert.assertTrue(label + " parameter types expected " + Arrays.toString(expected)
                        + " but got " + Arrays.toString(method.getParameterTypes()),
                Arrays.equals(method.getParameterTypes(), expected));
    }

    static Object allocateInstance(Class<?> clazz) throws Exception {
        // Pure reflection: sun.misc is not on the Android unit-test
        // compile classpath, so load Unsafe by name at runtime.
        Class<?> unsafeCls = Class.forName("sun.misc.Unsafe");
        Field theUnsafe = unsafeCls.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        Method allocateInstance = unsafeCls.getMethod("allocateInstance", Class.class);
        return allocateInstance.invoke(unsafe, clazz);
    }

    void initOn(IHook hook, ClassLoader loader, PackageInfo info) {
        try {
            resetStaticState(hook.getClass());
            Helper.packageInfo = new android.content.pm.PackageInfo();
            Helper.packageInfo.versionCode = info.versionCode;
            Helper.versionCode = info.versionCode;
            Helper.initSharedClasses(loader);
            hook.init(loader);
        } catch (Throwable e) {
            throw new AssertionError(hook.getName() + ", " + info.name
                    + " (" + loader.getClass().getName() + ")", e);
        }
    }

    static Object staticFieldValue(Class<?> hookClass, String name) throws Exception {
        Field field = hookClass.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    static Object assertStaticNotNull(Class<?> hookClass, String name) {
        try {
            Object value = staticFieldValue(hookClass, name);
            Assert.assertNotNull(hookClass.getSimpleName() + "." + name, value);
            return value;
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new AssertionError("cannot read " + hookClass.getSimpleName() + "." + name, e);
        }
    }

    static int countNonNullStatic(Class<?> hookClass, String... names) {
        int count = 0;
        for (String name : names) {
            try {
                if (staticFieldValue(hookClass, name) != null) {
                    count++;
                }
            } catch (Exception e) {
                throw new AssertionError("cannot read " + hookClass.getSimpleName() + "." + name, e);
            }
        }
        return count;
    }

    /**
     * Assert the resolved targets of the core hooks. Caller must have run
     * initOn() for every asserted hook (on the latest fixture) immediately
     * before calling this, so the statics read here belong to that init().
     * Only targets the current implementations guarantee on 11.20.0 are
     * asserted; intentionally-optional branches (e.g. LaunchAd.showLaunchAd,
     * StatusBar.ThemeChangedEvent, HeadZoneBanner.feedsHotListFragment2)
     * are not.
     */
    static void assertCoreTargetsResolved() {
        // Shared gate.
        Assert.assertNotNull("Helper.MorphAdHelper", Helper.MorphAdHelper);
        Assert.assertNotNull("Helper.AnswerPagerFragment", Helper.AnswerPagerFragment);
        Assert.assertNotNull("Helper.IZhihuWebView", Helper.IZhihuWebView);
        Assert.assertNotNull("Helper.WebViewClientWrapper", Helper.WebViewClientWrapper);
        Assert.assertNotNull("Helper.DataUnique_type", Helper.DataUnique_type);

        assertStaticNotNull(LaunchAd.class, "AdNetworkManager");
        Method isShowLaunchAd = (Method) assertStaticNotNull(LaunchAd.class, "isShowLaunchAd");
        Assert.assertEquals("LaunchAd.isShowLaunchAd return type", boolean.class,
                isShowLaunchAd.getReturnType());
        Assert.assertEquals("LaunchAd.isShowLaunchAd parameter count", 0,
                isShowLaunchAd.getParameterCount());
        Method requestLaunchAd = (Method) assertStaticNotNull(LaunchAd.class, "requestLaunchAd");
        Assert.assertEquals("LaunchAd.requestLaunchAd return type", String.class,
                requestLaunchAd.getReturnType());
        assertMethodParams("LaunchAd.requestLaunchAd", requestLaunchAd,
                int.class, long.class, long.class, String.class);

        assertStaticNotNull(FeedAd.class, "BasePagingFragment");
        Class<?> feedAdvertCls = (Class<?>) assertStaticNotNull(FeedAd.class, "FeedAdvert");
        Class<?> listAdCls = (Class<?>) assertStaticNotNull(FeedAd.class, "ListAd");
        assertStaticNotNull(FeedAd.class, "Advert");
        assertStaticNotNull(FeedAd.class, "Ad");
        // 11.20: FeedList itself declares no data; the field is inherited
        // from ZHObjectList. The removed FeedList_templates branch must
        // stay gone, so FeedList_data is asserted directly.
        assertStaticNotNull(FeedAd.class, "FeedList_data");

        Method resolveFeedAdParam = (Method) assertStaticNotNull(FeedAd.class, "resolveFeedAdParam");
        Assert.assertEquals("FeedAd.resolveFeedAdParam return type", boolean.class,
                resolveFeedAdParam.getReturnType());
        Assert.assertEquals("FeedAd.resolveFeedAdParam parameter count", 4,
                resolveFeedAdParam.getParameterCount());
        Assert.assertEquals("FeedAd.resolveFeedAdParam[0]", Context.class,
                resolveFeedAdParam.getParameterTypes()[0]);
        Assert.assertEquals("FeedAd.resolveFeedAdParam[1]", feedAdvertCls,
                resolveFeedAdParam.getParameterTypes()[1]);
        Assert.assertEquals("FeedAd.resolveFeedAdParam[2]", boolean.class,
                resolveFeedAdParam.getParameterTypes()[2]);
        Assert.assertTrue("FeedAd.resolveFeedAdParam[3] must be boolean/Boolean, got "
                        + resolveFeedAdParam.getParameterTypes()[3],
                resolveFeedAdParam.getParameterTypes()[3] == boolean.class
                        || resolveFeedAdParam.getParameterTypes()[3] == Boolean.class);

        Method resolveListAdParam = (Method) assertStaticNotNull(FeedAd.class, "resolveListAdParam");
        Assert.assertEquals("FeedAd.resolveListAdParam return type", boolean.class,
                resolveListAdParam.getReturnType());
        assertMethodParams("FeedAd.resolveListAdParam", resolveListAdParam,
                Context.class, listAdCls, Boolean.class);

        Method advertIsSlidingWindow = (Method) assertStaticNotNull(FeedAd.class, "Advert_isSlidingWindow");
        Assert.assertEquals("FeedAd.Advert_isSlidingWindow return type", boolean.class,
                advertIsSlidingWindow.getReturnType());
        Assert.assertEquals("FeedAd.Advert_isSlidingWindow parameter count", 0,
                advertIsSlidingWindow.getParameterCount());

        Method adIsFloatAdCard = (Method) assertStaticNotNull(FeedAd.class, "Ad_isFloatAdCard");
        Assert.assertEquals("FeedAd.Ad_isFloatAdCard return type", boolean.class,
                adIsFloatAdCard.getReturnType());
        Assert.assertEquals("FeedAd.Ad_isFloatAdCard parameter count", 0,
                adIsFloatAdCard.getParameterCount());

        Method adCardView = (Method) assertStaticNotNull(FeedAd.class, "adCardView");
        Assert.assertEquals("FeedAd.adCardView return type", void.class, adCardView.getReturnType());
        Assert.assertEquals("FeedAd.adCardView parameter count", 2, adCardView.getParameterCount());
        Assert.assertTrue("FeedAd.adCardView[0] must be an interface, got "
                        + adCardView.getParameterTypes()[0],
                adCardView.getParameterTypes()[0].isInterface());
        Assert.assertEquals("FeedAd.adCardView[1]", int.class, adCardView.getParameterTypes()[1]);

        Object converts = assertStaticNotNull(SearchAd.class, "converts");
        Assert.assertTrue("SearchAd.converts should be a Collection", converts instanceof Collection);
        Assert.assertFalse("SearchAd.converts empty after init on latest fixture",
                ((Collection<?>) converts).isEmpty());
        for (Object convert : (Collection<?>) converts) {
            Assert.assertTrue("SearchAd.converts entry must be a Method", convert instanceof Method);
            Method convertMethod = (Method) convert;
            Assert.assertEquals("SearchAd.converts method name", "convert", convertMethod.getName());
            assertMethodParams("SearchAd.converts entry", convertMethod, Object.class);
            Assert.assertEquals("SearchAd.converts entry return type", Object.class,
                    convertMethod.getReturnType());
        }
        assertStaticNotNull(SearchAd.class, "SearchRecommendQuery_recommendQueries");

        assertStaticNotNull(CommentAd.class, "CommentListAd");
        Assert.assertTrue("CommentAd: neither resolveCommentAdParam nor bindCommentAd resolved",
                countNonNullStatic(CommentAd.class, "resolveCommentAdParam", "bindCommentAd") >= 1);

        Method shouldInterceptRequest = (Method) assertStaticNotNull(AnswerAd.class, "shouldInterceptRequest");
        Assert.assertEquals("AnswerAd.shouldInterceptRequest return type",
                WebResourceResponse.class, shouldInterceptRequest.getReturnType());
        assertMethodParams("AnswerAd.shouldInterceptRequest", shouldInterceptRequest,
                Helper.IZhihuWebView, WebResourceRequest.class);

        assertStaticNotNull(NextAnswer.class, "MixShortContainerFragment");
        assertStaticNotNull(NextAnswer.class, "initView");
        Field nextButton = (Field) assertStaticNotNull(NextAnswer.class, "nextButton");
        Assert.assertTrue("NextAnswer.nextButton type should be a PopupMenuNextButton, got "
                        + nextButton.getType().getName(),
                nextButton.getType().getSimpleName().contains("PopupMenuNextButton"));

        assertStaticNotNull(StatusBar.class, "CombinedDrawable");
        Class<?> statusBarDrawableCls = (Class<?>) assertStaticNotNull(StatusBar.class, "StatusBarDrawable");
        Method statusBarSetColor = (Method) assertStaticNotNull(StatusBar.class, "setColor");
        Assert.assertEquals("StatusBar.setColor return type", void.class, statusBarSetColor.getReturnType());
        assertMethodParams("StatusBar.setColor", statusBarSetColor, int.class);
        Field combinedStatusBarDrawable = (Field) assertStaticNotNull(StatusBar.class, "CombinedDrawable_statusBarDrawable");
        Assert.assertEquals("StatusBar.CombinedDrawable_statusBarDrawable type",
                statusBarDrawableCls, combinedStatusBarDrawable.getType());

        assertStaticNotNull(VIPBanner.class, "VipEntranceView");
        assertStaticNotNull(VIPBanner.class, "initView");
        assertStaticNotNull(VIPBanner.class, "initView_new");
        assertStaticNotNull(VIPBanner.class, "setData");

        assertStaticNotNull(FeedTopHotBanner.class, "feedTopHotAutoJacksonDeserializer");
        Method deserialize = (Method) assertStaticNotNull(FeedTopHotBanner.class, "deserialize");
        Assert.assertEquals("FeedTopHotBanner.deserialize parameter count",
                2, deserialize.getParameterCount());

        assertStaticNotNull(HeadZoneBanner.class, "rankFeedList");
        assertStaticNotNull(HeadZoneBanner.class, "headZones");

        Assert.assertTrue("FullScreen: no enterClearScreen target resolved",
                countNonNullStatic(FullScreen.class,
                        "ClearScreenToolBarView_enterClearScreen",
                        "UnifyClearScreenToolBarView_enterClearScreen",
                        "MixClearScreenToolBarView_enterClearScreen",
                        "AnswerClearScreenToolBarView_enterClearScreen") >= 1);

        assertStaticNotNull(RedDot.class, "BottomNavMenuItemView_setUnreadCount");
        assertStaticNotNull(RedDot.class, "BottomNavMenuItemViewForIconOnly_setUnreadCount");
        assertStaticNotNull(RedDot.class, "CountDotView_setUnreadCount");
        assertStaticNotNull(RedDot.class, "IconWithDotAndCountView_setUnreadCount");
        assertStaticNotNull(RedDot.class, "BaseFeedFollowAvatarViewHolder_setUnreadTipVisibility");

        assertStaticNotNull(NavRes.class, "BottomNav");
        assertStaticNotNull(NavRes.class, "BottomNavBgViewExploreA");
        assertStaticNotNull(NavRes.class, "BottomNavBgViewExploreA_right");
        assertStaticNotNull(NavRes.class, "BottomNavBgViewExploreA_center");
        Class<?> feedConfigManager = (Class<?>) assertStaticNotNull(NavRes.class, "FeedConfigManager");
        boolean feedConfigCtorFound = false;
        for (Constructor<?> ctor : feedConfigManager.getConstructors()) {
            Class<?>[] types = ctor.getParameterTypes();
            if (types.length == 6 && types[0] == String.class && types[1] == String.class
                    && types[2] == long.class && types[3] == long.class
                    && types[4] == types[5]) {
                feedConfigCtorFound = true;
                break;
            }
        }
        Assert.assertTrue("NavRes.FeedConfigManager needs a public 6-arg constructor "
                        + "(String,String,long,long,T,T), got " + Arrays.toString(feedConfigManager.getConstructors()),
                feedConfigCtorFound);

        assertStaticNotNull(NavButton.class, "BottomNavMenuView");
        assertStaticNotNull(NavButton.class, "IMenuItem");
        assertStaticNotNull(NavButton.class, "getItemId");
        assertStaticNotNull(NavButton.class, "Tab_tabView");

        Class<?> preferenceCls = (Class<?>) assertStaticNotNull(ZhihuPreference.class, "Preference");
        assertStaticNotNull(ZhihuPreference.class, "PreferenceFragmentCompat");
        assertStaticNotNull(ZhihuPreference.class, "PreferenceManager");
        assertStaticNotNull(ZhihuPreference.class, "PreferenceInflater");
        Class<?> preferenceGroupCls = (Class<?>) assertStaticNotNull(ZhihuPreference.class, "PreferenceGroup");

        Method findPreference = (Method) assertStaticNotNull(ZhihuPreference.class, "findPreference");
        assertMethodParams("ZhihuPreference.findPreference", findPreference, CharSequence.class);
        Assert.assertEquals("ZhihuPreference.findPreference return type", preferenceCls,
                findPreference.getReturnType());

        Method setSummary = (Method) assertStaticNotNull(ZhihuPreference.class, "setSummary");
        Assert.assertEquals("ZhihuPreference.setSummary return type", void.class, setSummary.getReturnType());
        Assert.assertEquals("ZhihuPreference.setSummary parameter count", 1, setSummary.getParameterCount());
        Assert.assertTrue("ZhihuPreference.setSummary param must be CharSequence/String, got "
                        + setSummary.getParameterTypes()[0],
                setSummary.getParameterTypes()[0] == CharSequence.class
                        || setSummary.getParameterTypes()[0] == String.class);

        Method setIcon = (Method) assertStaticNotNull(ZhihuPreference.class, "setIcon");
        Assert.assertEquals("ZhihuPreference.setIcon return type", void.class, setIcon.getReturnType());
        assertMethodParams("ZhihuPreference.setIcon", setIcon, Drawable.class);

        Method setVisible = (Method) assertStaticNotNull(ZhihuPreference.class, "setVisible");
        Assert.assertEquals("ZhihuPreference.setVisible return type", void.class, setVisible.getReturnType());
        assertMethodParams("ZhihuPreference.setVisible", setVisible, boolean.class);

        Method getKey = (Method) assertStaticNotNull(ZhihuPreference.class, "getKey");
        Assert.assertEquals("ZhihuPreference.getKey parameter count", 0, getKey.getParameterCount());
        Assert.assertEquals("ZhihuPreference.getKey return type", String.class, getKey.getReturnType());

        Method setChecked = (Method) assertStaticNotNull(ZhihuPreference.class, "setChecked");
        Assert.assertEquals("ZhihuPreference.setChecked return type", void.class, setChecked.getReturnType());
        assertMethodParams("ZhihuPreference.setChecked", setChecked, boolean.class);

        Method getText = (Method) assertStaticNotNull(ZhihuPreference.class, "getText");
        Assert.assertEquals("ZhihuPreference.getText parameter count", 0, getText.getParameterCount());
        Assert.assertEquals("ZhihuPreference.getText return type", String.class, getText.getReturnType());

        Method inflate = (Method) assertStaticNotNull(ZhihuPreference.class, "inflate");
        assertMethodParams("ZhihuPreference.inflate", inflate, XmlPullParser.class, preferenceGroupCls);
        Assert.assertEquals("ZhihuPreference.inflate return type", preferenceCls, inflate.getReturnType());

        Method inflateByResource = (Method) assertStaticNotNull(ZhihuPreference.class, "inflateByResource");
        assertMethodParams("ZhihuPreference.inflateByResource", inflateByResource, int.class, preferenceGroupCls);
        Assert.assertEquals("ZhihuPreference.inflateByResource return type", preferenceCls,
                inflateByResource.getReturnType());

        assertStaticNotNull(ZhihuPreference.class, "ZHIntent_ctor");
        assertStaticNotNull(ZhihuPreference.class, "SeekBarPreference_mMin");
        assertStaticNotNull(ZhihuPreference.class, "ListPreference_mEntries");
        assertStaticNotNull(ZhihuPreference.class, "ListPreference_mEntryValues");
        assertStaticNotNull(ZhihuPreference.class, "getLayoutResId_MethodName");
        assertStaticNotNull(ZhihuPreference.class, "onCreate_MethodName");

        assertStaticNotNull(WebView.class, "answerAppView");
    }

    @Test
    public void latestFixtureTargetResolutionTest() {
        // Every versionCode >= 40408 fixture (currently 11.19.0/41910 --
        // the real-device version -- and 11.20.0/42010), ascending, not
        // just the newest: a regression fixed for 11.20 only must fail
        // here. initOn() resets each hook's statics and re-resolves
        // Helper's shared classes before init(), so fixtures cannot leak
        // into each other; assertCoreTargetsResolved() runs immediately
        // after each fixture's own inits, before the next fixture.
        List<PackageInfo> fixtures = fixturesAtLeast(40408);
        Assume.assumeTrue("no versionCode >= 40408 fixture in test/",
                !fixtures.isEmpty());
        for (PackageInfo fixture : fixtures) {
            Assert.assertTrue(fixture.versionCode >= 40408);
            IHook[] coreHooks = {
                    new LaunchAd(), new FeedAd(), new SearchAd(), new CommentAd(),
                    new AnswerAd(), new NextAnswer(), new StatusBar(), new VIPBanner(),
                    new FeedTopHotBanner(), new HeadZoneBanner(), new FullScreen(),
                    new RedDot(), new NavRes(), new NavButton(), new ZhihuPreference(),
                    new WebView(),
            };
            for (IHook hook : coreHooks) {
                initOn(hook, fixture.classLoader, fixture);
            }
            assertCoreTargetsResolved();
        }
    }

    /**
     * Real behaviour, not just non-null resolution: on the latest fixture,
     * FeedAd.removeFromFeedListObject must delete only runtime FeedAdvert
     * entries from the inherited ZHObjectList.data list, conservatively
     * keeping a plain ZHObject and a plain ListAd. Instances are allocated
     * with Unsafe (no constructors) through latest.classLoader, mirroring
     * the feedad-probe; FeedAd statics come from initOn() on that loader.
     */
    @Test
    public void feedAdRemovesOnlyFeedAdvertsTest() throws Exception {
        PackageInfo latest = latestPackageInfo();
        Assume.assumeTrue("no versionCode >= 40408 fixture in test/ (only 11.20.0/42010 expected)",
                latest != null);
        initOn(new FeedAd(), latest.classLoader, latest);
        Field dataField = (Field) assertStaticNotNull(FeedAd.class, "FeedList_data");
        dataField.setAccessible(true);

        Class<?> feedListCls = latest.classLoader.loadClass("com.zhihu.android.api.model.FeedList");
        Class<?> zhObjectCls = latest.classLoader.loadClass("com.zhihu.android.api.model.ZHObject");
        // Use the classes FeedAd itself resolved (same loader identity).
        Class<?> feedAdvertCls = (Class<?>) assertStaticNotNull(FeedAd.class, "FeedAdvert");
        Class<?> listAdCls = (Class<?>) assertStaticNotNull(FeedAd.class, "ListAd");

        Object feedList = allocateInstance(feedListCls);
        Object normal = allocateInstance(zhObjectCls);
        Object ad = allocateInstance(feedAdvertCls);
        Object plainListAd = allocateInstance(listAdCls);
        List<Object> data = new ArrayList<>();
        data.add(normal);
        data.add(ad);
        data.add(plainListAd);
        dataField.set(feedList, data);
        Assert.assertEquals("precondition: 3 entries", 3, data.size());

        Method remove = FeedAd.class.getDeclaredMethod("removeFromFeedListObject", Object.class);
        remove.setAccessible(true);
        remove.invoke(null, feedList);

        Assert.assertFalse("FeedAdvert must be removed", data.contains(ad));
        Assert.assertTrue("plain ZHObject must be kept", data.contains(normal));
        Assert.assertTrue("plain ListAd must be kept (conservative, FeedAdvert only)",
                data.contains(plainListAd));
        Assert.assertEquals("list size after cleanup", 2, data.size());

        // Idempotent: a second pass must not drop the retained entries.
        remove.invoke(null, feedList);
        Assert.assertEquals("list size after second cleanup", 2, data.size());
        Assert.assertTrue(data.contains(normal) && data.contains(plainListAd));
    }

    /**
     * Production-style class loader: delegates every loadClass() to the
     * fixture's URLClassLoader but is itself NOT a URLClassLoader, so
     * TargetResolver.findByJarEntries() (the jar-entry enumeration
     * fallback) must not fire. On a real device classes come from
     * PathClassLoader, where only the cycleStart/cycleRound probe window
     * is available -- a hook that only resolves through jar enumeration
     * (e.g. a compact name outside its window) passes checkHook() yet
     * would silently degrade in production. This test makes that
     * distinction visible instead of hiding it.
     */
    static final class DelegatingClassLoader extends ClassLoader {
        private final ClassLoader delegate;

        DelegatingClassLoader(ClassLoader delegate) {
            super(delegate.getParent());
            this.delegate = delegate;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            Class<?> clazz = delegate.loadClass(name);
            if (resolve) {
                resolveClass(clazz);
            }
            return clazz;
        }

        @Override
        public URL getResource(String name) {
            return delegate.getResource(name);
        }

        @Override
        public Enumeration<URL> getResources(String name) throws IOException {
            return delegate.getResources(name);
        }
    }

    @Test
    public void productionClassLoaderTargetResolutionTest() {
        // Every versionCode >= 40408 fixture (11.19.0/41910 and
        // 11.20.0/42010), not just the newest: window probing must
        // resolve without the jar-entry fallback on the real-device
        // 11.19.0 build too. initOn() resets each hook before init, and
        // the core assertions run per fixture before the next one.
        List<PackageInfo> fixtures = fixturesAtLeast(40408);
        Assume.assumeTrue("no versionCode >= 40408 fixture in test/",
                !fixtures.isEmpty());
        // Cleaner.init() reads Helper.prefs; install the false stub for the
        // whole loop (its early-return path is version-independent).
        SharedPreferences previous = Helper.prefs;
        Helper.prefs = falsePrefs();
        List<String> failures = new ArrayList<>();
        try {
            for (PackageInfo fixture : fixtures) {
                ClassLoader production = new DelegatingClassLoader(fixture.classLoader);
                Assert.assertFalse("production loader must not be a URLClassLoader "
                                + "(that would re-enable the jar-entry fallback)",
                        production instanceof URLClassLoader);
                // All 31 hooks, in Hooks.java registration order.
                IHook[] allHooks = {
                        new ZhihuPreference(), new LaunchAd(), new CustomFilter(),
                        new FeedAd(), new AnswerListAd(), new CommentAd(), new AnswerAd(),
                        new ShareAd(), new LiveButton(), new Horizontal(), new NextAnswer(),
                        new RedDot(), new ExternLink(), new VIPBanner(), new NavButton(),
                        new HotBanner(), new ColorMode(), new Article(), new Tag(),
                        new SearchAd(), new StatusBar(), new ThirdPartyLogin(), new NavRes(),
                        new WebView(), new Cleaner(), new FeedTopHotBanner(),
                        new HeadZoneBanner(), new MineHybridView(), new FollowButton(),
                        new FullScreen(), new AutoRefresh(),
                };
                for (IHook hook : allHooks) {
                    try {
                        initOn(hook, production, fixture);
                    } catch (Throwable t) {
                        failures.add(hook.getName() + " init failed on " + fixture.name
                                + ": " + describe(t));
                    }
                }
                // Each hook's statics still reflect its own production-loader
                // init attempt (reset before init, never touched by later
                // hooks), so target assertions stay meaningful even if some
                // inits failed.
                try {
                    assertCoreTargetsResolved();
                } catch (AssertionError e) {
                    failures.add("core targets unresolved on " + fixture.name
                            + ": " + e.getMessage());
                }
            }
        } finally {
            Helper.prefs = previous;
        }
        Assert.assertTrue("production-loader (non-URLClassLoader) failures:\n"
                + String.join("\n", failures), failures.isEmpty());
    }

    /**
     * Real-device regression for Zhihu 11.19.0 (versionCode 41910,
     * the build on PJZ110): the 11.19-specific resolutions that
     * {@link #latestFixtureTargetResolutionTest} alone would mask by
     * picking only the newest fixture.
     * <ul>
     *   <li>Tag: {@code BaseTemplateNewFeedHolder.onBindData(Object)} is
     *       protected in 11.19 (getMethod misses it), and
     *       {@code SDUICard.onBindData(Object)} must also resolve.</li>
     *   <li>ZhihuPreference: the obfuscated preference triplet is
     *       h/k/j in 11.19 (not g/j/i as in 11.20).</li>
     *   <li>CustomFilter: {@code HtmlTextElement} extends Element
     *       directly (not TextElement) with its own private
     *       {@code String text}; reading it through TextElement's field
     *       throws IllegalArgumentException, so getElementText() must
     *       dispatch on the resolved HtmlTextElement class. Verified
     *       behaviourally with Unsafe-allocated instances, not just
     *       non-null fields.</li>
     * </ul>
     */
    @Test
    public void device119FixtureTargetResolutionTest() throws Exception {
        PackageInfo device119 = packageInfoByVersionCode(41910);
        Assume.assumeTrue("11.19.0/41910 fixture missing from test/",
                device119 != null && device119.name.contains("11.19.0"));
        ClassLoader loader = device119.classLoader;

        // --- Tag -----------------------------------------------------
        initOn(new Tag(), loader, device119);
        Class<?> holderCls = (Class<?>) assertStaticNotNull(Tag.class, "BaseTemplateNewFeedHolder");
        Assert.assertEquals("Tag.BaseTemplateNewFeedHolder",
                "com.zhihu.android.app.feed.ui.holder.template.optimal.BaseTemplateNewFeedHolder",
                holderCls.getName());
        Method onBindData = (Method) assertStaticNotNull(Tag.class, "onBindData");
        Assert.assertEquals("Tag.onBindData name", "onBindData", onBindData.getName());
        Assert.assertEquals("Tag.onBindData declaring class", holderCls,
                onBindData.getDeclaringClass());
        assertMethodParams("Tag.onBindData", onBindData, Object.class);
        Assert.assertTrue("11.19 Tag.onBindData must be protected (getMethod would miss it), got "
                        + Modifier.toString(onBindData.getModifiers()),
                Modifier.isProtected(onBindData.getModifiers()));
        Method cardOnBindData = (Method) assertStaticNotNull(Tag.class, "card_onBindData");
        Assert.assertEquals("Tag.card_onBindData name", "onBindData", cardOnBindData.getName());
        assertMethodParams("Tag.card_onBindData", cardOnBindData, Object.class);
        Assert.assertEquals("Tag.card_onBindData declaring class",
                "com.zhihu.android.app.feed.ui.holder.template.optimal.SDUICard",
                cardOnBindData.getDeclaringClass().getName());

        // --- ZhihuPreference triplet: h/k/j on 11.19 ----------------
        initOn(new ZhihuPreference(), loader, device119);
        Class<?> fragmentCompat = (Class<?>) assertStaticNotNull(
                ZhihuPreference.class, "PreferenceFragmentCompat");
        Class<?> preferenceManager = (Class<?>) assertStaticNotNull(
                ZhihuPreference.class, "PreferenceManager");
        Class<?> preferenceInflater = (Class<?>) assertStaticNotNull(
                ZhihuPreference.class, "PreferenceInflater");
        Assert.assertEquals("11.19 PreferenceFragmentCompat", "androidx.preference.h",
                fragmentCompat.getName());
        Assert.assertEquals("11.19 PreferenceManager", "androidx.preference.k",
                preferenceManager.getName());
        Assert.assertEquals("11.19 PreferenceInflater", "androidx.preference.j",
                preferenceInflater.getName());
        // Identity with what the fixture loader itself resolves, so the
        // triplet is not merely a same-named class from another loader.
        Assert.assertSame("PreferenceFragmentCompat loader identity", fragmentCompat,
                loader.loadClass("androidx.preference.h"));
        Assert.assertSame("PreferenceManager loader identity", preferenceManager,
                loader.loadClass("androidx.preference.k"));
        Assert.assertSame("PreferenceInflater loader identity", preferenceInflater,
                loader.loadClass("androidx.preference.j"));
        // 11.19 signatures (subset of assertCoreTargetsResolved, checked
        // here on this fixture only, after only this hook's init).
        Class<?> preferenceCls = (Class<?>) assertStaticNotNull(ZhihuPreference.class, "Preference");
        Class<?> preferenceGroupCls = (Class<?>) assertStaticNotNull(
                ZhihuPreference.class, "PreferenceGroup");
        Method findPreference = (Method) assertStaticNotNull(ZhihuPreference.class, "findPreference");
        assertMethodParams("11.19 ZhihuPreference.findPreference", findPreference, CharSequence.class);
        Assert.assertEquals("11.19 findPreference return type", preferenceCls,
                findPreference.getReturnType());
        Method setSummary = (Method) assertStaticNotNull(ZhihuPreference.class, "setSummary");
        Assert.assertEquals("11.19 setSummary return type", void.class, setSummary.getReturnType());
        Assert.assertEquals("11.19 setSummary parameter count", 1, setSummary.getParameterCount());
        Assert.assertTrue("11.19 setSummary param must be CharSequence/String, got "
                        + setSummary.getParameterTypes()[0],
                setSummary.getParameterTypes()[0] == CharSequence.class
                        || setSummary.getParameterTypes()[0] == String.class);
        Method setIcon = (Method) assertStaticNotNull(ZhihuPreference.class, "setIcon");
        Assert.assertEquals("11.19 setIcon return type", void.class, setIcon.getReturnType());
        assertMethodParams("11.19 ZhihuPreference.setIcon", setIcon, Drawable.class);
        Method setVisible = (Method) assertStaticNotNull(ZhihuPreference.class, "setVisible");
        Assert.assertEquals("11.19 setVisible return type", void.class, setVisible.getReturnType());
        assertMethodParams("11.19 ZhihuPreference.setVisible", setVisible, boolean.class);
        Method getKey = (Method) assertStaticNotNull(ZhihuPreference.class, "getKey");
        Assert.assertEquals("11.19 getKey parameter count", 0, getKey.getParameterCount());
        Assert.assertEquals("11.19 getKey return type", String.class, getKey.getReturnType());
        Method setChecked = (Method) assertStaticNotNull(ZhihuPreference.class, "setChecked");
        Assert.assertEquals("11.19 setChecked return type", void.class, setChecked.getReturnType());
        assertMethodParams("11.19 ZhihuPreference.setChecked", setChecked, boolean.class);
        Method getText = (Method) assertStaticNotNull(ZhihuPreference.class, "getText");
        Assert.assertEquals("11.19 getText parameter count", 0, getText.getParameterCount());
        Assert.assertEquals("11.19 getText return type", String.class, getText.getReturnType());
        Method inflate = (Method) assertStaticNotNull(ZhihuPreference.class, "inflate");
        assertMethodParams("11.19 ZhihuPreference.inflate", inflate,
                XmlPullParser.class, preferenceGroupCls);
        Assert.assertEquals("11.19 inflate return type", preferenceCls, inflate.getReturnType());
        Method inflateByResource = (Method) assertStaticNotNull(
                ZhihuPreference.class, "inflateByResource");
        assertMethodParams("11.19 ZhihuPreference.inflateByResource", inflateByResource,
                int.class, preferenceGroupCls);
        Assert.assertEquals("11.19 inflateByResource return type", preferenceCls,
                inflateByResource.getReturnType());
        assertStaticNotNull(ZhihuPreference.class, "ZHIntent_ctor");
        assertStaticNotNull(ZhihuPreference.class, "SeekBarPreference_mMin");
        assertStaticNotNull(ZhihuPreference.class, "ListPreference_mEntries");
        assertStaticNotNull(ZhihuPreference.class, "ListPreference_mEntryValues");
        assertStaticNotNull(ZhihuPreference.class, "getLayoutResId_MethodName");
        assertStaticNotNull(ZhihuPreference.class, "onCreate_MethodName");

        // --- CustomFilter: HtmlTextElement / TextElement ------------
        initOn(new CustomFilter(), loader, device119);
        Class<?> textElementCls = (Class<?>) assertStaticNotNull(CustomFilter.class, "TextElement");
        Class<?> htmlTextElementCls = (Class<?>) assertStaticNotNull(
                CustomFilter.class, "HtmlTextElement");
        Assert.assertEquals("CustomFilter.TextElement",
                "com.zhihu.android.ui.shared.sdui.model.TextElement", textElementCls.getName());
        Assert.assertEquals("CustomFilter.HtmlTextElement",
                "com.zhihu.android.ui.shared.sdui.model.HtmlTextElement", htmlTextElementCls.getName());
        Assert.assertSame("HtmlTextElement loader identity", htmlTextElementCls,
                loader.loadClass("com.zhihu.android.ui.shared.sdui.model.HtmlTextElement"));
        // 11.19 structure pin: HtmlTextElement is NOT a TextElement, so
        // the old TextElement_text.get(htmlInstance) would throw
        // IllegalArgumentException -- the bug getElementText() fixes.
        Assert.assertFalse("11.19 HtmlTextElement must not extend TextElement",
                textElementCls.isAssignableFrom(htmlTextElementCls));
        Assert.assertEquals("11.19 HtmlTextElement superclass",
                "com.zhihu.android.ui.shared.sdui.model.Element",
                htmlTextElementCls.getSuperclass().getName());
        Field textElementText = (Field) assertStaticNotNull(CustomFilter.class, "TextElement_text");
        Assert.assertEquals("TextElement_text name", "text", textElementText.getName());
        Assert.assertEquals("TextElement_text type", String.class, textElementText.getType());
        Assert.assertEquals("TextElement_text declaring class", textElementCls,
                textElementText.getDeclaringClass());
        Field htmlTextElementText = (Field) assertStaticNotNull(
                CustomFilter.class, "HtmlTextElement_text");
        Assert.assertEquals("HtmlTextElement_text name", "text", htmlTextElementText.getName());
        Assert.assertEquals("HtmlTextElement_text type", String.class, htmlTextElementText.getType());
        Assert.assertEquals("HtmlTextElement_text declaring class", htmlTextElementCls,
                htmlTextElementText.getDeclaringClass());

        // Behaviour: Unsafe-allocated instances (no constructors), text
        // written through the resolved fields, read back through the
        // reflective getElementText / isTextElement helpers. A regression
        // to TextElement_text-only reading throws here, not just nulls.
        textElementText.setAccessible(true);
        htmlTextElementText.setAccessible(true);
        Object textInstance = allocateInstance(textElementCls);
        textElementText.set(textInstance, "TEXT-TITLE");
        Object htmlInstance = allocateInstance(htmlTextElementCls);
        htmlTextElementText.set(htmlInstance, "HTML-TITLE");
        Method getElementText = CustomFilter.class.getDeclaredMethod("getElementText", Object.class);
        getElementText.setAccessible(true);
        Assert.assertEquals("getElementText(TextElement)", "TEXT-TITLE",
                getElementText.invoke(null, textInstance));
        Assert.assertEquals("getElementText(HtmlTextElement) must not throw "
                        + "IllegalArgumentException", "HTML-TITLE",
                getElementText.invoke(null, htmlInstance));
        Assert.assertNull("getElementText(null)",
                getElementText.invoke(null, new Object[]{null}));
        Assert.assertNull("getElementText(non-text)",
                getElementText.invoke(null, new Object[]{new Object()}));
        Method isTextElement = CustomFilter.class.getDeclaredMethod("isTextElement", Object.class);
        isTextElement.setAccessible(true);
        Assert.assertEquals("isTextElement(TextElement)", Boolean.TRUE,
                isTextElement.invoke(null, textInstance));
        Assert.assertEquals("isTextElement(HtmlTextElement)", Boolean.TRUE,
                isTextElement.invoke(null, htmlInstance));
        Assert.assertEquals("isTextElement(null)", Boolean.FALSE,
                isTextElement.invoke(null, new Object[]{null}));
        Assert.assertEquals("isTextElement(non-text)", Boolean.FALSE,
                isTextElement.invoke(null, new Object[]{new Object()}));
    }

    static String describe(Throwable t) {
        Throwable deepest = t;
        while (deepest.getCause() != null) {
            deepest = deepest.getCause();
        }
        return deepest.getClass().getSimpleName()
                + (deepest.getMessage() != null ? ": " + deepest.getMessage() : "");
    }

    static SharedPreferences falsePrefs() {
        InvocationHandler handler = (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return 0;
            }
            if (returnType == long.class) {
                return 0L;
            }
            if (returnType == float.class) {
                return 0f;
            }
            if (returnType == double.class) {
                return 0d;
            }
            return null;
        };
        return (SharedPreferences) Proxy.newProxyInstance(
                HookTest.class.getClassLoader(), new Class<?>[]{SharedPreferences.class}, handler);
    }
}
