package yumi.music.app.design

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 触感动效（Motion）。
 *
 * 液态玻璃是「材质」，这里是「手感」：按下时整个控件轻微内缩 + 玻璃表面泛白，
 * 松开用弹簧回弹（阻尼 0.62，带一点点过冲），而不是 Material 的水波纹。
 * 波浪扩散和玻璃材质放在一起会很塑料，所以全局关掉 indication。
 *
 * 系统设置「动画时长 0」（开发者选项 / 无障碍）时自动退化为无动画，
 * `animator_duration_scale == 0` 会直接返回静态状态。
 */

val YumiBouncy = spring<Float>(dampingRatio = 0.62f, stiffness = 420f)
val YumiGentle = spring<Float>(dampingRatio = 0.86f, stiffness = 260f)
val YumiSnap = spring<Float>(dampingRatio = 0.9f, stiffness = 700f)

/** 系统是否关闭了动画。 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun rememberPressSource(): MutableInteractionSource = remember { MutableInteractionSource() }

/**
 * 按下时：70ms 快速内缩 8% + 下沉 1.2dp，玻璃边缘亮起、中心透白、斜向扫光；
 * 松开时：低阻尼弹簧回弹并过冲到 1.03–1.04，形成明显的“弹回来”。
 * 纯视觉动效，不依赖震动。
 *
 * @param glow 按下时叠加的白色高光浓度；实色控件传 0.05 左右，玻璃面板 0.10–0.14。
 * @param radius 高光圆角，和控件本身的圆角保持一致。
 */
@Composable
fun Modifier.pressScale(
    source: MutableInteractionSource,
    pressedScale: Float = 0.965f,
    glow: Float = 0f,
    radius: Dp = 22.dp,
): Modifier {
    val reduce = rememberReduceMotion()
    val c = yumiColors
    val pressed by source.collectIsPressedAsState()
    // 浅色主题下白色泛光会看不见，改用深色墨晕；深色主题继续用白光
    val highlight = if (c.isDark) Color.White else c.text
    // 按下去至少要看得见：默认控件 8% 内缩，原本更浅的调用点也统一拉到这个深度
    val effectiveScale = if (pressedScale > 0.92f) 0.92f else pressedScale
    val effectiveGlow = if (glow > 0f) maxOf(glow, 0.14f) else 0f
    val scale = remember { Animatable(1f) }
    val press = remember { Animatable(0f) }
    // 从手指落点扩散的主题色液体，模仿控制中心磁贴被点亮的方式
    val fill = remember { Animatable(0f) }
    // 果冻挤压：按下变宽变矮，松手回弹时反向拉伸
    val squash = remember { Animatable(0f) }
    // 按下时的下沉，松手用弹簧把它弹回去
    val lift = remember { Animatable(0f) }
    // 松手后从指尖荡开的一圈光波
    val wave = remember { Animatable(1f) }
    var pressPoint by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                pressPoint = interaction.pressPosition
            }
        }
    }

    LaunchedEffect(pressed) {
        if (reduce) {
            scale.snapTo(1f)
            fill.snapTo(0f)
            squash.snapTo(0f)
            lift.snapTo(0f)
            wave.snapTo(1f)
            return@LaunchedEffect
        }
        if (pressed) {
            // 手指一落就压到底，短按也不会只缩一半；松开再弹回来
            scale.snapTo(effectiveScale)
        } else {
            // 低阻尼才会过冲：0.92 → 1.04 → 1.00，肉眼能看到弹一下
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.28f, stiffness = 520f),
            )
        }
    }

    LaunchedEffect(pressed) {
        if (reduce) {
            fill.snapTo(0f)
            return@LaunchedEffect
        }
        if (pressed) {
            fill.snapTo(0f)
            fill.animateTo(1f, tween(190, easing = FastOutSlowInEasing))
            squash.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 680f))
            lift.animateTo(1f, spring(dampingRatio = 0.40f, stiffness = 640f))
            wave.snapTo(1f)
        } else {
            fill.animateTo(0f, tween(360, easing = LinearOutSlowInEasing))
            squash.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = 320f))
            lift.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = 340f))
            wave.snapTo(0f)
            wave.animateTo(1f, tween(380, easing = LinearOutSlowInEasing))
        }
    }

    LaunchedEffect(pressed) {
        if (reduce) {
            press.snapTo(0f)
            return@LaunchedEffect
        }
        if (pressed) {
            press.snapTo(1f)
        } else {
            press.animateTo(0f, tween(280, easing = LinearOutSlowInEasing))
        }
    }

    return this
        .graphicsLayer {
            val sq = squash.value
            scaleX = scale.value * (1f + 0.03f * sq)
            scaleY = scale.value * (1f - 0.04f * sq)
            translationY = lift.value * 2.2.dp.toPx() + sq * 1.2.dp.toPx()
            rotationZ = -0.7f * sq
        }
        .drawWithContent {
            val f = fill.value
            val corner = CornerRadius(radius.toPx(), radius.toPx())
            if (f > 0.001f) {
                // 主题色铺满整块，透明度随按压推进
                drawRoundRect(
                    color = c.accent.copy(alpha = 0.50f * f),
                    cornerRadius = corner,
                )
                // 从手指位置向外扩散的亮色液体
                val origin = pressPoint ?: center
                val liquidRadius = size.maxDimension * (0.18f + 0.9f * f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to c.accent.copy(alpha = 0.80f * f),
                        0.55f to c.accent.copy(alpha = 0.45f * f),
                        1f to Color.Transparent,
                        center = origin,
                        radius = liquidRadius,
                    ),
                    radius = liquidRadius,
                    center = origin,
                )
                // 液体前沿的高亮圈，让扩散有明确的“推进边缘”
                drawCircle(
                    color = Color.White.copy(alpha = 0.32f * f),
                    radius = liquidRadius,
                    center = origin,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            drawContent()
            // 松手后的一圈光波
            val w = wave.value
            if (w < 0.999f) {
                val waveRadius = size.maxDimension * (0.22f + 0.85f * w)
                drawCircle(
                    color = c.accent.copy(alpha = (1f - w) * 0.55f),
                    radius = waveRadius,
                    center = pressPoint ?: center,
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }
            val p = press.value
            if (p > 0.001f) {
                // 边缘玻璃被点亮：中心透明，四周泛白
                drawRoundRect(
                    brush = Brush.radialGradient(
                        0f to Color.Transparent,
                        0.62f to Color.Transparent,
                        1f to highlight.copy(alpha = (if (c.isDark) 0.34f else 0.24f) * p),
                        center = center,
                        radius = size.maxDimension * 0.72f,
                    ),
                    cornerRadius = corner,
                )
                // 整块轻微透白
                drawRoundRect(
                    color = highlight.copy(
                        alpha = effectiveGlow * (if (c.isDark) 0.85f else 0.55f) * p *
                            (1f - 0.55f * f),
                    ),
                    cornerRadius = corner,
                )
                // 左上斜向扫光
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(
                            highlight.copy(alpha = 0.20f * p),
                            Color.Transparent,
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width * 0.9f, size.height * 0.95f),
                    ),
                    cornerRadius = corner,
                )
                // 外沿高光边
                drawRoundRect(
                    color = (if (c.isDark) highlight else c.accent).copy(
                        alpha = (effectiveGlow * 2.4f).coerceAtMost(0.56f) * p,
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }
        }
}

/** 带弹簧反馈的点击，无 Material 涟漪，更接近 iOS / 原生车机的手感。 */
@Composable
fun Modifier.liquidClickable(
    onClick: () -> Unit,
    source: MutableInteractionSource = rememberPressSource(),
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    glow: Float = 0.06f,
    radius: Dp = 22.dp,
): Modifier = this
    .pressScale(source, if (enabled) pressedScale else 1f, if (enabled) glow else 0f, radius)
    .clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        onClick = onClick,
    )

/** 既能点又能长按的入口（如歌曲行）用这个，长按弹操作面板。 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Modifier.liquidLongClickable(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    source: MutableInteractionSource = rememberPressSource(),
    pressedScale: Float = 0.97f,
    glow: Float = 0.06f,
    radius: Dp = 18.dp,
): Modifier = this
    .pressScale(source, pressedScale, glow, radius)
    .combinedClickable(
        interactionSource = source,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick,
    )
