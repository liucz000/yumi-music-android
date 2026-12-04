package yumi.music.app.design

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp

/**
 * 真·折射玻璃的共享背景。
 *
 * 只把 [AmbientBackdrop] 里那层「景」（虚化封面 + 遮罩）录进 GraphicsLayer，
 * 面板绘制时把这块景按自己的位置平移进来，交给 AGSL 的圆角矩形折射着色器采样，
 * 于是面板边缘会像 iOS 26 那样把背后的封面掰弯、带一点色散——而不是再盖一层半透明白。
 *
 * 着色器思路参考 Kyant0/AndroidLiquidGlass（Apache-2.0），按本项目 Compose 1.7 重写为最小实现。
 * RuntimeShader 需要 Android 13（API 33）；低版本自动退回 [drawLiquidGlass] 的纯绘制方案。
 */
class GlassBackdrop internal constructor() {
    var layer: GraphicsLayer? = null
    var coordinates: LayoutCoordinates? = null
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/**
 * 背景录制：把挂载的这个 Box 的内容录进 layer，再原样画到屏幕上。
 * 面板只是「读」这个 layer，不会造成递归采样。
 */
fun Modifier.glassBackdropSource(backdrop: GlassBackdrop): Modifier = composed {
    val layer = rememberGraphicsLayer()
    backdrop.layer = layer
    this
        .onGloballyPositioned { backdrop.coordinates = it }
        .drawWithContent {
            layer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(layer)
        }
}

/**
 * 面板背后的折射层。必须在已经 clip 成圆角的容器上调用。
 * 不满足条件（无背景 / 系统低于 13）时什么都不画。
 */
fun Modifier.refractedBackdrop(
    radius: Float,
    style: GlassStyle,
    strength: Float,
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@composed this
    val backdrop = LocalGlassBackdrop.current ?: return@composed this

    val scratch = rememberGraphicsLayer()
    val shader = remember { RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL) }
    var panelCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    this
        .onGloballyPositioned { panelCoords = it }
        .drawWithContent {
            drawGlassBackdrop(backdrop, scratch, shader, panelCoords, radius, style, strength)
            drawContent()
        }
}

private fun DrawScope.drawGlassBackdrop(
    backdrop: GlassBackdrop,
    scratch: GraphicsLayer,
    shader: RuntimeShader,
    panelCoords: LayoutCoordinates?,
    radius: Float,
    style: GlassStyle,
    strength: Float,
) {
    val bgLayer = backdrop.layer ?: return
    val bgCoords = backdrop.coordinates ?: return
    val coords = panelCoords ?: return
    if (size.width <= 1f || size.height <= 1f) return

    val offset = try {
        bgCoords.localPositionOf(coords, Offset.Zero)
    } catch (_: Exception) {
        return
    }

    // 1) 把整块景平移到面板坐标系，录进临时层
    scratch.record {
        translate(-offset.x, -offset.y) {
            drawLayer(bgLayer)
        }
    }

    // 2) AGSL：圆角 SDF + 边缘折射 + 色散
    val clear = style == GlassStyle.Clear
    val h = minOf(26f.dp.toPx(), minOf(size.width, size.height) * 0.42f)
    val amount = (if (clear) 32f else 24f).dp.toPx() * strength
    shader.setFloatUniform("size", size.width, size.height)
    shader.setFloatUniform("offset", 0f, 0f)
    shader.setFloatUniform("cornerRadii", radius, radius, radius, radius)
    shader.setFloatUniform("refractionHeight", h)
    shader.setFloatUniform("refractionAmount", -amount)
    shader.setFloatUniform("depthEffect", 1f)
    shader.setFloatUniform("chromaticAberration", if (clear) 0.9f else 0.55f)

    val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
    val blur = android.graphics.RenderEffect.createBlurEffect(
        (if (clear) 3.5f else 6f).dp.toPx(),
        (if (clear) 3.5f else 6f).dp.toPx(),
        Shader.TileMode.CLAMP,
    )
    scratch.renderEffect = android.graphics.RenderEffect
        .createChainEffect(lens, blur)
        .asComposeRenderEffect()

    // 3) 按面板圆角裁切后画出来
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(radius, radius),
            ),
        )
    }
    clipPath(path) {
        drawLayer(scratch)
    }
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop = remember { GlassBackdrop() }

private const val LIQUID_GLASS_REFRACTION_AGSL = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""
