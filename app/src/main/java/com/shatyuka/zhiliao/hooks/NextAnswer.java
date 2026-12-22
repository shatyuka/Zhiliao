package com.shatyuka.zhiliao.hooks;

import android.view.View;
import android.view.ViewGroup;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class NextAnswer implements IHook {
    static Class<?> NextContentAnimationView;
    static Class<?> NextContentAnimationView_short;
    static Class<?> NextContentAnimationView_feature;
    static Class<?> MixShortContainerFragment;
    static Class<?> PopupMenuNextButton;
    static Class<?> PopupMenuNextButton_short;
    static Class<?> PopupMenuNextButton_feature;

    static Method initView;
    static Method initLayout;

    static Field nextButton;

    @Override
    public String getName() {
        return "移除下一个回答按钮";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        if (Helper.versionCode <= 2614) {
            return;
        }
        NextContentAnimationView = loadClassOrNull(classLoader,
                "com.zhihu.android.mix.widget.NextContentAnimationView");
        // 短容器有两套平行实现：旧 mixshortcontainer（nextbutton / function.next 两种拼写）
        // 与新 feature.short_container_feature，按钮类互不继承，两条路都要找。
        NextContentAnimationView_short = loadClassOrNull(classLoader,
                "com.zhihu.android.mixshortcontainer.function.next.NextContentAnimationView");
        if (NextContentAnimationView_short == null) {
            NextContentAnimationView_short = loadClassOrNull(classLoader,
                    "com.zhihu.android.mixshortcontainer.nextbutton.NextContentAnimationView");
        }
        NextContentAnimationView_feature = loadClassOrNull(classLoader,
                "com.zhihu.android.feature.short_container_feature.ui.widget.next.NextContentAnimationView");

        PopupMenuNextButton_short = loadClassOrNull(classLoader,
                "com.zhihu.android.mixshortcontainer.nextbutton.PopupMenuNextButton");
        if (PopupMenuNextButton_short == null) {
            PopupMenuNextButton_short = loadClassOrNull(classLoader,
                    "com.zhihu.android.mixshortcontainer.function.next.PopupMenuNextButton");
        }
        PopupMenuNextButton_feature = loadClassOrNull(classLoader,
                "com.zhihu.android.feature.short_container_feature.ui.widget.next.PopupMenuNextButton");
        // 优先旧短容器的按钮类（MixShortContainerFragment 字段属于它），其次新短容器。
        PopupMenuNextButton = PopupMenuNextButton_short != null
                ? PopupMenuNextButton_short : PopupMenuNextButton_feature;

        MixShortContainerFragment = loadClassOrNull(classLoader,
                "com.zhihu.android.mixshortcontainer.MixShortContainerFragment");
        if (MixShortContainerFragment == null) {
            return;
        }

        initView = Helper.getMethodByParameterTypes(MixShortContainerFragment, 0, View.class);
        initLayout = Helper.getMethodByParameterTypes(MixShortContainerFragment, 1, View.class);
        if (initView != null) {
            initView.setAccessible(true);
        }
        if (initLayout != null) {
            initLayout.setAccessible(true);
        }

        // 11.20.0 字段已重命名为 x 且唯一类型为 PopupMenuNextButton，旧名表全落空。
        // 先按类型定位，再保留旧字段名 + ZHFrameLayout 类型的 fallback。
        Class<?>[] popupTypes = new Class<?>[]{PopupMenuNextButton_short, PopupMenuNextButton_feature};
        for (Class<?> popupType : popupTypes) {
            if (popupType == null) {
                continue;
            }
            nextButton = Helper.findFieldByType(MixShortContainerFragment, popupType);
            if (nextButton != null) {
                break;
            }
        }
        if (nextButton == null) {
            String[] nextButton_names = new String[]{"t", "f", "e", "M", "L", "d"};
            for (String name : nextButton_names) {
                try {
                    Field field = MixShortContainerFragment.getDeclaredField(name);
                    if (field.getType().getName().equals("com.zhihu.android.base.widget.ZHFrameLayout")) {
                        nextButton = field;
                        break;
                    }
                } catch (NoSuchFieldException ignore) {
                }
            }
        }
        if (nextButton == null) {
            throw new NoSuchFieldException("nextButton");
        }
        nextButton.setAccessible(true);
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_nextanswer", false)) {
            if (Helper.AnswerPagerFragment != null) {
                XposedHelpers.findAndHookMethod(Helper.AnswerPagerFragment, "setupNextAnswerBtn", XC_MethodReplacement.returnConstant(null));
            }
            if (nextButton != null) {
                if (initView != null) {
                    XposedBridge.hookMethod(initView, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            hideNextButton(param);
                        }
                    });
                }
                if (initLayout != null) {
                    XposedBridge.hookMethod(initLayout, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            hideNextButton(param);
                        }
                    });
                }
            }

            if (Helper.versionCode > 2614) {
                XposedHelpers.findAndHookMethod(ViewGroup.class, "addView", View.class, ViewGroup.LayoutParams.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.args.length > 0 && isNextButtonView(param.args[0]))
                            ((View) param.args[0]).setVisibility(View.GONE);
                    }
                });

                XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (isNextButtonView(param.thisObject))
                            param.args[0] = View.GONE;
                    }
                });
            }

            for (Class<?> buttonClass : new Class<?>[]{PopupMenuNextButton_short, PopupMenuNextButton_feature}) {
                if (buttonClass == null) {
                    continue;
                }
                XposedBridge.hookAllConstructors(buttonClass, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            View button = (View) param.thisObject;
                            button.setVisibility(View.GONE);
                            button.setScaleX(0);
                            button.setScaleY(0);
                        }
                    }
                });
            }
        }
    }

    static boolean isNextButtonView(Object object) {
        if (!(object instanceof View)) {
            return false;
        }
        return (NextContentAnimationView != null && NextContentAnimationView.isInstance(object))
                || (NextContentAnimationView_short != null && NextContentAnimationView_short.isInstance(object))
                || (NextContentAnimationView_feature != null && NextContentAnimationView_feature.isInstance(object));
    }

    // 置 null 会让宿主逻辑 NPE，只隐藏按钮本体；接收者必须是 thisObject 而非 args[0]。
    static void hideNextButton(XC_MethodHook.MethodHookParam param) {
        try {
            if (nextButton == null || MixShortContainerFragment == null
                    || !MixShortContainerFragment.isInstance(param.thisObject)) {
                return;
            }
            Object button = nextButton.get(param.thisObject);
            if (button instanceof View) {
                ((View) button).setVisibility(View.GONE);
            }
        } catch (Throwable e) {
        }
    }

    static Class<?> loadClassOrNull(ClassLoader classLoader, String name) {
        try {
            return classLoader.loadClass(name);
        } catch (Throwable e) {
            return null;
        }
    }
}
