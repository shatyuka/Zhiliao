package com.shatyuka.zhiliao.hooks;

import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import com.shatyuka.zhiliao.Helper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * 11.20.0 (42010) 变化：
 * <ul>
 *   <li>拦截方法已不在 {@code AppView$*} 内类声明，改为继承自
 *       {@code com.zhihu.android.app.mercury.web.i1} 的
 *       {@code c(IZhihuWebView, WebResourceRequest) -> WebResourceResponse}
 *       （{@code appview.j$h extends i1}）。改按「声明方法签名
 *       (IZhihuWebView, WebResourceRequest) -> WebResourceResponse」结构定位：
 *       先扫 {@code AppView$*} 内类，再沿父类链，最后扫
 *       {@code app.mercury.web.} 包；不写死 {@code i1} 或 {@code c}，
 *       旧版本内类声明的 {@code shouldInterceptRequest} 仍可命中。</li>
 *   <li>修复原有潜在 bug：请求/URL/方法与 segments 长度判空，
 *       {@code afterHookedMethod} 中 {@code response == null} /
 *       {@code response.getData() == null} 检查，响应流读取全部字节
 *       （原代码只读 {@code available()} 字节）。</li>
 * </ul>
 */
public class AnswerAd implements IHook {
    static Method shouldInterceptRequest;

    @Override
    public String getName() {
        return "去回答底部广告";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        Class<?> AppView = classLoader.loadClass("com.zhihu.android.answer.module.content.appview.AnswerAppView").getSuperclass();
        if (AppView == null)
            throw new ClassNotFoundException("com.zhihu.android.appview.AppView");
        if (Helper.IZhihuWebView == null) {
            throw new NoSuchMethodException("com.zhihu.android.app.mercury.api.IZhihuWebView 未解析，无法定位 shouldInterceptRequest");
        }

        // 1) AppView$* 内类声明的拦截方法（旧版本；11.20 为 j$h#c）。
        Helper.findClass(classLoader, AppView.getName() + "$",
                (Class<?> ZhihuWebViewClient) -> {
                    Method method = findInterceptMethod(ZhihuWebViewClient);
                    if (method != null) {
                        shouldInterceptRequest = method;
                    }
                    return method != null;
                });
        // 2) 沿父类链查找声明方法。
        if (shouldInterceptRequest == null) {
            for (Class<?> current = AppView; current != null && current != Object.class; current = current.getSuperclass()) {
                shouldInterceptRequest = findInterceptMethod(current);
                if (shouldInterceptRequest != null) {
                    break;
                }
            }
        }
        // 3) 最后扫 mercury.web 包（i1 本体等基类）。
        if (shouldInterceptRequest == null) {
            Helper.findClass(classLoader, "com.zhihu.android.app.mercury.web.",
                    (Class<?> clazz) -> {
                        Method method = findInterceptMethod(clazz);
                        if (method != null) {
                            shouldInterceptRequest = method;
                        }
                        return method != null;
                    });
        }
        if (shouldInterceptRequest == null)
            throw new NoSuchMethodException("com.zhihu.android.appview.AppView$ZhihuWebViewClient.shouldInterceptRequest(IZhihuWebView, WebResourceRequest)");
    }

    /** 按参数类型 + 返回 WebResourceResponse 找声明方法，不依赖方法名。 */
    private static Method findInterceptMethod(Class<?> clazz) {
        if (clazz == null || Helper.IZhihuWebView == null) {
            return null;
        }
        Method method = Helper.getMethodByParameterTypes(clazz, Helper.IZhihuWebView, WebResourceRequest.class);
        return method != null && method.getReturnType() == WebResourceResponse.class ? method : null;
    }

    @Override
    public void hook() throws Throwable {
        XposedBridge.hookMethod(shouldInterceptRequest, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!Helper.prefs.getBoolean("switch_mainswitch", false)
                        || param.args.length < 2)
                    return;
                WebResourceRequest request = (WebResourceRequest) param.args[1];
                if (request == null || request.getUrl() == null
                        || !"GET".equals(request.getMethod()))
                    return;
                List<String> segments = request.getUrl().getPathSegments();
                if (segments == null || segments.size() < 3) {
                    return;
                }
                if ((Helper.prefs.getBoolean("switch_answerad", true) && (segments.get(segments.size() - 1).equals("recommendations")
                        || (segments.get(2).equals("brand") && segments.get(segments.size() - 1).equals("card")))
                        || segments.get(segments.size() - 2).equals("hotmodule"))
                        || (Helper.prefs.getBoolean("switch_club", false) && segments.get(segments.size() - 1).equals("bind_club"))
                        || (Helper.prefs.getBoolean("switch_goods", false) && segments.get(segments.size() - 2).equals("goods"))
                        || (Helper.prefs.getBoolean("switch_article", false) && segments.get(segments.size() - 1).equals("recommendation"))
                        || (Helper.prefs.getBoolean("switch_related", false) && segments.get(segments.size() - 3).equals("related_queries"))
                        || (Helper.prefs.getBoolean("switch_searchwords", false) && segments.get(segments.size() - 1).equals("entity_word"))) {
                    WebResourceResponse response = new WebResourceResponse("application/json", "UTF-8", new ByteArrayInputStream("{}".getBytes()));
                    response.setStatusCodeAndReasonPhrase(200, "OK");
                    param.setResult(response);
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!Helper.prefs.getBoolean("switch_mainswitch", false)
                        || param.args.length < 2)
                    return;
                WebResourceRequest request = (WebResourceRequest) param.args[1];
                if (request == null || request.getUrl() == null
                        || !"GET".equals(request.getMethod()))
                    return;
                List<String> segments = request.getUrl().getPathSegments();
                if (segments == null || segments.size() < 2) {
                    return;
                }
                if (Helper.prefs.getBoolean("switch_searchwords", false)
                        && "appview".equals(segments.get(0)) && "answer".equals(segments.get(segments.size() - 2))) {
                    if (!(param.getResult() instanceof WebResourceResponse)) {
                        return;
                    }
                    WebResourceResponse response = (WebResourceResponse) param.getResult();
                    if (response == null || response.getData() == null) {
                        return;
                    }
                    try {
                        // 读取全部字节：available() 只给估计值，截断会破坏 JSON。
                        InputStream in = response.getData();
                        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                        byte[] chunk = new byte[8192];
                        int read;
                        while ((read = in.read(chunk)) != -1) {
                            buffer.write(chunk, 0, read);
                        }
                        String content = new String(buffer.toByteArray());
                        content = content.replace("\"searchWords\"", "\"searchWords_bak\"");
                        content = content.replace("\"search_words\"", "\"search_words_bak\"");
                        response.setData(new ByteArrayInputStream(content.getBytes()));
                        param.setResult(response);
                    } catch (IOException e) {
                        // 响应流不可读时保留原响应，不修改结果。
                    }
                }
            }
        });
    }
}
