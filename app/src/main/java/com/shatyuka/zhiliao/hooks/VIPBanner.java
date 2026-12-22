package com.shatyuka.zhiliao.hooks;

import android.content.Context;
import android.content.res.XmlResourceParser;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.shatyuka.zhiliao.Helper;
import com.shatyuka.zhiliao.R;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class VIPBanner implements IHook {
    static Class<?> VipEntranceView;
    static Class<?> MoreVipData;
    static Class<?> NewMoreFragment;

    static Method initView;
    static Method initView_new;
    static Method setData;
    static Method onClick;

    @Override
    public String getName() {
        return "隐藏会员卡片";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        Class<?> oldVipEntranceView = loadClassOrNull(classLoader,
                "com.zhihu.android.app.ui.fragment.more.more.widget.VipEntranceView");
        if (oldVipEntranceView != null) {
            VipEntranceView = oldVipEntranceView;
            // 旧版本入口是 a(Context)；initView_new 留空，hook() 据此选用旧布局。
            initView = findSingleParamMethod(VipEntranceView, Context.class);
            if (initView == null) {
                throw new NoSuchMethodException(VipEntranceView.getName() + ".a(Context)");
            }
            initView.setAccessible(true);
            setData = findNamedMethod(VipEntranceView, "setData");
            onClick = findSingleParamMethod(VipEntranceView, View.class);
            loadMoreVipData(classLoader);
            return;
        }

        // 新版本 premium.view.VipEntranceView：入口是 public init(Context)，
        // initView(Context) 只是其私有实现；11.20.0 已无 resetStyle。
        VipEntranceView = classLoader.loadClass("com.zhihu.android.premium.view.VipEntranceView");
        initView = VipEntranceView.getDeclaredMethod("init", Context.class);
        initView.setAccessible(true);
        try {
            initView_new = VipEntranceView.getDeclaredMethod("initView", Context.class);
            initView_new.setAccessible(true);
        } catch (NoSuchMethodException e) {
            initView_new = null;
        }
        onClick = findSingleParamMethod(VipEntranceView, View.class);
        loadMoreVipData(classLoader);
        if (MoreVipData != null) {
            setData = Helper.getMethodByParameterTypes(VipEntranceView, MoreVipData, String.class, boolean.class);
        }
        if (setData == null) {
            setData = findNamedMethod(VipEntranceView, "setData");
        }
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_vipbanner", false)) {
            boolean premium = initView_new != null || VipEntranceView.getName().startsWith("com.zhihu.android.premium.");
            if (initView != null) {
                XposedBridge.hookMethod(initView, premium ? newVipReplacement() : new XC_MethodReplacement() {
                    @Override
                    protected Object replaceHookedMethod(MethodHookParam param) {
                        if (param.args.length > 0 && param.args[0] instanceof Context && param.thisObject instanceof ViewGroup) {
                            XmlResourceParser layout_vipentranceview = Helper.modRes.getLayout(R.layout.layout_vipentranceview);
                            LayoutInflater.from((Context) param.args[0]).inflate(layout_vipentranceview, (ViewGroup) param.thisObject);
                        }
                        return null;
                    }
                });
            }
            if (initView_new != null) {
                XposedBridge.hookMethod(initView_new, newVipReplacement());
            }
            if (setData != null) {
                XposedBridge.hookMethod(setData, XC_MethodReplacement.returnConstant(null));
            }
            if (onClick != null) {
                XposedBridge.hookMethod(onClick, XC_MethodReplacement.returnConstant(null));
            }
            // 11.20.0 无 resetStyle，hookAllMethods 会抛 NoSuchMethodError，故不钩。

            if (MoreVipData != null && NewMoreFragment != null) {
                Method legacy = null;
                for (Method method : NewMoreFragment.getDeclaredMethods()) {
                    if (method.getName().equals("a")
                            && method.getParameterTypes().length == 1
                            && method.getParameterTypes()[0] == MoreVipData) {
                        legacy = method;
                        break;
                    }
                }
                if (legacy != null) {
                    XposedBridge.hookMethod(legacy, XC_MethodReplacement.returnConstant(null));
                }
            }

            if (MoreVipData != null && hasDeclaredMethod(MoreVipData, "isLegal")) {
                XposedBridge.hookAllMethods(MoreVipData, "isLegal", XC_MethodReplacement.returnConstant(Boolean.FALSE));
            }
        }
    }

    static XC_MethodReplacement newVipReplacement() {
        return new XC_MethodReplacement() {
            @Override
            protected Object replaceHookedMethod(MethodHookParam param) {
                if (param.args.length > 0 && param.args[0] instanceof Context && param.thisObject instanceof ViewGroup) {
                    XmlResourceParser layout_vipentranceview_new = Helper.modRes.getLayout(R.layout.layout_vipentranceview_new);
                    LayoutInflater.from((Context) param.args[0]).inflate(layout_vipentranceview_new, (ViewGroup) param.thisObject);
                }
                return null;
            }
        };
    }

    static void loadMoreVipData(ClassLoader classLoader) {
        try {
            MoreVipData = classLoader.loadClass("com.zhihu.android.api.MoreVipData");
        } catch (ClassNotFoundException e) {
            MoreVipData = null;
        }
        try {
            NewMoreFragment = classLoader.loadClass("com.zhihu.android.app.ui.fragment.more.more.NewMoreFragment");
        } catch (ClassNotFoundException e) {
            NewMoreFragment = null;
        }
    }

    // 按参数签名找唯一单参方法（旧版 a(Context)、onClick(View) 等，不写死混淆名之外的重载）。
    static Method findSingleParamMethod(Class<?> clazz, Class<?> paramType) {
        for (Method method : clazz.getDeclaredMethods()) {
            if (method.getParameterTypes().length == 1 && method.getParameterTypes()[0] == paramType) {
                method.setAccessible(true);
                return method;
            }
        }
        return null;
    }

    static Method findNamedMethod(Class<?> clazz, String name) {
        for (Method method : clazz.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                method.setAccessible(true);
                return method;
            }
        }
        return null;
    }

    static boolean hasDeclaredMethod(Class<?> clazz, String name) {
        for (Method method : clazz.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    static Class<?> loadClassOrNull(ClassLoader classLoader, String name) {
        try {
            return classLoader.loadClass(name);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }
}
