package com.ican.tvplay.collection

import com.ican.tvplay.ui.components.barContainerColor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.EmptyState
import com.ican.tvplay.ui.coui.CouiDropdownRow
import com.ican.tvplay.ui.coui.CouiSecondaryTopBar
import com.ican.tvplay.ui.coui.CouiSettingsDivider
import com.ican.tvplay.ui.coui.CouiSettingsGroup
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.coui.glowScrollOffsetPx
import com.ican.tvplay.ui.coui.rememberCouiPageBackdrop
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import kotlinx.coroutines.launch
import io.github.suqi8.coui.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 每周更新日选项：索引即存储值（0=不配置，1..7=周一..周日） */
private val WeekdayOptions = listOf("不配置", "周一", "周二", "周三", "周四", "周五", "周六", "周日")

/**
 * 更新提醒配置：为每部收藏设置每周几更新。
 * 启动弹窗按「今天星期几」筛出这些收藏，标题显示「周X的更新」。
 */
@Composable
fun UpdateScheduleScreen(onBack: () -> Unit = {}) {
    val viewModel = appViewModel { com.ican.tvplay.ui.UpdatesViewModel(this) }
    val favorites by viewModel.scheduleFavorites.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // 进入页面时排一次序：已配置星期的排前面，未配置的排后面；
    // 记录下顺序后不再重排，避免页面内改星期时当前行突然跳走
    val orderIds = remember { mutableStateListOf<String>() }
    LaunchedEffect(favorites) {
        val ids = favorites.map { it.videoId }
        if (orderIds.isEmpty()) {
            orderIds.addAll(
                favorites
                    // 已配置的按周一→周日排前面，未配置的排最后
                    .sortedBy { if (it.updateWeekday == 0) 8 else it.updateWeekday }
                    .map { it.videoId },
            )
        } else if (orderIds.any { it !in ids }) {
            orderIds.removeAll { it !in ids }
        }
    }
    val favoritesById = favorites.associateBy { it.videoId }
    val orderedFavorites = orderIds.mapNotNull { favoritesById[it] } +
        favorites.filter { it.videoId !in orderIds }

    val barColor = barContainerColor()
    val couiBackdrop = rememberCouiPageBackdrop(true, barColor)
    val listState = rememberLazyListState()

    CouiSettingsTheme {
    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = {
            CouiSecondaryTopBar(
                title = "更新提醒",
                onBack = onBack,
                backdrop = couiBackdrop,
                scrollOffsetPx = listState.glowScrollOffsetPx(),
                barColor = barColor,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (couiBackdrop != null) Modifier.layerBackdrop(couiBackdrop) else Modifier),
        ) {
            CouiSettingsTheme(popupBackdrop = couiBackdrop) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding(),
                        bottom = Spacing.contentBottomInset,
                    ),
                    verticalArrangement = Arrangement.Top,
                ) {
                    if (favorites.isNotEmpty()) {
                        item {
                            CouiSettingsGroup(topSpacing = 0.dp) {
                                orderedFavorites.forEachIndexed { index, favorite ->
                                    if (index > 0) {
                                        CouiSettingsDivider()
                                    }
                                    CouiDropdownRow(
                                        title = favorite.title,
                                        items = WeekdayOptions,
                                        selectedIndex = favorite.updateWeekday.coerceIn(0, 7),
                                        onSelectedIndexChange = { weekday ->
                                            scope.launch {
                                                viewModel.setUpdateWeekday(favorite.videoId, weekday)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (favorites.isEmpty()) {
                EmptyState(
                    text = "还没有收藏的视频",
                    modifier = Modifier.padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = Spacing.contentBottomInset,
                    ),
                )
            }
        }
    }
    }
}

