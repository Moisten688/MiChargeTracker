package com.micharge.tracker.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class NavTabSpec(
    val id: Int,
    val title: String,
    val icon: ImageVector
)

private val MI_TABS = listOf(
    NavTabSpec(0, "概况", Icons.Outlined.Bolt),
    NavTabSpec(1, "掉电分析", Icons.Outlined.ShowChart),
    NavTabSpec(2, "电池体检", Icons.Outlined.MonitorHeart),
    NavTabSpec(3, "统计日历", Icons.Outlined.CalendarMonth),
    NavTabSpec(4, "设置", Icons.Outlined.Settings)
)

/**
 * 1:1 复刻 iOS 26 悬浮液态玻璃左右滑动胶囊底栏：
 * - 按住底栏左右拖动：液态玻璃水滴透镜膨胀放大并紧跟手指像素级滑动，带速度果冻形变、虹彩玻璃边与图标光学放大 + 轻震动
 * - 直接点击分页：激发横向果冻拉伸冲量并丝滑弹射滑入目标分页
 */
@Composable
fun LiquidGlassTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var totalWidthPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragXPx by remember { mutableFloatStateOf(0f) }
    var dragVelocityPx by remember { mutableFloatStateOf(0f) }
    var lastHoveredIdx by remember { mutableIntStateOf(selectedTab) }

    val innerPadPx = with(density) { 6.dp.toPx() }
    val slotCount = MI_TABS.size
    val trackW = max(1f, totalWidthPx - innerPadPx * 2f)
    val slotW = trackW / slotCount

    val targetCenterX = innerPadPx + slotW * (selectedTab + 0.5f)
    val minCenterX = innerPadPx + slotW * 0.5f
    val maxCenterX = max(minCenterX, totalWidthPx - innerPadPx - slotW * 0.5f)

    // 平滑液态滑动位置 Animatable（点击时弹性飞滑，拖动时像素级紧跟手指）
    val animatedCenterX = remember { Animatable(0f) }
    val tapStretch = remember { Animatable(0f) }

    LaunchedEffect(totalWidthPx) {
        if (totalWidthPx > 0f && !isDragging) {
            animatedCenterX.snapTo(targetCenterX)
        }
    }

    LaunchedEffect(selectedTab, isDragging, totalWidthPx) {
        if (totalWidthPx > 0f && !isDragging) {
            animatedCenterX.animateTo(
                targetValue = targetCenterX,
                animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val rawCenterX = if (isDragging) {
        rubberBandClamp(dragXPx, minCenterX, maxCenterX)
    } else if (totalWidthPx > 0f) {
        animatedCenterX.value
    } else {
        targetCenterX
    }

    val dragScaleTarget by animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "dragScale"
    )
    val velocityStretch = if (isDragging) min(0.22f, abs(dragVelocityPx) / 36f) else 0f
    val totalStretch = min(0.26f, velocityStretch + tapStretch.value)
    val lensScaleX = (1.0f + 0.08f * dragScaleTarget) + totalStretch
    val lensScaleY = (1.0f + 0.10f * dragScaleTarget) - totalStretch * 0.28f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 10.dp)
            .height(62.dp)
            .onSizeChanged { totalWidthPx = it.width.toFloat() }
            .pointerInput(totalWidthPx, selectedTab) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    var prevX = startX
                    var moved = false
                    lastHoveredIdx = selectedTab

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            // 手指抬起：区分「滑动滑选」vs「点击弹射」
                            val endIdx = slotIndexForX(change.position.x, innerPadPx, slotW, slotCount)
                            if (moved) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                val snapFrom = rubberBandClamp(change.position.x, minCenterX, maxCenterX)
                                isDragging = false
                                dragVelocityPx = 0f
                                onSelectTab(endIdx)
                                scope.launch {
                                    animatedCenterX.snapTo(snapFrom)
                                    animatedCenterX.animateTo(
                                        innerPadPx + slotW * (endIdx + 0.5f),
                                        spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                            } else {
                                val jump = abs(endIdx - selectedTab)
                                if (jump > 0) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    val impulse = min(0.24f, 0.10f + jump * 0.045f)
                                    scope.launch {
                                        tapStretch.animateTo(impulse, tween(95))
                                        delay(20)
                                        tapStretch.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium))
                                    }
                                    onSelectTab(endIdx)
                                }
                            }
                            break
                        }

                        val curX = change.position.x
                        if (!moved && abs(curX - startX) >= with(density) { 6.dp.toPx() }) {
                            moved = true
                            isDragging = true
                            dragXPx = curX
                            prevX = curX
                            dragVelocityPx = 0f
                        }

                        if (moved) {
                            val dx = curX - prevX
                            prevX = curX
                            dragVelocityPx = dragVelocityPx * 0.55f + dx * 0.45f
                            dragXPx = curX
                            val hovered = slotIndexForX(curX, innerPadPx, slotW, slotCount)
                            if (hovered != lastHoveredIdx) {
                                lastHoveredIdx = hovered
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectTab(hovered)
                            }
                        }
                    }
                }
            }
    ) {
        // 1. 底层液态玻璃悬浮轨道（半透折射材质 + 顶部高光弧 + 双层玻璃描边）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = Color(0x280D1628),
                    spotColor = Color(0x320D1628)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.84f),
                            Color(0xFFF3F6FC).copy(alpha = 0.72f),
                            Color(0xFFECF1FA).copy(alpha = 0.78f)
                        )
                    )
                )
                .border(1.1.dp, Color.White.copy(alpha = 0.96f), CircleShape)
                .border(0.6.dp, Color(0x16141E30), CircleShape)
        ) {
            // 顶部弧面玻璃反光条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.80f), Color.Transparent)
                        )
                    )
            )
        }

        // 2. 液态玻璃折射水滴透镜（紧跟手指/弹性滑行，带微虹彩玻璃高光边）
        if (totalWidthPx > 0f) {
            val lensWdp = with(density) { (slotW + with(density) { 2.dp.toPx() }).toDp() }
            val offsetXPx = (rawCenterX - slotW * 0.5f - with(density) { 1.dp.toPx() }).roundToInt()

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(offsetXPx, 0) }
                    .width(lensWdp)
                    .height(52.dp)
                    .graphicsLayer {
                        scaleX = lensScaleX
                        scaleY = lensScaleY
                    }
                    .shadow(
                        elevation = if (isDragging) 12.dp else 6.dp,
                        shape = CircleShape,
                        ambientColor = Color(0x260F182A),
                        spotColor = Color(0x300F182A)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDragging) 0.90f else 0.96f),
                                Color(0xFFF2F6FF).copy(alpha = if (isDragging) 0.54f else 0.78f),
                                Color.White.copy(alpha = if (isDragging) 0.80f else 0.92f)
                            )
                        )
                    )
                    .border(
                        width = if (isDragging) 1.5.dp else 1.0.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.98f),
                                Color(0xFFC2EBFF).copy(alpha = if (isDragging) 0.82f else 0.45f),
                                Color(0xFFEBD9FF).copy(alpha = if (isDragging) 0.68f else 0.32f),
                                Color.White.copy(alpha = 0.96f)
                            )
                        ),
                        shape = CircleShape
                    )
            ) {
                // 水滴顶面高光弯月
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .height(20.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.92f), Color.Transparent)
                            )
                        )
                )
            }
        }

        // 3. 五个分页图标与文字（水滴滑过时光学放大渐亮）
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MI_TABS.forEach { item ->
                val tabCenter = innerPadPx + slotW * (item.id + 0.5f)
                val dist = abs(rawCenterX - tabCenter)
                val proximity = if (slotW > 1f) max(0f, 1f - dist / (slotW * 0.92f)) else if (item.id == selectedTab) 1f else 0f
                val isFocused = proximity > 0.55f
                val fg = if (isFocused) Color(0xFF0E1117) else Color(0xFF5D6472)
                val magScale = 1f + proximity * (if (isDragging) 0.13f else 0.05f)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = magScale
                            scaleY = magScale
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = fg,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.title,
                        color = fg,
                        fontSize = 9.5.sp,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

private fun slotIndexForX(x: Float, innerPad: Float, slotW: Float, count: Int): Int {
    if (slotW <= 1f) return 0
    val rel = (x - innerPad) / slotW
    return floor(rel).toInt().coerceIn(0, count - 1)
}

private fun rubberBandClamp(v: Float, minVal: Float, maxVal: Float): Float {
    if (v < minVal) return minVal - (minVal - v) * 0.22f
    if (v > maxVal) return maxVal + (v - maxVal) * 0.22f
    return v
}

/** 液态玻璃胶囊表面（用于顶部机名胶囊、按钮与充电方式下拉） */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(8.dp, CircleShape, ambientColor = Color(0x180E1624), spotColor = Color(0x200E1624))
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.86f),
                        Color(0xFFF5F8FF).copy(alpha = 0.72f)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.94f), CircleShape)
            .border(0.5.dp, Color(0x14000000), CircleShape),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** 子分页（掉电分析 / 电池体检 / 统计日历 / 设置）统一的偏白淡墨动漫底纹背景 */
@Composable
fun AiryMangaTabBackground(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF7F8FA))
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_manga_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            alpha = 0.13f,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 36.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.16f),
                            Color(0xFFF5F7FB).copy(alpha = 0.56f)
                        )
                    )
                )
        )
    }
}

/** 子页面半透白色磨砂卡片容器（轻透出偏白动漫底纹） */
@Composable
fun FrostedTabCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = Color(0x120E1624), spotColor = Color(0x160E1624))
            .clip(shape)
            .background(Color.White.copy(alpha = 0.82f))
            .border(1.dp, Color.White.copy(alpha = 0.95f), shape)
            .border(0.5.dp, Color(0x10000000), shape),
        content = content
    )
}
