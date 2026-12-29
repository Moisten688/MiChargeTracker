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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.R
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun BatteryHealthScreen(
    state: MiChargeSnapshot,
    onUpdateCapacity: (Int) -> Unit
) {
    var showCapacityDialog by remember { mutableStateOf(false) }
    var capacityDraft by remember { mutableStateOf(state.designCapacityMah.toString()) }

    val totalEquivCycles = remember(state.allSessions) {
        state.allSessions.sumOf { it.equivCycle }
    }

    // 仅在系统 ChargeCounter 数值处于合理单电芯区间时估算满充容量，避免双电芯机型显示偏差
    val estFullMah: Int? = remember(state.chargeCounterMah, state.level, state.designCapacityMah) {
        if (state.chargeCounterMah > 0 && state.level >= 25) {
            val raw = (state.chargeCounterMah * 100.0 / state.level).roundToInt()
            if (raw in (state.designCapacityMah * 0.68).toInt()..(state.designCapacityMah * 1.15).toInt()) {
                raw
            } else null
        } else null
    }
    val estHealthPct: Int? = estFullMah?.let {
        ((it * 100.0) / state.designCapacityMah).roundToInt().coerceIn(60, 100)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AiryMangaTabBackground(wallpaperRes = R.drawable.bg_color_4)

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
                    text = "电池体检",
                    color = Color(0xFF10131A),
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "安卓实时硬件传感器 · 电池健康 · 充电习惯评估",
                    color = Color(0xFF6B7280),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 卡片 1：电芯健康圆环 & 硬件概要
            FrostedTabCard {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val ringSweep = (estHealthPct ?: state.habitScore).coerceIn(10, 100) / 100f
                    Box(
                        modifier = Modifier.size(102.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 11.dp.toPx()
                            val pad = stroke / 2f
                            val arcSize = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = Color(0xFFE8ECF3),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(Color(0xFF1594D8), Color(0xFF14A86B), Color(0xFF1594D8))
                                ),
                                startAngle = -90f,
                                sweepAngle = 360f * ringSweep,
                                useCenter = false,
                                topLeft = Offset(pad, pad),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = estHealthPct?.let { "$it%" } ?: state.healthLabel,
                                color = Color(0xFF10131A),
                                fontSize = if (estHealthPct != null) 22.sp else 19.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = if (estHealthPct != null) "估算健康度" else "系统诊断",
                                color = Color(0xFF7B8290),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFEAF7F0))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "系统状态 · ${state.healthLabel}",
                                    color = Color(0xFF0E8A55),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = state.technology,
                                color = Color(0xFF7B8290),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        val cycleStr = if (state.cycleCount >= 0) {
                            "${state.cycleCount} 次（Android 硬件直读）"
                        } else {
                            String.format(Locale.US, "%.2f 次（本机记录等效）", totalEquivCycles)
                        }
                        Text(
                            text = "电池循环：$cycleStr",
                            color = Color(0xFF1A1E28),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "额定容量：${state.designCapacityMah} mAh",
                                color = Color(0xFF4B5260),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF14171F))
                                    .clickable {
                                        capacityDraft = state.designCapacityMah.toString()
                                        showCapacityDialog = true
                                    }
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text("校准", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (estFullMah != null) {
                            Text(
                                text = "当前估算满充约 $estFullMah mAh",
                                color = Color(0xFF7B8290),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // 卡片 2：小米实时硬件传感器（2×3 网格）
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
                        Text("实时硬件传感器", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("每秒直读", color = Color(0xFF7B8290), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    val tempColor = when {
                        state.tempC >= 42f -> Color(0xFFD1303E)
                        state.tempC >= 37f -> Color(0xFFD96B16)
                        else -> Color(0xFF0E8A55)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SensorTile(
                            label = "实时温度",
                            value = if (state.tempC > 0f) String.format(Locale.US, "%.1f °C", state.tempC) else "--",
                            valueColor = tempColor,
                            modifier = Modifier.weight(1f)
                        )
                        SensorTile(
                            label = "实时电压",
                            value = if (state.voltageV > 0f) String.format(Locale.US, "%.2f V", state.voltageV) else "--",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SensorTile(
                            label = "充电电流",
                            value = if (state.currentMa > 0) "${state.currentMa} mA" else "0 mA",
                            modifier = Modifier.weight(1f)
                        )
                        SensorTile(
                            label = "估算功率",
                            value = if (state.watts > 0.2f) String.format(Locale.US, "%.1f W", state.watts) else "0.0 W",
                            valueColor = if (state.watts >= 18f) Color(0xFF1576C2) else Color(0xFF14171F),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SensorTile(
                            label = "系统剩余计数",
                            value = if (state.chargeCounterMah > 0) "${state.chargeCounterMah} mAh" else "系统未开放",
                            modifier = Modifier.weight(1f)
                        )
                        SensorTile(
                            label = "当前电量",
                            value = "${state.level}%",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 卡片 3：充电习惯评分与 24 小时充电时段分布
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
                        Column {
                            Text("充电习惯评分", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("20%–85% 浅充浅放最有利于延缓锂电衰减", color = Color(0xFF7B8290), fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${state.habitScore}",
                                color = Color(0xFF10131A),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = " 分",
                                color = Color(0xFF6B7280),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HabitChip("健康区间", "${state.healthyRatioPct}%", Modifier.weight(1f))
                        HabitChip("低电才充", "${state.lowStartCount} 次", Modifier.weight(1f))
                        HabitChip("历史总次数", "${state.allSessions.size} 次", Modifier.weight(1f))
                    }

                    Text(
                        text = "24 小时充电时段分布",
                        color = Color(0xFF3E4552),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    HourDistributionChart(buckets = state.hourBuckets)
                }
            }
        }
    }

    if (showCapacityDialog) {
        AlertDialog(
            onDismissRequest = { showCapacityDialog = false },
            title = { Text("校准电池额定容量 (mAh)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "用于精准换算每次充入与掉电的 mAh 容量，可一键选择常见电池容量或手动输入：",
                        fontSize = 12.sp,
                        color = Color(0xFF565D6B)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(4500, 5000, 5500, 6000).forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (capacityDraft == preset.toString()) Color(0xFF14171F) else Color(0xFFEEF1F6))
                                    .clickable { capacityDraft = preset.toString() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "$preset",
                                    color = if (capacityDraft == preset.toString()) Color.White else Color(0xFF282D38),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = capacityDraft,
                        onValueChange = { txt -> capacityDraft = txt.filter { it.isDigit() }.take(5) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("电池容量 (mAh)") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    capacityDraft.toIntOrNull()?.let { onUpdateCapacity(it) }
                    showCapacityDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showCapacityDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SensorTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = Color(0xFF14171F)
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xFFF4F6FA).copy(alpha = 0.80f))
            .border(0.6.dp, Color(0x0E000000), RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, color = Color(0xFF7B8290), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = valueColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun HabitChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF4F6FA).copy(alpha = 0.80f))
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = Color(0xFF7B8290), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = Color(0xFF14171F), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HourDistributionChart(buckets: List<Int>) {
    val maxVal = max(1, buckets.maxOrNull() ?: 1)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFF7F9FC).copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            buckets.forEach { cnt ->
                val frac = (cnt.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(max(4f, frac * 54f).dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (cnt > 0) Color(0xFF181C26) else Color(0xFFDDE2EB))
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("0时", "6时", "12时", "18时", "23时").forEach { lbl ->
                Text(lbl, color = Color(0xFF838A98), fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
