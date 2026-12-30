package com.ican.tvplay.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.size.Scale
import com.ican.tvplay.util.posterModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 首页 hero 图片的进程级内存缓存：不随 HeroBanner 组合销毁，
 * 切底栏页、列表回收重建、首尾复制页瞬移时都能同步拿到已解码位图。
 */
internal object HeroImageCache {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val images = ConcurrentHashMap<String, ImageBitmap>()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

    fun peek(url: String): ImageBitmap? = images[url]

    suspend fun load(
        context: Context,
        url: String,
        widthPx: Int,
        heightPx: Int,
    ): ImageBitmap? {
        images[url]?.let { return it }
        val app = context.applicationContext
        pending[url]?.let { return it.await() }
        val deferred = CompletableDeferred<ImageBitmap?>()
        val previous = pending.putIfAbsent(url, deferred)
        if (previous != null) return previous.await()
        scope.launch {
            val bitmap = runCatching {
                decode(app, url, widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1))
            }.getOrNull()
            if (bitmap != null) images[url] = bitmap
            pending.remove(url, deferred)
            deferred.complete(bitmap)
        }
        return deferred.await()
    }

    private suspend fun decode(
        app: Context,
        url: String,
        widthPx: Int,
        heightPx: Int,
    ): ImageBitmap? {
        val model = posterModel(app, url) ?: return null
        val base = model as? ImageRequest
        val builder = base?.newBuilder()
            ?: ImageRequest.Builder(app).data(model).bitmapConfig(Bitmap.Config.RGB_565)
        val request = builder
            .size(widthPx, heightPx)
            .scale(Scale.FILL)
            .build()
        val result = SingletonImageLoader.get(app).execute(request)
        val bitmap = (result.image as? BitmapImage)?.bitmap ?: run {
            val drawable = result.image?.asDrawable(app.resources)
            (drawable as? BitmapDrawable)?.bitmap
        } ?: return null
        return bitmap.asImageBitmap()
    }

    /** 只保留当前 hero 列表还需要的图片，切换数据时清掉旧图。 */
    fun retain(urls: Set<String>) {
        val iterator = images.keys.iterator()
        while (iterator.hasNext()) {
            if (iterator.next() !in urls) iterator.remove()
        }
    }
}
