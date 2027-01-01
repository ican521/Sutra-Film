package com.ican.tvplay.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import org.json.JSONObject
import java.io.File

/**
 * 海报地址解析，逻辑照搬 fongmi ImgUtil.getUrl()。
 *
 * spider / 采集站返回的 vod_pic 可能携带 fongmi 私有的请求头后缀：
 *   https://img1.doubanio.com/xxx.jpg@Referer=https://api.douban.com/@User-Agent=Mozilla/5.0 ...
 * 其中 @Headers= 后是一段 JSON，@Cookie= / @Referer= / @User-Agent= 为单值，
 * 各段以 @ 结束。必须剥离后缀并把请求头注入图片请求，否则：
 *  1. 整串脏 URL 路径非法，图床无法识别；
 *  2. 豆瓣等防盗链图床会直接返回 403/418。
 *
 * 返回值直接作为 Coil AsyncImage 的 model：
 *  - 空地址返回 null；
 *  - data: URI 原样返回字符串（可能有 alpha，保持 coil 默认 ARGB_8888）；
 *  - 其余所有情况统一返回 ImageRequest，强制 RGB_565（海报不透明，省一半显存/内存）。
 */
fun posterModel(context: Context, raw: String?): Any? {
    val url = raw?.trim().orEmpty()
    if (url.isEmpty()) return null
    if (url.startsWith("data:")) return url
    // 「继续观看」退出播放时截下的本地画面：直接交给 Coil 读文件，不走网络请求/
    // 防盗链后缀解析，也不做豆瓣、优酷图床的 URL 升级替换
    if (url.startsWith("file://") || url.startsWith("/")) {
        val file = if (url.startsWith("/")) {
            File(url)
        } else {
            runCatching { Uri.parse(url).path?.let(::File) }.getOrNull()
        }
        if (file == null || !file.isFile) return null
        return ImageRequest.Builder(context)
            .data(file)
            // 截帧文件按 videoId 固定命名、每次覆盖：缓存键带入修改时间与大小，
            // 否则新截帧写盘后 Coil 仍按同一文件路径命中内存缓存里的旧图
            .memoryCacheKey("continue-frame:${file.absolutePath}:${file.lastModified()}:${file.length()}")
            .bitmapConfig(Bitmap.Config.RGB_565)
            .build()
    }

    var hasSuffix = false
    val headers = NetworkHeaders.Builder()

    fun suffixValue(marker: String): String? {
        if (!url.contains(marker)) return null
        return url.substringAfter(marker).substringBefore("@")
    }

    // @Headers={"Referer":"https://...","User-Agent":"..."}
    suffixValue("@Headers=")?.takeIf { it.isNotBlank() }?.let { json ->
        hasSuffix = true
        runCatching {
            val obj = JSONObject(json)
            for (key in obj.keys()) {
                headers.add(fixHeaderName(key), obj.optString(key))
            }
        }
    }
    suffixValue("@Cookie=")?.takeIf { it.isNotBlank() }?.let {
        hasSuffix = true
        headers.add("Cookie", it)
    }
    suffixValue("@Referer=")?.takeIf { it.isNotBlank() }?.let {
        hasSuffix = true
        headers.add("Referer", it)
    }
    suffixValue("@User-Agent=")?.takeIf { it.isNotBlank() }?.let {
        hasSuffix = true
        headers.add("User-Agent", it)
    }

    // fongmi ImgUtil.getUrl 同款：只有带 @Headers= / @Cookie= / @Referer= / @User-Agent=
    // 后缀标记时才按 @ 拆出图片地址；纯 URL 里自带 @（CDN 路径常见）原样保留，不截断
    val hasMarker = url.contains("@Headers=") || url.contains("@Cookie=") ||
        url.contains("@Referer=") || url.contains("@User-Agent=")
    val cleanUrl = if (hasMarker) url.substringBefore("@") else url
    if (cleanUrl.isEmpty()) return null

    return ImageRequest.Builder(context)
        .data(upgradePosterCover(upgradeMusicCover(cleanUrl)))
        .bitmapConfig(Bitmap.Config.RGB_565)
        .apply {
            if (hasSuffix) httpHeaders(headers.build())
        }
        .build()
}

/**
 * 网易云音乐图床的列表缩略图升级：
 * 音乐 spider 列表接口会给 `*.music.126.net/...jpg?param=170y120`（Coil 实际只解出 170×120，
 * 平板上放大后发糊），而详情接口返回的是同图去掉 param 的 1280×1280 原图。
 * 这里只对 `music.126.net` 且 `param=` 尺寸小于 600 的封面把 param 升级成 600y600，
 * 其他站源、无 param 的原图（详情/播放用）一律不动。
 */
private fun upgradeMusicCover(url: String): String {
    if (!url.contains("music.126.net/")) return url
    val q = url.indexOf('?')
    if (q < 0) return url
    val query = url.substring(q + 1)
    if (!query.contains("param=")) return url
    var changed = false
    val parts = query.split("&").map { part ->
        if (part.startsWith("param=")) {
            val m = Regex("""(\d+)y(\d+)""").find(part)
            val w = m?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val h = m?.groupValues?.get(2)?.toIntOrNull() ?: 0
            if (maxOf(w, h) < 600) {
                changed = true
                "param=600y600"
            } else part
        } else part
    }
    return if (changed) url.substring(0, q + 1) + parts.joinToString("&") else url
}

/**
 * 豆瓣/优酷封面升级（对所有站源生效；豆瓣内置站源原本就用 `pic.large`，不受影响）：
 * - 豆瓣 `view/photo/s_ratio_poster/` → `l_ratio_poster/`（270×404 → 1080×1619，保留 @Referer 后缀）；
 * - 优酷 `m.ykimg.com` 的 `resize,w_<600` → `resize,w_720`，`quality,Q_70` → `Q_80`（312×416 → 720×960）。
 * 百度 gimg 代理、腾讯 vcover 等源头即小图（改参数仍返回 270×378 / 120×160），不动。
 */
fun upgradePosterCover(raw: String?): String {
    val url = raw?.trim().orEmpty()
    if (url.isEmpty()) return url
    var out = url
    if (out.contains("doubanio.com/view/photo/s_ratio_poster/")) {
        out = out.replace("/view/photo/s_ratio_poster/", "/view/photo/l_ratio_poster/")
    }
    if (out.contains("ykimg.com/") && out.contains("resize,w_")) {
        out = Regex("""resize,w_(\d+)""").replace(out) { m ->
            val w = m.groupValues[1].toIntOrNull() ?: 0
            if (w < 600) "resize,w_720" else m.value
        }
        out = out.replace("quality,Q_70", "quality,Q_80")
    }
    return out
}

/** 与 fongmi UrlUtil.fixHeader 一致：标准请求头统一大小写，其余原样透传 */
private fun fixHeaderName(name: String): String = when {
    name.equals("User-Agent", ignoreCase = true) -> "User-Agent"
    name.equals("Referer", ignoreCase = true) -> "Referer"
    name.equals("Cookie", ignoreCase = true) -> "Cookie"
    else -> name
}
