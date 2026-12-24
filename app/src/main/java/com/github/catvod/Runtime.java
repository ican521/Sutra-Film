package com.github.catvod;

import android.content.Context;

import androidx.annotation.Keep;

/**
 * 全局 Context 持有者（对齐 fongmi catvod 的 Runtime.context()）。
 * 精简实现：只保留 context()，缓存落盘等相关能力不提供。
 */
@Keep
public final class Runtime {

    private static Context context;

    public static void init(Context ctx) {
        if (ctx != null) context = ctx.getApplicationContext();
    }

    public static Context context() {
        if (context == null) throw new IllegalStateException("Runtime not initialized");
        return context;
    }

    /** 对齐 fongmi Runtime.activity()：宿主未注入前台 Activity 时返回 null */
    public static android.app.Activity activity() {
        return null;
    }
}
