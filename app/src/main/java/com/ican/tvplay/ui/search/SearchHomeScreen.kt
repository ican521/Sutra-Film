package com.ican.tvplay.ui.search

import com.ican.tvplay.ui.components.barBackdropLayer
import com.ican.tvplay.ui.components.barBlurBackground
import com.ican.tvplay.ui.components.barContainerColor

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.suqi8.coui.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.ican.tvplay.ui.MultiSourceSearchViewModel
import com.ican.tvplay.ui.SearchViewModel
import com.ican.tvplay.ui.appViewModel
import com.ican.tvplay.ui.components.CouiSearchInputField
import com.ican.tvplay.ui.components.pageHorizontalPadding
import com.ican.tvplay.ui.components.topBarPadding
import com.ican.tvplay.ui.components.tvCardEffect
import com.ican.tvplay.ui.coui.CouiBackButton
import com.ican.tvplay.ui.coui.CouiSettingsTheme
import com.ican.tvplay.ui.theme.Spacing
import io.github.suqi8.coui.kmp.basic.IconButton as CouiIconButton
import io.github.suqi8.coui.kmp.effect.LocalCOUIMaterialEffectEnabled
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.GridView
import io.github.suqi8.coui.kmp.icon.extended.ListView
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch
import kotlin.math.PI

// COUI SearchBar 原版弹簧：搜索栏状态切换 response 0.5 / bounce 0.25；
// 右侧外置按钮回到常态 response 0.4 / bounce 0.3，从 0.5 倍放大回 1 倍
private val SearchBarStateChangeSpring = spring<Float>(
    dampingRatio = 0.75f,
    stiffness = (4f * PI.toFloat()).let { it * it },
    visibilityThreshold = 0.001f,
)
private val SearchOuterButtonToNormalSpring = spring<Float>(
    dampingRatio = 0.7f,
    stiffness = (5f * PI.toFloat()).let { it * it },
    visibilityThreshold = 0.001f,
)
private const val SearchOuterButtonInitScale = 0.5f
private const val SearchOuterButtonExitEndScale = 0.5f
private val SearchOuterButtonEnterOffset = 24.dp
private val SearchOuterButtonExitOffset = 32.dp
private const val SearchBarToEditDurationMs = 220

/**
 * 合并后的搜索页（搜索入口与首页热词/卡片直达结果共用）：
 * - 顶部：左上角返回圆钮 + 可编辑胶囊搜索栏
 * - 编辑态（未提交/输入中）：上半部分历史、下半部分推荐
 * - 结果态：左侧站源筛选 + 右侧跨站源视频卡片网格（边距/尺寸沿用原结果页基准）
 * - 结果态点击搜索栏 → 回到编辑态并保留当前词；返回 → 直接回首页
 */
@Composable
fun SearchHomeScreen(
    initialQuery: String = "",
    onBack: () -> Unit,
    onPlay: (videoId: String, episodeIndex: Int, flag: String, preInitialized: Boolean) -> Unit,
) {
    val vm = appViewModel { SearchViewModel(this) }
    val history by vm.history.collectAsStateWithLifecycle()
    val hotWords by vm.hotWords.collectAsStateWithLifecycle(initialValue = emptyList())
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    val multiVm = appViewModel { MultiSourceSearchViewModel(context) }

    val searchFieldState = rememberTextFieldState(initialQuery)
    val textSyncSuppressed = remember { booleanArrayOf(false) }
    val queryText = searchFieldState.text.toString()
    // 首页搜索胶囊进入本页即展开并弹键盘（空白搜索框）；从热词/卡片直达结果时保持收起，不弹键盘
    val startEditing = initialQuery.isBlank()
    // true = 编辑态（历史 + 推荐）；false = 结果态
    var editing by remember { mutableStateOf(startEditing) }
    // COUI SearchBar 外置按钮动画：搜索栏开始收缩的同时，右侧按钮从右侧滑入并从 0.5 倍放大出现；
    // 搜索栏由短变长时反向朝右缩小滑出
    val switchSlot = remember { Animatable(if (startEditing) 0f else 1f) }
    val switchScale = remember { Animatable(1f) }
    val switchVisibleState = remember { mutableStateOf(!startEditing) }
    var switchAnimInitialized by remember { mutableStateOf(false) }
    // 结果态点搜索栏时不立即让输入框抢焦点：先等搜索栏变长、切换钮退场动画结束再聚焦，
    // 避免宽度变化过程中已聚焦的光标手柄（竖条+水滴）反复重排闪烁。
    var pendingSearchFocus by remember { mutableStateOf(false) }
    var editTransitionRunning by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    // 输入框内容变化（用户输入/删除）同步到搜索建议与编辑态；程序化填词时跳过，避免提交后闪回编辑态
    LaunchedEffect(searchFieldState) {
        var lastText = searchFieldState.text.toString()
        snapshotFlow { searchFieldState.text.toString() }.collect { text ->
            if (text == lastText) return@collect
            lastText = text
            if (textSyncSuppressed[0]) {
                textSyncSuppressed[0] = false
            } else {
                vm.onQueryChange(text)
                editing = true
            }
        }
    }

    // 首页空白搜索入口：进入即聚焦弹键盘
    LaunchedEffect(Unit) {
        if (startEditing) {
            searchFocusRequester.requestFocus()
        }
    }

    // 输入时点击搜索栏以外区域（含历史/推荐词）收起输入法：清焦点（InputField 收起态不自接管外部点击）
    val focusManager = LocalFocusManager.current

    // 热词/卡片直达：进入即搜索并展示结果（已有同词结果则复用）
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            editing = false
            if (!multiVm.hasResultsFor(initialQuery)) multiVm.searchAll(initialQuery)
        }
    }

    LaunchedEffect(editing) {
        if (!switchAnimInitialized) {
            switchAnimInitialized = true
            return@LaunchedEffect
        }
        if (editing) {
            // 搜索栏由短变长：右侧切换钮朝右缩小滑出，同时槽位收回让输入框随之变长。
            // 用定长过渡避免弹簧尾部让最小形态的按钮在右缘停留；等宽度变化结束再聚焦，
            // 光标手柄只出现一次。过渡期间点击由顶栏遮罩接管，不会让输入框中途抢焦点。
            editTransitionRunning = true
            val exitSpec = tween<Float>(
                durationMillis = SearchBarToEditDurationMs,
                easing = FastOutSlowInEasing,
            )
            val slotJob = launch { switchSlot.animateTo(0f, exitSpec) }
            switchScale.animateTo(SearchOuterButtonExitEndScale, exitSpec)
            slotJob.join()
            switchVisibleState.value = false
            editTransitionRunning = false
            if (pendingSearchFocus) {
                pendingSearchFocus = false
                searchFocusRequester.requestFocus()
            }
        } else {
            editTransitionRunning = false
            switchVisibleState.value = false
            switchScale.snapTo(SearchOuterButtonInitScale)
            switchVisibleState.value = true
            val slotJob = launch { switchSlot.animateTo(1f, SearchBarStateChangeSpring) }
            switchScale.animateTo(1f, SearchOuterButtonToNormalSpring)
            slotJob.join()
        }
    }

    fun submit(keyword: String) {
        val q = keyword.trim()
        if (q.isEmpty()) return
        // 提交即离开输入态：先收起输入法，再切换到结果态。
        focusManager.clearFocus()
        vm.addHistory(q)
        if (searchFieldState.text.toString() != q) {
            textSyncSuppressed[0] = true
            searchFieldState.edit {
                replace(0, length, q)
                selection = TextRange(length)
            }
        }
        editing = false
        multiVm.searchAll(q)
    }

    // 固定顶栏（不透明 surface 底色，搜索栏不适合折叠，保持固定高度）
    val barColor = barContainerColor()
    val currentBarColor by rememberUpdatedState(barColor)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentFocusManager by rememberUpdatedState(focusManager)
    val currentVm by rememberUpdatedState(vm)
    val currentMultiVm by rememberUpdatedState(multiVm)

    // COUI Scaffold 用 remember(topBar) 缓存顶栏内容；若每次页面重组都传新 lambda，
    // 顶栏子组合会反复更新，已聚焦的 BasicTextField 会反复重建光标手柄（竖条+水滴连闪）。
    // 把顶栏 lambda 自身也 remember 住，状态值通过 State 委托读取，始终是最新值。
    val topBar: @Composable () -> Unit = remember {
        {
            val barText = searchFieldState.text.toString()
            Box {
                // 毛玻璃背景单独一层，不把前景控件录进它的裁剪层，
                // 否则搜索栏材质阴影会在顶栏底缘被硬裁出一条分界线
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .barBlurBackground(currentBarColor),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(topBarPadding())
                        // 状态栏下缘 → 搜索栏顶 16dp（与首页搜索栏一致）；
                        // 搜索栏底 → 顶栏底 16dp，顶栏底缘直接贴下方内容
                        .padding(
                            top = Spacing.searchBarVerticalGap,
                            bottom = Spacing.searchBarVerticalGap,
                        ),
                ) {
                    CouiSettingsTheme {
                        val backMaterial = LocalCOUIMaterialEffectEnabled.current
                        CouiBackButton(
                            onClick = {
                                // 先收键盘再返回，避免键盘跟着页面转场一直留到首页
                                currentFocusManager.clearFocus()
                                currentOnBack()
                            },
                            modifier = Modifier.size(Spacing.circleButton),
                            material = backMaterial,
                            // 材质开启时不能再叠实色圆底（会盖掉玻璃高光和边缘光）；关闭材质时保留纯色圆底
                            backgroundColor = if (backMaterial) Color.Unspecified else COUITheme.colorScheme.bar,
                            cornerRadius = Spacing.circleButton / 2f,
                        )
                    }

                    // COUI 同款胶囊搜索框（状态版 BasicTextField，避免旧 value 重载点击时光标手柄连闪）
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            // 距返回钮的间距（右侧距屏幕保持 pageHorizontalPadding 16dp 不变）
                            .padding(start = Spacing.topBarItemGap),
                    ) {
                        CouiSearchInputField(
                            state = searchFieldState,
                            onSearch = { submit(it) },
                            onClear = {
                                searchFieldState.edit { replace(0, length, "") }
                                currentVm.onQueryChange("")
                                editing = true
                            },
                            label = "搜索影片、剧集",
                            focusRequester = searchFocusRequester,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!editing || editTransitionRunning) {
                            // 结果态或切回编辑态的过渡期间盖一层透明点击区（右侧让出 36dp 清除钮）：
                            // 点搜索栏只先切回编辑态，等搜索栏变长与切换钮退场动画结束再请求焦点，
                            // 避免输入框在宽度变化过程中持焦导致光标手柄（竖条+水滴）连续闪烁；
                            // 过渡期间重复点击也只记录待聚焦，不会中途抢焦点。
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .padding(end = if (barText.isNotEmpty()) 36.dp else 0.dp)
                                    .pointerInput(Unit) {
                                        detectTapGestures {
                                            pendingSearchFocus = true
                                            editing = true
                                            searchFieldState.edit { selection = TextRange(length) }
                                            currentVm.onQueryChange(searchFieldState.text.toString())
                                        }
                                    },
                            )
                        }
                    }

                    // 右上角：结果卡片样式切换钮（竖版海报网格 ↔ 长条横卡），值持久化到设置
                    // 抄 COUI SearchBar 外置按钮：搜索栏先按状态弹簧让出槽位，槽位完全展开后按钮再从 0.5 倍放大出现；
                    // 动画只改实际尺寸不套 graphicsLayer，避免 alpha/离屏层让 COUI 材质按钮发黑。
                    // 槽位动画收敛在独立子组件里读：弹簧期间只重组这一块，不带着搜索框/输入框每帧重组
                    SearchSwitchSlot(
                        visible = switchVisibleState,
                        exiting = editing,
                        slotProgress = switchSlot,
                        scale = switchScale,
                        multiVm = currentMultiVm,
                    )
                }
            }
        }
    }

    Scaffold(
        containerColor = MiuixTheme.colorScheme.surface,
        topBar = topBar,
        contentWindowInsets = WindowInsets.systemBars
            .add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .barBackdropLayer()
                // 空白处点击（子项已消费的点击不受影响）→ 清焦点，输入法随之收起
                .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
        ) {
            Crossfade(
                targetState = editing,
                animationSpec = tween(200),
                label = "searchEditResult",
            ) { isEditing ->
            if (isEditing) {
                // ========== 编辑态：历史 + 推荐 ==========
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // 窗口已禁用系统级 IME 避让（MainActivity ADJUST_NOTHING），
                        // 键盘弹出时靠 imePadding 让历史/推荐底部内容仍可滚动到键盘上方
                        .imePadding()
                        .padding(horizontal = pageHorizontalPadding())
                        // 顶部间距走 Column 自身 padding，不放 Spacer 子项：
                        // 否则 spacedBy(sectionSpacing) 会在 Spacer 与首个板块之间多加 20dp
                        .padding(top = innerPadding.calculateTopPadding()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sectionSpacing),
                ) {
                    // 上半部分：历史（无历史整块隐藏；长按单个词删除，标题右侧给轻量提示）
                    if (history.isNotEmpty()) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "历史",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    text = "长按可删除",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Spacer(Modifier.height(Spacing.titleContentGap))
                            WordFlowRow(
                                words = history,
                                onWordClick = { submit(it) },
                                onWordLongClick = { vm.removeHistory(it) },
                            )
                        }
                    }

                    // 下半部分：推荐（空查询显示热搜词；输入关键词时优先搜索建议，建议为空回退热搜）
                    Column {
                        Text(
                            text = "推荐",
                            style = MaterialTheme.typography.titleMedium,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Spacing.titleContentGap))
                        // 输入时优先用实时搜索建议；建议未返回/为空时回退热搜，避免推荐区整组清空
                        val recommendWords = when {
                            queryText.isBlank() -> hotWords
                            suggestions.isNotEmpty() -> suggestions
                            else -> hotWords
                        }
                        WordFlowRow(words = recommendWords, onWordClick = { submit(it) })
                    }
                }
            } else {
                // ========== 结果态：沿用原跨站源结果页的顶部间距与边距基准 ==========
                // 顶部间距走滚动容器 contentPadding（不用外层 Spacer 占位），
                // 滚动内容才能进入顶栏后方，毛玻璃有内容可采样；
                // 内容贴顶栏底缘，额外视觉间距由顶栏底部 16dp 承担
                MultiSourceSearchResults(
                    vm = multiVm,
                    onPlay = onPlay,
                    topPadding = innerPadding.calculateTopPadding(),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            }
        }
    }
}

/**
 * 搜索页右上角样式切换钮的独立槽位：宽高弹簧都在本组件内读取，
 * 避免搜索结果页点搜索栏切换编辑态时整行（含 COUI InputField）跟着每帧重组。
 * 槽位宽度按 COUI 外置按钮方式收缩让位，按钮本体保持右缘锚定、朝右滑出缩小。
 */
@Composable
private fun SearchSwitchSlot(
    visible: State<Boolean>,
    exiting: Boolean,
    slotProgress: Animatable<Float, AnimationVector1D>,
    scale: Animatable<Float, AnimationVector1D>,
    multiVm: MultiSourceSearchViewModel,
) {
    val isVisible = visible.value
    val scaleValue = scale.value
    val buttonSize = Spacing.circleButton * scaleValue
    val buttonOffset = if (exiting) {
        val exitProgress = ((1f - scaleValue) / (1f - SearchOuterButtonExitEndScale))
            .coerceIn(0f, 1f)
        SearchOuterButtonExitOffset * exitProgress
    } else {
        val enterProgress = ((scaleValue - SearchOuterButtonInitScale) /
            (1f - SearchOuterButtonInitScale)).coerceIn(0f, 1f)
        SearchOuterButtonEnterOffset * (1f - enterProgress)
    }
    Box(
        modifier = Modifier.layout { measurable, constraints ->
            if (!isVisible) {
                return@layout layout(0, 0) {}
            }
            val reachPx = (Spacing.topBarItemGap + Spacing.circleButton).roundToPx()
            val progress = slotProgress.value.coerceIn(0f, 1f)
            val slotWidth = (reachPx * progress).toInt().coerceIn(0, reachPx)
            val fullButtonPx = Spacing.circleButton.roundToPx()
            val buttonCap = if (constraints.hasBoundedWidth) {
                minOf(fullButtonPx, constraints.maxWidth)
            } else {
                fullButtonPx
            }
            // 按按钮自身尺寸测量，不随槽位宽度被压窄；槽位只上报收缩后的占位宽度
            val placeable = measurable.measure(
                constraints.copy(minWidth = 0, maxWidth = buttonCap, minHeight = 0),
            )
            layout(slotWidth, placeable.height) {
                // 始终把按钮右缘锚定在行尾：槽位左移时按钮不会跟着左移，而是朝右滑出
                placeable.placeRelative(slotWidth - placeable.width, 0)
            }
        },
    ) {
        if (isVisible) {
            val cardStyle by multiVm.cardStyle.collectAsStateWithLifecycle()
            val wide = cardStyle == com.ican.tvplay.data.SearchCardStyle.WIDE
            CouiSettingsTheme {
                val switchMaterial = LocalCOUIMaterialEffectEnabled.current
                CouiIconButton(
                    onClick = { multiVm.toggleCardStyle() },
                    modifier = Modifier
                        .offset(x = buttonOffset)
                        .size(buttonSize),
                    material = switchMaterial,
                    backgroundColor = if (switchMaterial) Color.Unspecified else COUITheme.colorScheme.bar,
                    cornerRadius = buttonSize / 2f,
                    minWidth = buttonSize,
                    minHeight = buttonSize,
                ) {
                    Icon(
                        // 当前是横卡 → 显示「网格」图标提示可切回海报；反之显示「宽卡」图标
                        imageVector = if (wide) COUIIcons.GridView else COUIIcons.ListView,
                        contentDescription = if (wide) "切换为海报网格" else "切换为长条横卡",
                        tint = COUITheme.colorScheme.labelPrimary,
                        modifier = Modifier.size(20.dp * scaleValue),
                    )
                }
            }
        }
    }
}

/** 搜索词胶囊流式排列：固定 40dp 高（文字垂直居中）、左右 16dp、全圆角、miuix surfaceContainerHigh 底（KernelSU 搜索栏同款底色）、间距 8dp */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordFlowRow(
    words: List<String>,
    onWordClick: (String) -> Unit,
    onWordLongClick: ((String) -> Unit)? = null,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.searchChipGap),
        verticalArrangement = Arrangement.spacedBy(Spacing.searchChipGap),
    ) {
        val chipShape = RoundedCornerShape(percent = 50)
        words.forEach { word ->
            Box(
                modifier = Modifier
                    .tvCardEffect(
                        onClick = { onWordClick(word) },
                        onLongClick = onWordLongClick?.let { { it(word) } },
                        shape = chipShape,
                        focusedScale = 1.05f,
                        glow = false,
                    )
                    .background(MiuixTheme.colorScheme.surfaceContainer, chipShape)
                    .height(Spacing.chipHeight)
                    .padding(horizontal = Spacing.chipPaddingH),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = word,
                    style = MaterialTheme.typography.bodyMedium,
                    // 容器上的正文色（浅 #000 / 深 #E6FFFFFF），比 variant（#959595 / #737373）可读性高
                    color = MiuixTheme.colorScheme.onSurfaceContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
