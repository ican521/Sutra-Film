package com.github.catvod.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Keep;

import com.github.catvod.Runtime;

import java.security.MessageDigest;

/**
 * 站点级 key-value 存储（对齐 fongmi catvod utils.Local 的公开签名）。
 * 网盘类 spider 用它存 token / cookie / 目录 id 这类登录态，所以必须提供。
 *
 * 与 fongmi 的差异：fongmi 的 set() 会先做 JSON 严格校验（Json.strict），
 * 我们不做校验——jar 存纯字符串（比如一段 cookie）时不该被拒，宽松些只会更好用。
 */
@Keep
public final class Local {

    private final Context context;
    private final String name;

    public Local(String siteKey) {
        this(Runtime.context(), siteKey);
    }

    public Local(Context context, String siteKey) {
        if (siteKey == null || siteKey.isEmpty()) throw new IllegalArgumentException("Local requires a site key");
        this.context = context.getApplicationContext();
        this.name = "spider_local_" + sha256(siteKey).substring(0, 16);
    }

    public String get(String key) {
        String v = prefs().getString(key(key), null);
        if (com.ican.tvplay.BuildConfig.DEBUG) android.util.Log.d("CatvodTrace", "Local.get[" + name + "] key=" + key + " -> " + (v == null ? "null" : "len=" + v.length() + " head=" + v.substring(0, Math.min(60, v.length()))));
        return v;
    }

    public void set(String key, String value) {
        if (com.ican.tvplay.BuildConfig.DEBUG) android.util.Log.d("CatvodTrace", "Local.set[" + name + "] key=" + key + " value=" + (value == null ? "null" : "len=" + value.length()));
        if (value == null) {
            delete(key);
            return;
        }
        prefs().edit().putString(key(key), value).apply();
    }

    public void delete(String key) {
        prefs().edit().remove(key(key)).apply();
    }

    public void clear() {
        prefs().edit().clear().apply();
    }

    private SharedPreferences prefs() {
        return context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    private String key(String key) {
        if (key == null || key.isEmpty()) throw new IllegalArgumentException("Local requires a nonempty key");
        return key;
    }

    private static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(text.hashCode());
        }
    }
}
