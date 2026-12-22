package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class FeedTopHotBanner implements IHook {
    static Class<?> feedTopHotAutoJacksonDeserializer;
    static Method deserialize;

    @Override
    public String getName() {
        return "隐藏推荐页置顶热门";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        try {
            feedTopHotAutoJacksonDeserializer = classLoader.loadClass("com.zhihu.android.api.model.FeedTopHotAutoJacksonDeserializer");
        } catch (ClassNotFoundException e) {
            // 旧版本无此反序列化器：保持原有 no-op 行为，不抛错。
            feedTopHotAutoJacksonDeserializer = null;
            deserialize = null;
            return;
        }
        // 11.20.0 子类只声明构造器与 processMember，deserialize 已上移到父类
        // BaseObjectStdDeserializer（参数为混淆后的 j/g），沿继承链按结构签名找，
        // 不写死混淆参数名，也不只扫直接父类。
        for (Class<?> clazz = feedTopHotAutoJacksonDeserializer; clazz != null; clazz = clazz.getSuperclass()) {
            for (Method method : clazz.getDeclaredMethods()) {
                if (method.getName().equals("deserialize") && method.getParameterTypes().length == 2) {
                    method.setAccessible(true);
                    deserialize = method;
                    break;
                }
            }
            if (deserialize != null) {
                break;
            }
        }
        if (deserialize == null) {
            throw new NoSuchMethodException("BaseObjectStdDeserializer.deserialize");
        }
    }

    @Override
    public void hook() throws Throwable {
        if (deserialize == null) {
            return;
        }
        XposedBridge.hookMethod(deserialize, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                // 父类方法被所有 AutoJackson 反序列化复用，必须限定目标类型，
                // 否则会清空全站数据。
                if (param.thisObject == null || param.thisObject.getClass() != feedTopHotAutoJacksonDeserializer) {
                    return;
                }
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_feedtophot", false)) {
                    param.setResult(null);
                }
            }
        });
    }
}
