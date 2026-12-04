package yumi.music.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.drawWithCache
import kotlin.random.Random

/**
 * 氛围背景：暖炭底 + 两团极低饱和的光晕 + 手工颗粒。
 * 所有页面共用，保证「同一个房间」的空间感，而不是每页一张纯色卡片。
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    glow: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = yumiColors
    Box(modifier = modifier.background(c.background)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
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
                    val grain = grainPoints(size.width.toInt(), size.height.toInt())
                    onDrawBehind {
                        if (glow) {
                            drawRect(topGlow)
                            drawRect(bottomGlow)
                        }
                        drawGrain(grain, if (c.isDark) 0.035f else 0.05f)
                    }
                },
        ) { }
        content()
    }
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
fun Modifier.grainOverlay(alpha: Float = 0.05f): Modifier = this.drawWithCache {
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
