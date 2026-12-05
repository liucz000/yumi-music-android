package yumi.music.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import yumi.music.app.data.SourceOption
import yumi.music.app.design.GlassStyle
import yumi.music.app.design.liquidClickable
import yumi.music.app.design.yumiColors
import yumi.music.app.design.yumiPanel
import yumi.music.app.ui.components.Label
import yumi.music.app.ui.components.RoundIconButton
import yumi.music.app.ui.components.YumiPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    sources: List<SourceOption>,
    sourceIndex: Int,
    qualityLabels: List<String>,
    qualityIndex: Int,
    dark: Boolean,
    glass: Boolean,
    glassStyle: GlassStyle,
    wide: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onSource: (Int) -> Unit,
    onQuality: (Int) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleGlass: () -> Unit,
    onGlassStyle: (GlassStyle) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = yumiColors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = if (wide) 40.dp else 20.dp,
            end = if (wide) 40.dp else 20.dp,
            top = if (wide) 30.dp else 14.dp,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Label("Studio · 调音台")
                }
                RoundIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = "设置",
                    onClick = onOpenSettings,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "把声音\n调成你的。",
                style = if (wide) MaterialTheme.typography.displayMedium
                else MaterialTheme.typography.displaySmall,
                color = c.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "播放内核、五源聚合与本地数据完全沿用 1.x 后端，只重写了面前的这一层。",
                style = MaterialTheme.typography.bodySmall,
                color = c.textDim,
            )
            Spacer(Modifier.height(6.dp))
        }

        item {
            SettingCard(number = "01", title = "音源优先级", desc = "自动会轮询五家官方接口；指定音源时只在单源内搜索。") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sources.forEach { src ->
                        YumiPill(
                            text = src.label,
                            selected = src.index == sourceIndex,
                            onClick = { onSource(src.index) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = c.sage,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "当前：${sources.firstOrNull { it.index == sourceIndex }?.label ?: "自动"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textDim,
                    )
                }
            }
        }

        item {
            SettingCard(number = "02", title = "默认音质", desc = "取流失败时会自动按音质档位降级，再跨源匹配免费版本。") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    qualityLabels.forEachIndexed { index, label ->
                        YumiPill(
                            text = label,
                            selected = index == qualityIndex,
                            onClick = { onQuality(index) },
                        )
                    }
                }
            }
        }

        item {
            SettingCard(number = "03", title = "外观", desc = "Afterglow 深色与纸感浅色，两套排版共用同一套设计令牌。") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .yumiPanel(16.dp, solid = c.raised)
                        .liquidClickable(
                            onClick = onToggleTheme,
                            pressedScale = 0.975f,
                            glow = 0.06f,
                            radius = 16.dp,
                        )
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (dark) "余烬深色" else "纸感浅色",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.text,
                        )
                        Text(
                            text = "点击切换主题",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textFaint,
                        )
                    }
                    Box(
                        Modifier
                            .yumiPanel(50.dp, solid = c.surface)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = "切换",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.textDim,
                        )
                    }
                }
            }
        }

        item {
            SettingCard(
                number = "04",
                title = "液态玻璃",
                desc = "面板换成折射玻璃：色散描边、镜面高光、跟随封面流动的环境色。"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .yumiPanel(16.dp, solid = c.raised)
                        .liquidClickable(
                            onClick = onToggleGlass,
                            pressedScale = 0.975f,
                            glow = 0.06f,
                            radius = 16.dp,
                        )
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BlurOn,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (glass) "已开启 · Liquid Glass" else "未开启 · 实色面板",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.text,
                        )
                        Text(
                            text = if (glass) "封面颜色会透进面板" else "点击切换玻璃材质",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textFaint,
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (glass) c.accent.copy(alpha = 0.18f) else c.surface)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = if (glass) "关闭" else "开启",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (glass) c.accent else c.textDim,
                        )
                    }
                }
                if (glass) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassStyle.entries.forEach { option ->
                            val active = option == glassStyle
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (active) c.accent.copy(alpha = 0.15f) else Color.Transparent,
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (active) c.accent.copy(alpha = 0.45f) else c.hairline,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .liquidClickable(
                                        onClick = { onGlassStyle(option) },
                                        pressedScale = 0.95f,
                                        glow = 0.08f,
                                        radius = 14.dp,
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) c.accent else c.text,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = option.desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textFaint,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingCard(
                number = "05",
                title = "方控与按键",
                desc = "方向盘按键直控播放：选择车机协议，或现场记录原始键值。",
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .yumiPanel(16.dp, solid = c.raised)
                        .liquidClickable(
                            onClick = onOpenSettings,
                            pressedScale = 0.94f,
                            glow = 0.14f,
                            radius = 16.dp,
                        )
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c.accent.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DirectionsCar,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "打开设置页",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.text,
                        )
                        Text(
                            text = "方控协议 · 记录按键",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textFaint,
                        )
                    }
                    Text(
                        text = "进入",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textDim,
                    )
                }
            }
        }

        item {
            SettingCard(number = "06", title = "关于 YUMI 2.9", desc = "") {
                InfoRow("版本", "2.9.4 · Liquid Glass")
                InfoRow("最低系统", "Android 10（API 29）")
                InfoRow("界面", "Jetpack Compose · Material 3")
                InfoRow("后端", "SourceHub / MusicService 原样保留")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "音乐版权归各平台与版权方所有。本项目仅用于个人学习与技术研究，请支持正版音乐。",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textFaint,
                )
            }
        }
    }
}

@Composable
private fun SettingCard(
    number: String,
    title: String,
    desc: String,
    content: @Composable () -> Unit,
) {
    val c = yumiColors
    Column(
        Modifier
            .fillMaxWidth()
            .yumiPanel(24.dp, solid = c.surface.copy(alpha = 0.85f))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = c.accent,
                modifier = Modifier.padding(top = 3.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = c.text)
                if (desc.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = c.textDim)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun InfoRow(key: String, value: String) {
    val c = yumiColors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Text(key, style = MaterialTheme.typography.bodySmall, color = c.textFaint)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = c.textDim)
    }
}
