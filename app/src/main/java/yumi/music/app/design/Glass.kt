package yumi.music.app.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/**
 * 液态玻璃主题（Liquid Glass）。
 *
 * 与普通「半透明白卡片」的区别在四件事，缺一件就会退回塑料感：
 * 1. **厚度**：外侧 1px 亮边 + 内侧 1px 暗边，下缘再加一层内阴影，玻璃才有实体厚度；
 * 2. **折射**：上缘偏冷、下缘偏暖的色散描边（各 3% 不透明度），模拟白光穿过玻璃的分离；
 * 3. **镜面**：左上角一团柔和的高光 + 顶部一条窄亮带，方向恒定，全应用共享同一束光；
 * 4. **环境色**：面板从封面 / 强调色里吸一点颜色，玻璃后面才有「景」，不是纯灰片。
 *
 * 真背景模糊依赖 Android 12（API 31）的 RenderEffect，由 [AmbientBackdrop] 承担；
 * Android 10/11 上退化为更浓的环境色晕染，观感接近但更省电。
 */

val LocalGlassEnabled = staticCompositionLocalOf { false }

/** 玻璃的两档质感：通透（清玻璃，强镜面/色散）与磨砂（雾面，重填充/颗粒）。 */
enum class GlassStyle(val label: String, val desc: String) {
    Frosted("磨砂", "雾面玻璃，重填充 + 密颗粒，车机强光下更耐看"),
    Clear("通透", "清玻璃，弱填充 + 强镜面与色散，更接近 iOS 26"),
}

val LocalGlassStyle = staticCompositionLocalOf { GlassStyle.Frosted }

/**
 * 把封面字符串转成玻璃的环境色：同一首歌永远得到同一个色相，
 * 切歌时面板颜色跟着换，玻璃后面始终「有景」。
 */
fun seedTint(seed: String?, dark: Boolean): Color {
    if (seed.isNullOrBlank()) return Color.Transparent
    var h = 0
    for (ch in seed) h = h * 31 + ch.code
    val hue = (kotlin.math.abs(h) % 360).toFloat()
    return Color.hsv(
        hue = hue,
        saturation = if (dark) 0.55f else 0.45f,
        value = if (dark) 0.85f else 0.95f,
    ).copy(alpha = if (dark) 0.6f else 0.7f)
}

/** 玻璃面板的基础绘制：调用前已按圆角裁切，这里只负责材质。 */
private fun DrawScope.drawLiquidGlass(
    dark: Boolean,
    radius: Float,
    strength: Float,
    tint: Color,
    style: GlassStyle,
) {
    val clear = style == GlassStyle.Clear
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val corner = CornerRadius(radius, radius)

    // 1) 底：上亮下暗的极淡渐变，制造「玻璃被光穿过」的透明层
    val base = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(
                alpha = (if (dark) (if (clear) 0.085f else 0.16f) else (if (clear) 0.40f else 0.68f)) * strength,
            ),
            Color.White.copy(
                alpha = (if (dark) (if (clear) 0.025f else 0.06f) else (if (clear) 0.14f else 0.30f)) * strength,
            ),
        ),
        start = Offset(0f, 0f),
        end = Offset(w * 0.7f, h),
    )
    drawRoundRect(base, cornerRadius = corner)

    // 下缘压暗：玻璃厚度的暗侧
    val innerShadow = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            Color.Black.copy(alpha = (if (dark) (if (clear) 0.14f else 0.24f) else 0.08f) * strength),
        ),
        startY = h * 0.58f,
        endY = h,
    )
    drawRoundRect(innerShadow, cornerRadius = corner)

    // 2) 环境色：从右上渗进来的封面 / 强调色
    if (tint.alpha > 0f) {
        val env = Brush.radialGradient(
            colors = listOf(
                tint.copy(alpha = 0.26f * strength),
                tint.copy(alpha = 0.05f * strength),
                Color.Transparent,
            ),
            center = Offset(w * 0.86f, -h * 0.18f),
            radius = maxOf(w, h) * 0.9f,
        )
        drawRoundRect(env, cornerRadius = corner)
        val envBottom = Brush.radialGradient(
            colors = listOf(
                tint.copy(alpha = 0.12f * strength),
                Color.Transparent,
            ),
            center = Offset(w * 0.08f, h * 1.06f),
            radius = maxOf(w, h) * 0.75f,
        )
        drawRoundRect(envBottom, cornerRadius = corner)
    }

    // 3) 镜面：左上角柔光团
    val specular = Brush.radialGradient(
        colors = listOf(
            Color.White.copy(alpha = (if (dark) (if (clear) 0.28f else 0.18f) else (if (clear) 0.62f else 0.50f)) * strength),
            Color.White.copy(alpha = (if (dark) 0.05f else 0.14f) * strength),
            Color.Transparent,
        ),
        center = Offset(w * 0.10f, h * 0.02f),
        radius = maxOf(w, h) * 0.62f,
    )
    drawRoundRect(specular, cornerRadius = corner)

    // 顶部窄亮带（贴在圆角内侧，像玻璃边缘被灯管扫到）
    val topBandHeight = (h * 0.16f).coerceIn(1f, 26f)
    val topBand = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = (if (dark) (if (clear) 0.22f else 0.14f) else (if (clear) 0.50f else 0.38f)) * strength),
            Color.Transparent,
        ),
        startY = 0f,
        endY = topBandHeight,
    )
    drawRoundRect(topBand, cornerRadius = corner)

    // 4) 色散：上缘偏冷、下缘偏暖
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF7CE7FF).copy(alpha = (if (clear) 0.16f else 0.06f) * strength),
                Color.Transparent,
                Color(0xFFFFC7A8).copy(alpha = (if (clear) 0.13f else 0.05f) * strength),
            ),
        ),
        cornerRadius = corner,
        style = Stroke(1.2f),
    )

    // 5) 厚度：外亮边 + 内暗边
    val outerEdge = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = (if (dark) 0.55f else 0.92f) * strength),
            Color.White.copy(alpha = (if (dark) 0.12f else 0.35f) * strength),
            Color.White.copy(alpha = (if (dark) 0.30f else 0.62f) * strength),
        ),
        start = Offset(0f, 0f),
        end = Offset(w, h),
    )
    drawRoundRect(outerEdge, cornerRadius = corner, style = Stroke(1.dp.toPx()))

    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (if (dark) 0.22f else 0.45f) * strength),
                Color.Transparent,
                Color.Black.copy(alpha = (if (dark) 0.18f else 0.06f) * strength),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
        topLeft = Offset(1f, 1f),
        size = Size((w - 2f).coerceAtLeast(1f), (h - 2f).coerceAtLeast(1f)),
        cornerRadius = CornerRadius((radius - 1f).coerceAtLeast(0f)),
        style = Stroke(1.dp.toPx()),
    )
}

/**
 * 玻璃材质修饰符。会自动按 [radius] 裁切，直接套在容器上即可。
 *
 * @param tint 环境色，通常传封面主色或强调色；不传则是中性玻璃。
 */
fun Modifier.liquidGlass(
    dark: Boolean,
    radius: Dp = 22.dp,
    strength: Float = 1f,
    tint: Color = Color.Transparent,
): Modifier = composed {
    val style = LocalGlassStyle.current
    val clear = style == GlassStyle.Clear
    this
        .clip(RoundedCornerShape(radius))
        .drawWithCache {
            val r = radius.toPx()
            // 磨砂颗粒：通透档也留一点，但更稀更淡，避免变成纯塑料光面
            val rnd = Random(11)
            val divisor = if (clear) 9000f else 3200f
            val maxCount = if (clear) 260 else 700
            val count = ((size.width * size.height) / divisor).toInt().coerceIn(40, maxCount)
            val frost = List(count) {
                Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
            }
            onDrawBehind {
                drawLiquidGlass(dark, r, strength, tint, style)
                val dot = Color.White.copy(
                    alpha = (if (dark) 0.030f else 0.045f) * (if (clear) 0.5f else 1f),
                )
                frost.forEach { drawCircle(dot, radius = 0.8f, center = it) }
            }
        }
}

/**
 * 面板的统一入口：玻璃开着就是液态玻璃，关着就是原来那块实色面板。
 * 页面里凡是「一张卡片 / 一条工具栏 / 一块底栏」都应该走这里，两套主题才不会割裂。
 */
fun Modifier.yumiPanel(
    radius: Dp,
    strength: Float = 1f,
    tint: Color = Color.Transparent,
    solid: Color? = null,
): Modifier = composed {
    val glass = LocalGlassEnabled.current
    val c = yumiColors
    if (glass) {
        Modifier.liquidGlass(c.isDark, radius, strength, tint)
    } else {
        Modifier
            .clip(RoundedCornerShape(radius))
            .background(solid ?: c.raised)
    }
}

/**
 * 玻璃 + 弹簧点击的手感组合：按下内缩、表面泛白，松开回弹。
 * 页面里的玻璃按钮 / 卡片直接用它，就不需要再单独写 clickable。
 */
@Composable
fun Modifier.glassClickable(
    onClick: () -> Unit,
    radius: Dp,
    tint: Color = Color.Transparent,
    strength: Float = 1f,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val c = yumiColors
    val source = rememberPressSource()
    Modifier
        .liquidGlass(c.isDark, radius, strength, tint)
        .pressScale(
            source = source,
            pressedScale = pressedScale,
            glow = if (c.isDark) 0.12f else 0.20f,
            radius = radius,
        )
        .liquidTouchGlow(
            glow = if (c.isDark) 0.14f else 0.22f,
            radius = radius * 1.6f,
        )
        .clickable(
            interactionSource = source,
            indication = null,
            onClick = onClick,
        )
}

/**
 * 流动光带：一条很淡的斜向高光缓慢扫过面板，只有玻璃模式时才绘制。
 * 周期偏长（7.2s）且透明度低，避免变成廉价的「闪光贴纸」。
 */
@Composable
fun LiquidSheen(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    strength: Float = 1f,
) {
    if (!LocalGlassEnabled.current) return
    if (LocalGlassStyle.current != GlassStyle.Clear) return
    val c = yumiColors
    val transition = rememberInfiniteTransition(label = "liquid-sheen")
    val progress by transition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "liquid-sheen-progress",
    )
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .drawWithContent {
                drawContent()
                if (size.width <= 0f || size.height <= 0f) return@drawWithContent
                val bandWidth = size.width * 0.42f
                val x = progress * (size.width + bandWidth) - bandWidth
                val brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = (if (c.isDark) 0.10f else 0.30f) * strength),
                        Color.Transparent,
                    ),
                    start = Offset(x, -size.height * 0.2f),
                    end = Offset(x + bandWidth, size.height * 1.2f),
                )
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = size.height,
                            cornerRadius = CornerRadius(radius.toPx(), radius.toPx()),
                        ),
                    )
                }
                clipPath(path) { drawRect(brush) }
            },
    )
}

/**
 * 玻璃容器：把「裁切 + 材质 + 可选光带」打包，页面里直接包内容。
 */
@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    strength: Float = 1f,
    tint: Color = Color.Transparent,
    animated: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = yumiColors
    Box(
        modifier
            .clip(RoundedCornerShape(radius))
            .then(
                if (LocalGlassEnabled.current) {
                    Modifier.liquidGlass(c.isDark, radius, strength, tint)
                } else {
                    Modifier.background(c.raised)
                },
            ),
    ) {
        if (animated) LiquidSheen(Modifier.fillMaxSize(), radius, strength)
        content()
    }
}
