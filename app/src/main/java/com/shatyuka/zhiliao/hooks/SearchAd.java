package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collections;
import java.util.LinkedList;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 11.20.0 (42010) 变化：
 * <ul>
 *   <li>响应体转换器已改为 {@code retrofit2.converter.jackson.c}
 *       （{@code convert(Object) -> Object}）。旧 8 个混淆候选全部缺失。
 *       改按前缀 {@code retrofit2.converter.jackson.} + 结构谓词扫描：
 *       {@code convert(Object)} 返回 {@code Object} 且泛型首参是
 *       {@code okhttp3.ResponseBody}（{@code b} 是请求体转换器，泛型首参是
 *       模型类型 {@code T}，须排除）。旧 8 个候选保留为结构扫描落空时的
 *       fallback。{@code converts} 在 init 开头清空：它是静态累积列表，
 *       不清会在多 jar / 多次 init 时把旧版本转换器带进新版本。</li>
 *   <li>{@code SearchTopTabsItemList} 已不存在——只按存在与否安全解析，
 *       不再强制 loadClass。</li>
 *   <li>{@code SearchRecommendQuery} 已无 {@code content}，改为清
 *       {@code commercialData}（List，置空表）；{@code recommendQueries}
 *       仍存在。所有字段逐个 try 解析，缺失字段不让 init 失败。</li>
 * </ul>
 */
public class SearchAd implements IHook {
    /** 名单全落空时的兜底顺序（历史上各版本出现过的转换器类名）。 */
    private static final String[] LEGACY_CONVERTERS = {
            "com.zhihu.android.net.b.b",
            "com.zhihu.android.net.c.b",
            "com.zhihu.android.net.d.b",
            "com.zhihu.android.c3.f.c",
            "com.zhihu.android.e3.f.b",
            "retrofit2.b.a.c",
            "retrofit2.p.a.c",
            "j.b.a.c"
    };

    static LinkedList<Method> converts = new LinkedList<>();

    static Field SearchTopTabsItemList_commercialData;
    static Field PresetWords_preset;
    static Field SearchRecommendQuery_content;
    static Field SearchRecommendQuery_commercialData;
    static Field SearchRecommendQuery_recommendQueries;
    static Field HotSearchBean_searchHotList;

    @Override
    public String getName() {
        return "去搜索广告";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        converts.clear();
        SearchTopTabsItemList_commercialData = null;
        PresetWords_preset = null;
        SearchRecommendQuery_content = null;
        SearchRecommendQuery_commercialData = null;
        SearchRecommendQuery_recommendQueries = null;
        HotSearchBean_searchHotList = null;

        // 11.20+ 结构扫描：响应体转换器（泛型首参 okhttp3.ResponseBody）。
        Class<?> responseConverter = Helper.findClass(classLoader, "retrofit2.converter.jackson.",
                SearchAd::looksLikeResponseBodyConverter);
        if (responseConverter != null) {
            addConvert(responseConverter);
        }
        if (converts.isEmpty()) {
            // 宽松扫描：只认 convert(Object) -> Object（可能命中请求体转换器，
            // 其结果不是搜索模型时 hook 内部的类名 switch 不会命中，无副作用）。
            Class<?> converter = Helper.findClass(classLoader, "retrofit2.converter.jackson.",
                    SearchAd::looksLikeConverter);
            if (converter != null) {
                addConvert(converter);
            }
        }
        if (converts.isEmpty()) {
            for (String className : LEGACY_CONVERTERS) {
                try {
                    addConvert(classLoader.loadClass(className));
                } catch (ClassNotFoundException ignored) {
                    // 旧候选逐个尝试，全部落空才抛错。
                }
            }
        }
        if (converts.isEmpty()) {
            throw new ClassNotFoundException("retrofit2.converter.jackson.JacksonResponseBodyConverter");
        }

        try {
            SearchTopTabsItemList_commercialData = classLoader.loadClass(
                    "com.zhihu.android.api.model.SearchTopTabsItemList").getField("commercialData");
        } catch (ClassNotFoundException | NoSuchFieldException ignored) {
            // 11.20 已无此类；缺失时 hook 内的类名分支不会命中。
        }

        try {
            Class<?> SearchRecommendQuery = classLoader.loadClass("com.zhihu.android.api.model.SearchRecommendQuery");
            SearchRecommendQuery_content = findFieldOrNull(SearchRecommendQuery, "content");
            SearchRecommendQuery_recommendQueries = findFieldOrNull(SearchRecommendQuery, "recommendQueries");
            Field commercialData = findFieldOrNull(SearchRecommendQuery, "commercialData");
            // commercialData 是 List：11.20 置空表；类型不是 List 时不误用。
            SearchRecommendQuery_commercialData = commercialData != null
                    && commercialData.getType() == java.util.List.class ? commercialData : null;
        } catch (ClassNotFoundException ignored) {
            // 类缺失时所有相关字段保持 null，hook 安全空跑。
        }

        try {
            PresetWords_preset = classLoader.loadClass("com.zhihu.android.api.model.PresetWords").getField("preset");
        } catch (ClassNotFoundException | NoSuchFieldException ignored) {
            // 旧代码这里硬抛错；改为缺失不让 init 失败，hook 内判空。
        }

        try {
            HotSearchBean_searchHotList = classLoader.loadClass("com.zhihu.android.api.model.HotSearchBean")
                    .getField("searchHotList");
        } catch (ClassNotFoundException | NoSuchFieldException ignored) {
        }
    }

    private static void addConvert(Class<?> converter) {
        try {
            converts.add(converter.getMethod("convert", Object.class));
        } catch (NoSuchMethodException ignored) {
            // 没有 convert(Object) 的候选不是转换器，跳过。
        }
    }

    private static Field findFieldOrNull(Class<?> clazz, String name) {
        try {
            return clazz.getField(name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    /** 转换器的结构特征：有一个 convert(Object) 返回 Object。 */
    private static boolean looksLikeConverter(Class<?> clazz) {
        try {
            return clazz.getMethod("convert", Object.class).getReturnType() == Object.class;
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * 响应体转换器：满足 {@link #looksLikeConverter} 且实现
     * {@code retrofit2.i<okhttp3.ResponseBody, T>}（泛型首参按类型名比对，
     * 避免在测试 JVM 里加载 okhttp3 类）。请求体转换器
     * {@code retrofit2.i<T, okhttp3.RequestBody>} 不满足。
     */
    private static boolean looksLikeResponseBodyConverter(Class<?> clazz) {
        if (!looksLikeConverter(clazz)) {
            return false;
        }
        for (Type iface : clazz.getGenericInterfaces()) {
            if (!(iface instanceof ParameterizedType)) {
                continue;
            }
            Type raw = ((ParameterizedType) iface).getRawType();
            if (raw instanceof Class && "retrofit2.i".equals(((Class<?>) raw).getName())) {
                Type[] args = ((ParameterizedType) iface).getActualTypeArguments();
                if (args.length > 0 && "okhttp3.ResponseBody".equals(args[0].getTypeName())) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void hook() throws Throwable {
        XC_MethodHook hook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) throws Throwable {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_searchad", true)) {
                    Object result = param.getResult();
                    if (result != null) {
                        switch (result.getClass().getName()) {
                            case "com.zhihu.android.api.model.SearchTopTabsItemList": {
                                if (SearchTopTabsItemList_commercialData != null)
                                    SearchTopTabsItemList_commercialData.set(result, null);
                                break;
                            }
                            case "com.zhihu.android.api.model.PresetWords": {
                                if (PresetWords_preset != null)
                                    PresetWords_preset.set(result, null);
                                break;
                            }
                            case "com.zhihu.android.api.model.SearchRecommendQuery": {
                                if (SearchRecommendQuery_content != null)
                                    SearchRecommendQuery_content.set(result, null);
                                if (SearchRecommendQuery_recommendQueries != null)
                                    SearchRecommendQuery_recommendQueries.set(result, null);
                                if (SearchRecommendQuery_commercialData != null)
                                    SearchRecommendQuery_commercialData.set(result, Collections.emptyList());
                                break;
                            }
                            case "com.zhihu.android.api.model.HotSearchBean": {
                                if (HotSearchBean_searchHotList != null)
                                    HotSearchBean_searchHotList.set(result, null);
                                break;
                            }
                        }
                        param.setResult(result);
                    }
                }
            }
        };
        for (Method convert : converts)
            XposedBridge.hookMethod(convert, hook);
    }
}
