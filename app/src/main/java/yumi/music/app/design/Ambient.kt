package yumi.music.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.random.Random

/**
 * 氛围背景：暖炭底 + 两团极低饱和的光晕 + 手工颗粒。
 * 所有页面共用，保证「同一个房间」的空间感，而不是每页一张纯色卡片。
 *
 * 液态玻璃模式（[LocalGlassEnabled]）下切换成「被磨砂的景」：
 * 三到四团更大的环境色光晕（强调色 / 余烬色 / 当前封面的色相），
 * 再整体做一次 RenderEffect 虚化，玻璃面板透出来的颜色才有层次。
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    glow: Boolean = true,
    coverSeed: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = yumiColors
    val glass = LocalGlassEnabled.current
    val style = LocalGlassStyle.current
    Box(modifier = modifier.background(c.background)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .let {
                    if (glass) {
                        // 通透档只做轻虚化，保留封面色块；磨砂档压到雾面
                        if (style == GlassStyle.Clear) it.blur(10.dp) else it.blur(26.dp)
                    } else {
                        it
                    }
                }
                .drawWithCache {
                    val seedColor = coverSeed
                        ?.takeIf { it.isNotBlank() }
                        ?.let { Color.hsv(hueOf(it), if (c.isDark) 0.52f else 0.42f, if (c.isDark) 0.72f else 0.92f) }
                        ?: c.accent

                    val topGlow = Brush.radialGradient(
                        colors = listOf(
                            c.accent.copy(alpha = if (c.isDark) 0.13f else 0.22f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.86f, size.height * 0.02f),
                        radius = size.minDimension * 1.05f,
                    )
                    val bottomGlow = Brush.radialGradient(
                        colors = listOf(
                            c.ember.copy(alpha = if (c.isDark) 0.10f else 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.04f, size.height * 0.96f),
                        radius = size.minDimension * 0.95f,
                    )

                    // 玻璃模式：更大、更饱和、位置更靠中间的几团环境光
                    val glassTop = Brush.radialGradient(
                        colors = listOf(
                            seedColor.copy(alpha = if (c.isDark) 0.34f else 0.42f),
                            seedColor.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.08f),
                        radius = size.minDimension * 1.15f,
                    )
                    val glassBottom = Brush.radialGradient(
                        colors = listOf(
                            c.ember.copy(alpha = if (c.isDark) 0.28f else 0.30f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.92f),
                        radius = size.minDimension * 1.0f,
                    )
                    val glassMid = Brush.radialGradient(
                        colors = listOf(
                            c.accent.copy(alpha = if (c.isDark) 0.16f else 0.20f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.28f, size.height * 0.42f),
                        radius = size.minDimension * 0.75f,
                    )

                    val grain = grainPoints(size.width.toInt(), size.height.toInt())
                    onDrawBehind {
                        if (glass) {
                            if (glow) {
                                drawRect(glassTop)
                                drawRect(glassBottom)
                                drawRect(glassMid)
                            }
                            drawGrain(grain, if (c.isDark) 0.018f else 0.025f)
                        } else {
                            if (glow) {
                                drawRect(topGlow)
                                drawRect(bottomGlow)
                            }
                            drawGrain(grain, if (c.isDark) 0.035f else 0.05f)
                        }
                    }
                },
        ) { }
        content()
    }
}

/** 用稳定哈希把封面字符串转成 0–360 的色相，同一首歌永远是同一个颜色。 */
private fun hueOf(seed: String): Float {
    var h = 0
    for (ch in seed) h = h * 31 + ch.code
    return (abs(h) % 360).toFloat()
}

private fun grainPoints(w: Int, h: Int): List<Offset> {
    if (w <= 0 || h <= 0) return emptyList()
    val rnd = Random(29)
    val count = ((w * h) / 5200).coerceIn(180, 1100)
    return List(count) {
        Offset(rnd.nextFloat() * w, rnd.nextFloat() * h)
    }
}

private fun DrawScope.drawGrain(points: List<Offset>, alpha: Float) {
    val ink = Color.White.copy(alpha = alpha)
    points.forEach { p ->
        drawCircle(ink, radius = 0.9f, center = p)
    }
}

/** 在封面之上叠一层细颗粒，避免大色块显得像塑料。 */
fun Modifier.grainOverlay(alpha: Float = 0.05f): Modifier = drawWithCache {
    val rnd = Random(7)
    val pts = List(((size.width * size.height) / 4200).toInt().coerceIn(120, 900)) {
        Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
    }
    onDrawBehind {
        val color = Color.White.copy(alpha = alpha)
        pts.forEach { drawCircle(color, 0.8f, it) }
    }
}

/** 自适应外壳用：暗色状态栏图标切换。 */
fun Color.isLightSurface(): Boolean = luminance() > 0.55f
