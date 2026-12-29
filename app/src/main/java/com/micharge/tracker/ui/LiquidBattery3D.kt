package com.micharge.tracker.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.service.ChargingMonitorService
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class CrystalPalette(
    val liqTop: Color,
    val liqMid: Color,
    val liqDeep: Color,
    val liqBounce: Color,
    val backWave: Color,
    val foam: Color,
    val innerGlow: Color,
    val rimTint: Color,
    val causticShadow: Color,
    val causticSoft: Color
)

private fun paletteFor(style: BatteryLiquidStyle): CrystalPalette = when (style) {
    BatteryLiquidStyle.RUBY_RED -> CrystalPalette(
        liqTop = Color(0xE0FF8761),
        liqMid = Color(0xE6E32436),
        liqDeep = Color(0xF07A0D1C),
        liqBounce = Color(0xE6EB4D45),
        backWave = Color(0x70E33645),
        foam = Color(0xE0FFDACC),
        innerGlow = Color(0x90FFA88A),
        rimTint = Color(0x58DC2436),
        causticShadow = Color(0x4DDC2436),
        causticSoft = Color(0x18DC2436)
    )
    BatteryLiquidStyle.EMERALD -> CrystalPalette(
        liqTop = Color(0xE05CECAE),
        liqMid = Color(0xE612AE6C),
        liqDeep = Color(0xF0095C3E),
        liqBounce = Color(0xE626C684),
        backWave = Color(0x7016B272),
        foam = Color(0xE0DAFFEE),
        innerGlow = Color(0x9094FCCE),
        rimTint = Color(0x5812AE6C),
        causticShadow = Color(0x4D12AE6C),
        causticSoft = Color(0x1812AE6C)
    )
    BatteryLiquidStyle.MERCURY -> CrystalPalette(
        liqTop = Color(0xDCB0B8C4),
        liqMid = Color(0xE0565E6C),
        liqDeep = Color(0xEB1E232C),
        liqBounce = Color(0xE0687282),
        backWave = Color(0x6B6C7482),
        foam = Color(0xE0EEF2F8),
        innerGlow = Color(0x7AD8E0EC),
        rimTint = Color(0x52323A48),
        causticShadow = Color(0x3D28303E),
        causticSoft = Color(0x1428303E)
    )
    BatteryLiquidStyle.ICE_BLUE -> CrystalPalette(
        liqTop = Color(0xE074E0FF),
        liqMid = Color(0xE61894E0),
        liqDeep = Color(0xF00C4A94),
        liqBounce = Color(0xEB2AA8F0),
        backWave = Color(0x7026A2E8),
        foam = Color(0xE0DAF7FF),
        innerGlow = Color(0x949BEBff),
        rimTint = Color(0x581894E0),
        causticShadow = Color(0x521894E0),
        causticSoft = Color(0x1A1894E0)
    )
}

/**
 * 1:1 复刻 iOS v2.0.1 奢华高透水晶玻璃 3D 液态电池：
 * - 透明硼硅水晶玻璃腔体 + 拉丝钛金属顶帽与颈环 + 精密蚀刻刻度线
 * - 双层立体流体波浪 + 圆柱菲涅尔折射 + 底部焦散内发光 + 3D 椭圆液面弯月 + 微气泡
 * - 充电时实时两位小数平滑递增 + 直接按住手指自由 3D 倾斜旋转
 */
@Composable
fun LiquidBattery3D(
    level: Int,
    isCharging: Boolean,
    liquidStyle: BatteryLiquidStyle,
    modifier: Modifier = Modifier,
    interactiveTilt: Boolean = true
) {
    val pal = remember(liquidStyle) { paletteFor(liquidStyle) }
    val density = LocalDensity.current

    var animTimeSec by remember { mutableDoubleStateOf(0.0) }
    var smoothPct by remember { mutableDoubleStateOf(level.toDouble()) }
    var targetTiltX by remember { mutableFloatStateOf(0f) }
    var targetTiltY by remember { mutableFloatStateOf(0f) }

    val tiltX by animateFloatAsState(
        targetValue = targetTiltX,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 260f),
        label = "tiltX"
    )
    val tiltY by animateFloatAsState(
        targetValue = targetTiltY,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 260f),
        label = "tiltY"
    )

    // 60fps 流体动画帧驱动
    LaunchedEffect(isCharging, level) {
        while (true) {
            withFrameNanos { nanos ->
                animTimeSec = nanos / 1_000_000_000.0
                smoothPct = if (isCharging) {
                    ChargingMonitorService.smoothChargingPercent(System.currentTimeMillis(), true)
                } else {
                    level.toDouble()
                }
            }
        }
    }

    val autoYaw = if (isCharging) (sin(animTimeSec * 0.80) * 3.8).toFloat() else (sin(animTimeSec * 0.40) * 1.4).toFloat()
    val autoPitch = if (isCharging) (cos(animTimeSec * 0.60) * 1.8).toFloat() else 0f

    val clampedExact = smoothPct.coerceIn(0.0, 100.0)
    val intPart = min(100, clampedExact.toInt())
    val fracPart = if (intPart >= 100) 0 else ((clampedExact - intPart) * 100.0).toInt().coerceIn(0, 99)
    val fillFrac = (clampedExact / 100.0).coerceIn(0.05, 1.0).toFloat()
    val isLowClear = clampedExact < 36.0

    val gestureMod = if (interactiveTilt) {
        Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = {
                    targetTiltX = 0f
                    targetTiltY = 0f
                },
                onDragCancel = {
                    targetTiltX = 0f
                    targetTiltY = 0f
                },
                onDrag = { _, dragAmount ->
                    targetTiltX = (targetTiltX + dragAmount.x * 0.16f).coerceIn(-20f, 20f)
                    targetTiltY = (targetTiltY - dragAmount.y * 0.14f).coerceIn(-14f, 14f)
                }
            )
        }
    } else Modifier

    Box(
        modifier = modifier
            .then(gestureMod)
            .graphicsLayer {
                rotationY = autoYaw + tiltX
                rotationX = autoPitch + tiltY
                cameraDistance = 12f * density.density
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCrystalBatteryCanvas(
                time = animTimeSec,
                fillFrac = fillFrac,
                isCharging = isCharging,
                pal = pal
            )
        }

        // 中心高对比电量读数（低电量空腔自动切换深墨色，高电量液内纯白）
        val digitColor = if (isLowClear) Color(0xFF1A1E28) else Color.White
        val fracColor = if (isLowClear) Color(0xFF383F4D) else Color.White.copy(alpha = 0.92f)
        val shadowCol = if (isLowClear) Color.White.copy(alpha = 0.78f) else Color.Black.copy(alpha = 0.50f)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = 14.dp)
        ) {
            if (isCharging) {
                val pulse = 1.0f + 0.05f * sin(animTimeSec * 3.4).toFloat()
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    tint = digitColor,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { scaleX = pulse; scaleY = pulse }
                )
                Spacer(modifier = Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$intPart",
                        style = TextStyle(
                            color = digitColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            shadow = Shadow(color = shadowCol, offset = Offset(0f, 3f), blurRadius = 10f)
                        )
                    )
                    Text(
                        text = String.format(".%02d%%", fracPart),
                        style = TextStyle(
                            color = fracColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(color = shadowCol, offset = Offset(0f, 3f), blurRadius = 8f)
                        ),
                        modifier = Modifier.offset(y = (-2).dp)
                    )
                }
            } else {
                Text(
                    text = "$level%",
                    style = TextStyle(
                        color = digitColor,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(color = shadowCol, offset = Offset(0f, 3f), blurRadius = 10f)
                    )
                )
            }
        }
    }
}

private fun DrawScope.drawCrystalBatteryCanvas(
    time: Double,
    fillFrac: Float,
    isCharging: Boolean,
    pal: CrystalPalette
) {
    val w = size.width
    val h = size.height

    val capW = w * 0.34f
    val capH = h * 0.056f
    val capX = (w - capW) * 0.5f
    val capY = h * 0.025f

    val collarW = capW * 1.24f
    val collarH = h * 0.026f
    val collarX = (w - collarW) * 0.5f
    val collarY = capY + capH - 3f

    val bx = w * 0.085f
    val by = collarY + collarH - 3f
    val bw = w * 0.83f
    val bh = h * 0.80f
    val br = bw * 0.25f

    val bodyPath = Path().apply {
        addRoundRect(RoundRect(bx, by, bx + bw, by + bh, CornerRadius(br, br)))
    }

    // 1. 底部焦散彩光影 + 贴合微影
    drawOval(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to pal.causticShadow,
                0.55f to pal.causticSoft,
                1.0f to Color.Transparent
            ),
            center = Offset(w * 0.5f, by + bh + 6f),
            radius = bw * 0.62f
        ),
        topLeft = Offset(w * 0.5f - bw * 0.56f, by + bh - h * 0.015f),
        size = Size(bw * 1.12f, h * 0.115f)
    )
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x360C121C), Color.Transparent),
            center = Offset(w * 0.5f, by + bh + 3f),
            radius = bw * 0.42f
        ),
        topLeft = Offset(w * 0.5f - bw * 0.40f, by + bh - 1f),
        size = Size(bw * 0.80f, h * 0.045f)
    )

    // 2. 拉丝钛金属 3D 顶帽 + 金属颈环
    val capCr = CornerRadius(capW * 0.24f, capW * 0.24f)
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFF7E8794),
                0.18f to Color(0xFFD9E0E8),
                0.36f to Color.White,
                0.60f to Color(0xFFB4BDC9),
                0.84f to Color(0xFF6C7582),
                1.00f to Color(0xFFA7B0BC)
            ),
            startX = capX,
            endX = capX + capW
        ),
        topLeft = Offset(capX, capY),
        size = Size(capW, capH + 4f),
        cornerRadius = capCr
    )
    drawRoundRect(
        color = Color(0x48283241),
        topLeft = Offset(capX, capY),
        size = Size(capW, capH + 4f),
        cornerRadius = capCr,
        style = Stroke(width = 1.6f)
    )
    drawOval(
        color = Color.White.copy(alpha = 0.88f),
        topLeft = Offset(w * 0.5f - capW * 0.36f, capY + 2f),
        size = Size(capW * 0.72f, 4.5f)
    )

    val collarCr = CornerRadius(collarH * 0.45f, collarH * 0.45f)
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.00f to Color(0xFF68707C),
                0.28f to Color(0xFFE3E8EE),
                0.46f to Color.White,
                0.76f to Color(0xFF8D96A3),
                1.00f to Color(0xFF59616D)
            ),
            startX = collarX,
            endX = collarX + collarW
        ),
        topLeft = Offset(collarX, collarY),
        size = Size(collarW, collarH + 4f),
        cornerRadius = collarCr
    )
    drawRoundRect(
        color = Color(0x401E2837),
        topLeft = Offset(collarX, collarY),
        size = Size(collarW, collarH + 4f),
        cornerRadius = collarCr,
        style = Stroke(width = 1.4f)
    )

    // 3. 高透硼硅水晶玻璃壳体
    drawPath(
        path = bodyPath,
        brush = Brush.horizontalGradient(
            colorStops = arrayOf(
                0.00f to Color(0x8FB4C2D2),
                0.14f to Color(0xB8F4F8FC),
                0.48f to Color(0x6BFCFEFF),
                0.84f to Color(0x99E8F0F8),
                1.00f to Color(0x94A2B0C2)
            ),
            startX = bx,
            endX = bx + bw
        )
    )

    clipPath(bodyPath) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x24141E30), Color(0x06141E30), Color.Transparent),
                startY = by,
                endY = by + bh * 0.34f
            ),
            topLeft = Offset(bx, by),
            size = Size(bw, bh * 0.34f)
        )
        drawOval(
            color = Color.White.copy(alpha = 0.82f),
            topLeft = Offset(w * 0.5f - bw * 0.41f, by + bh * 0.015f),
            size = Size(bw * 0.82f, bw * 0.17f),
            style = Stroke(width = 2.0f)
        )
        // 右壁精密蚀刻刻度线
        for (pct in 20..80 step 20) {
            val ty = by + bh - bh * (pct / 100f)
            val len = if (pct == 50) 14f else 10f
            drawLine(
                color = Color(0x38192332),
                start = Offset(bx + bw - 14f - len, ty),
                end = Offset(bx + bw - 14f, ty),
                strokeWidth = 1.8f
            )
        }
    }

    // 4. 内部琉璃液态柱体
    val wall = max(6f, bw * 0.052f)
    val ix = bx + wall
    val iy = by + wall
    val iw = bw - wall * 2f
    val ih = bh - wall * 2f
    val ir = max(14f, br - wall * 0.78f)
    val innerPath = Path().apply {
        addRoundRect(RoundRect(ix, iy, ix + iw, iy + ih, CornerRadius(ir, ir)))
    }

    val liquidBaseY = iy + ih - ih * fillFrac
    val waveAmp = if (isCharging) max(6.5f, iw * 0.048f) else max(2.6f, iw * 0.018f)
    val speed = if (isCharging) 2.5 else 0.9

    clipPath(innerPath) {
        // 4A. 后层半透景深波
        val backWave = buildWavePath(ix, iy, iw, ih, liquidBaseY - waveAmp * 0.35f, waveAmp * 0.82f, -time * speed * 0.78 + 2.0, 1.05)
        drawPath(backWave, color = pal.backWave)

        // 4B. 前层琉璃通透液柱
        val frontWave = buildWavePath(ix, iy, iw, ih, liquidBaseY, waveAmp, time * speed, 0.95)
        drawPath(
            path = frontWave,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to pal.liqTop,
                    0.42f to pal.liqMid,
                    0.84f to pal.liqDeep,
                    1.00f to pal.liqBounce
                ),
                startY = liquidBaseY - waveAmp,
                endY = iy + ih
            )
        )

        // 4C. 圆柱菲涅尔折射明暗
        drawRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to Color(0x52080E1A),
                    0.16f to Color.White.copy(alpha = 0.24f),
                    0.36f to Color.White.copy(alpha = 0.08f),
                    0.72f to Color.Black.copy(alpha = 0.05f),
                    0.90f to Color.White.copy(alpha = 0.16f),
                    1.00f to Color(0x5C080E1A)
                ),
                startX = ix,
                endX = ix + iw
            ),
            topLeft = Offset(ix, liquidBaseY - waveAmp - 6f),
            size = Size(iw, iy + ih - liquidBaseY + waveAmp + 12f)
        )

        // 4D. 底部琉璃焦散内反光
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(pal.innerGlow, Color.Transparent),
                center = Offset(ix + iw * 0.5f, iy + ih - 10f),
                radius = iw * 0.56f
            ),
            topLeft = Offset(ix, iy + ih - iw * 0.62f),
            size = Size(iw, iw * 0.65f)
        )

        // 4E. 3D 椭圆液面弯月
        val menH = max(10f, iw * 0.20f)
        val menTop = liquidBaseY - menH * 0.42f
        drawOval(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = 0.94f),
                    0.45f to pal.foam,
                    0.85f to pal.liqTop,
                    1.00f to Color.White.copy(alpha = 0.22f)
                ),
                center = Offset(ix + iw * 0.42f, liquidBaseY - 1f),
                radius = iw * 0.52f
            ),
            topLeft = Offset(ix + 1f, menTop),
            size = Size(iw - 2f, menH)
        )
        drawOval(
            color = Color.White.copy(alpha = 0.78f),
            topLeft = Offset(ix + 1f, menTop),
            size = Size(iw - 2f, menH),
            style = Stroke(width = 1.6f)
        )

        // 4F. 精致微气泡（偏两侧与下层轻盈上升，不遮中心数字）
        if (isCharging) {
            val liqH = max(24f, iy + ih - liquidBaseY)
            val offsets = floatArrayOf(0.16f, 0.82f, 0.24f, 0.75f, 0.19f, 0.80f, 0.46f, 0.62f, 0.28f)
            for (i in offsets.indices) {
                val seed = (i + 1) * 1.6180339
                val bSpeed = 0.22 + ((seed * 0.31) % 0.22)
                val prog = ((time * bSpeed + ((seed * 1.93) % 1.0)) % 1.0).toFloat()
                val y = iy + ih - prog * (liqH - 12f)
                if (y <= liquidBaseY + 14f) continue
                val sway = (sin(time * 2.0 + seed * 4.2) * iw * 0.035).toFloat()
                val x = ix + iw * offsets[i] + sway
                val r = ((3.0 + ((seed * 3.8) % 3.6)) * (1.0 - prog * 0.25)).toFloat()
                val a = (sin(prog * PI) * 0.78).toFloat().coerceIn(0f, 1f)

                drawCircle(color = Color.White.copy(alpha = a * 0.28f), radius = r, center = Offset(x, y))
                drawCircle(color = Color.White.copy(alpha = a * 0.82f), radius = r, center = Offset(x, y), style = Stroke(width = 1.3f))
                drawCircle(color = Color.White.copy(alpha = a), radius = max(1f, r * 0.30f), center = Offset(x - r * 0.35f, y - r * 0.35f))
            }
        }

        // 底部圆弧玻璃反光环
        drawOval(
            color = Color.White.copy(alpha = 0.44f),
            topLeft = Offset(ix + iw * 0.10f, iy + ih - iw * 0.165f),
            size = Size(iw * 0.80f, iw * 0.15f),
            style = Stroke(width = 1.8f)
        )
    }

    // 5. 前层水晶玻璃镜面高光柱
    clipPath(bodyPath) {
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = 0.72f),
                    0.45f to Color.White.copy(alpha = 0.28f),
                    1.00f to Color.Transparent
                ),
                startX = bx + bw * 0.07f,
                endX = bx + bw * 0.23f
            ),
            topLeft = Offset(bx + bw * 0.07f, by + bh * 0.04f),
            size = Size(bw * 0.16f, bh * 0.91f),
            cornerRadius = CornerRadius(bw * 0.08f, bw * 0.08f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.82f),
            topLeft = Offset(bx + bw * 0.055f, by + bh * 0.06f),
            size = Size(4.2f, bh * 0.86f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.00f to Color.Transparent,
                    0.65f to Color.White.copy(alpha = 0.46f),
                    1.00f to Color.White.copy(alpha = 0.12f)
                ),
                startX = bx + bw * 0.85f,
                endX = bx + bw * 0.925f
            ),
            topLeft = Offset(bx + bw * 0.85f, by + bh * 0.06f),
            size = Size(bw * 0.075f, bh * 0.86f),
            cornerRadius = CornerRadius(bw * 0.04f, bw * 0.04f)
        )
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.58f), Color.Transparent),
                startY = by,
                endY = by + bh * 0.12f
            ),
            topLeft = Offset(w * 0.5f - bw * 0.38f, by - bh * 0.02f),
            size = Size(bw * 0.76f, bh * 0.14f)
        )
    }

    // 6. 双层水晶外轮廓描边
    drawPath(
        path = bodyPath,
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color(0x57283446),
                0.5f to pal.rimTint,
                1.0f to Color(0x611E2838)
            ),
            start = Offset(bx, by),
            end = Offset(bx + bw, by + bh)
        ),
        style = Stroke(width = 2.8f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.78f),
        topLeft = Offset(bx + 2.2f, by + 2.2f),
        size = Size(bw - 4.4f, bh - 4.4f),
        cornerRadius = CornerRadius(max(12f, br - 2f), max(12f, br - 2f)),
        style = Stroke(width = 1.7f)
    )
}

private fun buildWavePath(
    ix: Float,
    iy: Float,
    iw: Float,
    ih: Float,
    baseY: Float,
    amp: Float,
    phase: Double,
    cycles: Double
): Path {
    val path = Path()
    val steps = 40
    val startX = ix - 4f
    val endX = ix + iw + 4f
    val width = endX - startX
    path.moveTo(startX, iy + ih + 6f)
    for (i in 0..steps) {
        val frac = i.toDouble() / steps
        val x = startX + (width * frac).toFloat()
        val y = baseY + (sin(frac * cycles * 2.0 * PI + phase) * amp).toFloat()
        path.lineTo(x, y)
    }
    path.lineTo(endX, iy + ih + 6f)
    path.close()
    return path
}
