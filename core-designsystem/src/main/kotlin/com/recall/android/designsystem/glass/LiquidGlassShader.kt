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
    val saturation: Float = 1.30f,
    val edgeHighlight: Float = 0.08f,
    val tint: Color? = null,
    val elevated: Boolean = false,
    /** 0 = fully frosted (cards, sheets) … 1 = clear optical glass (floating bars, rails). */
    val clarity: Float = 0f,
)

/**
 * AGSL backdrop shader (Android 13+ / API 33+). Runs on the blurred pixels behind a glass surface:
 * - Rounded-rect SDF lens: displacement is concentrated in the outer bevel (cubic falloff) so the
 *   centre of the glass stays flat and optically clean instead of smearing the whole surface
 * - R/G/B chromatic dispersion along the bevel normal
 * - Vibrancy: saturation boost on the refracted backdrop, so glass reads as coloured light rather
 *   than grey fog
 * - Frost + tint, and a thin "glass thickness" tone on the bevel
 *
 * Highlights are intentionally *not* drawn here — [LIQUID_GLASS_SPECULAR_OVERLAY_AGSL] owns all
 * specular light, so the rim is never lit twice.
 */
const val LIQUID_GLASS_REFRACTION_AGSL: String = """
uniform shader content;
uniform float2 resolution;
uniform float cornerRadius;
uniform float refractionStrength;
uniform float chromaticDispersion;
uniform float4 tintColor;
uniform float isDark;
uniform float saturation;
uniform float frostAmount;
uniform float density;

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

    float px = max(density, 1.0);
    float2 normal = sdfNormal(p, halfSize, r);

    // Convex bevel: 1 at the edge, 0 across the flat optical centre.
    float bevelWidth = clamp(min(size.x, size.y) * 0.30, 6.0 * px, 22.0 * px);
    float edgeT = clamp(1.0 + d / bevelWidth, 0.0, 1.0);
    float lens = edgeT * edgeT * edgeT;

    float2 baseOffset = -normal * (refractionStrength * lens);
    float2 dispOffset = -normal * (chromaticDispersion * lens);

    float2 maxUv = size - float2(1.0);
    float2 uvR = clamp(fragCoord + baseOffset + dispOffset, float2(0.0), maxUv);
    float2 uvG = clamp(fragCoord + baseOffset, float2(0.0), maxUv);
    float2 uvB = clamp(fragCoord + baseOffset - dispOffset, float2(0.0), maxUv);

    half4 sR = content.eval(uvR);
    half4 sG = content.eval(uvG);
    half4 sB = content.eval(uvB);
    half3 fallbackBg = mix(half3(0.914, 0.933, 0.961), half3(0.027, 0.035, 0.059), half(isDark));
    half srcAlpha = clamp(sG.a, half(0.0), half(1.0));
    half3 refracted = half3(sR.r, sG.g, sB.b) + fallbackBg * (half(1.0) - srcAlpha);

    // Vibrancy
    half luma = dot(refracted, half3(0.2126, 0.7152, 0.0722));
    half3 vivid = clamp(mix(half3(luma), refracted, half(saturation)), half3(0.0), half3(1.0));

    // Frost towards pure white (light) or deep ink (dark), never towards grey
    half3 frostBase = mix(half3(1.0, 1.0, 1.0), half3(0.050, 0.064, 0.106), half(isDark));
    half3 frosted = mix(vivid, frostBase, half(clamp(frostAmount, 0.0, 1.0)));
    half3 tinted = mix(frosted, half3(tintColor.rgb), half(clamp(tintColor.a, 0.0, 1.0)));

    // Glass thickness: the bevel gathers light on a light canvas and deepens on a dark one
    half3 edgeTone = mix(half3(1.0, 1.0, 1.0), half3(0.0, 0.004, 0.016), half(isDark));
    half3 outColor = mix(tinted, edgeTone, half(lens * mix(0.10, 0.15, isDark)));

    half alpha = half(1.0 - smoothstep(-0.75, 0.75, d));
    return half4(clamp(outColor, half3(0.0), half3(1.0)) * alpha, alpha);
}
"""

/**
 * AGSL overlay shader (Android 13+ / API 33+) drawn on top of the backdrop via [ShaderBrush].
 * All distances are in dp (scaled by the `density` uniform) so the rim is equally crisp on
 * every screen density. Layers, back to front:
 * 1. Surface tint (premultiplied, so accent glass stays luminous instead of darkening)
 * 2. Broad top-left sheen
 * 3. Caustic: light focused by the lens onto the inside of the far (bottom-right) edge
 * 4. Soft inner bevel glow hugging the lit edge
 * 5. Hairline specular rim: brightest facing the light, with a faint exit glint opposite
 * 6. Light theme only: an ink hairline on the shaded edges so white glass separates crisply
 *    from the pale canvas
 */
const val LIQUID_GLASS_SPECULAR_OVERLAY_AGSL: String = """
uniform float2 resolution;
uniform float cornerRadius;
uniform float4 tintColor;
uniform float isDark;
uniform float rimIntensity;
uniform float density;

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

    float px = max(density, 1.0);
    float2 normal = sdfNormal(p, halfSize, r);
    float2 lightDir = normalize(float2(-0.62, -0.78));
    float facing = dot(normal, lightDir);
    float lit = pow(clamp(facing, 0.0, 1.0), 1.4);
    float exitLight = pow(clamp(-facing, 0.0, 1.0), 2.4);

    // Hairline specular rim (about 1dp)
    float rim = smoothstep(-1.7 * px, -0.7 * px, d) * (1.0 - smoothstep(-0.4 * px, 0.45 * px, d));
    float rimA = rim * rimIntensity * (
        lit * mix(0.95, 0.56, isDark) +
        exitLight * mix(0.40, 0.17, isDark) +
        mix(0.30, 0.11, isDark)
    );

    // Inner bevel glow on the lit edge
    float bevel = smoothstep(-9.0 * px, -1.2 * px, d) * (1.0 - smoothstep(-1.2 * px, 0.0, d));
    float bevelA = bevel * lit * mix(0.22, 0.10, isDark);

    // Caustic band just inside the far edge
    float caustic = smoothstep(-13.0 * px, -5.0 * px, d) * (1.0 - smoothstep(-5.0 * px, -1.6 * px, d));
    float causticA = caustic * exitLight * mix(0.18, 0.055, isDark);

    // Broad diagonal sheen
    float2 uv = fragCoord / size;
    float sheen = clamp(1.0 - (uv.x * 0.45 + uv.y * 0.95), 0.0, 1.0);
    float sheenA = sheen * sheen * mix(0.16, 0.045, isDark);

    float hA = clamp(sheenA + rimA + bevelA + causticA, 0.0, 0.96);
    float coolMix = clamp((bevelA + causticA) * 5.0, 0.0, 1.0) * mix(0.35, 1.0, isDark);
    half3 hC = mix(half3(1.0, 1.0, 1.0), half3(0.80, 0.89, 1.0), half(coolMix));

    float tA = clamp(tintColor.a, 0.0, 0.97);
    half3 rgb = half3(tintColor.rgb) * half(tA * (1.0 - hA)) + hC * half(hA);
    float a = hA + tA * (1.0 - hA);

    // Light theme: ink hairline on the shaded edges
    float edge = smoothstep(-1.1 * px, -0.3 * px, d) * (1.0 - smoothstep(-0.3 * px, 0.5 * px, d));
    float edgeA = edge * (1.0 - lit) * (1.0 - isDark) * 0.11;
    rgb = rgb * half(1.0 - edgeA) + half3(0.055, 0.094, 0.196) * half(edgeA);
    a = a + edgeA * (1.0 - a);

    float aaMask = 1.0 - smoothstep(-0.75, 0.75, d);
    return half4(rgb * half(aaMask), half(clamp(a, 0.0, 0.98) * aaMask));
}
"""

/**
 * Lazily verifies that each AGSL program compiles on this device's GPU driver. If a vendor
 * compiler rejects one, glass falls back to the gradient path instead of crashing the app.
 */
internal object LiquidGlassShaderSupport {
    val refraction: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            runCatching { RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL) }.isSuccess
    }
    val overlay: Boolean by lazy {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            runCatching { RuntimeShader(LIQUID_GLASS_SPECULAR_OVERLAY_AGSL) }.isSuccess
    }
}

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
    saturation: Float = 1.3f,
    frostAmount: Float = if (isDark) 0.34f else 0.46f,
    density: Float = 1f,
): RenderEffect? {
    if (widthPx < 2f || heightPx < 2f) return null
    if (!LiquidGlassShaderSupport.refraction) return null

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
        setFloatUniform("saturation", saturation)
        setFloatUniform("frostAmount", frostAmount)
        setFloatUniform("density", density.coerceAtLeast(1f))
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
                        density = density.density,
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
    // Neutral glass tints the backdrop itself; caller-tinted glass keeps the backdrop clean and
    // lets the overlay carry the full tint so accent chips read as jewel-coloured, not washed out.
    val backdropTint = if (style.tint != null) {
        baseTint.copy(alpha = (baseTint.alpha * 0.18f).coerceIn(0f, 0.20f))
    } else {
        baseTint.copy(alpha = (baseTint.alpha * 0.56f).coerceIn(0.14f, 0.62f))
    }
    val clarity = style.clarity.coerceIn(0f, 1f)
    val frostAmount = (if (palette.isDark) 0.34f else 0.46f) * (1f - 0.55f * clarity)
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
                val dp = density.density
                val blurPx = with(density) { style.frostRadius.toPx().coerceAtLeast(1f) }
                val refractionPx = (style.refraction * 36f * dp).coerceIn(1.5f * dp, 14f * dp)
                val dispersionPx = (style.dispersion * 24f * dp).coerceIn(0.3f * dp, 3f * dp)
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
                    saturation = style.saturation,
                    frostAmount = frostAmount,
                ) {
                    val lensEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        createLiquidGlassRenderEffect(
                            widthPx = size.width,
                            heightPx = size.height,
                            cornerRadiusPx = cornerPx,
                            blurRadiusPx = blurPx,
                            tintColor = backdropTint,
                            isDark = palette.isDark,
                            refractionStrengthPx = refractionPx,
                            chromaticDispersionPx = dispersionPx,
                            saturation = style.saturation,
                            frostAmount = frostAmount,
                            density = dp,
                        )
                    } else {
                        null
                    }
                    // API 31–32, or a driver that rejected the AGSL program: plain frosted blur.
                    (lensEffect ?: RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP))
                        .asComposeRenderEffect()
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
    private var saturation: Float = -1f
    private var frostAmount: Float = -1f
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
        saturation: Float,
        frostAmount: Float,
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
            this.dispersionPx != dispersionPx ||
            this.saturation != saturation ||
            this.frostAmount != frostAmount
        ) {
            this.width = width
            this.height = height
            this.cornerPx = cornerPx
            this.blurPx = blurPx
            this.tintArgb = tintArgb
            this.isDark = isDark
            this.refractionPx = refractionPx
            this.dispersionPx = dispersionPx
            this.saturation = saturation
            this.frostAmount = frostAmount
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
    // Only elevated/floating glass (tab bar, rail, top bar, hero/study cards, sheets) pays for
    // live backdrop RenderEffect capture; nested chips/pills/list cards use the single-pass AGSL
    // specular shader so 30+ glass controls on one screen stay locked at 120 fps with zero ANR.
    val hasLiveBackdrop = resolvedLiquidState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        (style.elevated || style.clarity >= 0.35f)

    // Neutral glass over a live backdrop keeps its overlay tint translucent so the refracted
    // pixels shine through; caller-tinted glass carries its tint in the overlay at full strength.
    val overlayTint = if (hasLiveBackdrop && style.tint == null) {
        baseTint.copy(alpha = (baseTint.alpha * 0.34f).coerceIn(0.08f, 0.44f))
    } else if (hasLiveBackdrop) {
        baseTint.copy(alpha = (baseTint.alpha * (1f - 0.30f * style.clarity.coerceIn(0f, 1f))).coerceIn(0f, 0.97f))
    } else {
        baseTint
    }

    val withBackdrop = if (hasLiveBackdrop) {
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
        rimIntensity = (if (style.elevated) 1.12f else 0.92f) + style.edgeHighlight,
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

    if (LiquidGlassShaderSupport.overlay && size.width >= 2f && size.height >= 2f) {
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
            setFloatUniform("density", density.coerceAtLeast(1f))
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
                palette.glassSpecularTop.copy(alpha = if (palette.isDark) 0.07f else 0.30f),
                Color.Transparent,
            ),
            center = Offset(size.width * 0.18f, size.height * 0.12f),
            radius = maxOf(size.width, size.height) * 0.75f,
        )
        val rimStroke = Brush.linearGradient(
            colors = listOf(
                palette.glassSpecularTop,
                palette.glassEdge,
                palette.glassSpecularBottom,
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        val strokeWidthPx = 1.dp.toPx()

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
