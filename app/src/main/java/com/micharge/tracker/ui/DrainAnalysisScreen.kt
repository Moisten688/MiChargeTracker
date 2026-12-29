package com.micharge.tracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.R
import com.micharge.tracker.data.ChargeDatabaseHelper
import com.micharge.tracker.data.ChargeSession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@Composable
fun DrainAnalysisScreen(
    state: MiChargeSnapshot,
    onRecordSample: () -> Unit,
    onExportDrainCsv: () -> Unit
) {
    var chartMode by remember { mutableIntStateOf(0) } // 0=24h, 1=48h, 2=7d

    Box(modifier = Modifier.fillMaxSize()) {
        AiryMangaTabBackground(wallpaperRes = R.drawable.bg_color_2)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 顶部标题与操作胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "掉电分析",
                        color = Color(0xFF10131A),
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "离电耗电速率 · 电量曲线 · 夜间待机审计",
                        color = Color(0xFF6B7280),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassPill(modifier = Modifier.clickable { onRecordSample() }) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddCircleOutline,
                                contentDescription = "手动打点",
                                tint = Color(0xFF151820),
                                modifier = Modifier.size(14.dp)
                            )
                            Text("打点", color = Color(0xFF151820), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    LiquidGlassPill(modifier = Modifier.clickable { onExportDrainCsv() }) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "导出 CSV",
                                tint = Color(0xFF151820),
                                modifier = Modifier.size(14.dp)
                            )
                            Text("导出", color = Color(0xFF151820), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 卡片 1：实时离电追踪与续航预测
            LiveDrainCard(state = state)

            // 卡片 2：电量曲线 / 近 7 天掉电柱状图
            DrainCurveCard(
                state = state,
                chartMode = chartMode,
                onSelectMode = { chartMode = it }
            )

            // 卡片 3：夜间待机掉电体检
            OvernightStandbyCard(report = state.overnight)

            // 卡片 4：近期离电会话列表
            DrainHistoryCard(
                discharges = state.allDischarges,
                designCapacityMah = state.designCapacityMah
            )
        }
    }
}

@Composable
private fun LiveDrainCard(state: MiChargeSnapshot) {
    FrostedTabCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "实时离电追踪",
                    color = Color(0xFF11141C),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                val statusText = if (state.liveCharge.isActive) "充电中 · 暂停掉电统计" else "离电监测中"
                val statusBg = if (state.liveCharge.isActive) Color(0xFFEAF7F0) else Color(0xFFEEF5FD)
                val statusFg = if (state.liveCharge.isActive) Color(0xFF0E8A55) else Color(0xFF1576C2)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(statusBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(statusText, color = statusFg, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            val drain = state.liveDrain
            if (state.liveCharge.isActive) {
                Text(
                    text = "设备当前正在充电（${state.level}%）。拔掉充电线后将自动开启新一轮离电续航追踪、每小时耗电速率与 20% 预警倒计时。",
                    color = Color(0xFF565D6B),
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            } else if (drain != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "-${drain.dropPercent}%",
                            color = Color(0xFF10131A),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-1).sp
                        )
                        Text(
                            text = "本轮已离电 ${ChargeSession.formatDurationCompact(drain.elapsedMs)}（${drain.startLevel}% → ${drain.currentLevel}%）",
                            color = Color(0xFF6B7280),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = drain.ratePerHour?.let { String.format(Locale.US, "%.1f%%/时", it) } ?: "速率采集中",
                            color = Color(0xFF1576C2),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        val diff = drain.baselineDiffPct
                        if (diff != null) {
                            val better = diff <= 0
                            val badgeBg = if (better) Color(0xFFEAF7F0) else Color(0xFFFFEFEF)
                            val badgeFg = if (better) Color(0xFF0E8A55) else Color(0xFFD1303E)
                            val diffTxt = if (better) "较近7天省电 ${abs(diff)}%" else "较近7天偏快 +$diff%"
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(badgeBg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(diffTxt, color = badgeFg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.Black.copy(alpha = 0.06f))
                )

                val eta20Val = when {
                    state.level <= 20 -> "已低于 20%"
                    drain.eta20TimeText != null && drain.eta20Hours != null ->
                        "${drain.eta20TimeText}（约 ${String.format(Locale.US, "%.1f", drain.eta20Hours)}h）"
                    else -> "采集中"
                }
                val estFullVal = drain.estFullHours?.let { String.format(Locale.US, "约 %.1f 小时", it) } ?: "采集中"
                val thermalVal = if (state.tempC > 0f) String.format(Locale.US, "%.1f°C · %.2fV", state.tempC, state.voltageV) else "--"

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DrainMetricCell("预计降至 20%", eta20Val, Modifier.weight(1f))
                    DrainMetricCell("满电估算续航", estFullVal, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DrainMetricCell("本轮估算耗电", "-${drain.drainedMah} mAh", Modifier.weight(1f))
                    DrainMetricCell("当前电芯状态", thermalVal, Modifier.weight(1f))
                }
            } else {
                Text(
                    text = "正在初始化离电采样点，稍等片刻或点击右上角「打点」即可立即记录基准电量。",
                    color = Color(0xFF565D6B),
                    fontSize = 12.5.sp
                )
            }
        }
    }
}

@Composable
private fun DrainMetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF4F6FA).copy(alpha = 0.78f))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = Color(0xFF7B8290), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Text(
            text = value,
            color = Color(0xFF14171F),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DrainCurveCard(
    state: MiChargeSnapshot,
    chartMode: Int,
    onSelectMode: (Int) -> Unit
) {
    FrostedTabCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (chartMode == 2) "近 7 天每日掉电" else "实时电量变化曲线",
                    color = Color(0xFF11141C),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                SegmentedPillRow(
                    options = listOf("24h", "48h", "7天"),
                    selectedIndex = chartMode,
                    onSelect = onSelectMode
                )
            }

            if (chartMode == 2) {
                DailyDropBarChart(daily = state.daily7)
            } else {
                val windowMs = if (chartMode == 0) 24L * 3600_000L else 48L * 3600_000L
                val cutoff = state.nowMs - windowMs
                val pts = remember(state.samples48h, chartMode) {
                    state.samples48h.filter { it.timestamp >= cutoff }
                }
                BatteryCurveCanvas(samples = pts, windowMs = windowMs, nowMs = state.nowMs)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(Color(0xFF14A86B), "充电段")
                    LegendDot(Color(0xFF1594D8), "正常掉电")
                    LegendDot(Color(0xFFE65100), "偏热掉电(≥38°C)")
                }
            }
        }
    }
}

@Composable
private fun BatteryCurveCanvas(
    samples: List<ChargeDatabaseHelper.BatterySample>,
    windowMs: Long,
    nowMs: Long
) {
    if (samples.size < 2) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF5F7FB).copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "当前窗口已采集 ${samples.size} 个样本点\n电量每变化 1% 或点右上角「打点」即自动绘制曲线",
                color = Color(0xFF7B8290),
                fontSize = 11.5.sp,
                lineHeight = 18.sp
            )
        }
        return
    }

    val startTs = minOf(samples.first().timestamp, nowMs - windowMs)
    val endTs = maxOf(samples.last().timestamp, nowMs)
    val span = max(60_000L, endTs - startTs).toFloat()
    val hhmm = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(166.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF7F9FC).copy(alpha = 0.75f))
                .padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // 水平参考线 0 / 25 / 50 / 75 / 100
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                    val y = h * (1f - frac)
                    drawLine(
                        color = Color(0x18101828),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.2f,
                        pathEffect = if (frac == 0f || frac == 1f) null else dash
                    )
                }

                val coords = samples.map { s ->
                    val x = ((s.timestamp - startTs).toFloat() / span).coerceIn(0f, 1f) * w
                    val y = (1f - s.level.coerceIn(0, 100) / 100f) * h
                    Triple(Offset(x, y), s.isCharging, s.tempC)
                }

                // 半透填充面积
                val areaPath = Path().apply {
                    moveTo(coords.first().first.x, h)
                    coords.forEach { (pt, _, _) -> lineTo(pt.x, pt.y) }
                    lineTo(coords.last().first.x, h)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x2E1594D8), Color(0x041594D8)),
                        startY = 0f,
                        endY = h
                    )
                )

                // 分段着色折线
                for (i in 0 until coords.size - 1) {
                    val (p1, chg1, temp1) = coords[i]
                    val (p2, chg2, temp2) = coords[i + 1]
                    val segColor = when {
                        chg1 || chg2 -> Color(0xFF14A86B)
                        temp1 >= 38f || temp2 >= 38f -> Color(0xFFE65100)
                        else -> Color(0xFF1594D8)
                    }
                    drawLine(
                        color = segColor,
                        start = p1,
                        end = p2,
                        strokeWidth = 5.2f,
                        cap = StrokeCap.Round
                    )
                }

                // 终点高亮圆点
                val lastPt = coords.last().first
                drawCircle(color = Color.White, radius = 9f, center = lastPt)
                drawCircle(color = Color(0xFF14171F), radius = 5.5f, center = lastPt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(hhmm.format(Date(samples.first().timestamp)), color = Color(0xFF838A98), fontSize = 10.sp)
            Text("最新 ${samples.last().level}% · ${hhmm.format(Date(samples.last().timestamp))}", color = Color(0xFF4B5260), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun DailyDropBarChart(daily: List<ChargeDatabaseHelper.DailyStat>) {
    val maxDrop = max(20, daily.maxOfOrNull { it.dropPercent } ?: 20)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFF7F9FC).copy(alpha = 0.75f))
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            daily.forEach { d ->
                val frac = (d.dropPercent.toFloat() / maxDrop.toFloat()).coerceIn(0f, 1f)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = if (d.dropPercent > 0) "${d.dropPercent}%" else "",
                        color = Color(0xFF4B5260),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(max(6f, frac * 78f).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = if (d.dropPercent > 0) listOf(Color(0xFF2B9CE8), Color(0xFF1569C7))
                                    else listOf(Color(0xFFE3E7EF), Color(0xFFE3E7EF))
                                )
                            )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(d.label, color = Color(0xFF7B8290), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun OvernightStandbyCard(report: OvernightReport) {
    FrostedTabCard {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF161922)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.NightsStay,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("夜间待机体检", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    if (report.dateText != null) {
                        Text(report.dateText, color = Color(0xFF7B8290), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (report.dropPct != null && report.ratePerHour != null) {
                    Text(
                        text = "整夜掉电 -${report.dropPct}% · 速率 ${String.format(Locale.US, "%.2f", report.ratePerHour)}%/时",
                        color = Color(0xFF181C24),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                val gradeCol = when {
                    report.isWarn -> Color(0xFFD1303E)
                    report.isGood -> Color(0xFF0E8A55)
                    else -> Color(0xFF6B7280)
                }
                Text(report.gradeLabel, color = gradeCol, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DrainHistoryCard(
    discharges: List<ChargeDatabaseHelper.DischargeSession>,
    designCapacityMah: Int
) {
    val dayFmt = remember { SimpleDateFormat("M月d日 HH:mm", Locale.CHINA) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }

    FrostedTabCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("近期离电明细", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("共 ${discharges.size} 段", color = Color(0xFF7B8290), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            if (discharges.isEmpty()) {
                Text(
                    text = "暂无已完成的离电续航记录，拔掉充电线正常使用后将自动生成。",
                    color = Color(0xFF7B8290),
                    fontSize = 12.sp
                )
            } else {
                discharges.take(10).forEachIndexed { idx, d ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.8.dp)
                                .background(Color.Black.copy(alpha = 0.06f))
                        )
                    }
                    val rangeStr = dayFmt.format(Date(d.startTime)) + " ~ " +
                        if (d.isActive || d.endTime <= 0L) "离电中" else timeFmt.format(Date(d.endTime))
                    val mah = (d.dropPercent / 100.0 * designCapacityMah).toInt()
                    val rateStr = d.drainPctPerHour?.let { String.format(Locale.US, "%.1f%%/时", it) } ?: "--"

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(rangeStr, color = Color(0xFF181C24), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                if (d.isOvernightIdle) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFFEDEFF5))
                                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    ) {
                                        Text("夜间待机", color = Color(0xFF3E4552), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Text(
                                text = "${d.startLevel}% → ${d.endLevel}% · -${mah}mAh · 速率 $rateStr",
                                color = Color(0xFF6B7280),
                                fontSize = 11.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "-${d.dropPercent}%",
                                color = Color(0xFF1576C2),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = ChargeSession.formatDurationCompact(d.durationMs),
                                color = Color(0xFF7B8290),
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SegmentedPillRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xFFEEF1F6))
            .border(0.6.dp, Color(0x12000000), CircleShape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (selected) Color(0xFF14171F) else Color.Transparent)
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else Color(0xFF565D6B),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, color = Color(0xFF6B7280), fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
    }
}
