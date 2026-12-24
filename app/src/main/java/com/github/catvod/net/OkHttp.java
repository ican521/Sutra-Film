package com.github.catvod.net;

import android.annotation.SuppressLint;

import androidx.collection.ArrayMap;

import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.Call;
import okhttp3.FormBody;
import okhttp3.Headers;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 简化版 OkHttp（对齐 fongmi catvod 的公开 API 签名，供 spider jar 调用）：
 * 去掉拦截器/代理/DoH 依赖，保留 trust-all SSL 与 hosts 映射 DNS。
 */
public class OkHttp {

    private static final long TIMEOUT = TimeUnit.SECONDS.toMillis(30);

    private OkHttpClient client;
    private OkHttpClient player;
    private OkDns dns;

    public static OkHttp get() {
        return Loader.INSTANCE;
    }

    public static OkDns dns() {
        if (get().dns != null) return get().dns;
        return get().dns = new OkDns();
    }

    public static synchronized OkHttpClient client() {
        if (get().client != null) return get().client;
        return get().client = getBuilder().build();
    }

    public static synchronized OkHttpClient player() {
        if (get().player != null) return get().player;
        return get().player = getBuilder().build();
    }

    public static OkHttpClient client(long timeout) {
        return client().newBuilder().connectTimeout(timeout, TimeUnit.MILLISECONDS).readTimeout(timeout, TimeUnit.MILLISECONDS).writeTimeout(timeout, TimeUnit.MILLISECONDS).build();
    }

    public static OkHttpClient noRedirect() {
        return noRedirect(TIMEOUT);
    }

    public static OkHttpClient noRedirect(long timeout) {
        return client().newBuilder().connectTimeout(timeout, TimeUnit.MILLISECONDS).readTimeout(timeout, TimeUnit.MILLISECONDS).writeTimeout(timeout, TimeUnit.MILLISECONDS).followRedirects(false).followSslRedirects(false).build();
    }

    public static OkHttpClient client(boolean redirect, long timeout) {
        return redirect ? client(timeout) : noRedirect(timeout);
    }

    public static String string(String url) {
        if (com.ican.tvplay.BuildConfig.DEBUG) trace("OkHttp.string1 url=" + url);
        if (!url.startsWith("http")) return "";
        try (Response res = newCall(url).execute()) {
            return res.body().string();
        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    public static String string(String url, Map<String, String> headers) {
        if (com.ican.tvplay.BuildConfig.DEBUG) trace("OkHttp.string2 url=" + url + " headers=" + headers);
        if (!url.startsWith("http")) return "";
        try (Response res = newCall(url, headers).execute()) {
            return res.body().string();
        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    private static void trace(String msg) {
        StringBuilder sb = new StringBuilder(msg).append(" | stack=");
        StackTraceElement[] st = new Throwable().getStackTrace();
        for (int i = 0; i < Math.min(st.length, 10); i++) {
            sb.append(" <- ").append(st[i].toString());
            if (sb.length() > 1400) break;
        }
        android.util.Log.d("CatvodTrace", sb.toString());
    }

    public static Call newCall(String url) {
        return client().newCall(new Request.Builder().url(url).build());
    }

    public static Call newCall(String url, String tag) {
        return client().newCall(new Request.Builder().url(url).tag(tag).build());
    }

    public static Call newCall(OkHttpClient client, String url) {
        return client.newCall(new Request.Builder().url(url).build());
    }

    public static Call newCall(OkHttpClient client, String url, String tag) {
        return client.newCall(new Request.Builder().url(url).tag(tag).build());
    }

    public static Call newCall(String url, Map<String, String> headers) {
        return client().newCall(new Request.Builder().url(url).headers(Headers.of(headers)).build());
    }

    public static Call newCall(String url, Map<String, String> headers, ArrayMap<String, String> params) {
        return client().newCall(new Request.Builder().url(buildUrl(url, params)).headers(Headers.of(headers)).build());
    }

    public static Call newCall(String url, Map<String, String> headers, RequestBody body) {
        return client().newCall(new Request.Builder().url(url).headers(Headers.of(headers)).post(body).build());
    }

    public static Call newCall(String url, RequestBody body, String tag) {
        return client().newCall(new Request.Builder().url(url).post(body).tag(tag).build());
    }

    public static Call newCall(OkHttpClient client, String url, RequestBody body) {
        return client.newCall(new Request.Builder().url(url).post(body).build());
    }

    public static void cancel(String tag) {
        cancel(client(), tag);
    }

    public static void cancel(OkHttpClient client, String tag) {
        for (Call call : client.dispatcher().queuedCalls()) if (tag.equals(call.request().tag())) call.cancel();
        for (Call call : client.dispatcher().runningCalls()) if (tag.equals(call.request().tag())) call.cancel();
    }

    public static void cancelAll() {
        cancelAll(client());
    }

    public static void cancelAll(OkHttpClient client) {
        client.dispatcher().cancelAll();
    }

    public static FormBody toBody(ArrayMap<String, String> params) {
        FormBody.Builder body = new FormBody.Builder();
        for (Map.Entry<String, String> entry : params.entrySet()) body.add(entry.getKey(), entry.getValue());
        return body.build();
    }

    private static HttpUrl buildUrl(String url, ArrayMap<String, String> params) {
        HttpUrl.Builder builder = Objects.requireNonNull(HttpUrl.parse(url)).newBuilder();
        for (Map.Entry<String, String> entry : params.entrySet()) builder.addQueryParameter(entry.getKey(), entry.getValue());
        return builder.build();
    }

    private static OkHttpClient.Builder getBuilder() {
        // 跳转必须跟随：fongmi 的 client 虽然是 followRedirects(false)，但它挂了 ProxyRedirectInterceptor
        // 自己逐跳重发 30x（最多 20 跳）。我们没移植那个拦截器，所以直接交给 OkHttp 跟随；
        // 否则蜘蛛拿 301/302 的空响应体去解析，就会出现「jar 调通了但列表永远空」。
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
            .connectTimeout(TIMEOUT, TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT, TimeUnit.MILLISECONDS)
            .writeTimeout(TIMEOUT, TimeUnit.MILLISECONDS)
            .dns(dns())
            .hostnameVerifier((hostname, session) -> true)
            .sslSocketFactory(getSSLContext().getSocketFactory(), trustAllCertificates())
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(new QuarkTraceInterceptor())
            .addNetworkInterceptor(new ResponseFixInterceptor());
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            builder.addInterceptor(new NetStartTrace());
            builder.eventListener(new NetFailTrace());
        }
        return builder;
    }

    /** 临时诊断：打印蜘蛛直连 OkHttp 发出的请求与失败原因（aowu 的 HTTP helper 会吞 IOException）。 */
    private static class NetStartTrace implements okhttp3.Interceptor {
        @androidx.annotation.NonNull
        @Override
        public Response intercept(@androidx.annotation.NonNull Chain chain) throws java.io.IOException {
            Request req = chain.request();
            StringBuilder sb = new StringBuilder("net start ").append(req.method()).append(' ').append(req.url())
                .append(" thread=").append(Thread.currentThread().getName())
                .append(" interrupted=").append(Thread.currentThread().isInterrupted())
                .append(" headers=");
            for (String name : req.headers().names()) {
                String v = req.header(name);
                if (name.equalsIgnoreCase("sign") || name.equalsIgnoreCase("authorization") || name.equalsIgnoreCase("cookie")) v = v == null ? "" : "<len " + v.length() + ">";
                sb.append(name).append(':').append(v).append("; ");
                if (sb.length() > 1400) break;
            }
            android.util.Log.d("CatvodTrace", sb.toString());
            try {
                return chain.proceed(req);
            } catch (java.io.IOException e) {
                android.util.Log.e("CatvodTrace", "net failed " + req.method() + " " + req.url(), e);
                throw e;
            }
        }
    }

    private static class NetFailTrace extends okhttp3.EventListener {
        @Override
        public void dnsEnd(@androidx.annotation.NonNull okhttp3.Call call, @androidx.annotation.NonNull String domainName, @androidx.annotation.NonNull java.util.List<java.net.InetAddress> inetAddressList) {
            android.util.Log.d("CatvodTrace", "dns " + domainName + " -> " + inetAddressList);
        }

        @Override
        public void connectFailed(@androidx.annotation.NonNull okhttp3.Call call, @androidx.annotation.NonNull java.net.InetSocketAddress inetSocketAddress, @androidx.annotation.NonNull java.net.Proxy proxy, @androidx.annotation.NonNull okhttp3.Protocol protocol, @androidx.annotation.NonNull java.io.IOException e) {
            android.util.Log.e("CatvodTrace", "connectFailed " + inetSocketAddress + " proxy=" + proxy + " proto=" + protocol, e);
        }

        @Override
        public void callFailed(@androidx.annotation.NonNull okhttp3.Call call, @androidx.annotation.NonNull java.io.IOException e) {
            android.util.Log.e("CatvodTrace", "callFailed " + call.request().method() + " " + call.request().url(), e);
        }
    }

    /**
     * 对齐 fongmi ResponseInterceptor 的两件事：
     * ① 服务器回 Content-Encoding: deflate（raw deflate，OkHttp 只认 gzip）时自己解压，否则蜘蛛拿到乱码正文；
     * ② DEBUG 下打印蜘蛛发出的每个请求与响应体积，定位「请求失败还是解析失败」。
     */
    private static class ResponseFixInterceptor implements okhttp3.Interceptor {
        @androidx.annotation.NonNull
        @Override
        public Response intercept(@androidx.annotation.NonNull Chain chain) throws java.io.IOException {
            Request request = chain.request();
            Response response = chain.proceed(request);
            String encoding = response.header("Content-Encoding");
            if (encoding != null && encoding.equalsIgnoreCase("deflate")) {
                java.io.InputStream is = new java.util.zip.InflaterInputStream(
                    response.body().byteStream(), new java.util.zip.Inflater(true));
                byte[] bytes = readAll(is);
                response = response.newBuilder()
                    .removeHeader("Content-Encoding")
                    .removeHeader("Content-Length")
                    .body(okhttp3.ResponseBody.create(bytes, response.body().contentType()))
                    .build();
            }
            if (com.ican.tvplay.BuildConfig.DEBUG) {
                int code = response.code();
                android.util.Log.d("CatvodNet", "req " + request.method() + " " + request.url() + " -> " + code +
                    " len=" + response.body().contentLength() + " enc=" + encoding);
            }
            return response;
        }

        private static byte[] readAll(java.io.InputStream is) throws java.io.IOException {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    /**
     * 夸克删除/转存追踪（仅 DEBUG）：定位「转存进 0000temp 后被删掉」是谁发起的。
     * 只记录，不修改请求；命中 delete/move/rename/recycle/save/task 才打日志。
     */
    private static class QuarkTraceInterceptor implements okhttp3.Interceptor {
        @androidx.annotation.NonNull
        @Override
        public Response intercept(@androidx.annotation.NonNull Chain chain) throws java.io.IOException {
            Request request = chain.request();
            String url = request.url().toString();
            String kind = quarkTraceKind(url);
            if (kind == null) return chain.proceed(request);
            if (!com.ican.tvplay.BuildConfig.DEBUG) return chain.proceed(request);
            String reqBody = readRequestBody(request);
            String caller = "";
            if (!"share/save".equals(kind)) {
                caller = "\ncaller:\n" + android.util.Log.getStackTraceString(new Throwable());
                if (caller.length() > 1400) caller = caller.substring(0, 1400);
            }
            Response response = chain.proceed(request);
            String respBody = "";
            try {
                respBody = response.peekBody(1600).string();
            } catch (Throwable ignored) {
            }
            android.util.Log.i("QuarkTrace", "[" + kind + "] t=" + System.currentTimeMillis()
                + " " + request.method() + " " + url
                + "\nbody=" + reqBody
                + "\n-> " + response.code() + " resp=" + respBody + caller);
            return response;
        }

        /** 只在删除/移动/转存族接口上返回标记，其它返回 null 不记录 */
        private static String quarkTraceKind(String url) {
            if (url == null || !url.contains("/clouddrive/")) return null;
            if (url.contains("/file/delete")) return "file/delete";
            if (url.contains("/file/move")) return "file/move";
            if (url.contains("/file/rename")) return "file/rename";
            if (url.contains("/recycle")) return "recycle";
            if (url.contains("/share/sharepage/save")) return "share/save";
            if (url.contains("/file/task")) return "file/task";
            return null;
        }

        private static String readRequestBody(Request request) {
            RequestBody body = request.body();
            if (body == null) return "";
            try {
                okio.Buffer buffer = new okio.Buffer();
                body.writeTo(buffer);
                String s = buffer.readUtf8();
                return s.length() > 700 ? s.substring(0, 700) : s;
            } catch (Throwable t) {
                return "<unreadable " + t.getClass().getSimpleName() + ">";
            }
        }
    }

    private static SSLContext getSSLContext() {
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{trustAllCertificates()}, new SecureRandom());
            return context;
        } catch (Throwable e) {
            return null;
        }
    }

    @SuppressLint({"TrustAllX509TrustManager", "CustomX509TrustManager"})
    private static X509TrustManager trustAllCertificates() {
        return new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
    }

    public void clear() {
        cancelAll();
        dns().clear();
    }

    private static class Loader {
        static volatile OkHttp INSTANCE = new OkHttp();
    }
}
