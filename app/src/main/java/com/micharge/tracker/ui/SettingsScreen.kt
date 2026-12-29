package com.micharge.tracker.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.micharge.tracker.R
import com.micharge.tracker.util.XiaomiPermissionHelper

@Composable
fun SettingsScreen(
    state: MiChargeSnapshot,
    onToggleAutoOpen: (Boolean) -> Unit,
    onToggleWakeLock: (Boolean) -> Unit,
    onToggleAntiFlicker: (Boolean) -> Unit,
    onToggleIgnoreShort: (Boolean) -> Unit,
    onSelectLiquidStyle: (BatteryLiquidStyle) -> Unit,
    onSelectWallpaper: (Int) -> Unit,
    onRestartService: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onMergeFragmented: () -> Unit,
    onExportChargeCsv: () -> Unit,
    onExportDrainCsv: () -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var showClearConfirm by remember { mutableStateOf(false) }

    val isXiaomi = remember { XiaomiPermissionHelper.isXiaomiDevice() }
    val hasOverlay = XiaomiPermissionHelper.hasOverlayPermission(context)
    val hasBatteryExemption = XiaomiPermissionHelper.isIgnoringBatteryOptimizations(context)
    val hasNotif = XiaomiPermissionHelper.hasNotificationPermission(context)

    Box(modifier = Modifier.fillMaxSize()) {
        AiryMangaTabBackground(wallpaperRes = R.drawable.bg_color_1)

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
                    text = "设置",
                    color = Color(0xFF10131A),
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "安卓插线自启守卫 · 彩色壁纸与液态外观 · 数据导出",
                    color = Color(0xFF6B7280),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 卡片 1：安卓「一插线自动打开」权限中心（自动适配小米与各品牌安卓）
            FrostedTabCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isXiaomi) "澎湃 OS 一插线自动打开" else "安卓一插线自动打开权限",
                                color = Color(0xFF11141C),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text("开启以下权限即可实现锁屏/桌面插线秒开", color = Color(0xFF7B8290), fontSize = 11.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (state.serviceRunning) Color(0xFFEAF7F0) else Color(0xFFFFEFEF))
                                .clickable { onRestartService() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (state.serviceRunning) "守卫运行中" else "点此启动守卫",
                                color = if (state.serviceRunning) Color(0xFF0E8A55) else Color(0xFFD1303E),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    PermissionRow(
                        title = "悬浮窗权限",
                        subtitle = "允许充电时从后台立即弹出晴充记",
                        granted = hasOverlay,
                        actionLabel = if (hasOverlay) "已开启" else "去开启",
                        onClick = { XiaomiPermissionHelper.openOverlaySettings(context) }
                    )
                    HairlineDivider()
                    PermissionRow(
                        title = if (isXiaomi) "后台弹出界面 & 锁屏显示" else "应用权限管理（后台弹窗/锁屏显示）",
                        subtitle = if (isXiaomi) "小米「其他权限」页内勾选这两项" else "在系统应用详情中允许后台弹出界面与锁屏显示",
                        granted = null,
                        actionLabel = "去核对",
                        onClick = {
                            if (isXiaomi) XiaomiPermissionHelper.openXiaomiBackgroundPopupSettings(context)
                            else XiaomiPermissionHelper.openAppDetails(context)
                        }
                    )
                    HairlineDivider()
                    PermissionRow(
                        title = "应用自启动 / 后台保活",
                        subtitle = "手机重启后自动恢复后台充电监听",
                        granted = null,
                        actionLabel = "去开启",
                        onClick = {
                            if (isXiaomi) XiaomiPermissionHelper.openXiaomiAutoStartSettings(context)
                            else XiaomiPermissionHelper.openAppDetails(context)
                        }
                    )
                    HairlineDivider()
                    PermissionRow(
                        title = "电池优化设为「无限制」",
                        subtitle = "防止系统省电清理中断充电计时",
                        granted = hasBatteryExemption,
                        actionLabel = if (hasBatteryExemption) "已无限制" else "去设置",
                        onClick = { XiaomiPermissionHelper.openBatteryOptimizationSettings(context) }
                    )
                    HairlineDivider()
                    PermissionRow(
                        title = "常驻监听通知权限",
                        subtitle = "保持前台服务保活与充电状态提醒",
                        granted = hasNotif,
                        actionLabel = if (hasNotif) "已允许" else "去授权",
                        onClick = onRequestNotificationPermission
                    )
                }
            }

            // 卡片 2：充电自动化与防抖开关
            FrostedTabCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("自动记录与防误触", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))

                    SettingSwitchRow(
                        title = "插上充电线自动打开晴充记",
                        subtitle = "监测到通电立即拉起概况充电界面",
                        checked = state.autoOpenEnabled,
                        onCheckedChange = onToggleAutoOpen
                    )
                    HairlineDivider()
                    SettingSwitchRow(
                        title = "锁屏状态下亮屏弹出",
                        subtitle = "熄屏插线时自动点亮屏幕展示 3D 电池",
                        checked = state.wakeOnLockEnabled,
                        onCheckedChange = onToggleWakeLock
                    )
                    HairlineDivider()
                    SettingSwitchRow(
                        title = "90 秒短断连防抖自动续接",
                        subtitle = "快充握手或线材微松时自动合并为同一条记录",
                        checked = state.antiFlickerEnabled,
                        onCheckedChange = onToggleAntiFlicker
                    )
                    HairlineDivider()
                    SettingSwitchRow(
                        title = "忽略 5 秒内短插误触",
                        subtitle = "插拔不足 5 秒不写入历史记录",
                        checked = state.ignoreShortEnabled,
                        onCheckedChange = onToggleIgnoreShort
                    )
                }
            }

            // 卡片 3：4 张全彩壁纸选择 + 3D 电池液态配色 & 碎片合并
            FrostedTabCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("首页全彩动漫壁纸", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ColorWallpaperPreset.entries.forEach { wp ->
                            val selected = state.wallpaperIndex == wp.index
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectWallpaper(wp.index) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.70f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (selected) 2.4.dp else 0.8.dp,
                                            color = if (selected) Color(0xFF14171F) else Color(0x20000000),
                                            shape = RoundedCornerShape(12.dp)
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
                                    color = if (selected) Color(0xFF10131A) else Color(0xFF7B8290),
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    HairlineDivider()

                    Text("3D 水晶电池液态配色", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BatteryLiquidStyle.entries.forEach { style ->
                            val selected = state.liquidStyle == style
                            val dot = when (style) {
                                BatteryLiquidStyle.ICE_BLUE -> Color(0xFF1594D8)
                                BatteryLiquidStyle.RUBY_RED -> Color(0xFFD92638)
                                BatteryLiquidStyle.EMERALD -> Color(0xFF14A86B)
                                BatteryLiquidStyle.MERCURY -> Color(0xFF4A5260)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (selected) Color(0xFF14171F) else Color(0xFFF3F5FA))
                                    .clickable { onSelectLiquidStyle(style) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(dot)
                                        .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                )
                                Text(
                                    text = style.label.take(2),
                                    color = if (selected) Color.White else Color(0xFF282D38),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    HairlineDivider()

                    ActionRow(
                        title = "一键合并历史短断连碎片记录",
                        subtitle = "自动将间隔 ≤ 90 秒的相邻充电段合并整理",
                        onClick = onMergeFragmented
                    )
                }
            }

            // 卡片 4：数据导出与清理
            FrostedTabCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("本地数据管理", color = Color(0xFF11141C), fontSize = 14.sp, fontWeight = FontWeight.Bold)

                    ActionRow(
                        title = "导出全部充电记录 (CSV)",
                        subtitle = "生成 Excel / 表格可直接打开的完整账单文件",
                        onClick = onExportChargeCsv
                    )
                    HairlineDivider()
                    ActionRow(
                        title = "导出全部掉电记录 (CSV)",
                        subtitle = "导出每段离电时长、耗电速率与夜间待机数据",
                        onClick = onExportDrainCsv
                    )
                    HairlineDivider()
                    ActionRow(
                        title = "清空历史充电记录",
                        subtitle = "仅清空已完成的历史数据，不影响正在进行的充电",
                        titleColor = Color(0xFFD1303E),
                        onClick = { showClearConfirm = true }
                    )
                }
            }

            Text(
                text = "晴充记 v2.0.1 · 100% 本地离线运行 · 不上传任何隐私数据",
                color = Color(0xFF8A91A0),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp)
            )
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空全部历史充电记录？", fontWeight = FontWeight.Bold) },
            text = { Text("清空后无法恢复，建议先导出 CSV 备份。") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    showClearConfirm = false
                }) { Text("确认清空", color = Color(0xFFD1303E)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean?,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color(0xFF161922), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF7B8290), fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        val bg = when (granted) {
            true -> Color(0xFFEAF7F0)
            false -> Color(0xFF14171F)
            null -> Color(0xFFEEF1F6)
        }
        val fg = when (granted) {
            true -> Color(0xFF0E8A55)
            false -> Color.White
            null -> Color(0xFF282D38)
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(bg)
                .padding(horizontal = 11.dp, vertical = 5.dp)
        ) {
            Text(actionLabel, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color(0xFF161922), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF7B8290), fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF14171F),
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFD5DAE4),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    titleColor: Color = Color(0xFF161922),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF7B8290), fontSize = 11.sp)
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = Color(0xFF9AA1AE),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun HairlineDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.8.dp)
            .background(Color.Black.copy(alpha = 0.06f))
    )
}
