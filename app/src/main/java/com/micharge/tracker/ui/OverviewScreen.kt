package com.micharge.tracker.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.R
import com.micharge.tracker.data.ChargeSession
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 1:1 复刻 v2.0.1 方案 A「概况」页（全彩多壁纸版）：
 * - 全彩动漫壁纸满屏展示（4 张支持右上角一键切换，面部 100% 不遮挡）
 * - 顶部极简液态玻璃胶囊（点机名改名 + 换壁纸 + 壁纸/电池液态配色选择）
 * - 底部柔白羽化雾层承托高透水晶 3D 电池（可手指拖动倾斜）+ 极简排版充电数据 + 双胶囊操作行
 */
@Composable
fun OverviewScreen(
    state: MiChargeSnapshot,
    onRenameDevice: (String?) -> Unit,
    onSelectLiquidStyle: (BatteryLiquidStyle) -> Unit,
    onNextWallpaper: () -> Unit,
    onSelectWallpaper: (Int) -> Unit,
    onChangePlugMode: (String) -> Unit,
    onStartManualCharge: () -> Unit,
    onStopCharge: () -> Unit
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf(state.deviceName) }
    var showColorDialog by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }

    val isCharging = state.liveCharge.isActive
    val accentDot = when (state.activeLiquidStyle) {
        BatteryLiquidStyle.ICE_BLUE -> Color(0xFF1594D8)
        BatteryLiquidStyle.RUBY_RED -> Color(0xFFD92638)
        BatteryLiquidStyle.EMERALD -> Color(0xFF14A86B)
        BatteryLiquidStyle.MERCURY -> Color(0xFF3A3F4A)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        // 1. 全屏全彩动漫壁纸（4 张平滑交叉淡入切换，人物面部位于上方清晰展示区）
        Crossfade(
            targetState = state.currentWallpaper,
            animationSpec = tween(durationMillis = 420),
            label = "wallpaperFade"
        ) { preset ->
            Image(
                painter = painterResource(id = preset.drawableRes),
                contentDescription = preset.title,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 1.5 顶部极轻柔白状态栏通透光幕（保证全彩图上方状态栏时钟电量图标清晰）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(82.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
        )

        // 2. 底部柔白羽化雾层（保留上半部全彩人物鲜活通透，同时让下方 3D 电池、数据与液态玻璃底栏清晰优雅）
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(430.dp)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.White.copy(alpha = 0.00f),
                            0.18f to Color.White.copy(alpha = 0.42f),
                            0.38f to Color.White.copy(alpha = 0.84f),
                            0.64f to Color.White.copy(alpha = 0.94f),
                            1.00f to Color(0xF6F8FAFD)
                        )
                    )
                )
        )

        // 3. 顶部极简液态玻璃控制条
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassPill(
                modifier = Modifier.clickable {
                    renameDraft = state.deviceName
                    showRenameDialog = true
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.deviceName,
                        color = Color(0xFF111318),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.tempC > 0f) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(11.dp)
                                .background(Color.Black.copy(alpha = 0.16f))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f°C", state.tempC),
                            color = Color(0xFF3A3F49),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassPill(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { onNextWallpaper() }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shuffle,
                        contentDescription = "切换壁纸",
                        tint = Color(0xFF16181F),
                        modifier = Modifier.size(16.dp)
                    )
                }

                LiquidGlassPill(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { showColorDialog = true }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = "壁纸与电池配色",
                        tint = Color(0xFF16181F),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // 4. 底部核心充电舞台（贴合液态玻璃导航栏上方）
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 86.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                LiquidBattery3D(
                    level = state.level,
                    isCharging = isCharging,
                    liquidStyle = state.activeLiquidStyle,
                    interactiveTilt = true,
                    modifier = Modifier.size(width = 112.dp, height = 186.dp)
                )

                // 右侧极简编辑排版区
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentDot)
                        )
                        val thermalText = when {
                            state.tempC >= 42f -> String.format(Locale.US, "偏热 %.1f°C", state.tempC)
                            state.tempC >= 37f -> String.format(Locale.US, "微温 %.1f°C", state.tempC)
                            state.tempC > 0f -> String.format(Locale.US, "凉爽 %.1f°C", state.tempC)
                            else -> "凉爽正常"
                        }
                        Text(
                            text = if (isCharging) "充电中 · $thermalText" else "未充电 · $thermalText",
                            color = Color(0xFF464C56),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    if (isCharging) {
                        Text(
                            text = ChargeSession.formatClockTimer(state.liveCharge.elapsedMs),
                            color = Color(0xFF101217),
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-1).sp,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = "待机续航中",
                            color = Color(0xFF101217),
                            fontSize = 27.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .height(1.dp)
                            .background(Color.Black.copy(alpha = 0.08f))
                    )

                    if (isCharging) {
                        val addedVal = when {
                            state.liveCharge.addedMah > 0 && state.watts > 0.5f ->
                                String.format(Locale.US, "+%dmAh · %.0fW", state.liveCharge.addedMah, state.watts)
                            state.liveCharge.addedMah > 0 -> "+${state.liveCharge.addedMah} mAh"
                            state.watts > 0.5f -> String.format(Locale.US, "实时 %.1f W", state.watts)
                            else -> "计算中"
                        }
                        val eta80 = state.liveCharge.eta80Text ?: if (state.level >= 80) "已达成" else "估算中"
                        val eta100 = state.liveCharge.eta100Text ?: if (state.level >= 100) "已充满" else "估算中"

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricItem("起始电量", "${state.liveCharge.startLevel}%", Modifier.weight(1f))
                            MetricItem("已充入", addedVal, Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricItem("预计 80%", eta80, Modifier.weight(1f))
                            MetricItem("预计充满", eta100, Modifier.weight(1f))
                        }
                    } else {
                        val last = state.lastFinishedCharge
                        val lastTimeTxt = if (last != null) {
                            val cal = Calendar.getInstance()
                            val todayY = cal.get(Calendar.YEAR)
                            val todayD = cal.get(Calendar.DAY_OF_YEAR)
                            cal.timeInMillis = last.startTime
                            if (cal.get(Calendar.YEAR) == todayY && cal.get(Calendar.DAY_OF_YEAR) == todayD) {
                                "今天 " + SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(last.startTime))
                            } else {
                                SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(last.startTime))
                            }
                        } else "暂无记录"
                        val lastDurTxt = last?.let { ChargeSession.formatDurationCompact(it.durationMs) } ?: "--"

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricItem("当前电量", "${state.level}%", Modifier.weight(1f))
                            MetricItem("电池容量", "${state.designCapacityMah} mAh", Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricItem("上次充电", lastTimeTxt, Modifier.weight(1f))
                            MetricItem("上次时长", lastDurTxt, Modifier.weight(1f))
                        }
                    }
                }
            }

            // 底部双胶囊极简操作栏（无全屏3D按钮）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isCharging) {
                    Box {
                        LiquidGlassPill(modifier = Modifier.clickable { showModeMenu = true }) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = plugLabel(state.liveCharge.plugType),
                                    color = Color(0xFF1C1F26),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Color(0xFF1C1F26),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false }
                        ) {
                            listOf("AC" to "有线充电", "WIRELESS" to "无线充电", "POWERBANK" to "充电宝", "USB" to "USB 充电").forEach { (code, lbl) ->
                                DropdownMenuItem(
                                    text = { Text(lbl) },
                                    trailingIcon = {
                                        if (state.liveCharge.plugType == code) {
                                            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = {
                                        showModeMenu = false
                                        onChangePlugMode(code)
                                    }
                                )
                            }
                        }
                    }
                } else {
                    LiquidGlassPill {
                        Text(
                            text = "插线自动弹出记录",
                            color = Color(0xFF4A4F5A),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                // 右侧黑曜石胶囊动作按钮
                Box(
                    modifier = Modifier
                        .shadow(8.dp, CircleShape, ambientColor = Color(0x300F1218), spotColor = Color(0x360F1218))
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF252933), Color(0xFF111318))
                            )
                        )
                        .border(0.8.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                        .clickable {
                            if (isCharging) onStopCharge() else onStartManualCharge()
                        }
                        .padding(horizontal = 18.dp, vertical = 8.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isCharging) "结束充电" else "手动计时",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("修改手机显示名称", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    placeholder = { Text("例如：我的手机") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameDevice(renameDraft)
                    showRenameDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onRenameDevice(null)
                        showRenameDialog = false
                    }) { Text("恢复默认") }
                    TextButton(onClick = { showRenameDialog = false }) { Text("取消") }
                }
            }
        )
    }

    if (showColorDialog) {
        AlertDialog(
            onDismissRequest = { showColorDialog = false },
            title = { Text("彩色壁纸与 3D 电池配色", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("选择首页全彩壁纸", color = Color(0xFF6B7280), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ColorWallpaperPreset.entries.forEach { wp ->
                            val isSel = state.wallpaperIndex == wp.index
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectWallpaper(wp.index) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.68f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isSel) 2.2.dp else 0.8.dp,
                                            color = if (isSel) Color(0xFF14171F) else Color(0x22000000),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                ) {
                                    Image(
                                        painter = painterResource(id = wp.drawableRes),
                                        contentDescription = wp.title,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(
                                    text = wp.title,
                                    color = if (isSel) Color(0xFF10131A) else Color(0xFF7B8290),
                                    fontSize = 9.5.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Text("3D 水晶电池液态配色", color = Color(0xFF6B7280), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    BatteryLiquidStyle.entries.forEach { style ->
                        val selected = state.liquidStyle == style
                        val dotCol = when (style) {
                            BatteryLiquidStyle.ICE_BLUE -> Color(0xFF1594D8)
                            BatteryLiquidStyle.RUBY_RED -> Color(0xFFD92638)
                            BatteryLiquidStyle.EMERALD -> Color(0xFF14A86B)
                            BatteryLiquidStyle.MERCURY -> Color(0xFF4A5260)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color(0xFF14161B) else Color(0xFFF2F4F8))
                                .clickable {
                                    onSelectLiquidStyle(style)
                                    showColorDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(dotCol)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = style.label,
                                color = if (selected) Color.White else Color(0xFF181B22),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showColorDialog = false }) { Text("完成") }
            }
        )
    }
}

@Composable
private fun MetricItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            color = Color(0xFF7D838F),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = value,
            color = Color(0xFF16181E),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun plugLabel(type: String?): String = when (type) {
    "WIRELESS" -> "无线充电"
    "POWERBANK" -> "充电宝"
    "USB" -> "USB 充电"
    else -> "有线充电"
}
