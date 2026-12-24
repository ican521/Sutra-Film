package com.ican.tvplay.data.model

import kotlinx.serialization.Serializable

/** 视频分类 */
@Serializable
data class VideoCategory(
    val id: String,
    val name: String,
    /** 采集站 class 里的 type_flag（OK猫 sortData.flag）：'1' 文件夹模式、'2' 带缩略图文件夹模式，空=普通分类 */
    val typeFlag: String = "",
    /** 分类自带的卡片样式（fongmi Class.getStyle 的 land/circle/ratio 折算），空 = 无信号 */
    val cardStyleType: String = "",
    val cardStyleRatio: Float = 0f,
    /** 分类筛选维度（fongmi bean/Class.filters，来自 homeContent 根级 filters 按 type_id 分发）；空 = 该分类无筛选 */
    val filters: List<VideoFilter> = emptyList(),
)

/**
 * 分类筛选的一个维度（对齐 fongmi bean/Filter）：
 * key 为 categoryContent 的 extend 键，name 是面板上的行标题，init 是站点声明的默认值，
 * value 为该维度的全部候选（点击切换，再点同一个值取消）。
 */
@Serializable
data class VideoFilter(
    val key: String = "",
    val name: String = "",
    val init: String? = null,
    val value: List<VideoFilterValue> = emptyList(),
)

/** 筛选项（对齐 fongmi bean/Value）：n = 展示名，v = 传给站点的值 */
@Serializable
data class VideoFilterValue(
    val n: String = "",
    val v: String = "",
)

/** 单集（电影通常只有一个「正片」） */
@Serializable
data class Episode(
    val index: Int,
    val title: String,
    val playUrl: String,
)

/** 一条播放线路（vod_play_from 以 $$$ 分隔的其中一条） */
@Serializable
data class PlayLine(
    /** 线路标识（传给 spider playerContent 的 flag） */
    val flag: String,
    val episodes: List<Episode>,
)

/**
 * 站源下发的可跳过片段（对齐 fongmi bean/SkipSegment）：
 * - type=opening 片头（start 通常为 0）
 * - type=middle 中段（广告/前情提要），落在区间内时给一键跳过
 * - type=ending 片尾（end 缺省表示一直到片尾）
 *
 * 单位毫秒。endMs < 0 表示「没有结束点」，只有 ending 允许这样。
 */
@Serializable
data class SkipSegment(
    val type: String,
    val startMs: Long,
    val endMs: Long = -1L,
) {
    val isOpening: Boolean get() = type.equals("opening", ignoreCase = true)
    val isMiddle: Boolean get() = type.equals("middle", ignoreCase = true)
    val isEnding: Boolean get() = type.equals("ending", ignoreCase = true)
    val isToEnd: Boolean get() = endMs < 0L

    fun isValid(): Boolean {
        if (startMs < 0L) return false
        if (!isOpening && !isMiddle && !isEnding) return false
        return if (isToEnd) isEnding && startMs > 0L else endMs > startMs
    }

    fun contains(positionMs: Long): Boolean =
        isValid() && positionMs >= startMs && (isToEnd || positionMs < endMs)
}

/** 视频条目 */
@Serializable
data class Video(
    val id: String,
    val title: String,
    val cover: String,
    val categoryId: String,
    val categoryName: String,
    val year: Int,
    val rating: String,
    val region: String,
    val description: String,
    val tags: List<String>,
    val episodes: List<Episode>,
    /** 第一源的线路标识（vod_play_from），spider 站 playerContent 需要 */
    val playFrom: String = "",
    /** 视频所属站源显示名（搜索左侧栏选中的站源，仅取 | 前名称），播放页站源行用 */
    val sourceName: String = "",
    /** 全部播放线路（vod_play_from / vod_play_url 按 $$$ 分隔完整保留） */
    val playSources: List<PlayLine> = emptyList(),
    /** 网盘配置动作标识（fongmi Vod.action）：非空表示此卡片为网盘配置入口，点击弹出配置弹窗而非进入播放页 */
    val action: String = "",
    /** 网盘文件夹标记（fongmi Vod.isFolder）：true 表示点击后进入该目录，而不是直接播放 */
    val isFolder: Boolean = false,
    /** 带缩略图的目录（vod_tag == "cover"）：点击同样进入目录，但用横版宽卡渲染（对齐 OK猫 flag '2'） */
    val isCoverFolder: Boolean = false,
    /** 条目自带卡片样式类型（fongmi Vod.style.type: rect/oval/list），空 = 无信号 */
    val cardStyleType: String = "",
    /** 条目自带宽高比（fongmi Vod.style.ratio / land / circle 折算），0 = 无信号 */
    val cardStyleRatio: Float = 0f,
    /** 站源更新时间（vod_time，常形如「2026-12-02 18:00:00」）：详情页「更新：」行用，空 = 站源没给 */
    val updatedAt: String = "",
    /** 导演（vod_director）：播放页信息行用，空 = 站源没给 */
    val director: String = "",
    /** 演员（vod_actor）：通常是用逗号分隔的一串名字，空 = 站源没给 */
    val actor: String = "",
    /** 音乐站源（配置里 genre == "music"）：播放页据此切到独立音乐播放器界面，对齐 CatTV */
    val isMusic: Boolean = false,
)
