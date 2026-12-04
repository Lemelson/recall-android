package com.recall.android.designsystem.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.recall.android.designsystem.tokens.LocalRecallColors
import com.recall.android.designsystem.tokens.RecallPalette
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared backdrop capture state for real-time Liquid Glass refraction across a screen.
 *
 * Mirrors the `LiquidState` / `liquefiable` / `liquid` pattern:
 * - Tag the background or scrollable content layer with [Modifier.liquefiable]
 * - Foreground glass controls read [LocalLiquidState] and refract the captured pixels
 *   through an Android 13+ AGSL [RuntimeShader] + [RenderEffect.createChainEffect] pipeline.
 */
@Stable
class LiquidState internal constructor(
    internal val graphicsLayer: GraphicsLayer,
) {
    internal var positionInRoot: Offset by mutableStateOf(Offset.Zero)
    internal var sizePx: IntSize by mutableStateOf(IntSize.Zero)
    internal var hasRecorded: Boolean by mutableStateOf(false)
    internal var isRecording: Boolean = false

    val isReady: Boolean
        get() = hasRecorded && sizePx.width > 0 && sizePx.height > 0
}

/**
 * Creates and remembers a screen-scoped [LiquidState] backed by a Compose [GraphicsLayer].
 */
@Composable
fun rememberLiquidState(): LiquidState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidState(layer) }
}

/**
 * Alias for [rememberLiquidState].
 */
@Composable
fun rememberRecallLiquidState(): LiquidState = rememberLiquidState()

/**
 * CompositionLocal holding the screen-level [LiquidState].
 *
 * Provided automatically by [LiquidGlassBackground]; when non-null, glass surfaces sample
 * and refract live content behind them via GPU shaders.
 */
val LocalLiquidState = compositionLocalOf<LiquidState?> { null }

/**
 * Marks a background / content layer as a live refraction source for foreground Liquid Glass controls.
 */
fun Modifier.liquefiable(liquidState: LiquidState): Modifier = this
    .onGloballyPositioned { coords ->
        liquidState.positionInRoot = coords.positionInRoot()
        liquidState.sizePx = coords.size
    }
    .drawWithContent {
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w > 0 && h > 0 && !liquidState.isRecording) {
            liquidState.isRecording = true
            try {
                liquidState.graphicsLayer.record(size = IntSize(w, h)) {
                    this@drawWithContent.drawContent()
                }
                if (!liquidState.hasRecorded) {
                    liquidState.hasRecorded = true
                }
                drawLayer(liquidState.graphicsLayer)
            } finally {
                liquidState.isRecording = false
            }
        } else {
            drawContent()
        }
    }

/**
 * Nullable convenience wrapper for [Modifier.liquefiable].
 */
fun Modifier.recallLiquefiable(liquidState: LiquidState?): Modifier =
    if (liquidState != null) this.liquefiable(liquidState) else this

/**
 * Optical tuning parameters for Recall's Liquid Glass material.
 */
@Immutable
data class LiquidGlassStyle(
    val cornerRadius: Dp = 20.dp,
    val frostRadius: Dp = 14.dp,
    val refraction: Float = 0.22f,
    val curve: Float = 0.28f,
    val dispersion: Float = 0.06f,
    val saturation: Float = 1.12f,
    val edgeHighlight: Float = 0.08f,
    val tint: Color? = null,
    val elevated: Boolean = false,
)

/**
 * AGSL shader (Android 13+ / API 33+) performing:
 * - Signed Distance Field (SDF) rounded-rectangle edge lens refraction
 * - Subtle R/G/B chromatic edge dispersion along the glass bevel normal
 * - Directional specular rim highlights (bright top-left rim, soft bottom-right caustic rim)
 * - Translucent frosted luminance tinting
 *
 * Used with [RenderEffect.createRuntimeShaderEffect] and chained after a Gaussian blur
 * via [RenderEffect.createChainEffect].
 */
const val LIQUID_GLASS_REFRACTION_AGSL: String = """
uniform shader content;
uniform float2 resolution;
uniform float cornerRadius;
uniform float refractionStrength;
uniform float chromaticDispersion;
uniform float4 tintColor;
uniform float isDark;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float2 sdfNormal(float2 p, float2 b, float r) {
    float eps = 1.0;
    float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 1e-4 ? (g / len) : float2(0.0, -1.0);
}

half4 main(float2 fragCoord) {
    float2 size = max(resolution, float2(2.0));
    float2 halfSize = size * 0.5;
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, r);
    if (d > 1.0) {
        return half4(0.0);
    }

    float2 normal = sdfNormal(p, halfSize, r);
    float bevelWidth = clamp(min(size.x, size.y) * 0.22, 8.0, 28.0);
    float edgeT = clamp(1.0 + d / bevelWidth, 0.0, 1.0);
    float lensCurve = edgeT * edgeT * (3.0 - 2.0 * edgeT);

    // Refract inward along the rounded-rect bevel normal with subtle chromatic dispersion
    float2 baseOffset = -normal * (refractionStrength * lensCurve);
    float2 dispOffset = -normal * (chromaticDispersion * lensCurve * edgeT);

    float2 uvR = clamp(fragCoord + baseOffset + dispOffset, float2(0.0), size - float2(1.0));
    float2 uvG = clamp(fragCoord + baseOffset, float2(0.0), size - float2(1.0));
    float2 uvB = clamp(fragCoord + baseOffset - dispOffset, float2(0.0), size - float2(1.0));

    half4 sR = content.eval(uvR);
    half4 sG = content.eval(uvG);
    half4 sB = content.eval(uvB);
    half3 fallbackBg = mix(half3(0.955, 0.965, 0.99), half3(0.075, 0.085, 0.115), half(isDark));
    half srcAlpha = clamp(sG.a, half(0.0), half(1.0));
    half3 refracted = half3(sR.r, sG.g, sB.b) + fallbackBg * (half(1.0) - srcAlpha);

    // Frosted luminance tinting (preserve bright frosted milkiness in light mode)
    half3 frostBase = mix(half3(0.985, 0.99, 1.0), half3(0.11, 0.125, 0.165), half(isDark));
    half frostLift = mix(half(0.42), half(0.18), half(isDark));
    half3 frosted = mix(refracted, frostBase, frostLift);
    half3 tinted = mix(frosted, half3(tintColor.rgb), half(tintColor.a));

    // Directional specular rim: crisp top-left highlight + soft bottom-right caustic
    float2 lightDir = normalize(float2(-0.72, -0.69));
    float rimMask = smoothstep(-2.8, -0.2, d) * (1.0 - smoothstep(-0.2, 0.8, d));
    float topLeft = pow(clamp(dot(normal, lightDir), 0.0, 1.0), 1.6);
    float bottomRight = pow(clamp(dot(normal, -lightDir), 0.0, 1.0), 2.2);

    float specTopStrength = mix(0.62, 0.38, isDark);
    float specBottomStrength = mix(0.18, 0.14, isDark);
    half3 specular = half3(1.0) * half(rimMask * (topLeft * specTopStrength + bottomRight * specBottomStrength));

    // Subtle prismatic iridescence on the bevel rim
    half3 prism = half3(0.76, 0.89, 1.0) * half(rimMask * topLeft * 0.11);

    half alpha = half(1.0 - smoothstep(-0.75, 0.75, d));
    half3 outColor = clamp(tinted + specular + prism, half3(0.0), half3(1.0));
    return half4(outColor * alpha, alpha);
}
"""

/**
 * Standalone AGSL overlay shader (Android 13+ / API 33+) that renders an SDF rounded-rect
 * specular bevel rim, subtle prismatic edge dispersion, and inner top-left frosted sheen
 * using [ShaderBrush].
 */
const val LIQUID_GLASS_SPECULAR_OVERLAY_AGSL: String = """
uniform float2 resolution;
uniform float cornerRadius;
uniform float4 tintColor;
uniform float isDark;
uniform float rimIntensity;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

float2 sdfNormal(float2 p, float2 b, float r) {
    float eps = 1.0;
    float dx = sdRoundedBox(p + float2(eps, 0.0), b, r) - sdRoundedBox(p - float2(eps, 0.0), b, r);
    float dy = sdRoundedBox(p + float2(0.0, eps), b, r) - sdRoundedBox(p - float2(0.0, eps), b, r);
    float2 g = float2(dx, dy);
    float len = length(g);
    return len > 1e-4 ? (g / len) : float2(0.0, -1.0);
}

half4 main(float2 fragCoord) {
    float2 size = max(resolution, float2(2.0));
    float2 halfSize = size * 0.5;
    float r = clamp(cornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float d = sdRoundedBox(p, halfSize, r);
    if (d > 1.0) {
        return half4(0.0);
    }

    float2 normal = sdfNormal(p, halfSize, r);
    float2 lightDir = normalize(float2(-0.70, -0.71));

    // Crisp outer specular rim (~1.5px) + soft inner lens bevel glow (~12px)
    float outerRim = smoothstep(-2.2, -0.35, d) * (1.0 - smoothstep(-0.35, 0.75, d));
    float innerBevel = smoothstep(-14.0, -0.8, d) * (1.0 - smoothstep(-0.8, 0.5, d));

    float topLeft = pow(clamp(dot(normal, lightDir), 0.0, 1.0), 1.5);
    float bottomRight = pow(clamp(dot(normal, -lightDir), 0.0, 1.0), 2.0);

    // Subtle frosted vertical gradient sheen inside the lens
    float verticalGrad = clamp(1.0 - (fragCoord.y / size.y), 0.0, 1.0);
    float sheenAlpha = verticalGrad * mix(0.14, 0.07, isDark);

    // Directional specular rim highlight
    float rimAlpha = outerRim * rimIntensity * (
        topLeft * mix(0.78, 0.42, isDark) +
        bottomRight * mix(0.22, 0.16, isDark) +
        mix(0.12, 0.08, isDark)
    );
    float bevelGlow = innerBevel * topLeft * mix(0.14, 0.09, isDark);

    // Subtle chromatic dispersion highlight near top-left lens bevel
    half3 dispersionTint = mix(
        half3(1.0, 1.0, 1.0),
        half3(0.86, 0.94, 1.0),
        half(innerBevel * topLeft)
    );

    float aaMask = 1.0 - smoothstep(-0.75, 0.75, d);
    // Composite tint, white frosted sheen, and specular rim independently in premultiplied space
    // so accent-tinted glass in Light mode stays bright and airy instead of darkening.
    float tA = clamp(tintColor.a, 0.0, 0.82);
    float hA = clamp(sheenAlpha + rimAlpha + bevelGlow, 0.0, 0.92);
    half3 premulTint = half3(tintColor.rgb) * half(tA);
    half3 premulHighlight = dispersionTint * half(hA);
    half3 outRgb = clamp(premulHighlight + premulTint * half(1.0 - hA), half3(0.0), half3(1.0));
    half outA = clamp(half(hA + tA * (1.0 - hA)), half(0.0), half(0.95));
    return half4(outRgb * half(aaMask), outA * half(aaMask));
}
"""

/**
 * Builds an Android 13+ (API 33+) chained [RenderEffect] combining Gaussian frost blur
 * with [LIQUID_GLASS_REFRACTION_AGSL] rounded-rect SDF refraction and chromatic dispersion.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
fun createLiquidGlassRenderEffect(
    widthPx: Float,
    heightPx: Float,
    cornerRadiusPx: Float,
    blurRadiusPx: Float,
    tintColor: Color,
    isDark: Boolean,
    refractionStrengthPx: Float = 10f,
    chromaticDispersionPx: Float = 2.2f,
): RenderEffect? {
    if (widthPx < 2f || heightPx < 2f) return null

    val shader = RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL).apply {
        setFloatUniform("resolution", widthPx, heightPx)
        setFloatUniform("cornerRadius", cornerRadiusPx.coerceAtLeast(1f))
        setFloatUniform("refractionStrength", refractionStrengthPx)
        setFloatUniform("chromaticDispersion", chromaticDispersionPx)
        val argb = tintColor.toArgb()
        setFloatUniform(
            "tintColor",
            ((argb ushr 16) and 0xFF) / 255f,
            ((argb ushr 8) and 0xFF) / 255f,
            (argb and 0xFF) / 255f,
            tintColor.alpha,
        )
        setFloatUniform("isDark", if (isDark) 1f else 0f)
    }

    val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    return if (blurRadiusPx >= 0.5f) {
        val blurEffect = RenderEffect.createBlurEffect(
            blurRadiusPx,
            blurRadiusPx,
            Shader.TileMode.CLAMP,
        )
        RenderEffect.createChainEffect(shaderEffect, blurEffect)
    } else {
        shaderEffect
    }
}

/**
 * Applies the chained AGSL [RenderEffect] (`blur -> SDF lens refraction + chromatic dispersion`)
 * directly to a composable's graphics layer on Android 13+ (API 33+). No-op on API 26–32.
 */
fun Modifier.agslLiquidLensRenderEffect(
    cornerRadius: Dp = 20.dp,
    blurRadius: Dp = 12.dp,
    tintColor: Color = Color.Transparent,
    isDark: Boolean = true,
    refractionStrength: Dp = 8.dp,
    chromaticDispersion: Dp = 1.5.dp,
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this
    }
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize.Zero) }

    this
        .onSizeChanged { size = it }
        .graphicsLayer {
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (w >= 2f && h >= 2f) {
                val effect = with(density) {
                    createLiquidGlassRenderEffect(
                        widthPx = w,
                        heightPx = h,
                        cornerRadiusPx = cornerRadius.toPx(),
                        blurRadiusPx = blurRadius.toPx(),
                        tintColor = tintColor,
                        isDark = isDark,
                        refractionStrengthPx = refractionStrength.toPx(),
                        chromaticDispersionPx = chromaticDispersion.toPx(),
                    )
                }
                if (effect != null) {
                    renderEffect = effect.asComposeRenderEffect()
                }
            }
        }
}

/**
 * Modifier applying live backdrop refraction from [liquidState] behind this composable
 * without blurring the composable's own child content.
 *
 * - Android 13+ (API 33+): Chains Gaussian frost blur with [LIQUID_GLASS_REFRACTION_AGSL]
 *   via [RenderEffect.createChainEffect].
 * - Android 12 (API 31–32): Applies native [RenderEffect.createBlurEffect] to the sampled backdrop.
 * - Android 8–11 (API 26–30): Gracefully skips shader backdrop capture and lets [liquidGlassOverlay]
 *   draw a crisp layered frosted gradient + specular rim.
 */
fun Modifier.liquid(
    liquidState: LiquidState,
    style: LiquidGlassStyle = LiquidGlassStyle(),
    shape: Shape = RoundedCornerShape(style.cornerRadius),
): Modifier = composed {
    val palette = LocalRecallColors.current
    val density = LocalDensity.current
    val backdropLayer = rememberGraphicsLayer()
    var selfPositionInRoot by remember { mutableStateOf(Offset.Zero) }

    val baseTint = style.tint ?: if (style.elevated) palette.glassSurfaceElevated else palette.glassSurface
    val backdropTint = if (style.tint != null) {
        baseTint.copy(alpha = (baseTint.alpha * if (palette.isDark) 0.55f else 0.32f).coerceIn(0.04f, 0.45f))
    } else {
        baseTint.copy(alpha = (baseTint.alpha * 0.56f).coerceIn(0.14f, 0.62f))
    }
    val effectCache = remember { CachedBackdropEffect() }

    this
        .clip(shape)
        .onGloballyPositioned { coords ->
            selfPositionInRoot = coords.positionInRoot()
        }
        .drawWithContent {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()

            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                liquidState.isReady &&
                !liquidState.isRecording &&
                w >= 2 &&
                h >= 2
            ) {
                val relOffset = selfPositionInRoot - liquidState.positionInRoot
                val cornerPx = with(density) {
                    min(style.cornerRadius.toPx(), min(size.width, size.height) * 0.5f).coerceAtLeast(1f)
                }
                val blurPx = with(density) { style.frostRadius.toPx().coerceAtLeast(1f) }
                val refractionPx = (style.refraction * 44f).coerceIn(2f, 22f)
                val dispersionPx = (style.dispersion * 36f).coerceIn(0.5f, 5f)
                val tintArgb = backdropTint.toArgb()

                val cachedEffect = effectCache.getOrCreate(
                    width = w,
                    height = h,
                    cornerPx = cornerPx,
                    blurPx = blurPx,
                    tintArgb = tintArgb,
                    isDark = palette.isDark,
                    refractionPx = refractionPx,
                    dispersionPx = dispersionPx,
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        createLiquidGlassRenderEffect(
                            widthPx = size.width,
                            heightPx = size.height,
                            cornerRadiusPx = cornerPx,
                            blurRadiusPx = blurPx,
                            tintColor = backdropTint,
                            isDark = palette.isDark,
                            refractionStrengthPx = refractionPx,
                            chromaticDispersionPx = dispersionPx,
                        )?.asComposeRenderEffect()
                    } else {
                        RenderEffect.createBlurEffect(
                            blurPx,
                            blurPx,
                            Shader.TileMode.CLAMP,
                        ).asComposeRenderEffect()
                    }
                }

                backdropLayer.renderEffect = cachedEffect
                backdropLayer.clip = true
                backdropLayer.record(size = IntSize(w, h)) {
                    translate(left = -relOffset.x, top = -relOffset.y) {
                        drawLayer(liquidState.graphicsLayer)
                    }
                }
                drawLayer(backdropLayer)
            }

            drawContent()
        }
}

private class CachedBackdropEffect {
    private var width: Int = -1
    private var height: Int = -1
    private var cornerPx: Float = -1f
    private var blurPx: Float = -1f
    private var tintArgb: Int = 0
    private var isDark: Boolean = false
    private var refractionPx: Float = -1f
    private var dispersionPx: Float = -1f
    private var effect: ComposeRenderEffect? = null

    inline fun getOrCreate(
        width: Int,
        height: Int,
        cornerPx: Float,
        blurPx: Float,
        tintArgb: Int,
        isDark: Boolean,
        refractionPx: Float,
        dispersionPx: Float,
        factory: () -> ComposeRenderEffect?,
    ): ComposeRenderEffect? {
        if (
            effect == null ||
            this.width != width ||
            this.height != height ||
            this.cornerPx != cornerPx ||
            this.blurPx != blurPx ||
            this.tintArgb != tintArgb ||
            this.isDark != isDark ||
            this.refractionPx != refractionPx ||
            this.dispersionPx != dispersionPx
        ) {
            this.width = width
            this.height = height
            this.cornerPx = cornerPx
            this.blurPx = blurPx
            this.tintArgb = tintArgb
            this.isDark = isDark
            this.refractionPx = refractionPx
            this.dispersionPx = dispersionPx
            this.effect = factory()
        }
        return effect
    }
}

/**
 * Primary Liquid Glass surface modifier used by all Recall glass components.
 *
 * Layering strategy across Android 8–16 (API 26–36):
 * 1. On Android 12+ when [LocalLiquidState] (or [liquidState]) is present, captures & refracts
 *    live background pixels via [Modifier.liquid] (`RenderEffect.createChainEffect` + AGSL SDF lens on API 33+,
 *    `RenderEffect.createBlurEffect` on API 31–32).
 * 2. On Android 13+ (API 33+), composites [LIQUID_GLASS_SPECULAR_OVERLAY_AGSL] via [ShaderBrush]
 *    for crisp directional top-left / bottom-right specular rim & inner bevel glow.
 * 3. On Android 8–12 (API 26–32), falls back seamlessly to layered radial/linear frosted gradients
 *    and directional specular stroke — never crashes on any Android version 8–16.
 */
fun Modifier.liquidGlassSurface(
    style: LiquidGlassStyle = LiquidGlassStyle(),
    liquidState: LiquidState? = null,
    shape: Shape = RoundedCornerShape(style.cornerRadius),
): Modifier = composed {
    val palette = LocalRecallColors.current
    val resolvedLiquidState = liquidState ?: LocalLiquidState.current
    val baseTint = style.tint ?: if (style.elevated) palette.glassSurfaceElevated else palette.glassSurface
    val hasLiveBackdrop = resolvedLiquidState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    // When live backdrop refraction is active, keep overlay tint translucent so refracted backdrop shines through.
    val overlayTint = if (hasLiveBackdrop) {
        baseTint.copy(alpha = (baseTint.alpha * 0.34f).coerceIn(0.08f, 0.44f))
    } else {
        baseTint
    }

    val withBackdrop = if (resolvedLiquidState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.liquid(
            liquidState = resolvedLiquidState,
            style = style,
            shape = shape,
        )
    } else {
        this.clip(shape)
    }

    withBackdrop.liquidGlassOverlay(
        cornerRadius = style.cornerRadius,
        tintColor = overlayTint,
        palette = palette,
        rimIntensity = if (style.elevated) 1.15f else 0.92f,
    )
}

/**
 * Draws the Liquid Glass specular rim, frosted sheen, and subtle chromatic bevel:
 * - API 33+: Real AGSL [RuntimeShader] via [ShaderBrush]
 * - API 26–32: Layered radial/linear frosted gradients + directional specular stroke
 */
internal fun Modifier.liquidGlassOverlay(
    cornerRadius: Dp,
    tintColor: Color,
    palette: RecallPalette,
    rimIntensity: Float = 1f,
): Modifier = this.drawWithCache {
    val radiusPx = min(cornerRadius.toPx(), min(size.width, size.height) * 0.5f).coerceAtLeast(1f)
    val cr = CornerRadius(radiusPx, radiusPx)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && size.width >= 2f && size.height >= 2f) {
        val shader = RuntimeShader(LIQUID_GLASS_SPECULAR_OVERLAY_AGSL).apply {
            setFloatUniform("resolution", size.width, size.height)
            setFloatUniform("cornerRadius", radiusPx)
            val argb = tintColor.toArgb()
            setFloatUniform(
                "tintColor",
                ((argb ushr 16) and 0xFF) / 255f,
                ((argb ushr 8) and 0xFF) / 255f,
                (argb and 0xFF) / 255f,
                tintColor.alpha,
            )
            setFloatUniform("isDark", if (palette.isDark) 1f else 0f)
            setFloatUniform("rimIntensity", rimIntensity)
        }
        val brush = ShaderBrush(shader)
        onDrawBehind {
            drawRoundRect(
                brush = brush,
                size = size,
                cornerRadius = cr,
            )
        }
    } else {
        // Crisp graceful fallback for Android 8–12 (API 26–32)
        val frostGradient = Brush.linearGradient(
            colors = listOf(
                tintColor.copy(alpha = (tintColor.alpha + if (palette.isDark) 0.08f else 0.14f).coerceAtMost(0.95f)),
                tintColor,
                tintColor.copy(alpha = (tintColor.alpha * 0.88f).coerceAtLeast(0.10f)),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val radialGlow = Brush.radialGradient(
            colors = listOf(
                palette.glassSpecularTop.copy(alpha = if (palette.isDark) 0.14f else 0.35f),
                Color.Transparent,
            ),
            center = Offset(size.width * 0.18f, size.height * 0.12f),
            radius = maxOf(size.width, size.height) * 0.75f,
        )
        val rimStroke = Brush.linearGradient(
            colors = listOf(
                palette.glassSpecularTop,
                palette.glassSpecularTop.copy(alpha = if (palette.isDark) 0.10f else 0.25f),
                palette.glassSpecularBottom,
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val strokeWidthPx = 1.25.dp.toPx()

        onDrawBehind {
            drawRoundRect(brush = frostGradient, size = size, cornerRadius = cr)
            drawRoundRect(brush = radialGlow, size = size, cornerRadius = cr)
            drawRoundRect(
                brush = rimStroke,
                topLeft = Offset(strokeWidthPx * 0.5f, strokeWidthPx * 0.5f),
                size = Size(
                    (size.width - strokeWidthPx).coerceAtLeast(0f),
                    (size.height - strokeWidthPx).coerceAtLeast(0f),
                ),
                cornerRadius = cr,
                style = Stroke(width = strokeWidthPx),
            )
        }
    }
}
