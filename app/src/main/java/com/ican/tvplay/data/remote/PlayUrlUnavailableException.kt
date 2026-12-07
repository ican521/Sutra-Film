package com.ican.tvplay.data.remote

import java.io.IOException

/**
 * 站点明确回了「这次没有可用地址」，并且给了原因（fongmi Result.msg）。
 *
 * 典型：玩偶哥哥的夸克/夸父盘线路要先转存到网盘再出直链，网盘空间满了的时候 jar 会回
 * `{"parse":0,"url":"","msg":"夸克盘容量不足,请购买会员扩容或清理空间"}`。
 * 以前这里统一抛 `IOException("invalid play url")`，播放页只能显示通用的
 * 「该站源可能不支持此影片」，真正的原因（网盘满了 / 需要扫码 / 需要 VIP）被吞掉，
 * 用户看着就是一直转圈 0 KB/s，无从下手。
 *
 * [siteMsg] 为空表示站点没给原因，调用方退回通用文案。
 */
class PlayUrlUnavailableException(
    val siteMsg: String,
    val siteKey: String = "",
) : IOException(siteMsg.ifBlank { "invalid play url" })
