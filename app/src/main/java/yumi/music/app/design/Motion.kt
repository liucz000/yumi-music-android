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
import kotlinx.coroutines.delay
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
    fillEnabled: Boolean = true,
): Modifier {
    val reduce = rememberReduceMotion()
    val c = yumiColors
    val pressed by source.collectIsPressedAsState()
    // 按下去至少要看得见：普通按钮 8% 内缩；会随列表滚动的大行只做很浅的反馈
    val effectiveScale = if (fillEnabled && pressedScale > 0.92f) 0.92f else pressedScale
    val effectiveGlow = if (glow <= 0f) 0f else if (fillEnabled) maxOf(glow, 0.14f) else glow
    val scale = remember { Animatable(1f) }
    val press = remember { Animatable(0f) }
    // 从手指落点扩散的主题色液体，模仿控制中心磁贴被点亮的方式
    val fill = remember { Animatable(0f) }
    // 果冻挤压：按下变宽变矮，松手回弹时反向拉伸
    val squash = remember { Animatable(0f) }
    // 按下时的下沉，松手用弹簧把它弹回去
    val lift = remember { Animatable(0f) }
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
            return@LaunchedEffect
        }
        if (pressed) {
            // 先等 40ms：如果是滑动列表，press 会在滑动开始时取消，避免整屏卡片随手指闪
            delay(55)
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
            delay(55)
            if (fillEnabled) {
                fill.snapTo(0f)
                fill.animateTo(1f, tween(170, easing = FastOutSlowInEasing))
            }
            squash.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 680f))
            lift.animateTo(1f, spring(dampingRatio = 0.40f, stiffness = 640f))
        } else {
            if (fillEnabled) fill.animateTo(0f, tween(300, easing = LinearOutSlowInEasing))
            squash.animateTo(0f, spring(dampingRatio = 0.24f, stiffness = 360f))
            lift.animateTo(0f, spring(dampingRatio = 0.24f, stiffness = 380f))
        }
    }

    LaunchedEffect(pressed) {
        if (reduce) {
            press.snapTo(0f)
            return@LaunchedEffect
        }
        if (pressed) {
            // 边缘光也要等，否则滑动列表时卡片边缘先亮一下再被取消
            delay(55)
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
        }
        .drawWithContent {
            val f = fill.value
            val corner = CornerRadius(radius.toPx(), radius.toPx())
            if (f > 0.001f) {
                // 主题色铺满整块，透明度随按压推进
                drawRoundRect(
                    color = c.accent.copy(alpha = 0.16f * f),
                    cornerRadius = corner,
                )
                // 从手指位置向外扩散的亮色液体
                val origin = pressPoint ?: center
                val liquidRadius = size.maxDimension * (0.18f + 0.9f * f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to c.accent.copy(alpha = 0.32f * f),
                        0.55f to c.accent.copy(alpha = 0.18f * f),
                        1f to Color.Transparent,
                        center = origin,
                        radius = liquidRadius,
                    ),
                    radius = liquidRadius,
                    center = origin,
                )
            }
            drawContent()
            val p = press.value
            if (p > 0.001f) {
                // 只在边缘点一圈主题色光，不做整块泛白，避免点一下闪一片
                drawRoundRect(
                    brush = Brush.radialGradient(
                        0f to Color.Transparent,
                        0.66f to Color.Transparent,
                        1f to c.accent.copy(alpha = 0.30f * p),
                        center = center,
                        radius = size.maxDimension * 0.72f,
                    ),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = c.accent.copy(
                        alpha = (effectiveGlow * 2.2f).coerceAtMost(0.38f) * p,
                    ),
                    cornerRadius = corner,
                    style = Stroke(width = 1.2.dp.toPx()),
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
    .pressScale(source, if (enabled) pressedScale else 1f, if (enabled) glow else 0f, radius, fillEnabled = true)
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
    glow: Float = 0.04f,
    radius: Dp = 18.dp,
): Modifier = this
    // 列表行会跟着滚动，不能铺主题色，否则一滑就整屏闪；只留 3% 内缩
    .pressScale(source, pressedScale, glow, radius, fillEnabled = false)
    .combinedClickable(
        interactionSource = source,
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick,
    )
