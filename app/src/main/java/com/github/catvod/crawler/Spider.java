package com.github.catvod.crawler;

import android.content.Context;
import android.net.Uri;

import com.github.catvod.Proxy;
import com.github.catvod.net.Net;
import com.github.catvod.net.OkHttp;
import com.github.catvod.utils.Local;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Dns;
import okhttp3.OkHttpClient;

public abstract class Spider implements AutoCloseable {

    public String siteKey;

    /** 宿主注入（对齐 fongmi JarLoader）：jar 用它发请求/读写 cookie，也是扫码登录能生效的前提 */
    public Net net;

    /** 宿主注入：站点级 key-value，网盘 jar 用它存 token / 目录 id */
    public Local local;

    public static Dns safeDns() {
        return OkHttp.dns();
    }

    public static OkHttpClient client() {
        return OkHttp.client();
    }

    /** 对齐 fongmi Spider.getActivity()（宿主未注入时返回 null） */
    public android.app.Activity getActivity() {
        return com.github.catvod.Runtime.activity();
    }

    /** aowu 系 jar 编译期 catvod SDK 把 proxy 拆成 proxyLocal/proxy 两个入口，补上兜底 */
    public Object[] proxyLocal(Map<String, String> params) throws Exception {
        return proxy(params);
    }

    @Override
    public void close() {
        destroy();
    }

    // ---------------- 本地代理地址（对齐 fongmi Spider） ----------------
    // 网盘类 jar 常用 proxyUrl() 拼「扫码登录 / 二维码」页面地址，再以 web.url 下发给宿主。
    // 宿主没有这几个方法时 jar 会 NoSuchMethodError 被自己吞掉，表现就是 action 返回空串。

    public String proxyUrl() {
        return proxyUrl(Collections.emptyMap());
    }

    public String proxyUrl(Map<String, String> params) {
        return proxyUrl(params, true);
    }

    public String proxyUrl(Map<String, String> params, boolean local) {
        if (params == null) params = Collections.emptyMap();
        Uri.Builder url = Uri.parse(Proxy.getUrl(local)).buildUpon();
        url.appendQueryParameter("do", "jar");
        url.appendQueryParameter("siteKey", siteKey == null ? "" : siteKey);
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String name = entry.getKey();
            if (name == null || name.equals("do") || name.equals("siteKey")) continue;
            url.appendQueryParameter(name, entry.getValue() == null ? "" : entry.getValue());
        }
        return url.build().toString();
    }

    public String danmakuUrl(String id) {
        return danmakuUrl(siteKey, id);
    }

    public static String danmakuUrl(String siteKey, String id) {
        if (siteKey == null || siteKey.isEmpty() || id == null || id.isEmpty()) return "";
        return new Uri.Builder().scheme("spider").authority(siteKey).appendPath(id).build().toString();
    }

    public void init(Context context) throws Exception {
    }

    public void init(Context context, String extend) throws Exception {
        init(context);
    }

    public String homeContent(boolean filter) throws Exception {
        return "";
    }

    public String homeVideoContent() throws Exception {
        return "";
    }

    public String categoryContent(String tid, String pg, boolean filter, HashMap<String, String> extend) throws Exception {
        return "";
    }

    public String detailContent(List<String> ids) throws Exception {
        return "";
    }

    public String searchContent(String key, boolean quick) throws Exception {
        return "";
    }

    public String searchContent(String key, boolean quick, String pg) throws Exception {
        return "";
    }

    public String playerContent(String flag, String id, List<String> vipFlags) throws Exception {
        return "";
    }

    public String liveContent(String url) throws Exception {
        return "";
    }

    public boolean manualVideoCheck() throws Exception {
        return false;
    }

    public boolean isVideoFormat(String url) throws Exception {
        return false;
    }

    public Object[] proxy(Map<String, String> params) throws Exception {
        return null;
    }

    public String action(String action) throws Exception {
        return null;
    }

    public void destroy() {
    }
}
