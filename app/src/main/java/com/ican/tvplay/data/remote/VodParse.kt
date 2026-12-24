package com.ican.tvplay.data.remote

import android.util.Log
import com.ican.tvplay.data.model.Episode
import com.ican.tvplay.data.model.PlayLine
import com.ican.tvplay.data.model.Video
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * VodItem JSON / Video 映射的共享工具：跨站源搜索与收藏播放共用，避免两处重复解析逻辑。
 */
object VodParse {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** 解析 spider searchContent/detailContent 返回的 {list:[...]} JSON */
    fun parseVodListJson(jsonStr: String): List<VodItem> {
        if (jsonStr.isBlank()) return emptyList()
        return runCatching {
            val root = json.parseToJsonElement(jsonStr).jsonObject
            val arr = root["list"]?.jsonArray ?: return@runCatching emptyList<VodItem>()
            arr.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement(VodItem.serializer(), el) }.getOrNull()
            }
        }.onFailure { Log.e("VodParse", "parseVodListJson fail", it) }.getOrDefault(emptyList())
    }

    /** VodItem → Video（withEpisodes=true 时解析全部播放线路与选集） */
    fun VodItem.toVideo(withEpisodes: Boolean = false): Video {
        val playSources = if (withEpisodes && vodPlayUrl.isNotBlank()) {
            parsePlayLines(vodPlayFrom, vodPlayUrl)
        } else {
            emptyList()
        }
        val firstPlayFrom = vodPlayFrom.split("$$$").firstOrNull()?.trim().orEmpty()
        return Video(
            id = vodId,
            title = vodName,
            cover = vodPic,
            categoryId = "",
            categoryName = typeName.ifBlank { "未知" },
            year = vodYear.toIntOrNull() ?: 0,
            rating = vodRemarks,
            region = vodArea,
            director = vodDirector.trim(),
            actor = vodActor.trim(),
            description = vodContent.trim(),
            tags = emptyList(),
            episodes = playSources.firstOrNull()?.episodes.orEmpty(),
            playFrom = firstPlayFrom,
            playSources = playSources,
            action = action,
            // 文件夹判定对齐 fongmi Vod.isFolder()：vod_tag == "folder" 或带 cate 目录元数据
            isFolder = isFolderItem(),
        )
    }

    /**
     * vod_play_from / vod_play_url → 多线路列表（对标 fongmi `Vod.setFlags` + `Flag.setEpisodes`，
     * 所有入口共用这一份：首页/分类/详情/跨站源搜索/豆瓣线路/收藏更新）：
     * ① 多线路用 $$$ 分隔，两串一一对应；线路名为空或选集串为空的线路丢弃（fongmi filter 同款）
     * ② 单线路内选集用 # 分隔；整串没有 # 时整串就是唯一一集
     * ③ 每集按首个 $ 切成「集名$地址」，地址里允许再出现 $；没有 $ 的段落保留，整段作为地址
     * ④ 集名为空时用 %02d 编号（"01"、"02"...，fongmi `String.format("%02d", i + 1)`）
     * ⑤ 同名同地址的选集去重（fongmi `Episode.equals`）
     */
    fun parsePlayLines(playFrom: String, playUrl: String): List<PlayLine> {
        val flags = playFrom.split("$$$").map { it.trim() }
        val urlGroups = playUrl.split("$$$")
        return urlGroups.mapIndexedNotNull { groupIndex, group ->
            val flag = flags.getOrNull(groupIndex)?.trim().orEmpty()
            if (flag.isEmpty() || group.isEmpty()) return@mapIndexedNotNull null
            val segments = if (group.contains("#")) group.split("#") else listOf(group)
            val episodes = mutableListOf<Episode>()
            segments.forEachIndexed { index, segment ->
                val number = (index + 1).toString().padStart(2, '0')
                val pair = segment.split("$", limit = 2)
                val title = if (pair.size > 1) pair[0].trim().ifBlank { number } else number
                val url = (if (pair.size > 1) pair[1] else segment).trim()
                if (url.isEmpty()) return@forEachIndexed
                val episode = Episode(index = index, title = title, playUrl = url)
                if (episodes.none { it.title == episode.title && it.playUrl == episode.playUrl }) {
                    episodes.add(episode)
                }
            }
            if (episodes.isEmpty()) return@mapIndexedNotNull null
            PlayLine(flag = flag, episodes = episodes)
        }
    }
}
