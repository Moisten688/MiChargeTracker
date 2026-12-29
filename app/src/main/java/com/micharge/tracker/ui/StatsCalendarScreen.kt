package com.micharge.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.R
import com.micharge.tracker.data.ChargeDatabaseHelper
import com.micharge.tracker.data.ChargeSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun StatsCalendarScreen(
    state: MiChargeSnapshot,
    onDeleteSession: (Long) -> Unit
) {
    var rangeIdx by remember { mutableIntStateOf(1) } // 0=今天, 1=近7天, 2=近30天, 3=全部
    var trendMode by remember { mutableIntStateOf(0) } // 0=时长, 1=次数
    var showAllHistory by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val initCal = remember { Calendar.getInstance() }
    var calYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var calMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var selectedDayKey by remember { mutableStateOf(todayKey) }

    val filteredSessions = remember(state.allSessions, rangeIdx) {
        val boundary = when (rangeIdx) {
            0 -> ChargeDatabaseHelper.getStartOfTodayMs()
            1 -> ChargeDatabaseHelper.getStartOfDaysAgoMs(7)
            2 -> ChargeDatabaseHelper.getStartOfDaysAgoMs(30)
            else -> 0L
        }
        if (boundary <= 0L) state.allSessions else state.allSessions.filter { it.startTime >= boundary }
    }

    val sessionsByDay = remember(state.allSessions) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        state.allSessions.groupBy { fmt.format(Date(it.startTime)) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AiryMangaTabBackground(wallpaperRes = R.drawable.bg_color_3)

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
            Column {
                Text(
                    text = "统计日历",
                    color = Color(0xFF10131A),
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "周期充电统计 · 每日趋势 · 月历回溯",
                    color = Color(0xFF6B7280),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 卡片 1：周期 KPI 汇总
            StatsSummaryCard(
                sessions = filteredSessions,
                designCapacityMah = state.designCapacityMah,
                rangeIdx = rangeIdx,
                onSelectRange = { rangeIdx = it }
            )

            // 卡片 2：每日充电趋势柱状图
            DailyTrendCard(
                daily = if (rangeIdx == 2) state.daily30.takeLast(14) else state.daily7,
                trendMode = trendMode,
                onSelectTrendMode = { trendMode = it }
            )

            // 卡片 3：交互式月历 + 选中日明细
            MonthlyCalendarCard(
                year = calYear,
                month = calMonth,
                todayKey = todayKey,
                selectedDayKey = selectedDayKey,
                sessionsByDay = sessionsByDay,
                designCapacityMah = state.designCapacityMah,
                onPrevMonth = {
                    if (calMonth == 0) {
                        calMonth = 11
                        calYear -= 1
                    } else {
                        calMonth -= 1
                    }
                },
                onNextMonth = {
                    if (calMonth == 11) {
                        calMonth = 0
                        calYear += 1
                    } else {
                        calMonth += 1
                    }
                },
                onJumpToday = {
                    val now = Calendar.getInstance()
                    calYear = now.get(Calendar.YEAR)
                    calMonth = now.get(Calendar.MONTH)
                    selectedDayKey = todayKey
                },
                onSelectDay = { selectedDayKey = it }
            )

            // 卡片 4：完整历史充电记录
            HistorySessionsCard(
                sessions = state.allSessions,
                designCapacityMah = state.designCapacityMah,
                showAll = showAllHistory,
                onToggleShowAll = { showAllHistory = !showAllHistory },
                onRequestDelete = { pendingDeleteId = it }
            )
        }
    }

    pendingDeleteId?.let { idToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("删除这条充电记录？", fontWeight = FontWeight.Bold) },
            text = { Text("删除后将从统计与日历中移除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteSession(idToDelete)
                    pendingDeleteId = null
                }) { Text("删除", color = Color(0xFFD1303E)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun StatsSummaryCard(
    sessions: List<ChargeSession>,
    designCapacityMah: Int,
    rangeIdx: Int,
    onSelectRange: (Int) -> Unit
) {
    val count = sessions.size
    val totalDur = sessions.sumOf { it.durationMs }
    val avgDur = if (count > 0) totalDur / count else 0L
    val totalMah = sessions.sumOf { it.getChargedMah(designCapacityMah) }
    val equivCycles = sessions.sumOf { it.equivCycle }
    val wattList = sessions.map { it.peakWatts }.filter { it > 0.5f }
    val avgWatts = if (wattList.isNotEmpty()) wattList.average() else 0.0

    FrostedTabCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("充电汇总", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                SegmentedPillRow(
                    options = listOf("今天", "7天", "30天", "全部"),
                    selectedIndex = rangeIdx,
                    onSelect = onSelectRange
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiTile("充电次数", "$count 次", Modifier.weight(1f))
                KpiTile("累计时长", ChargeSession.formatDurationCompact(totalDur), Modifier.weight(1f))
                KpiTile("估算充入", "+${totalMah}mAh", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiTile("单次平均", ChargeSession.formatDurationCompact(avgDur), Modifier.weight(1f))
                KpiTile("平均峰值", if (avgWatts > 0.5) String.format(Locale.US, "%.1f W", avgWatts) else "--", Modifier.weight(1f))
                KpiTile("等效循环", String.format(Locale.US, "%.2f 次", equivCycles), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun KpiTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF4F6FA).copy(alpha = 0.80f))
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = Color(0xFF7B8290), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(
            text = value,
            color = Color(0xFF14171F),
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DailyTrendCard(
    daily: List<ChargeDatabaseHelper.DailyStat>,
    trendMode: Int,
    onSelectTrendMode: (Int) -> Unit
) {
    val maxVal = if (trendMode == 0) {
        max(15f, daily.maxOfOrNull { it.durationMs / 60_000f } ?: 15f)
    } else {
        max(2f, daily.maxOfOrNull { it.count.toFloat() } ?: 2f)
    }

    FrostedTabCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("每日充电趋势", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                SegmentedPillRow(
                    options = listOf("按时长", "按次数"),
                    selectedIndex = trendMode,
                    onSelect = onSelectTrendMode
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFF7F9FC).copy(alpha = 0.78f))
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                daily.forEach { d ->
                    val raw = if (trendMode == 0) d.durationMs / 60_000f else d.count.toFloat()
                    val frac = (raw / maxVal).coerceIn(0f, 1f)
                    val topLabel = if (raw <= 0f) "" else if (trendMode == 0) "${raw.toInt()}m" else "${d.count}"
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = topLabel,
                            color = Color(0xFF4B5260),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(if (daily.size > 10) 11.dp else 18.dp)
                                .height(max(5f, frac * 76f).dp)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = if (raw > 0f) listOf(Color(0xFF282E3A), Color(0xFF10131A))
                                        else listOf(Color(0xFFE1E5EE), Color(0xFFE1E5EE))
                                    )
                                )
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = d.label,
                            color = Color(0xFF7B8290),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyCalendarCard(
    year: Int,
    month: Int,
    todayKey: String,
    selectedDayKey: String,
    sessionsByDay: Map<String, List<ChargeSession>>,
    designCapacityMah: Int,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    onSelectDay: (String) -> Unit
) {
    val cells = remember(year, month) {
        val cal = Calendar.getInstance()
        cal.set(year, month, 1, 0, 0, 0)
        val firstDow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
        val leadBlanks = if (firstDow == Calendar.SUNDAY) 6 else firstDow - 2
        val maxDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val list = mutableListOf<Pair<Int, String>?>()
        repeat(leadBlanks) { list.add(null) }
        for (day in 1..maxDays) {
            val key = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            list.add(day to key)
        }
        while (list.size % 7 != 0) list.add(null)
        list
    }

    val daySessions = sessionsByDay[selectedDayKey].orEmpty()

    FrostedTabCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF0F2F7))
                        .clickable { onPrevMonth() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "上个月", tint = Color(0xFF1A1E28), modifier = Modifier.size(18.dp))
                }

                Text(
                    text = "${year}年${month + 1}月",
                    color = Color(0xFF10131A),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFF0F2F7))
                        .clickable { onJumpToday() }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("今天", color = Color(0xFF282D38), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF0F2F7))
                        .clickable { onNextMonth() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "下个月", tint = Color(0xFF1A1E28), modifier = Modifier.size(18.dp))
                }
            }

            // 星期栏
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { wd ->
                    Text(
                        text = wd,
                        color = Color(0xFF8A91A0),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 日历网格
            val rows = cells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        week.forEach { cell ->
                            if (cell == null) {
                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val (dayNum, key) = cell
                                val hasCharge = !sessionsByDay[key].isNullOrEmpty()
                                val isSelected = key == selectedDayKey
                                val isToday = key == todayKey

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> Color(0xFF14171F)
                                                hasCharge -> Color(0xFFEAF4FD)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .then(
                                            if (isToday && !isSelected) Modifier.border(1.2.dp, Color(0xFF14171F), CircleShape)
                                            else Modifier
                                        )
                                        .clickable { onSelectDay(key) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "$dayNum",
                                            color = if (isSelected) Color.White else Color(0xFF1A1E28),
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected || hasCharge) FontWeight.Bold else FontWeight.Medium
                                        )
                                        if (hasCharge) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) Color(0xFF66D1FF) else Color(0xFF1594D8))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(Color.Black.copy(alpha = 0.06f))
            )

            Text(
                text = "$selectedDayKey · 共 ${daySessions.size} 次充电",
                color = Color(0xFF3E4552),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            if (daySessions.isEmpty()) {
                Text("当日暂无充电记录", color = Color(0xFF838A98), fontSize = 11.5.sp)
            } else {
                daySessions.forEach { s ->
                    val mah = s.getChargedMah(designCapacityMah)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFFF4F6FA).copy(alpha = 0.85f))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${s.dateTimeRangeText} · ${s.plugLabel}",
                                color = Color(0xFF181C24),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${s.startLevel}% → ${s.endLevel}% (+${mah}mAh)",
                                color = Color(0xFF6B7280),
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = ChargeSession.formatDurationCompact(s.durationMs),
                            color = Color(0xFF14171F),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorySessionsCard(
    sessions: List<ChargeSession>,
    designCapacityMah: Int,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onRequestDelete: (Long) -> Unit
) {
    val visible = if (showAll) sessions else sessions.take(15)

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
                Text("历史充电记录", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("共 ${sessions.size} 条", color = Color(0xFF7B8290), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            if (sessions.isEmpty()) {
                Text("插入充电线后即可自动记录每次充电时长、电量与温度。", color = Color(0xFF7B8290), fontSize = 12.sp)
            } else {
                visible.forEachIndexed { idx, s ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.8.dp)
                                .background(Color.Black.copy(alpha = 0.06f))
                        )
                    }
                    val mah = s.getChargedMah(designCapacityMah)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = s.dateTimeRangeText,
                                    color = Color(0xFF14171F),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFFEEF1F6))
                                        .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                ) {
                                    Text(s.plugLabel, color = Color(0xFF434A57), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                text = buildString {
                                    append("${s.startLevel}% → ${s.endLevel}% (+${mah}mAh)")
                                    if (s.peakWatts > 0.5f) append(String.format(Locale.US, " · 峰值%.0fW", s.peakWatts))
                                    if (s.maxTemp > 1f) append(String.format(Locale.US, " · %.1f°C", s.maxTemp))
                                },
                                color = Color(0xFF6B7280),
                                fontSize = 11.sp
                            )
                        }

                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 6.dp)) {
                            Text(
                                text = ChargeSession.formatDurationCompact(s.durationMs),
                                color = Color(0xFF10131A),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val tag = when {
                                s.isActive -> "进行中"
                                s.isHealthyRange -> "健康区间"
                                s.isLowStart -> "低电起始"
                                s.reachedFull -> "已充满"
                                else -> ""
                            }
                            if (tag.isNotEmpty()) {
                                Text(
                                    text = tag,
                                    color = if (s.isHealthyRange) Color(0xFF0E8A55) else Color(0xFF7B8290),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (!s.isActive) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable { onRequestDelete(s.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "删除记录",
                                    tint = Color(0xFF9AA1AE),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                if (sessions.size > 15) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF0F2F7))
                            .clickable { onToggleShowAll() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showAll) "收起记录" else "展开全部 ${sessions.size} 条记录",
                            color = Color(0xFF282D38),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
