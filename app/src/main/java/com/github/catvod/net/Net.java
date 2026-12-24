package com.github.catvod.net;

import androidx.annotation.Keep;

import com.github.catvod.Runtime;
import com.github.catvod.crawler.SpiderDebug;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import okhttp3.FormBody;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 精简版 Net：对齐 fongmi catvod `com.github.catvod.net.Net` 的公开签名，供 spider jar 直接链接。
 *
 * 只保留两类真实能力：
 * 1) cookie 桥接——getCookie/setCookie 全部转发给宿主注入的 {@link Cookies}（WebView CookieManager）。
 *    这是「扫码登录后 jar 能读到自己的登录态、从而把视频转存到自己网盘」的关键；
 * 2) 常用请求——get / post / json / req，走宿主 OkHttp（trust-all + deflate 修复 + 跟随跳转）。
 *
 * 缓存、WebSocket、分片下载只保留方法签名（fongmi 的实现依赖 NetCache/NetStore/Download 等十几个配套类）：
 * 缓存降级为「不缓存，直接执行 loader」，下载降级为单线程直连，ws 降级为普通 GET。
 * 目的只有一个：jar 调用这些方法时不会 NoSuchMethodError，行为仍然正确，只是不走优化路径。
 */
@Keep
public final class Net implements AutoCloseable {

    @Keep
    public interface Cookies {

        String getCookie(String url);

        boolean setCookie(String url, String cookie);
    }

    @Keep
    public interface Mapper<T, R> {

        R apply(T item, int index) throws Exception;
    }

    private static final MediaType JSON_TYPE = MediaType.parse("application/json;charset=utf-8");
    private static final MediaType TEXT_TYPE = MediaType.parse("text/plain;charset=utf-8");
    private static final MediaType FORM_TYPE = MediaType.parse("application/x-www-form-urlencoded;charset=utf-8");

    private final OkHttpClient client;
    private final Cookies cookies;
    private final String siteKey;

    public Net() {
        this(null);
    }

    public Net(Cookies cookies) {
        this(cookies, "default");
    }

    public Net(Cookies cookies, String siteKey) {
        this(OkHttp.client(), cookies, siteKey);
    }

    private Net(OkHttpClient client, Cookies cookies, String siteKey) {
        this.client = client;
        this.cookies = cookies;
        this.siteKey = siteKey == null || siteKey.isEmpty() ? "default" : siteKey;
    }

    /** fongmi 用 session() 做「本请求独立 cookie」；我们直接用宿主 CookieManager，返回自身即可。 */
    public Net session() {
        return this;
    }

    // ---------------- cookie 桥接 ----------------

    public String getCookie(String url) {
        String safe = safeUrl(url);
        if (cookies == null || safe.isEmpty()) return "";
        try {
            String value = cookies.getCookie(safe);
            return value == null ? "" : value;
        } catch (Throwable e) {
            SpiderDebug.log(e);
            return "";
        }
    }

    public boolean setCookie(String url, String cookie) {
        String safe = safeUrl(url);
        if (cookies == null || safe.isEmpty() || cookie == null) return false;
        try {
            return cookies.setCookie(safe, cookie);
        } catch (Throwable e) {
            SpiderDebug.log(e);
            return false;
        }
    }

    // ---------------- 常用请求 ----------------

    public String get(String url) {
        return get(url, null);
    }

    public String get(String url, Map<String, String> headers) {
        return text(url, "GET", null, headers);
    }

    public String get(String url, int timeout) {
        return get(url);
    }

    public String post(String url, String body) {
        return post(url, body, null);
    }

    public String post(String url, String body, Map<String, String> headers) {
        return text(url, "POST", body, headers);
    }

    /** jar 传进来的 options 是 JSON（method/headers/body/params/timeout），解析后发一次请求，返回正文。 */
    public String json(String url, String options) {
        if (com.ican.tvplay.BuildConfig.DEBUG) android.util.Log.d("CatvodTrace", "Net.json url=" + url + " options=" + options);
        Options opt = Options.parse(options);
        String target = opt.appendParams(url);
        Map<String, String> headers = opt.headers;
        String body = opt.body;
        return text(target, opt.method, body, headers);
    }

    public String jsonText(String url, String options) {
        return json(url, options);
    }

    public String req(String url, String json) {
        return json(url, json);
    }

    /** 无 WebSocket 实现：降级成一次普通请求，至少不让 jar 直接崩。 */
    public String ws(String url, String json) {
        SpiderDebug.log("Net", "ws() 降级为普通请求: %s", url);
        return json(url, json);
    }

    public Object[] reqParts(String url, String json) {
        return new Object[]{"{}", json(url, json)};
    }

    public Object[] wsParts(String url, String json) {
        return new Object[]{"{}", ws(url, json)};
    }

    // ---------------- 缓存：内存实现（对齐 fongmi cached 语义） ----------------

    private static final long DEFAULT_TTL = 60_000L;
    private static final int MAX_ENTRIES = 256;
    /** 全局共享：jar 常 new 多个 Net 实例，缓存必须跨实例命中才有意义。 */
    private static final LinkedHashMap<String, CacheEntry> CACHE =
        new LinkedHashMap<String, CacheEntry>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    /** 同一 key 的并发加载只放一个线程出去，其余等结果（single-flight）。 */
    private static final Map<String, java.util.concurrent.FutureTask<String>> INFLIGHT = new java.util.HashMap<>();

    private static final class CacheEntry {

        final String value;
        final long expireAt;

        CacheEntry(String value, long expireAt) {
            this.value = value;
            this.expireAt = expireAt;
        }

        boolean valid() {
            return System.currentTimeMillis() < expireAt;
        }
    }

    public String cached(String key, String options, Callable<String> loader) throws Exception {
        if (loader == null) throw new IllegalArgumentException("Cache loader is required");
        long ttl = ttlOf(options);
        synchronized (CACHE) {
            CacheEntry entry = CACHE.get(key);
            if (entry != null && entry.valid()) {
                if (com.ican.tvplay.BuildConfig.DEBUG) SpiderDebug.log("Net", "cache hit: %s", key);
                return entry.value;
            }
        }
        java.util.concurrent.FutureTask<String> task;
        boolean owner = false;
        synchronized (INFLIGHT) {
            task = INFLIGHT.get(key);
            if (task == null) {
                task = new java.util.concurrent.FutureTask<>(loader::call);
                INFLIGHT.put(key, task);
                owner = true;
            }
        }
        if (owner) {
            if (com.ican.tvplay.BuildConfig.DEBUG) SpiderDebug.log("Net", "cache miss: %s ttl=%dms", key, ttl);
            task.run();
        }
        try {
            String value = task.get();
            synchronized (CACHE) {
                CACHE.put(key, new CacheEntry(value, System.currentTimeMillis() + ttl));
            }
            return value;
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException(cause);
        } finally {
            if (owner) {
                synchronized (INFLIGHT) {
                    INFLIGHT.remove(key);
                }
            }
        }
    }

    public void refresh(String key, String options, Callable<String> loader) {
        if (loader == null) return;
        long ttl = ttlOf(options);
        try {
            String value = loader.call();
            synchronized (CACHE) {
                CACHE.put(key, new CacheEntry(value, System.currentTimeMillis() + ttl));
            }
        } catch (Throwable e) {
            SpiderDebug.log(e);
        }
    }

    public String peek(String key) {
        synchronized (CACHE) {
            CacheEntry entry = CACHE.get(key);
            return entry == null ? null : entry.value;
        }
    }

    public void clearCache(String key) {
        synchronized (CACHE) {
            CACHE.remove(key);
        }
    }

    public void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    public boolean invalidateCache(String key, String expected) {
        synchronized (CACHE) {
            CacheEntry entry = CACHE.get(key);
            if (entry == null) return false;
            if (expected != null && !expected.equals(entry.value)) return false;
            CACHE.remove(key);
            return true;
        }
    }

    /** options 里的 ttl 是毫秒（fongmi CacheOptions 语义）；缺失或非法时用默认 60s。 */
    private static long ttlOf(String options) {
        if (options == null || options.isEmpty()) return DEFAULT_TTL;
        try {
            JsonElement parsed = JsonParser.parseString(options);
            if (!parsed.isJsonObject()) return DEFAULT_TTL;
            JsonElement ttl = parsed.getAsJsonObject().get("ttl");
            if (ttl == null || !ttl.isJsonPrimitive() || !ttl.getAsJsonPrimitive().isNumber()) return DEFAULT_TTL;
            long value = ttl.getAsLong();
            return value <= 0 ? DEFAULT_TTL : value;
        } catch (Throwable e) {
            return DEFAULT_TTL;
        }
    }

    // ---------------- 下载：单线程直连 ----------------

    public void download(String url, String json, File file) throws IOException {
        File target = file.isAbsolute() ? file : new File(Runtime.context().getCacheDir(), file.getPath());
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create dir: " + parent);
        Request.Builder builder = new Request.Builder().url(url).get();
        String cookie = getCookie(url);
        if (!cookie.isEmpty()) builder.header("Cookie", cookie);
        Request request = builder.build();
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
            if (body == null) throw new IOException("Empty body");
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
        }
    }

    // ---------------- 并发 map：串行实现 ----------------

    public <T, R> List<R> map(List<T> items, Mapper<T, R> mapper) throws Exception {
        return map(items, mapper, 4);
    }

    public <T, R> List<R> map(List<T> items, Mapper<T, R> mapper, int limit) throws Exception {
        List<R> result = new ArrayList<>();
        if (items == null || mapper == null) return result;
        for (int i = 0; i < items.size(); i++) result.add(mapper.apply(items.get(i), i));
        return result;
    }

    public void sleep(long milliseconds) {
        if (milliseconds <= 0) return;
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
    }

    // ---------------- 内部实现 ----------------

    private String text(String url, String method, Object body, Map<String, String> headers) {
        if (com.ican.tvplay.BuildConfig.DEBUG) {
            StringBuilder sb = new StringBuilder("Net.text url=" + url + " method=" + method + " body=" + (body == null ? "null" : String.valueOf(body).substring(0, Math.min(80, String.valueOf(body).length()))) + " | stack=");
            StackTraceElement[] st = new Throwable().getStackTrace();
            for (int i = 0; i < Math.min(st.length, 10); i++) {
                sb.append(" <- ").append(st[i].toString());
                if (sb.length() > 1400) break;
            }
            android.util.Log.d("CatvodTrace", sb.toString());
        }
        if (url == null || url.isEmpty()) return "";
        try (Response response = client.newCall(request(url, method, body, headers)).execute()) {
            ResponseBody payload = response.body();
            String result = payload == null ? "" : payload.string();
            if (com.ican.tvplay.BuildConfig.DEBUG) android.util.Log.d("CatvodTrace", "Net.text ret len=" + result.length() + " head=" + result.substring(0, Math.min(80, result.length())));
            return result;
        } catch (Throwable e) {
            SpiderDebug.log(e);
            return "";
        }
    }

    private Request request(String url, String method, Object body, Map<String, String> headers) {
        Request.Builder builder = new Request.Builder().url(url);
        if (headers != null && !headers.isEmpty()) builder.headers(Headers.of(headers));
        String verb = method == null ? "GET" : method.toUpperCase();
        if ("POST".equals(verb) || "PUT".equals(verb)) {
            RequestBody payload;
            if (body instanceof RequestBody) payload = (RequestBody) body;
            else if (body instanceof String) payload = RequestBody.create((String) body, looksJson((String) body) ? JSON_TYPE : TEXT_TYPE);
            else if (body instanceof byte[]) payload = RequestBody.create((byte[]) body, JSON_TYPE);
            else payload = RequestBody.create("", TEXT_TYPE);
            builder.method(verb, payload);
        } else {
            builder.get();
        }
        // 宿主 CookieManager 里有登录态时自动补 Cookie 头（jar 自己给了就不覆盖）
        if ((headers == null || !headers.containsKey("Cookie")) && cookies != null) {
            String cookie = getCookie(url);
            if (!cookie.isEmpty()) builder.header("Cookie", cookie);
        }
        return builder.build();
    }

    private boolean looksJson(String text) {
        String trimmed = text.trim();
        return trimmed.startsWith("{") || trimmed.startsWith("[");
    }

    private static String safeUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        try {
            okhttp3.HttpUrl parsed = okhttp3.HttpUrl.parse(url);
            return parsed == null ? "" : parsed.toString();
        } catch (Throwable e) {
            return "";
        }
    }

    /** jar 传的 options：method / headers / body / data / params / timeout，够用就好。 */
    private static final class Options {

        private String method = "GET";
        private String body;
        private String postType = "json";
        private final Map<String, String> headers = new LinkedHashMap<>();
        private final Map<String, String> params = new LinkedHashMap<>();

        static Options parse(String json) {
            Options options = new Options();
            if (json == null || json.trim().isEmpty()) return options;
            try {
                JsonElement element = JsonParser.parseString(json);
                if (!element.isJsonObject()) return options;
                JsonObject object = element.getAsJsonObject();
                JsonElement method = object.get("method");
                if (method != null && method.isJsonPrimitive()) options.method = method.getAsString();
                JsonElement postType = object.get("postType");
                if (postType != null && postType.isJsonPrimitive()) options.postType = postType.getAsString();
                JsonElement body = object.get("body");
                JsonElement data = object.get("data");
                if (body != null && !body.isJsonNull()) {
                    options.body = body.isJsonPrimitive() ? body.getAsString() : body.toString();
                } else if (data != null && !data.isJsonNull()) {
                    if ("form".equalsIgnoreCase(options.postType) && data.isJsonObject()) {
                        // 对齐 fm NetRequest：postType=form 时对象按表单提交
                        StringBuilder sb = new StringBuilder();
                        for (Map.Entry<String, JsonElement> e : data.getAsJsonObject().entrySet()) {
                            JsonElement v = e.getValue();
                            if (v == null || v.isJsonNull() || !v.isJsonPrimitive()) continue;
                            if (sb.length() > 0) sb.append('&');
                            sb.append(java.net.URLEncoder.encode(e.getKey(), "UTF-8"))
                              .append('=').append(java.net.URLEncoder.encode(v.getAsString(), "UTF-8"));
                        }
                        options.body = sb.toString();
                        if (!options.headers.containsKey("Content-Type")) options.headers.put("Content-Type", "application/x-www-form-urlencoded; charset=utf-8");
                    } else {
                        options.body = data.isJsonPrimitive() ? data.getAsString() : data.toString();
                    }
                }
                readMap(object.get("headers"), options.headers);
                readMap(object.get("params"), options.params);
            } catch (Throwable ignored) {
            }
            return options;
        }

        private static void readMap(JsonElement element, Map<String, String> target) {
            if (element == null || element.isJsonNull()) return;
            if (element.isJsonPrimitive()) {
                try {
                    element = JsonParser.parseString(element.getAsString());
                } catch (Throwable e) {
                    return;
                }
            }
            if (element == null || !element.isJsonObject()) return;
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                JsonElement value = entry.getValue();
                if (value == null || value.isJsonNull()) continue;
                String text = value.isJsonPrimitive() ? value.getAsString().trim() : value.toString();
                target.put(entry.getKey(), text);
            }
        }

        String appendParams(String url) {
            if (params.isEmpty() || url == null || url.isEmpty()) return url;
            okhttp3.HttpUrl.Builder builder = okhttp3.HttpUrl.parse(url) == null ? null : okhttp3.HttpUrl.parse(url).newBuilder();
            if (builder == null) return url;
            for (Map.Entry<String, String> entry : params.entrySet()) builder.addQueryParameter(entry.getKey(), entry.getValue());
            return builder.build().toString();
        }
    }
}
