package com.sakana.timetable.ui.components

import android.graphics.RenderEffect
import android.os.Build

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.sakana.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

val LocalStableStatusBarTop = compositionLocalOf { 0.dp }

/**
 * Restrained Apple-style spring press feedback returning the current animated scale.
 */
@Composable
fun rememberApplePressScaleState(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.66f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "apple_press_scale"
    )
}

@Composable
fun rememberApplePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): Float = rememberApplePressScaleState(interactionSource, pressedScale).value

/**
 * Core Liquid Glass container powered by Kyant0/AndroidLiquidGlass (Backdrop):
 * - With a live [backdrop]: renders true AGSL RuntimeShader SDF lens refraction,
 *   chromatic dispersion, vibrancy, color luminance lift, Gaussian blur,
 *   directional AGSL specular rim [Highlight], sculpted concave [InnerShadow] meniscus,
 *   and touch-illuminated internal glass glow on clickable surfaces.
 * - Fallback when [backdrop] is null: multi-layered specular translucent surface.
 */
@Composable
fun LiquidGlassSurface(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 24.dp,
    chromaticAberration: Boolean = true,
    strongTint: Boolean = false,
    crystalClear: Boolean = false,
    enableOuterShadow: Boolean = !crystalClear,
    highlightAngle: Float = 45f,
    elevation: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = TimetableTheme.colors
    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null
    val isPressed = if (interactionSource != null) {
        interactionSource.collectIsPressedAsState().value
    } else {
        false
    }
    val pressScaleState = if (interactionSource != null) {
        rememberApplePressScaleState(interactionSource, pressedScale = 0.945f)
    } else {
        null
    }
    val pressGlowState = if (interactionSource != null) {
        animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = if (isPressed) {
                tween(durationMillis = 85, easing = FastOutSlowInEasing)
            } else {
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "glass_press_glow"
        )
    } else {
        null
    }
    val scaleModifier = if (pressScaleState != null) {
        Modifier.graphicsLayer {
            val s = pressScaleState.value
            scaleX = s
            scaleY = s
        }
    } else {
        Modifier
    }
    val clickModifier = if (onClick != null && interactionSource != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    if (backdrop != null) {
        val isLightCrystal = !colors.isDark && crystalClear
        val surfaceTint = remember(colors.isDark, strongTint, crystalClear) {
            if (crystalClear) {
                if (colors.isDark) Color(0x20121216) else Color(0xA6FDFDFF)
            } else if (colors.isDark) {
                if (strongTint) Color(0x5A15151A) else Color(0x2C15151A)
            } else {
                if (strongTint) Color(0x88F4F5F8) else Color(0x7AEBEFF5)
            }
        }
        val topCausticSheen = remember(colors.isDark, crystalClear) {
            if (!colors.isDark && crystalClear) {
                // Airy diagonal top-left specular glow -> whisper-light bottom-right depth
                Brush.linearGradient(
                    0.00f to Color.White.copy(alpha = 0.28f),
                    0.36f to Color.Transparent,
                    0.78f to Color.Transparent,
                    1.00f to Color.Black.copy(alpha = 0.035f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            } else {
                Brush.verticalGradient(
                    0.00f to Color.White.copy(
                        alpha = when {
                            colors.isDark && crystalClear -> 0.055f
                            colors.isDark -> 0.042f
                            else -> 0.24f
                        }
                    ),
                    0.34f to Color.Transparent,
                    0.80f to Color.Transparent,
                    1.00f to if (colors.isDark) {
                        Color.White.copy(alpha = if (crystalClear) 0.024f else 0.016f)
                    } else {
                        Color.Black.copy(alpha = 0.045f)
                    }
                )
            }
        }
        val crispBorder = remember(colors.isDark, crystalClear, strongTint) {
            if (colors.isDark) {
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (crystalClear) 0.17f else 0.14f),
                        Color.White.copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.018f),
                        Color.White.copy(alpha = if (crystalClear) 0.11f else 0.085f),
                    )
                )
            } else if (crystalClear) {
                // Fine airy light-black hairline matching glass popover cards, gently deepest at bottom-right
                Brush.linearGradient(
                    0.00f to Color.Black.copy(alpha = 0.13f),
                    0.45f to Color.Black.copy(alpha = 0.17f),
                    1.00f to Color.Black.copy(alpha = 0.24f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            } else {
                // Continuous delicate light-black hairline so glass cards/pills separate crisply from white backgrounds!
                Brush.linearGradient(
                    0.00f to Color.Black.copy(alpha = 0.14f),
                    0.50f to Color.Black.copy(alpha = 0.17f),
                    1.00f to Color.Black.copy(alpha = 0.24f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            }
        }


        val backdropModifier = Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                colorControls(
                    brightness = if (colors.isDark) {
                        if (crystalClear) 0.03f else 0.02f
                    } else {
                        if (crystalClear) 0.015f else -0.01f
                    },
                    contrast = 1.025f,
                    saturation = if (colors.isDark) 1.12f else 1.08f,
                )
                blur(blurRadius.toPx())
                if (shape is androidx.compose.foundation.shape.CornerBasedShape) {
                    lens(
                        refractionHeight = refractionHeight.toPx(),
                        refractionAmount = refractionAmount.toPx(),
                        depthEffect = true,
                        chromaticAberration = chromaticAberration,
                    )
                }
            },
            highlight = if (isLightCrystal) {
                // Avoid symmetric 180-deg HighlightStyle.Default washing out the bottom-right dark rim
                null
            } else {
                {
                    if (colors.isDark) {
                        Highlight(
                            width = if (crystalClear) 0.7.dp else 0.6.dp,
                            blurRadius = 0.55.dp,
                            alpha = (0.82f + 0.14f * (pressGlowState?.value ?: 0f)).coerceAtMost(0.96f),
                            style = HighlightStyle.Default(
                                color = Color.White.copy(
                                    alpha = ((if (crystalClear) 0.24f else 0.18f) + 0.14f * (pressGlowState?.value ?: 0f)).coerceAtMost(0.42f)
                                ),
                                blendMode = BlendMode.Plus,
                                angle = highlightAngle,
                                falloff = 1.65f,
                            )
                        )
                    } else {
                        Highlight(
                            width = 0.65.dp,
                            blurRadius = 0.55.dp,
                            alpha = 0.90f,
                            style = HighlightStyle.Default(
                                color = Color.White.copy(alpha = 0.56f),
                                blendMode = BlendMode.SrcOver,
                                angle = highlightAngle,
                                falloff = 1.50f,
                            )
                        )
                    }
                }
            },
            shadow = if (enableOuterShadow) {
                {
                    Shadow(
                        radius = elevation.coerceIn(8.dp, 18.dp),
                        offset = DpOffset(0.dp, 5.dp),
                        color = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.11f),
                    )
                }
            } else {
                null
            },
            innerShadow = {
                if (colors.isDark) {
                    InnerShadow(
                        radius = if (crystalClear) 7.dp else 10.dp,
                        offset = DpOffset(0.dp, 1.2.dp),
                        color = Color.White.copy(
                            alpha = (if (crystalClear) 0.055f else 0.038f) + 0.04f * (pressGlowState?.value ?: 0f)
                        ),
                        blendMode = BlendMode.Plus,
                    )
                } else if (crystalClear) {
                    // Whisper-light concave glass shadow hugging the bottom-right arc
                    InnerShadow(
                        radius = 7.0.dp,
                        offset = DpOffset((-1.2).dp, (-1.2).dp),
                        color = Color.Black.copy(alpha = 0.055f),
                    )
                } else {
                    InnerShadow(
                        radius = 9.5.dp,
                        offset = DpOffset(0.dp, 1.5.dp),
                        color = Color.Black.copy(alpha = 0.075f),
                    )
                }
            },
            onDrawSurface = {
                drawRect(surfaceTint)
                drawRect(topCausticSheen)
                val glow = pressGlowState?.value ?: 0f
                if (glow > 0.005f) {
                    drawRect(Color.White.copy(alpha = (if (colors.isDark) 0.14f else 0.34f) * glow))
                }
            }
        )

        Box(
            modifier = modifier
                .then(scaleModifier)
                .then(backdropModifier)
                .clip(shape)
                .border(
                    width = when {
                        isLightCrystal -> 0.85.dp
                        !colors.isDark -> 0.8.dp
                        else -> 0.6.dp
                    },
                    brush = crispBorder,
                    shape = shape
                )
                .then(clickModifier),
            content = content
        )
    } else {
        val tintColor = if (strongTint) colors.glassTintStrong else colors.glassTint
        val isLightFallbackCircle = !colors.isDark && shape == CircleShape
        val borderBrush = remember(colors.isDark, isLightFallbackCircle) {
            if (colors.isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.06f),
                        Color.White.copy(alpha = 0.02f),
                        Color.White.copy(alpha = 0.10f),
                    )
                )
            } else if (isLightFallbackCircle) {
                Brush.linearGradient(
                    0.00f to Color.Black.copy(alpha = 0.13f),
                    0.45f to Color.Black.copy(alpha = 0.17f),
                    1.00f to Color.Black.copy(alpha = 0.24f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            } else {
                Brush.linearGradient(
                    0.00f to Color.Black.copy(alpha = 0.14f),
                    0.50f to Color.Black.copy(alpha = 0.17f),
                    1.00f to Color.Black.copy(alpha = 0.24f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            }
        }
        val innerSheen = remember(colors.isDark, isLightFallbackCircle) {
            if (colors.isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.06f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.14f),
                    )
                )
            } else if (isLightFallbackCircle) {
                Brush.linearGradient(
                    0.00f to Color.White.copy(alpha = 0.28f),
                    0.38f to Color.Transparent,
                    0.78f to Color.Transparent,
                    1.00f to Color.Black.copy(alpha = 0.03f),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.44f),
                        Color.White.copy(alpha = 0.08f),
                        Color.Black.copy(alpha = 0.045f),
                    )
                )
            }
        }

        Box(
            modifier = modifier
                .then(scaleModifier)
                .then(
                    if (enableOuterShadow) {
                        Modifier.shadow(
                            elevation = elevation,
                            shape = shape,
                            ambientColor = if (colors.isDark) Color.Black else Color.Black.copy(alpha = 0.14f),
                            spotColor = if (colors.isDark) Color.Black else Color.Black.copy(alpha = 0.16f),
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(shape)
                .background(tintColor)
                .background(innerSheen)
                .then(
                    if (pressGlowState != null) {
                        Modifier.drawBehind {
                            val glow = pressGlowState.value
                            if (glow > 0.005f) {
                                drawRect(Color.White.copy(alpha = (if (colors.isDark) 0.12f else 0.26f) * glow))
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .border(width = if (colors.isDark) 0.6.dp else 0.85.dp, brush = borderBrush, shape = shape)
                .then(clickModifier),
            content = content
        )
    }
}

/**
 * Circular Liquid Glass icon button with true spherical lens refraction & tactile press illumination.
 */
@Composable
fun LiquidGlassCircleButton(
    backdrop: Backdrop?,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    crystalClear: Boolean = false,
    iconTint: Color = TimetableTheme.colors.labelPrimary,
) {
    LiquidGlassSurface(
        backdrop = backdrop,
        shape = CircleShape,
        blurRadius = if (crystalClear) 2.8.dp else 4.5.dp,
        refractionHeight = if (crystalClear) 15.dp else 11.dp,
        refractionAmount = if (crystalClear) 28.dp else 20.dp,
        chromaticAberration = true,
        crystalClear = crystalClear,
        elevation = 8.dp,
        onClick = onClick,
        modifier = modifier.size(size)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier
                .size(iconSize)
                .align(Alignment.Center)
        )
    }
}

data class GlassNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

/**
 * Floating 3-tab iOS 26 Liquid Glass Pill Navigation Bar powered by Kyant0/AndroidLiquidGlass.
 * Supports BOTH:
 * 1) Instant tap selection on any tab
 * 2) Press-and-drag scrubbing on the inner liquid-glass oval lens across tabs with continuous
 *    optical melt (frosted pill -> crystal magnifying lens), velocity-reactive liquid inertia,
 *    dynamic AGSL specular angle shimmer, spring physics, and crisp haptic ticks!
 */
private const val NAV_PILL_INWARD_LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float horizHeight;
uniform float horizAmount;
uniform float depthEffect;
uniform float chromaticAberration;

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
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
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    float maxH = max(refractionHeight, horizHeight);
    if (-sd >= maxH) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    // Vertical (Y): seamless dome profile (0 at sd=0) so refracted top/bottom dock borders
    // curve smoothly back to meet the unrefracted dock border with zero step discontinuity!
    float tY = clamp(-sd / refractionHeight, 0.0, 1.0);
    float dY = (6.75 * tY * (1.0 - tY) * (1.0 - tY)) * refractionAmount;

    // Horizontal (X): classic convex droplet rim magnification (negative sign) so tab icons
    // curl and magnify smoothly as the oval glides across them!
    float tX = clamp(-sd / horizHeight, 0.0, 1.0);
    float dX = -circleMap(1.0 - tX) * horizAmount;

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + float2(dX * grad.x, dY * grad.y);
    float edgeFactor = smoothstep(0.0, 1.0, 1.0 - min(tX, tY));
    float dispersionIntensity = chromaticAberration * edgeFactor * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = float2(dX * 0.32 * grad.x, dY * grad.y) * dispersionIntensity;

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

private fun BackdropEffectScope.inwardPinchLens(
    refractionHeight: Float,
    refractionAmount: Float,
    horizHeight: Float,
    horizAmount: Float,
    depthEffect: Float = 0.35f,
    chromaticAberration: Float = 0.72f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (refractionHeight <= 0.5f || refractionAmount <= 0.5f) return
    padding = max(padding, max(refractionAmount, horizAmount * 0.35f))
    val radius = min(size.width, size.height) * 0.5f
    val shader = obtainRuntimeShader("NavPillHybridLens", NAV_PILL_INWARD_LENS_SHADER)
    shader.setFloatUniform("size", size.width, size.height)
    shader.setFloatUniform("offset", -padding, -padding)
    shader.setFloatUniform("cornerRadii", floatArrayOf(radius, radius, radius, radius))
    shader.setFloatUniform("refractionHeight", refractionHeight)
    shader.setFloatUniform("refractionAmount", refractionAmount)
    shader.setFloatUniform("horizHeight", horizHeight.coerceAtLeast(1f))
    shader.setFloatUniform("horizAmount", horizAmount.coerceAtLeast(0f))
    shader.setFloatUniform("depthEffect", depthEffect)
    shader.setFloatUniform("chromaticAberration", chromaticAberration)
    val lensEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    renderEffect = renderEffect?.let { RenderEffect.createChainEffect(lensEffect, it) } ?: lensEffect
}

@Composable
fun LiquidGlassBottomNavBar(
    backdrop: Backdrop,
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    darkUnderlayOverlap: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val colors = TimetableTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selectedIndex)

    var isPressedOrDragging by remember { mutableStateOf(false) }
    var activePreviewIndex by remember(selectedIndex) { mutableIntStateOf(selectedIndex) }
    val pillFractionAnim = remember { Animatable(selectedIndex.toFloat()) }
    var isScrubbingPill by remember { mutableStateOf(false) }
    var livePillSlot by remember { mutableFloatStateOf(selectedIndex.toFloat()) }

    // Velocity-reactive liquid stretch & highlight shimmer (auto-settles when finger holds still)
    var rawDragVelocity by remember { mutableFloatStateOf(0f) }
    var dragMoveStamp by remember { mutableIntStateOf(0) }
    LaunchedEffect(dragMoveStamp, isPressedOrDragging) {
        if (!isPressedOrDragging) {
            rawDragVelocity = 0f
        } else if (abs(rawDragVelocity) > 0.01f) {
            delay(75L)
            rawDragVelocity = 0f
        }
    }
    val smoothVelocityState = animateFloatAsState(
        targetValue = if (isPressedOrDragging) rawDragVelocity else 0f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 300f),
        label = "nav_lens_velocity"
    )

    // Sync spring animation when tab changes externally (e.g., BackHandler or tap)
    LaunchedEffect(selectedIndex) {
        if (!isPressedOrDragging) {
            activePreviewIndex = selectedIndex
            pillFractionAnim.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    // Continuous spring progress (0 = calm resting frosted capsule, 1 = overflowing crystal water droplet!)
    val pressProgressState = animateFloatAsState(
        targetValue = if (isPressedOrDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 340f),
        label = "nav_lens_press_progress"
    )

    // Smoothly adapts Light-Mode glass frosting & text contrast when dark UI (e.g. solid black
    // "继续阅读" button or dark book covers) scrolls beneath the floating Liquid Glass dock!
    val smoothDarkOverlapState = animateFloatAsState(
        targetValue = if (colors.isDark) 0f else darkUnderlayOverlap.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 160),
        label = "nav_dark_underlay_overlap"
    )
    val dockTopSheen = remember(colors.isDark) {
        if (colors.isDark) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.14f),
                0.24f to Color.White.copy(alpha = 0.04f),
                0.55f to Color.Transparent,
                0.86f to Color.Transparent,
                1.00f to Color.White.copy(alpha = 0.055f),
            )
        } else {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.40f),
                0.26f to Color.White.copy(alpha = 0.08f),
                0.52f to Color.Transparent,
                0.84f to Color.Transparent,
                1.00f to Color.Black.copy(alpha = 0.055f),
            )
        }
    }
    // Cached zero-allocation meniscus brushes for the sliding glass droplet (modulated via drawRect alpha)
    val pillTopMeniscusBrush = remember {
        Brush.verticalGradient(
            0.00f to Color.White,
            0.14f to Color.Transparent,
            1.00f to Color.Transparent,
        )
    }
    val pillBottomMeniscusBrush = remember(colors.isDark) {
        val rimTint = if (colors.isDark) Color.White else Color.Black
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.88f to Color.Transparent,
            1.00f to rimTint,
        )
    }

    val navHorizontalPad = if (items.size >= 4) 18.dp else 36.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = navHorizontalPad, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        // Dual-layer optical architecture matching iOS 26 Liquid Glass Tab Bar:
        // 1) navBarDockBackdrop records ONLY the frosted dock platform.
        // 2) Visible base Row renders crisp dark/unselected icons & labels outside the glass lens.
        // 3) Offscreen navBarActiveIconsBackdrop records ALL tabs in vibrant Accent Blue;
        //    the sliding crystal oval samples (backdrop + dock + Accent Blue icons), so even
        //    halfway between two tabs, ONLY the pixels inside the lens turn vibrant blue with
        //    authentic prismatic rim dispersion!
        val navBarDockBackdrop = rememberLayerBackdrop {
            drawContent()
        }
        val navBarActiveIconsBackdrop = rememberLayerBackdrop {
            drawContent()
        }
        val pillLensBackdrop = rememberCombinedBackdrop(backdrop, navBarDockBackdrop, navBarActiveIconsBackdrop)

        // Outer wrapper intentionally NOT clipped so the active glass oval smoothly overflows
        // above & below the 64dp base glass platform when held/dragged!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.Center
        ) {
            // Layer 1: Base floating Liquid Glass dock platform (recorded into navBarDockBackdrop)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(navBarDockBackdrop)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = {
                            vibrancy()
                            colorControls(
                                brightness = if (colors.isDark) {
                                    0.09f
                                } else {
                                    lerp(0.01f, 0.03f, smoothDarkOverlapState.value)
                                },
                                contrast = if (colors.isDark) 1.06f else 1.04f,
                                saturation = if (colors.isDark) 1.18f else 1.12f,
                            )
                            blur((if (colors.isDark) 2.2.dp else lerp(1.8f, 2.4f, smoothDarkOverlapState.value).dp).toPx())
                            lens(
                                refractionHeight = 15.dp.toPx(),
                                refractionAmount = (if (colors.isDark) 24.dp else 26.dp).toPx(),
                                depthEffect = true,
                                chromaticAberration = false,
                            )
                        },
                        highlight = {
                            if (colors.isDark) {
                                Highlight(
                                    width = 0.75.dp,
                                    blurRadius = 0.55.dp,
                                    alpha = 0.85f,
                                    style = HighlightStyle.Default(
                                        color = Color.White.copy(alpha = 0.24f),
                                        blendMode = BlendMode.Plus,
                                        angle = 45f,
                                        falloff = 1.65f,
                                    )
                                )
                            } else {
                                Highlight(
                                    width = 0.85.dp,
                                    blurRadius = 0.65.dp,
                                    alpha = 0.86f,
                                    style = HighlightStyle.Default(
                                        color = Color.White.copy(alpha = 0.55f),
                                        blendMode = BlendMode.SrcOver,
                                        angle = 45f,
                                        falloff = 1.55f,
                                    )
                                )
                            }
                        },
                        shadow = {
                            Shadow(
                                radius = 18.dp,
                                offset = DpOffset(0.dp, 6.dp),
                                color = Color.Black.copy(alpha = if (colors.isDark) 0.38f else 0.10f),
                            )
                        },
                        innerShadow = {
                            if (colors.isDark) {
                                InnerShadow(
                                    radius = 8.dp,
                                    offset = DpOffset(0.dp, 1.3.dp),
                                    color = Color.White.copy(alpha = 0.045f),
                                    blendMode = BlendMode.Plus,
                                )
                            } else {
                                InnerShadow(
                                    radius = 8.dp,
                                    offset = DpOffset(0.dp, 1.2.dp),
                                    color = Color.Black.copy(alpha = 0.055f),
                                )
                            }
                        },
                        onDrawSurface = {
                            val tint = if (colors.isDark) {
                                Color(0xFF3A3A42).copy(alpha = 0.30f)
                            } else {
                                Color.White.copy(alpha = lerp(0.18f, 0.24f, smoothDarkOverlapState.value))
                            }
                            drawRect(tint)
                            drawRect(dockTopSheen)
                        }
                    )
                    .clip(CircleShape)
                    .drawWithContent {
                        drawContent()
                        val p = pressProgressState.value
                        val strokePx = lerp(0.85f, 1.05f, p).dp.toPx()
                        val half = strokePx * 0.5f
                        val r = (size.height * 0.5f - half).coerceAtLeast(0f)
                        val rimBrush = if (colors.isDark) {
                            Brush.verticalGradient(
                                0.00f to Color.White.copy(alpha = lerp(0.32f, 0.42f, p)),
                                0.45f to Color.White.copy(alpha = lerp(0.10f, 0.16f, p)),
                                1.00f to Color.White.copy(alpha = lerp(0.22f, 0.30f, p)),
                            )
                        } else {
                            Brush.verticalGradient(
                                0.00f to Color.Black.copy(alpha = lerp(0.12f, 0.18f, p)),
                                0.50f to Color.Black.copy(alpha = lerp(0.08f, 0.14f, p)),
                                1.00f to Color.Black.copy(alpha = lerp(0.16f, 0.24f, p)),
                            )
                        }
                        drawRoundRect(
                            brush = rimBrush,
                            topLeft = Offset(half, half),
                            size = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = strokePx),
                        )
                    }
            )

            // Layer 2: Resting unselected tab icons & labels (visible outside the sliding glass oval)
            val restInkColor = if (colors.isDark) colors.labelSecondary else Color(0xFF141418)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = restInkColor,
                            modifier = Modifier.size(23.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = restInkColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Layer 3: Offscreen-only Accent Blue active tab icons & labels (alpha=0.001f keeps draw pass alive
            // while rendering 0/255 on screen; layerBackdrop captures at full 1.0f opacity for the glass lens!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.001f }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .layerBackdrop(navBarActiveIconsBackdrop),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val isHovered = index == activePreviewIndex
                        val itemScaleState = animateFloatAsState(
                            targetValue = if (isHovered && isPressedOrDragging) 1.05f else 1.0f,
                            animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMedium),
                            label = "tab_item_scale"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val s = itemScaleState.value
                                    scaleX = s
                                    scaleY = s
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = item.selectedIcon,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(23.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.label,
                                color = colors.accentBlue,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Unclipped interactive layer ON TOP hosting the overflowing Liquid Glass magnifying lens pill
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
            ) {
                val count = items.size.coerceAtLeast(1)
                val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val itemWidthPx = totalWidthPx / count

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(count, totalWidthPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startX = down.position.x
                                var totalDragX = 0f
                                var isScrubbing = false
                                var lastTickIdx = latestSelected
                                isPressedOrDragging = true
                                rawDragVelocity = 0f

                                // On press, move preview oval gently under finger without switching page yet
                                val downTabIdx = (startX / itemWidthPx).toInt().coerceIn(0, count - 1)
                                if (downTabIdx != latestSelected) {
                                    activePreviewIndex = downTabIdx
                                    lastTickIdx = downTabIdx
                                    scope.launch {
                                        pillFractionAnim.animateTo(
                                            downTabIdx.toFloat(),
                                            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                        )
                                    }
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        // Commit tab switch ONLY upon releasing the finger!
                                        val releaseSlot = if (isScrubbing) livePillSlot else pillFractionAnim.value
                                        val finalIdx = if (isScrubbing) {
                                            releaseSlot.roundToInt().coerceIn(0, count - 1)
                                        } else {
                                            (change.position.x / itemWidthPx).toInt().coerceIn(0, count - 1)
                                        }
                                        isPressedOrDragging = false
                                        rawDragVelocity = 0f
                                        activePreviewIndex = finalIdx
                                        if (finalIdx != latestSelected) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSelect(finalIdx)
                                        }
                                        scope.launch {
                                            if (isScrubbing) {
                                                pillFractionAnim.snapTo(releaseSlot)
                                                isScrubbingPill = false
                                            }
                                            pillFractionAnim.animateTo(
                                                targetValue = finalIdx.toFloat(),
                                                animationSpec = spring(
                                                    dampingRatio = 0.70f,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                        break
                                    }

                                    val delta = change.positionChange()
                                    totalDragX += abs(delta.x)
                                    if (!isScrubbing && totalDragX > 8f) {
                                        isScrubbing = true
                                        isScrubbingPill = true
                                    }
                                    if (isScrubbing) {
                                        change.consume()
                                        // Smoothly track horizontal velocity for subtle water-droplet stretch
                                        val velSample = (delta.x / itemWidthPx * 6.5f).coerceIn(-1f, 1f)
                                        rawDragVelocity = (rawDragVelocity * 0.65f + velSample * 0.35f).coerceIn(-1f, 1f)
                                        dragMoveStamp++

                                        // Direct main-thread state write (zero coroutine dispatch lag, 120Hz finger lock!)
                                        val rawSlot = (change.position.x - itemWidthPx * 0.5f) / itemWidthPx
                                        val clampedSlot = rawSlot.coerceIn(-0.08f, (count - 1) + 0.08f)
                                        livePillSlot = clampedSlot

                                        val hoveredIdx = clampedSlot.roundToInt().coerceIn(0, count - 1)
                                        if (hoveredIdx != lastTickIdx) {
                                            lastTickIdx = hoveredIdx
                                            activePreviewIndex = hoveredIdx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    // Sliding active Liquid Glass magnifying oval lens sampling the tab bar layer (dock + icons/labels)!
                    // All animated states are read strictly in layout/draw/graphicsLayer phases -> 0 recompositions at 120fps.
                    Box(
                        modifier = Modifier
                            .layout { measurable, _ ->
                                val slot = if (isScrubbingPill) livePillSlot else pillFractionAnim.value
                                val p = pressProgressState.value
                                val stretchFactor = abs(smoothVelocityState.value)
                                val sx = lerp(1.0f, 1.15f, p) * (1f + stretchFactor * 0.08f)
                                val sy = lerp(1.0f, 1.18f, p) * (1f - stretchFactor * 0.07f)
                                val pillW = (itemWidthPx * sx).roundToInt().coerceAtLeast(1)
                                val pillH = (trackHeightPx * sy).roundToInt().coerceAtLeast(1)
                                val placeable = measurable.measure(Constraints.fixed(pillW, pillH))
                                layout(0, 0) {
                                    val centerX = (slot + 0.5f) * itemWidthPx
                                    val x = (centerX - pillW * 0.5f).roundToInt()
                                    val y = ((trackHeightPx - pillH) * 0.5f).roundToInt()
                                    placeable.place(x, y)
                                }
                            }
                            .drawBackdrop(
                                backdrop = pillLensBackdrop,
                                shape = { CircleShape },
                                effects = {
                                    val p = pressProgressState.value
                                    vibrancy()
                                    colorControls(
                                        brightness = if (colors.isDark) {
                                            lerp(0.03f, 0.045f, p)
                                        } else {
                                            lerp(0.00f, 0.012f, p)
                                        },
                                        contrast = if (colors.isDark) {
                                            lerp(1.03f, 1.06f, p)
                                        } else {
                                            lerp(1.01f, 1.045f, p)
                                        },
                                        saturation = if (colors.isDark) {
                                            lerp(1.10f, 1.24f, p)
                                        } else {
                                            lerp(1.06f, 1.24f, p)
                                        },
                                    )
                                    if (p > 0.01f) {
                                        inwardPinchLens(
                                            refractionHeight = lerp(0f, 18.5f, p).dp.toPx(),
                                            refractionAmount = lerp(0f, 2.7f, p).dp.toPx(),
                                            horizHeight = lerp(0f, 12.0f, p).dp.toPx(),
                                            horizAmount = lerp(0f, 11.5f, p).dp.toPx(),
                                            depthEffect = 0.32f,
                                            chromaticAberration = 0.72f,
                                        )
                                    }
                                },
                                highlight = {
                                    val p = pressProgressState.value
                                    val dynamicHighlightAngle = 45f + smoothVelocityState.value * 24f
                                    if (colors.isDark) {
                                        Highlight(
                                            width = lerp(0.55f, 1.00f, p).dp,
                                            blurRadius = lerp(0.45f, 0.70f, p).dp,
                                            alpha = lerp(0.42f, 0.66f, p),
                                            style = HighlightStyle.Default(
                                                color = Color.White.copy(alpha = lerp(0.16f, 0.26f, p)),
                                                blendMode = BlendMode.Plus,
                                                angle = dynamicHighlightAngle,
                                                falloff = lerp(1.65f, 1.42f, p),
                                            )
                                        )
                                    } else {
                                        Highlight(
                                            width = lerp(0.55f, 1.05f, p).dp,
                                            blurRadius = lerp(0.45f, 0.75f, p).dp,
                                            alpha = lerp(0.32f, 0.62f, p),
                                            style = HighlightStyle.Default(
                                                color = Color.White.copy(alpha = lerp(0.32f, 0.46f, p)),
                                                blendMode = BlendMode.SrcOver,
                                                angle = dynamicHighlightAngle,
                                                falloff = lerp(1.60f, 1.40f, p),
                                            )
                                        )
                                    }
                                },
                                shadow = {
                                    val p = pressProgressState.value
                                    Shadow(
                                        radius = lerp(0f, 9.5f, p).dp,
                                        offset = DpOffset(0.dp, lerp(0f, 3.5f, p).dp),
                                        color = Color.Black.copy(alpha = if (colors.isDark) lerp(0f, 0.36f, p) else lerp(0f, 0.18f, p)),
                                    )
                                },
                                innerShadow = {
                                    val p = pressProgressState.value
                                    if (colors.isDark) {
                                        InnerShadow(
                                            radius = lerp(4.5f, 7.2f, p).dp,
                                            offset = DpOffset(0.dp, lerp(0.7f, 1.2f, p).dp),
                                            color = Color.White.copy(alpha = lerp(0.025f, 0.042f, p)),
                                            blendMode = BlendMode.Plus,
                                        )
                                    } else {
                                        InnerShadow(
                                            radius = lerp(3.5f, 6.5f, p).dp,
                                            offset = DpOffset(0.dp, lerp(0.5f, 1.1f, p).dp),
                                            color = Color.Black.copy(alpha = lerp(0.025f, 0.045f, p)),
                                        )
                                    }
                                },
                                onDrawSurface = {
                                    val p = pressProgressState.value
                                    if (colors.isDark) {
                                        drawRect(Color.White.copy(alpha = lerp(0.12f, 0.0f, p)))
                                    } else {
                                        // Calm frosted silver capsule at rest -> 100% pure crystal water droplet when held!
                                        drawRect(Color(0xFFD8DCE6).copy(alpha = lerp(0.34f, 0.0f, p)))
                                    }
                                    // Crisp edge-only top & bottom glass meniscus (center 14%-88% stays crystal clear)
                                    drawRect(
                                        brush = pillTopMeniscusBrush,
                                        alpha = if (colors.isDark) lerp(0.045f, 0.085f, p) else lerp(0.12f, 0.16f, p),
                                    )
                                    drawRect(
                                        brush = pillBottomMeniscusBrush,
                                        alpha = if (colors.isDark) lerp(0.02f, 0.04f, p) else lerp(0.015f, 0.03f, p),
                                    )
                                }
                            )
                            .clip(CircleShape)
                            .drawWithContent {
                                drawContent()
                                val p = pressProgressState.value
                                val strokePx = (if (colors.isDark) lerp(0.45f, 0.62f, p) else lerp(0.50f, 0.62f, p)).dp.toPx()
                                val half = strokePx * 0.5f
                                val r = (size.height * 0.5f - half).coerceAtLeast(0f)
                                val borderBrush = if (colors.isDark) {
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = lerp(0.12f, 0.24f, p)),
                                            Color.White.copy(alpha = lerp(0.03f, 0.08f, p)),
                                            Color.White.copy(alpha = 0.02f),
                                            Color.White.copy(alpha = lerp(0.06f, 0.16f, p)),
                                        )
                                    )
                                } else {
                                    Brush.linearGradient(
                                        0.00f to Color.White.copy(alpha = lerp(0.24f, 0.34f, p)),
                                        0.48f to Color.Black.copy(alpha = lerp(0.04f, 0.09f, p)),
                                        1.00f to Color.Black.copy(alpha = lerp(0.06f, 0.13f, p)),
                                        start = Offset.Zero,
                                        end = Offset.Infinite,
                                    )
                                }
                                drawRoundRect(
                                    brush = borderBrush,
                                    topLeft = Offset(half, half),
                                    size = Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
                                    cornerRadius = CornerRadius(r, r),
                                    style = Stroke(width = strokePx),
                                )
                            }
                    )
                }
            }
        }
    }
}

/**
 * iOS 26-inspired Liquid Glass interactive scrubber:
 * - Track gently swells from 4dp -> 6dp while scrubbing.
 * - Sleek glossy capsule thumb smoothly blooms into a translucent crystal glass droplet while
 *   dragged, revealing the glowing accent track right through the lens with a curved specular rim!
 */
@Composable
fun AppleSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    activeTrackColor: Color = TimetableTheme.colors.accentBlue,
    trackHeightRest: Dp = 4.2.dp,
    trackHeightActive: Dp = 6.2.dp,
    thumbWidth: Dp = 24.dp,
    thumbHeight: Dp = 16.dp,
    scrollSafe: Boolean = false,
) {
    val colors = TimetableTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val clamped = value.coerceIn(0f, 1f)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isInteracting by remember { mutableStateOf(false) }
    var isLocalDragging by remember { mutableStateOf(false) }
    var localDragValue by remember { mutableFloatStateOf(clamped) }
    val latestClamped by rememberUpdatedState(clamped)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val thumbWidthPx = with(density) { thumbWidth.toPx() }
    val thumbHitHalfPx = with(density) { 28.dp.toPx() }
    val offsetBlendDistPx = with(density) { 36.dp.toPx() }

    val displayValue = if (isLocalDragging) localDragValue else clamped

    val activeProgressState = animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "slider_droplet_progress"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(scrollSafe, thumbWidthPx) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.isConsumed) return@awaitEachGesture

                    val travelPx = (widthPx - thumbWidthPx).coerceAtLeast(1f)
                    val startX = down.position.x
                    val startY = down.position.y
                    val startVal = latestClamped
                    val currentThumbCenterX = thumbWidthPx * 0.5f + startVal * travelPx
                    val initialThumbOffset = startX - currentThumbCenterX
                    val startedNearThumb = abs(initialThumbOffset) <= thumbHitHalfPx

                    var isDragging = false
                    var dragAnchorX = startX
                    var dragAnchorVal = startVal
                    var exceededSlop = false
                    var lastHitEdge = -1

                    fun emitNorm(rawNorm: Float) {
                        val next = rawNorm.coerceIn(0f, 1f)
                        localDragValue = next
                        val edge = when {
                            next <= 0.002f -> 0
                            next >= 0.998f -> 1
                            else -> -1
                        }
                        if (edge != -1 && edge != lastHitEdge) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        lastHitEdge = edge
                        latestOnChange(next)
                    }

                    fun computeDragNorm(x: Float): Float {
                        return if (!scrollSafe) {
                            (x - thumbWidthPx * 0.5f) / travelPx
                        } else if (startedNearThumb) {
                            // Zero-jump start when grabbing thumb, smoothly aligning to finger center over 36dp
                            val blend = (abs(x - startX) / offsetBlendDistPx).coerceIn(0f, 1f)
                            val targetCenterX = x - initialThumbOffset * (1f - blend)
                            (targetCenterX - thumbWidthPx * 0.5f) / travelPx
                        } else {
                            // Started away from thumb in scrollSafe mode: relative fine-tune without teleporting!
                            dragAnchorVal + (x - dragAnchorX) / travelPx
                        }
                    }

                    if (!scrollSafe && startedNearThumb) {
                        isInteracting = true
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                if (isDragging) {
                                    isInteracting = false
                                    isLocalDragging = false
                                    latestOnFinished()
                                } else if (!scrollSafe && !exceededSlop && !change.isConsumed) {
                                    // Intentional tap on non-scrollable bars (progress / brightness)
                                    emitNorm((change.position.x - thumbWidthPx * 0.5f) / travelPx)
                                    latestOnFinished()
                                    isInteracting = false
                                } else {
                                    isInteracting = false
                                }
                                break
                            }

                            if (!isDragging) {
                                if (change.isConsumed) {
                                    isInteracting = false
                                    break
                                }
                                val dx = change.position.x - startX
                                val dy = change.position.y - startY
                                val absDx = abs(dx)
                                val absDy = abs(dy)

                                val vertThreshold = if (scrollSafe) touchSlop * 0.55f else touchSlop * 0.85f
                                val horizThreshold = if (scrollSafe) {
                                    if (startedNearThumb) touchSlop * 0.65f else touchSlop * 1.10f
                                } else {
                                    touchSlop * 0.45f
                                }

                                if (absDy > vertThreshold && absDy >= absDx * (if (scrollSafe) 0.85f else 1.15f)) {
                                    // Vertical scroll intent: immediately yield to parent scrollable!
                                    exceededSlop = true
                                    isInteracting = false
                                    break
                                }

                                if (absDx > horizThreshold && absDx > absDy * (if (scrollSafe) 1.30f else 1.05f)) {
                                    exceededSlop = true
                                    isDragging = true
                                    isInteracting = true
                                    isLocalDragging = true
                                    dragAnchorX = change.position.x
                                    dragAnchorVal = startVal
                                    localDragValue = startVal
                                    change.consume()
                                    if (scrollSafe) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    emitNorm(computeDragNorm(change.position.x))
                                }
                            } else {
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                    emitNorm(computeDragNorm(change.position.x))
                                }
                            }
                        }
                    } finally {
                        isInteracting = false
                        isLocalDragging = false
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Recessed translucent track + active fill drawn in a single pass (zero per-frame recomposition!)
        val activeFillBrush = remember(activeTrackColor) {
            Brush.verticalGradient(
                0.0f to activeTrackColor.copy(alpha = 0.92f),
                0.45f to activeTrackColor,
                1.0f to activeTrackColor,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeightActive)
                .drawBehind {
                    val p = activeProgressState.value
                    val hPx = lerp(trackHeightRest.toPx(), trackHeightActive.toPx(), p)
                    val topY = (size.height - hPx) * 0.5f
                    val cr = CornerRadius(hPx * 0.5f, hPx * 0.5f)
                    val bgColor = if (colors.isDark) {
                        Color.White.copy(alpha = lerp(0.18f, 0.24f, p))
                    } else {
                        Color.Black.copy(alpha = lerp(0.12f, 0.16f, p))
                    }
                    drawRoundRect(color = bgColor, topLeft = Offset(0f, topY), size = Size(size.width, hPx), cornerRadius = cr)
                    val fillW = (size.width * displayValue.coerceAtLeast(0.006f)).coerceAtMost(size.width)
                    drawRoundRect(brush = activeFillBrush, topLeft = Offset(0f, topY), size = Size(fillW, hPx), cornerRadius = cr)
                }
        )
        // Liquid Glass interactive droplet thumb
        val thumbAmbient = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.18f)
        val thumbSpot = Color.Black.copy(alpha = if (colors.isDark) 0.50f else 0.22f)
        Box(
            modifier = Modifier
                .offset {
                    val maxTravelPx = (widthPx - thumbWidthPx).coerceAtLeast(0f)
                    IntOffset((maxTravelPx * displayValue).roundToInt(), 0)
                }
                .size(width = thumbWidth, height = thumbHeight)
                .graphicsLayer {
                    val p = activeProgressState.value
                    scaleX = lerp(1.0f, 1.24f, p)
                    scaleY = lerp(1.0f, 1.30f, p)
                    shadowElevation = lerp(4.5f, 8.5f, p).dp.toPx()
                    shape = CircleShape
                    ambientShadowColor = thumbAmbient
                    spotShadowColor = thumbSpot
                    clip = true
                }
                .drawBehind {
                    val p = activeProgressState.value
                    val coreAlpha = if (colors.isDark) lerp(0.95f, 0.22f, p) else lerp(0.98f, 0.26f, p)
                    drawRect(Color.White.copy(alpha = coreAlpha))
                    drawRect(
                        Brush.verticalGradient(
                            0.00f to Color.White.copy(alpha = lerp(0.50f, 0.62f, p)),
                            0.38f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1.00f to if (colors.isDark) {
                                Color.White.copy(alpha = lerp(0.12f, 0.28f, p))
                            } else {
                                Color.Black.copy(alpha = lerp(0.05f, 0.09f, p))
                            }
                        )
                    )
                    val rimBrush = Brush.linearGradient(
                        colors = if (colors.isDark) {
                            listOf(
                                Color.White.copy(alpha = lerp(0.36f, 0.62f, p)),
                                Color.White.copy(alpha = lerp(0.12f, 0.20f, p)),
                                Color.Black.copy(alpha = 0.18f),
                                Color.White.copy(alpha = lerp(0.22f, 0.44f, p)),
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.85f),
                                Color.White.copy(alpha = lerp(0.48f, 0.65f, p)),
                                Color.Black.copy(alpha = lerp(0.10f, 0.14f, p)),
                                Color.White.copy(alpha = lerp(0.65f, 0.78f, p)),
                            )
                        }
                    )
                    val outline = CircleShape.createOutline(size, layoutDirection, this)
                    drawOutline(outline = outline, brush = rimBrush, style = Stroke(width = lerp(0.7f, 1.25f, p).dp.toPx()))
                }
        )
    }
}

/**
 * iOS 26-style Draggable Liquid Glass Segmented Control:
 * Supports BOTH instant tap AND press-and-drag scrubbing across parallel options!
 * While held or dragged, the active glass capsule elastically swells slightly past the track,
 * melts into a crystal translucent droplet with velocity-reactive stretch & luminous refraction rim,
 * emits subtle haptic ticks as it glides over each option, and commits on finger release.
 */
@Composable
fun LiquidGlassSegmentedControl(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    fontSizeSp: Float = 13f,
    itemHeight: Dp = 34.dp,
    accentPill: Boolean = false,
) {
    val colors = TimetableTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val count = items.size.coerceAtLeast(1)
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val latestSelected by rememberUpdatedState(safeSelected)
    val latestOnSelect by rememberUpdatedState(onSelect)

    var isPressedOrDragging by remember { mutableStateOf(false) }
    var previewIndex by remember(safeSelected) { mutableIntStateOf(safeSelected) }
    val slideAnim = remember { Animatable(safeSelected.toFloat()) }

    // Velocity-reactive liquid stretch while dragging (auto-settles when finger holds still)
    var rawDragVelocity by remember { mutableFloatStateOf(0f) }
    var dragMoveStamp by remember { mutableIntStateOf(0) }
    LaunchedEffect(dragMoveStamp, isPressedOrDragging) {
        if (!isPressedOrDragging) {
            rawDragVelocity = 0f
        } else if (abs(rawDragVelocity) > 0.01f) {
            delay(70L)
            rawDragVelocity = 0f
        }
    }
    val smoothVelocityState = animateFloatAsState(
        targetValue = if (isPressedOrDragging) rawDragVelocity else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "seg_drag_velocity"
    )

    LaunchedEffect(safeSelected) {
        if (!isPressedOrDragging) {
            previewIndex = safeSelected
            slideAnim.animateTo(
                targetValue = safeSelected.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val pressProgressState = animateFloatAsState(
        targetValue = if (isPressedOrDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "seg_lens_press"
    )

    val trackShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val pillShape = remember(cornerRadius) { RoundedCornerShape((cornerRadius - 2.5.dp).coerceAtLeast(8.dp)) }
    val trackBg = if (colors.isDark) Color.White.copy(alpha = 0.085f) else Color.Black.copy(alpha = 0.065f)
    val trackBorder = if (colors.isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.14f)

    // Outer Box is intentionally UNCLIPPED so the crystal glass pill smoothly overflows above/below when dragged!
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(itemHeight + 6.dp),
        contentAlignment = Alignment.Center
    ) {
        // Recessed translucent track background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(trackShape)
                .background(trackBg)
                .border(0.65.dp, trackBorder, trackShape)
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
        ) {
            val itemWidthDp = maxWidth / count
            val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val itemWidthPx = totalWidthPx / count

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(count, totalWidthPx) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.isConsumed) return@awaitEachGesture
                            val startX = down.position.x
                            val startY = down.position.y
                            var isScrubbing = false
                            var cancelledByScroll = false
                            var movedPastSlop = false
                            var lastTickIdx = latestSelected
                            rawDragVelocity = 0f

                            // Only swell glass lens immediately if pressing the active pill; avoid jumping on vertical scroll!
                            val downIdx = (startX / itemWidthPx).toInt().coerceIn(0, count - 1)
                            if (downIdx == latestSelected) {
                                isPressedOrDragging = true
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        isPressedOrDragging = false
                                        rawDragVelocity = 0f
                                        if (!cancelledByScroll && !change.isConsumed) {
                                            val finalIdx = if (isScrubbing) {
                                                slideAnim.value.roundToInt().coerceIn(0, count - 1)
                                            } else if (!movedPastSlop) {
                                                (change.position.x / itemWidthPx).toInt().coerceIn(0, count - 1)
                                            } else {
                                                latestSelected
                                            }
                                            previewIndex = finalIdx
                                            if (finalIdx != latestSelected) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                latestOnSelect(finalIdx)
                                            }
                                            scope.launch {
                                                slideAnim.animateTo(
                                                    targetValue = finalIdx.toFloat(),
                                                    animationSpec = spring(
                                                        dampingRatio = 0.70f,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                        } else {
                                            previewIndex = latestSelected
                                            scope.launch {
                                                slideAnim.animateTo(
                                                    targetValue = latestSelected.toFloat(),
                                                    animationSpec = spring(
                                                        dampingRatio = 0.72f,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                        }
                                        break
                                    }

                                    val dx = change.position.x - startX
                                    val dy = change.position.y - startY
                                    if (!isScrubbing) {
                                        if (change.isConsumed || (abs(dy) > touchSlop * 0.65f && abs(dy) > abs(dx) * 1.05f)) {
                                            // Parent vertical scroll claimed gesture: restore committed selection & yield!
                                            cancelledByScroll = true
                                            movedPastSlop = true
                                            isPressedOrDragging = false
                                            previewIndex = latestSelected
                                            scope.launch {
                                                slideAnim.animateTo(
                                                    targetValue = latestSelected.toFloat(),
                                                    animationSpec = spring(
                                                        dampingRatio = 0.72f,
                                                        stiffness = Spring.StiffnessMedium
                                                    )
                                                )
                                            }
                                            break
                                        }
                                        if (abs(dx) > touchSlop * 0.65f && abs(dx) > abs(dy) * 1.25f) {
                                            isScrubbing = true
                                            movedPastSlop = true
                                            isPressedOrDragging = true
                                        }
                                    }
                                    if (isScrubbing) {
                                        val delta = change.positionChange()
                                        change.consume()
                                        val velSample = (delta.x / itemWidthPx * 6.5f).coerceIn(-1f, 1f)
                                        rawDragVelocity = (rawDragVelocity * 0.65f + velSample * 0.35f).coerceIn(-1f, 1f)
                                        dragMoveStamp++

                                        val rawSlot = (change.position.x - itemWidthPx * 0.5f) / itemWidthPx
                                        val clampedSlot = rawSlot.coerceIn(-0.08f, (count - 1) + 0.08f)
                                        scope.launch { slideAnim.snapTo(clampedSlot) }

                                        val hoveredIdx = clampedSlot.roundToInt().coerceIn(0, count - 1)
                                        if (hoveredIdx != lastTickIdx) {
                                            lastTickIdx = hoveredIdx
                                            previewIndex = hoveredIdx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            } finally {
                                isPressedOrDragging = false
                                rawDragVelocity = 0f
                            }
                        }
                    }
            ) {
                // Sliding & elastically blooming Liquid Glass indicator capsule (zero per-frame recomposition!)
                val pillAmbientColor = if (accentPill) colors.accentBlue.copy(alpha = 0.36f) else Color.Black.copy(alpha = 0.16f)
                val pillSpotColor = if (accentPill) colors.accentBlue.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.22f)
                Box(
                    modifier = Modifier
                        .offset { IntOffset((slideAnim.value * itemWidthPx).roundToInt(), 0) }
                        .width(itemWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val p = pressProgressState.value
                            val stretch = abs(smoothVelocityState.value)
                            scaleX = lerp(1.0f, 1.07f, p) * (1f + stretch * 0.055f)
                            scaleY = lerp(1.0f, 1.18f, p) * (1f - stretch * 0.032f)
                            shadowElevation = lerp(1.5f, 7.5f, p).dp.toPx()
                            shape = pillShape
                            ambientShadowColor = pillAmbientColor
                            spotShadowColor = pillSpotColor
                            clip = true
                        }
                        .drawBehind {
                            val p = pressProgressState.value
                            val fill = when {
                                accentPill -> colors.accentBlue.copy(alpha = lerp(0.96f, 0.72f, p))
                                colors.isDark -> Color.White.copy(alpha = lerp(0.20f, 0.13f, p))
                                else -> Color.White.copy(alpha = lerp(0.84f, 0.42f, p))
                            }
                            drawRect(fill)
                            drawRect(
                                Brush.verticalGradient(
                                    0.00f to Color.White.copy(
                                        alpha = when {
                                            accentPill -> lerp(0.20f, 0.36f, p)
                                            colors.isDark -> lerp(0.13f, 0.24f, p)
                                            else -> lerp(0.38f, 0.52f, p)
                                        }
                                    ),
                                    0.42f to Color.Transparent,
                                    0.82f to Color.Transparent,
                                    1.00f to if (colors.isDark || accentPill) {
                                        Color.White.copy(alpha = lerp(0.03f, 0.14f, p))
                                    } else {
                                        Color.Black.copy(alpha = lerp(0.03f, 0.07f, p))
                                    }
                                )
                            )
                            val rim = when {
                                accentPill -> Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = lerp(0.26f, 0.56f, p)),
                                        Color.White.copy(alpha = lerp(0.08f, 0.18f, p)),
                                        Color.White.copy(alpha = lerp(0.16f, 0.42f, p)),
                                    )
                                )
                                colors.isDark -> Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = lerp(0.20f, 0.44f, p)),
                                        Color.White.copy(alpha = lerp(0.06f, 0.14f, p)),
                                        Color.White.copy(alpha = lerp(0.12f, 0.30f, p)),
                                    )
                                )
                                else -> Brush.linearGradient(
                                    0.00f to Color.Black.copy(alpha = lerp(0.13f, 0.17f, p)),
                                    0.55f to Color.Black.copy(alpha = lerp(0.16f, 0.20f, p)),
                                    1.00f to Color.Black.copy(alpha = lerp(0.22f, 0.26f, p)),
                                    start = Offset.Zero,
                                    end = Offset.Infinite,
                                )
                            }
                            val outline = pillShape.createOutline(size, layoutDirection, this)
                            drawOutline(outline = outline, brush = rim, style = Stroke(width = lerp(0.7f, 1.05f, p).dp.toPx()))
                        }
                )

                // Segment labels
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { idx, label ->
                        val selected = idx == previewIndex
                        val textColor by animateColorAsState(
                            targetValue = when {
                                selected && accentPill -> Color.White
                                selected -> colors.labelPrimary
                                else -> colors.labelSecondary
                            },
                            animationSpec = tween(160),
                            label = "seg_text_color"
                        )
                        val labelScaleState = animateFloatAsState(
                            targetValue = if (selected && isPressedOrDragging) 1.06f else 1.0f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                            label = "seg_label_scale"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val s = labelScaleState.value
                                    scaleX = s
                                    scaleY = s
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = textColor,
                                fontSize = fontSizeSp.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * iOS 26-style seamless Progressive Variable Blur at the top edge (status bar + soft feather zone).
 * Stacks 3 smoothly alpha-masked RenderEffect blur bands (6dp -> 14dp -> 24dp) via Offscreen DstIn
 * masking so scrolled content melts naturally into creamy blur behind the status bar with zero hard edge!
 */
@Composable
fun TopProgressiveBlurEdge(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    extraFeatherHeight: Dp = 24.dp,
    tintColor: Color = TimetableTheme.colors.background,
) {
    val colors = TimetableTheme.colors
    val liveStatusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarHeight = LocalStableStatusBarTop.current
    val statusBarHeight = if (stableStatusBarHeight > 0.dp) stableStatusBarHeight else liveStatusBarHeight
    val totalHeight = statusBarHeight + extraFeatherHeight

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) {
        // Band 1: Full height gentle blur (7dp) fading smoothly to zero before static header titles
        ProgressiveBlurBand(
            backdrop = backdrop,
            blurRadius = 7.dp,
            height = totalHeight,
            maskStops = arrayOf(
                0.00f to Color.Black,
                0.50f to Color.Black,
                0.76f to Color.Black.copy(alpha = 0.48f),
                1.00f to Color.Transparent,
            )
        )

        // Band 2: Upper 82% medium creamy blur (15dp) fading smoothly
        ProgressiveBlurBand(
            backdrop = backdrop,
            blurRadius = 15.dp,
            height = totalHeight * 0.82f,
            maskStops = arrayOf(
                0.00f to Color.Black,
                0.46f to Color.Black,
                0.74f to Color.Black.copy(alpha = 0.42f),
                1.00f to Color.Transparent,
            )
        )

        // Band 3: Status-bar zone dense blur (24dp) melting seamlessly into band 2
        ProgressiveBlurBand(
            backdrop = backdrop,
            blurRadius = 24.dp,
            height = totalHeight * 0.64f,
            maskStops = arrayOf(
                0.00f to Color.Black,
                0.48f to Color.Black,
                0.78f to Color.Black.copy(alpha = 0.32f),
                1.00f to Color.Transparent,
            )
        )

        // Subtle atmospheric top tint keeping status bar clock & icons crisp on any book cover
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to tintColor.copy(alpha = if (colors.isDark) 0.52f else 0.44f),
                        0.52f to tintColor.copy(alpha = if (colors.isDark) 0.22f else 0.18f),
                        0.82f to tintColor.copy(alpha = if (colors.isDark) 0.05f else 0.04f),
                        1.00f to Color.Transparent,
                    )
                )
        )
    }
}

@Composable
private fun ProgressiveBlurBand(
    backdrop: Backdrop,
    blurRadius: Dp,
    height: Dp,
    maskStops: Array<Pair<Float, Color>>,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(colorStops = maskStops),
                    blendMode = BlendMode.DstIn
                )
            }
            .drawPlainBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {
                    blur(blurRadius.toPx())
                }
            )
    )
}

/**
 * High-FPS (120Hz) GPU-accelerated Liquid Glass surface builder used by morphing buttons & popovers:
 * Keeps layout size, shape, AGSL RenderEffect, Highlight layer, and InnerShadow layer 100% STATIC
 * across animation frames while delegating all scale/translation/alpha motion to `layerBlock`,
 * where `kyant0/backdrop`'s `InverseLayerScope` automatically keeps background refraction locked!
 */
@Composable
fun LiquidGlassMorphCard(
    backdrop: Backdrop?,
    shape: Shape,
    layerBlock: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 13.dp,
    refractionHeight: Dp = 20.dp,
    refractionAmount: Dp = 36.dp,
    darkSurfaceAlpha: Float = 0.76f,
    lightSurfaceAlpha: Float = 0.78f,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = TimetableTheme.colors
    val isLightOrb = !colors.isDark && shape == CircleShape
    val surfaceTint = remember(colors.isDark, darkSurfaceAlpha, lightSurfaceAlpha, isLightOrb) {
        when {
            colors.isDark -> Color(0xFF141418).copy(alpha = darkSurfaceAlpha)
            isLightOrb -> Color(0xFFFDFDFF).copy(alpha = lightSurfaceAlpha.coerceAtLeast(0.65f))
            else -> Color(0xFFFDFDFF).copy(alpha = lightSurfaceAlpha)
        }
    }
    val topCausticSheen = remember(colors.isDark, isLightOrb) {
        if (isLightOrb) {
            Brush.linearGradient(
                0.00f to Color.White.copy(alpha = 0.28f),
                0.36f to Color.Transparent,
                0.78f to Color.Transparent,
                1.00f to Color.Black.copy(alpha = 0.035f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        } else {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = if (colors.isDark) 0.048f else 0.17f),
                0.30f to Color.Transparent,
                0.80f to Color.Transparent,
                1.00f to if (colors.isDark) Color.White.copy(alpha = 0.018f) else Color.Black.copy(alpha = 0.025f),
            )
        }
    }
    val rimBrush = remember(colors.isDark, isLightOrb) {
        if (colors.isDark) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.045f),
                    Color.White.copy(alpha = 0.018f),
                    Color.White.copy(alpha = 0.10f),
                )
            )
        } else if (isLightOrb) {
            // Exact match to LiquidGlassCircleButton & glass popover cards: airy pale hairline -> gently deepest at bottom-right
            Brush.linearGradient(
                0.00f to Color.Black.copy(alpha = 0.13f),
                0.45f to Color.Black.copy(alpha = 0.17f),
                1.00f to Color.Black.copy(alpha = 0.24f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        } else {
            // Continuous delicate light-black hairline around all Light-Mode Liquid Glass popovers & setting cards!
            Brush.linearGradient(
                0.00f to Color.Black.copy(alpha = 0.15f),
                0.50f to Color.Black.copy(alpha = 0.18f),
                1.00f to Color.Black.copy(alpha = 0.25f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
    }

    val glassModifier = if (backdrop != null) {
        Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    colorControls(
                        brightness = when {
                            colors.isDark -> 0.02f
                            isLightOrb -> 0.015f
                            else -> 0.02f
                        },
                        contrast = if (isLightOrb) 1.025f else 1.03f,
                        saturation = if (colors.isDark) 1.12f else 1.08f,
                    )
                    blur(blurRadius.toPx())
                    lens(
                        refractionHeight = refractionHeight.toPx(),
                        refractionAmount = refractionAmount.toPx(),
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                },
                highlight = if (colors.isDark) {
                    {
                        Highlight(
                            width = 0.7.dp,
                            blurRadius = 0.55.dp,
                            alpha = 0.84f,
                            style = HighlightStyle.Default(
                                color = Color.White.copy(alpha = 0.20f),
                                blendMode = BlendMode.Plus,
                                angle = 45f,
                                falloff = 1.65f,
                            )
                        )
                    }
                } else {
                    null
                },
                shadow = null,
                innerShadow = {
                    if (colors.isDark) {
                        InnerShadow(
                            radius = 9.5.dp,
                            offset = DpOffset(0.dp, 1.4.dp),
                            color = Color.White.copy(alpha = 0.04f),
                            blendMode = BlendMode.Plus,
                        )
                    } else if (isLightOrb) {
                        InnerShadow(
                            radius = 7.0.dp,
                            offset = DpOffset((-1.2).dp, (-1.2).dp),
                            color = Color.Black.copy(alpha = 0.055f),
                        )
                    } else {
                        InnerShadow(
                            radius = 9.5.dp,
                            offset = DpOffset(0.dp, 1.5.dp),
                            color = Color.Black.copy(alpha = 0.065f),
                        )
                    }
                },
                layerBlock = layerBlock,
                onDrawSurface = {
                    drawRect(surfaceTint)
                    drawRect(topCausticSheen)
                }
            )
            .clip(shape)
            .border(
                width = when {
                    isLightOrb -> 0.85.dp
                    !colors.isDark -> 0.85.dp
                    else -> 0.55.dp
                },
                brush = rimBrush,
                shape = shape
            )
    } else {
        Modifier
            .graphicsLayer(layerBlock)
            .clip(shape)
            .background(
                when {
                    colors.isDark -> Color(0xE818181C)
                    isLightOrb -> Color(0xDCFDFDFF)
                    else -> Color(0xF0F8F8FC)
                }
            )
            .background(topCausticSheen)
            .border(
                width = when {
                    isLightOrb -> 0.85.dp
                    !colors.isDark -> 0.85.dp
                    else -> 0.55.dp
                },
                brush = rimBrush,
                shape = shape
            )
    }

    Box(
        modifier = modifier.then(glassModifier),
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * iOS 26-style Liquid Glass Circular Button that morphs IN-PLACE into a floating glass popover
 * menu directly out of the circular button at locked 120 FPS (zero relayout, zero shader rebuild!).
 */
/**
 * Hides a trigger button while its anchored Liquid Morph popover is expanding, open, or collapsing
 * back into a droplet, then fades it back in cleanly right as the droplet lands on the button.
 */
val LocalActiveBookActionId = compositionLocalOf<String?> { null }

/**
 * Bespoke liquid-physics `•••` icon that physically participates in the popover morph:
 * - Expand: outer dots rush inward and coalesce into a swollen central liquid bead dipping into the neck, then dissolve.
 * - Collapse: waits until the collapsing dewdrop lands, then pops in as one bead and splits elastically back into 3 bouncy dots.
 */
@Composable
fun AnimatedLiquidDotsIcon(
    expanded: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val coalesce = remember { Animatable(if (expanded) 1f else 0f) }
    val dotsAlpha = remember { Animatable(if (expanded) 0f else 1f) }
    var lastExpanded by remember { mutableStateOf(expanded) }
    LaunchedEffect(expanded) {
        if (expanded == lastExpanded) return@LaunchedEffect
        lastExpanded = expanded
        kotlinx.coroutines.coroutineScope {
            if (expanded) {
                launch {
                    coalesce.animateTo(
                        targetValue = 0.62f,
                        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    kotlinx.coroutines.delay(18L)
                    dotsAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                    )
                }
            } else {
                kotlinx.coroutines.delay(140L)
                launch {
                    coalesce.snapTo(0.62f)
                    coalesce.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.54f,
                            stiffness = 360f,
                            visibilityThreshold = 0.002f,
                        )
                    )
                }
                launch {
                    dotsAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 115, easing = LinearOutSlowInEasing)
                    )
                }
            }
        }
    }
    Canvas(modifier = modifier.size(size)) {
        val a = dotsAlpha.value.coerceIn(0f, 1f)
        if (a <= 0.004f) return@Canvas
        val c = coalesce.value
        val cPos = c.coerceIn(0f, 1f)
        val dim = min(this.size.width, this.size.height)
        val dotR = dim * 0.092f
        val baseSpacing = dim * 0.255f
        val spacing = baseSpacing * (1f - c)
        val centerR = dotR * (1f - 0.12f * cPos)
        val sideR = dotR * (1f - 0.24f * cPos)
        val pullX = -2.dp.toPx() * cPos
        val pullY = 2.5.dp.toPx() * cPos
        val cx = this.size.width * 0.5f + pullX
        val cy = this.size.height * 0.5f + pullY
        val drawColor = tint.copy(alpha = tint.alpha * a)
        drawCircle(color = drawColor, radius = sideR, center = Offset(cx - spacing, cy))
        drawCircle(color = drawColor, radius = sideR, center = Offset(cx + spacing, cy))
        drawCircle(color = drawColor, radius = centerR, center = Offset(cx, cy))
    }
}

enum class MorphIconMotion {
    OrbPulse,
    GearSpin,
    GlobeYaw,
    DotsSqueeze,
    PillPress,
}

enum class MorphTriggerStyle {
    CircleGlass,
    BareIcon,
    PillCapsule,
    RowCard,
}

@Composable
fun Modifier.morphTriggerVisibility(
    expanded: Boolean,
    iconMotion: MorphIconMotion = MorphIconMotion.OrbPulse,
): Modifier {
    val catchDelayMs = when (iconMotion) {
        MorphIconMotion.PillPress -> 325
        else -> 340
    }
    val triggerAlphaState = animateFloatAsState(
        targetValue = if (expanded) 0f else 1f,
        animationSpec = if (expanded) {
            tween(durationMillis = 42, easing = FastOutLinearInEasing)
        } else {
            tween(durationMillis = 105, delayMillis = catchDelayMs, easing = LinearOutSlowInEasing)
        },
        label = "morph_trigger_alpha"
    )
    val exitScaleX = when (iconMotion) {
        MorphIconMotion.DotsSqueeze -> 1.18f
        MorphIconMotion.PillPress -> 0.94f
        MorphIconMotion.GlobeYaw -> 0.84f
        else -> 0.78f
    }
    val exitScaleY = when (iconMotion) {
        MorphIconMotion.DotsSqueeze -> 0.68f
        MorphIconMotion.PillPress -> 0.86f
        MorphIconMotion.GlobeYaw -> 0.84f
        else -> 0.78f
    }
    val exitRotZ = when (iconMotion) {
        MorphIconMotion.GearSpin -> 34f
        MorphIconMotion.OrbPulse -> 12f
        else -> 0f
    }
    val catchStartRotZ = when (iconMotion) {
        MorphIconMotion.GearSpin -> -26f
        MorphIconMotion.OrbPulse -> -10f
        else -> 0f
    }
    val exitRotY = if (iconMotion == MorphIconMotion.GlobeYaw) 38f else 0f
    val catchStartRotY = if (iconMotion == MorphIconMotion.GlobeYaw) -30f else 0f

    val triggerScaleX = remember { Animatable(if (expanded) exitScaleX else 1f) }
    val triggerScaleY = remember { Animatable(if (expanded) exitScaleY else 1f) }
    val triggerRotZ = remember { Animatable(if (expanded) exitRotZ else 0f) }
    val triggerRotY = remember { Animatable(if (expanded) exitRotY else 0f) }
    var lastExpanded by remember { mutableStateOf(expanded) }

    LaunchedEffect(expanded) {
        if (expanded == lastExpanded) return@LaunchedEffect
        lastExpanded = expanded
        kotlinx.coroutines.coroutineScope {
            if (expanded) {
                launch { triggerRotZ.animateTo(exitRotZ, tween(durationMillis = 45, easing = FastOutLinearInEasing)) }
                launch { triggerRotY.animateTo(exitRotY, tween(durationMillis = 45, easing = FastOutLinearInEasing)) }
                launch { triggerScaleX.animateTo(exitScaleX, tween(durationMillis = 45, easing = FastOutLinearInEasing)) }
                launch { triggerScaleY.animateTo(exitScaleY, tween(durationMillis = 45, easing = FastOutLinearInEasing)) }
            } else {
                kotlinx.coroutines.delay(catchDelayMs.toLong())
                launch {
                    triggerRotZ.snapTo(catchStartRotZ)
                    triggerRotZ.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = 260f, visibilityThreshold = 0.05f)
                    )
                }
                launch {
                    triggerRotY.snapTo(catchStartRotY)
                    triggerRotY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = 260f, visibilityThreshold = 0.05f)
                    )
                }
                launch {
                    triggerScaleX.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = 280f, visibilityThreshold = 0.001f)
                    )
                }
                launch {
                    triggerScaleY.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = 280f, visibilityThreshold = 0.001f)
                    )
                }
            }
        }
    }
    return this.graphicsLayer {
        alpha = triggerAlphaState.value
        scaleX = triggerScaleX.value
        scaleY = triggerScaleY.value
        rotationZ = triggerRotZ.value
        rotationY = triggerRotY.value
        if (iconMotion == MorphIconMotion.GlobeYaw) {
            cameraDistance = 12f * this.density
        }
    }
}

/**
 * Consumes pointer events during Initial pass when a morphing menu is collapsing/exiting so
 * taps over the fading menu footprint can never accidentally trigger inner buttons or rows.
 */
internal fun Modifier.blockChildPointerEvents(blocked: Boolean): Modifier =
    if (!blocked) {
        this
    } else {
        this.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }

// Pre-cached RoundedCornerShape buckets (0.5dp resolution, 0..64dp -> 129 entries)
// Eliminates per-frame RoundedCornerShape allocations while staying 100% CornerBasedShape-compatible for backdrop lens().
private val CachedRoundedCornerShapes = Array(129) { idx ->
    RoundedCornerShape((idx * 0.5f).dp)
}

internal fun cachedRoundedCornerShape(radiusDp: Float): RoundedCornerShape {
    val idx = (radiusDp * 2f).roundToInt().coerceIn(0, CachedRoundedCornerShapes.lastIndex)
    return CachedRoundedCornerShapes[idx]
}

/**
 * Zero-recomposition 120Hz Liquid Glass Morph Card:
 * - Reads animated shape & surface alpha strictly in Draw/GraphicsLayer phases via deferred lambdas.
 * - Keeps AGSL lens/blur `effects` strictly constant during morphing (no per-frame RenderEffect rebuilds),
 *   temporarily downshifting to 1-tap refraction (chromaticAberration = false) and lighter blur while
 *   `isActivelyMorphing` is true, then seamlessly restoring full chromatic dispersion + InnerShadow at rest.
 * - Uses pre-cached Brushes and Strokes in `onDrawSurface` for zero per-frame allocations.
 */
@Composable
internal fun LiquidGlassDynamicMorphCard(
    backdrop: Backdrop?,
    shapeProvider: () -> Shape,
    surfaceAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
    blurRadius: Dp = 13.dp,
    refractionHeight: Dp = 20.dp,
    refractionAmount: Dp = 36.dp,
    isLightOrb: Boolean = false,
    isActivelyMorphing: Boolean = false,
    morphSheenProgressProvider: (() -> Float)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    layerBlock: GraphicsLayerScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = TimetableTheme.colors
    val isDark = colors.isDark
    val density = LocalDensity.current
    val surfaceBaseColor = remember(isDark, isLightOrb) {
        if (isDark) Color(0xFF141418) else Color(0xFFFDFDFF)
    }
    val topCausticSheen = remember(isDark, isLightOrb) {
        if (isDark) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = 0.08f),
                0.18f to Color.Transparent,
                0.85f to Color.Transparent,
                1.00f to Color.Black.copy(alpha = 0.14f),
            )
        } else if (isLightOrb) {
            Brush.linearGradient(
                0.00f to Color.White.copy(alpha = 0.34f),
                0.38f to Color.Transparent,
                0.76f to Color.Transparent,
                1.00f to Color.Black.copy(alpha = 0.06f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        } else {
            Brush.linearGradient(
                0.00f to Color.White.copy(alpha = 0.28f),
                0.28f to Color.Transparent,
                0.76f to Color.Transparent,
                1.00f to Color.Black.copy(alpha = 0.045f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
    }
    val cachedSheenHighlightBrush = remember {
        Brush.linearGradient(
            0.00f to Color.White,
            0.55f to Color.White.copy(alpha = 0.32f),
            1.00f to Color.Transparent,
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }
    val rimBrush = remember(isDark, isLightOrb) {
        if (isDark) {
            Brush.linearGradient(
                0.00f to Color.White.copy(alpha = 0.28f),
                0.30f to Color.White.copy(alpha = 0.08f),
                0.70f to Color.White.copy(alpha = 0.05f),
                1.00f to Color.White.copy(alpha = 0.16f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        } else if (isLightOrb) {
            Brush.linearGradient(
                0.00f to Color.Black.copy(alpha = 0.13f),
                0.50f to Color.Black.copy(alpha = 0.16f),
                1.00f to Color.Black.copy(alpha = 0.22f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        } else {
            Brush.linearGradient(
                0.00f to Color.Black.copy(alpha = 0.15f),
                0.50f to Color.Black.copy(alpha = 0.18f),
                1.00f to Color.Black.copy(alpha = 0.25f),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
    }
    val borderWidthDp = if (isLightOrb || !isDark) 0.85.dp else 0.55.dp
    val rimStrokePx = with(density) { borderWidthDp.toPx() }
    val rimStroke = remember(rimStrokePx) { Stroke(width = rimStrokePx) }
    val activeBlurDp = if (isActivelyMorphing) minOf(blurRadius, 7.5.dp) else blurRadius

    val glassModifier = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = {
                shapeProvider()
            },
            effects = {
                vibrancy()
                colorControls(
                    brightness = when {
                        isDark -> 0.02f
                        isLightOrb -> 0.015f
                        else -> 0.02f
                    },
                    contrast = if (isLightOrb) 1.025f else 1.03f,
                    saturation = if (isDark) 1.12f else 1.08f,
                )
                blur(activeBlurDp.toPx())
                lens(
                    refractionHeight = refractionHeight.toPx(),
                    refractionAmount = refractionAmount.toPx(),
                    depthEffect = true,
                    chromaticAberration = !isActivelyMorphing,
                )
            },
            highlight = if (isDark && !isActivelyMorphing) {
                {
                    Highlight(
                        width = 0.7.dp,
                        blurRadius = 0.55.dp,
                        alpha = 0.84f,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = 0.20f),
                            blendMode = BlendMode.Plus,
                            angle = 45f,
                            falloff = 1.65f,
                        )
                    )
                }
            } else {
                null
            },
            shadow = null,
            innerShadow = if (isActivelyMorphing) {
                null
            } else {
                {
                    if (isDark) {
                        InnerShadow(
                            radius = 9.5.dp,
                            offset = DpOffset(0.dp, 1.4.dp),
                            color = Color.White.copy(alpha = 0.04f),
                            blendMode = BlendMode.Plus,
                        )
                    } else if (isLightOrb) {
                        InnerShadow(
                            radius = 7.0.dp,
                            offset = DpOffset((-1.2).dp, (-1.2).dp),
                            color = Color.Black.copy(alpha = 0.055f),
                        )
                    } else {
                        InnerShadow(
                            radius = 9.5.dp,
                            offset = DpOffset(0.dp, 1.5.dp),
                            color = Color.Black.copy(alpha = 0.065f),
                        )
                    }
                }
            },
            layerBlock = layerBlock,
            onDrawSurface = {
                drawRect(surfaceBaseColor.copy(alpha = surfaceAlphaProvider().coerceIn(0f, 1f)))
                drawRect(topCausticSheen)
                if (morphSheenProgressProvider != null) {
                    val sheenT = morphSheenProgressProvider.invoke().coerceIn(0f, 1f)
                    val sheenEnergy = sin(sheenT * PI).toFloat()
                    if (sheenEnergy > 0.01f) {
                        drawRect(
                            brush = cachedSheenHighlightBrush,
                            alpha = (if (isDark) 0.09f else 0.14f) * sheenEnergy,
                        )
                    }
                }
                val shape = shapeProvider()
                if (shape is CornerBasedShape) {
                    val half = rimStrokePx * 0.5f
                    val maxR = (min(size.width, size.height) * 0.5f - half).coerceAtLeast(0f)
                    val cornerPx = shape.topStart.toPx(size, this).coerceAtMost(maxR)
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(half, half),
                        size = Size((size.width - rimStrokePx).coerceAtLeast(0f), (size.height - rimStrokePx).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = rimStroke,
                    )
                } else {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(
                        outline = outline,
                        brush = rimBrush,
                        style = rimStroke,
                    )
                }
            }
        )
    } else {
        val fallbackBg = when {
            isDark -> Color(0xE818181C)
            isLightOrb -> Color(0xDCFDFDFF)
            else -> Color(0xF0F8F8FC)
        }
        Modifier
            .graphicsLayer {
                layerBlock()
                shape = shapeProvider()
                clip = true
            }
            .drawBehind {
                drawRect(fallbackBg)
                drawRect(topCausticSheen)
                val shape = shapeProvider()
                if (shape is CornerBasedShape) {
                    val half = rimStrokePx * 0.5f
                    val maxR = (min(size.width, size.height) * 0.5f - half).coerceAtLeast(0f)
                    val cornerPx = shape.topStart.toPx(size, this).coerceAtMost(maxR)
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(half, half),
                        size = Size((size.width - rimStrokePx).coerceAtLeast(0f), (size.height - rimStrokePx).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = rimStroke,
                    )
                } else {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(
                        outline = outline,
                        brush = rimBrush,
                        style = rimStroke,
                    )
                }
            }
    }

    Box(
        modifier = modifier.then(glassModifier),
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Harmonious iOS 26 Liquid Glass popover axis shaping derived from a single spring `t`:
 * Gentle organic ease without extreme aspect distortion or dangling droplet neck.
 */
internal fun morphHeightProgress(t: Float, isExpanding: Boolean): Float {
    if (!isExpanding || t >= 1f) return t
    val c = t.coerceIn(0f, 1f)
    return lerp(c, 1f - (1f - c) * (1f - c), 0.16f)
}

internal fun morphWidthProgress(t: Float, isExpanding: Boolean): Float {
    if (!isExpanding || t >= 1f) return t
    val c = t.coerceIn(0f, 1f)
    return lerp(c * c, c, 0.72f)
}

/**
 * Exact root-window bounds (in pixels) of a small trigger button so a Liquid Glass popover
 * can morph directly out of that exact button and collapse right back into it.
 */
data class AnchorBoundsPx(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/**
 * Safely captures the live root-window bounds of any trigger button or chevron arrow (`>`)
 * right at tap time using `positionInRoot()` + unclipped `size`, so scrollable or animated
 * parent menus always report exact, unclipped pixel coordinates.
 */
fun LayoutCoordinates?.toAnchorBoundsPx(): AnchorBoundsPx? {
    val coords = this?.takeIf { it.isAttached } ?: return null
    val w = coords.size.width.toFloat()
    val h = coords.size.height.toFloat()
    if (w <= 0.5f || h <= 0.5f) return null
    val pos = coords.positionInRoot()
    return AnchorBoundsPx(
        left = pos.x,
        top = pos.y,
        width = w,
        height = h,
    )
}

/**
 * iOS 26 Liquid Glass Anchored Popover:
 * - Clean single-bubble expansion directly from the tapped button or `•••` anchor (zero dangling neck).
 * - Authentic Gaussian blur-to-sharp content reveal (`11-12dp -> 0dp`) with gentle proportional scaling.
 * - Smooth 120fps in-place size & position spring when `expandedWidth` / `expandedHeight` change
 *   while open (e.g., expanding an accordion submenu inside the same glass popover).
 */
@Composable
fun LiquidGlassAnchoredMorphPopover(
    visible: Boolean,
    anchorBounds: AnchorBoundsPx?,
    backdrop: Backdrop?,
    expandedWidth: Dp,
    expandedHeight: Dp,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    expandedCornerRadius: Dp = 28.dp,
    preferHorizontalCenter: Boolean = false,
    preferVerticalCenter: Boolean = false,
    dismissOnOutsideTap: Boolean = true,
    scrimAlphaBoost: Boolean = false,
    triggerStyle: MorphTriggerStyle = MorphTriggerStyle.CircleGlass,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = TimetableTheme.colors
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var latchedAnchor by remember { mutableStateOf(anchorBounds) }
    var lastOpenedAnchor by remember { mutableStateOf<AnchorBoundsPx?>(null) }
    if (visible && anchorBounds != null) {
        latchedAnchor = anchorBounds
    }

    val latestVisible = rememberUpdatedState(visible)
    var keepMounted by remember { mutableStateOf(visible) }
    var isMorphAnimating by remember { mutableStateOf(false) }
    if (visible && !keepMounted) {
        keepMounted = true
    }
    val progressAnim = remember { Animatable(if (visible) 1f else 0f) }

    LaunchedEffect(visible) {
        if (visible) {
            val cur = progressAnim.value
            val isFreshOpen = cur <= 0.05f || (anchorBounds != null && anchorBounds != lastOpenedAnchor && cur < 0.85f)
            if (isFreshOpen) {
                progressAnim.snapTo(0f)
            }
            lastOpenedAnchor = anchorBounds
            isMorphAnimating = true
            try {
                if (isFreshOpen) {
                    // Let the first mounted frame finish cold composition/layout before advancing spring clock
                    withFrameNanos { }
                }
                val expandSpec = if (triggerStyle == MorphTriggerStyle.RowCard) {
                    spring(dampingRatio = 0.74f, stiffness = 245f, visibilityThreshold = 0.001f)
                } else {
                    spring(dampingRatio = 0.78f, stiffness = 340f, visibilityThreshold = 0.001f)
                }
                progressAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = expandSpec
                )
            } finally {
                isMorphAnimating = false
            }
        } else {
            keyboardController?.hide()
            if (keepMounted) {
                isMorphAnimating = true
                try {
                    val collapseSpec = if (triggerStyle == MorphTriggerStyle.RowCard) {
                        spring(dampingRatio = 0.86f, stiffness = 290f, visibilityThreshold = 0.001f)
                    } else {
                        spring(dampingRatio = 0.84f, stiffness = 220f, visibilityThreshold = 0.001f)
                    }
                    progressAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = collapseSpec
                    )
                } finally {
                    isMorphAnimating = false
                }
                keepMounted = false
            }
        }
    }

    if (!keepMounted) return

    val statusBarTopPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    val navBarBottomPx = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() }
    val imeBottomPx = with(density) { WindowInsets.ime.asPaddingValues().calculateBottomPadding().toPx() }
    val scrimMaxAlpha = when {
        scrimAlphaBoost && colors.isDark -> 0.14f
        scrimAlphaBoost -> 0.05f
        else -> 0f
    }
    var hostOriginX by remember { mutableFloatStateOf(0f) }
    var hostOriginY by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                hostOriginX = p.x
                hostOriginY = p.y
            }
    ) {
        val rootWPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val rootHPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val edgePadPx = with(density) { 12.dp.toPx() }
        val topSafePx = statusBarTopPx + with(density) { 8.dp.toPx() }
        val bottomSafePx = max(navBarBottomPx, imeBottomPx) + with(density) { 14.dp.toPx() }

        val rawTargetWPx = min(with(density) { expandedWidth.toPx() }, rootWPx - edgePadPx * 2f).coerceAtLeast(120f)
        val rawTargetHPx = min(with(density) { expandedHeight.toPx() }, (rootHPx - topSafePx - bottomSafePx).coerceAtLeast(140f))

        // Smooth 120fps in-place container morphing when expandedWidth/expandedHeight changes (read strictly in layout/draw)
        val animatedTargetWPxState = animateFloatAsState(
            targetValue = rawTargetWPx,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f, visibilityThreshold = 0.5f),
            label = "popover_dynamic_w"
        )
        val animatedTargetHPxState = animateFloatAsState(
            targetValue = rawTargetHPx,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f, visibilityThreshold = 0.5f),
            label = "popover_dynamic_h"
        )
        val targetWPx = rawTargetWPx
        val targetHPx = rawTargetHPx

        val fallbackSizePx = with(density) { 36.dp.toPx() }
        val anchor = latchedAnchor?.let { raw ->
            AnchorBoundsPx(
                left = raw.left - hostOriginX,
                top = raw.top - hostOriginY,
                width = raw.width,
                height = raw.height,
            )
        } ?: AnchorBoundsPx(
            left = rootWPx - with(density) { 56.dp.toPx() },
            top = topSafePx + with(density) { 16.dp.toPx() },
            width = fallbackSizePx,
            height = fallbackSizePx,
        )
        val rawCx = anchor.left + anchor.width * 0.5f
        val rawCy = anchor.top + anchor.height * 0.5f
        val aW = anchor.width.coerceIn(with(density) { 28.dp.toPx() }, targetWPx)
        val aH = anchor.height.coerceIn(with(density) { 28.dp.toPx() }, targetHPx)
        val anchorCx = rawCx.coerceIn(edgePadPx + aW * 0.5f, (rootWPx - edgePadPx - aW * 0.5f).coerceAtLeast(edgePadPx))
        val anchorCy = rawCy.coerceIn(topSafePx + aH * 0.5f, (rootHPx - bottomSafePx - aH * 0.5f).coerceAtLeast(topSafePx))
        val aL = anchorCx - aW * 0.5f
        val aT = anchorCy - aH * 0.5f

        val targetLeft = when {
            preferHorizontalCenter -> {
                ((rootWPx - targetWPx) * 0.5f).coerceIn(edgePadPx, (rootWPx - targetWPx - edgePadPx).coerceAtLeast(edgePadPx))
            }
            triggerStyle == MorphTriggerStyle.RowCard -> {
                (anchorCx - targetWPx * 0.5f).coerceIn(edgePadPx, (rootWPx - targetWPx - edgePadPx).coerceAtLeast(edgePadPx))
            }
            else -> {
                val rawTargetLeft = aL + aW + with(density) { 10.dp.toPx() } - targetWPx
                rawTargetLeft.coerceIn(edgePadPx, (rootWPx - targetWPx - edgePadPx).coerceAtLeast(edgePadPx))
            }
        }

        val usableHPx = (rootHPx - topSafePx - bottomSafePx).coerceAtLeast(targetHPx)
        val maxTargetTop = (rootHPx - bottomSafePx - targetHPx).coerceAtLeast(topSafePx)
        val centeredTop = (topSafePx + (usableHPx - targetHPx) * 0.5f).coerceIn(topSafePx, maxTargetTop)
        val nearTopEdgePx = with(density) { 88.dp.toPx() }
        val targetTop = when {
            preferVerticalCenter -> centeredTop
            preferHorizontalCenter && (aT - topSafePx) > nearTopEdgePx -> {
                val minCoveringTop = (anchorCy - targetHPx * 0.86f).coerceIn(topSafePx, maxTargetTop)
                val maxCoveringTop = (anchorCy - targetHPx * 0.14f).coerceIn(topSafePx, maxTargetTop)
                if (minCoveringTop <= maxCoveringTop) {
                    centeredTop.coerceIn(minCoveringTop, maxCoveringTop)
                } else {
                    centeredTop
                }
            }
            else -> {
                val spaceBelow = (rootHPx - bottomSafePx) - aT
                val spaceAbove = (aT + aH) - topSafePx
                val openDownward = spaceBelow >= targetHPx || spaceBelow >= spaceAbove
                val verticalNudgePx = with(density) { 10.dp.toPx() }
                if (openDownward) {
                    (aT - verticalNudgePx).coerceIn(topSafePx, maxTargetTop)
                } else {
                    (aT + aH + verticalNudgePx - targetHPx).coerceIn(topSafePx, maxTargetTop)
                }
            }
        }

        val pivotX = if (triggerStyle == MorphTriggerStyle.RowCard) {
            0.5f
        } else {
            ((anchorCx - targetLeft) / targetWPx).coerceIn(0f, 1f)
        }
        val pivotY = ((anchorCy - targetTop) / targetHPx).coerceIn(0f, 1f)
        val contentAlign = when {
            triggerStyle == MorphTriggerStyle.RowCard || pivotX in 0.35f..0.65f -> {
                if (pivotY < 0.5f) Alignment.TopCenter else Alignment.BottomCenter
            }
            pivotX < 0.5f && pivotY < 0.5f -> Alignment.TopStart
            pivotX >= 0.5f && pivotY < 0.5f -> Alignment.TopEnd
            pivotX < 0.5f && pivotY >= 0.5f -> Alignment.BottomStart
            else -> Alignment.BottomEnd
        }

        val targetWDp = with(density) { targetWPx.toDp() }
        val targetHDp = with(density) { targetHPx.toDp() }
        val contentOrigin = TransformOrigin(pivotX, pivotY)

        // Tap-outside dismiss layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (scrimMaxAlpha > 0f) {
                        val a = scrimMaxAlpha * progressAnim.value.coerceIn(0f, 1f)
                        if (a > 0.002f) {
                            drawRect(Color.Black.copy(alpha = a))
                        }
                    }
                }
                .then(
                    if (visible) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (dismissOnOutsideTap) onDismiss() }
                        )
                    } else {
                        Modifier
                    }
                )
        )

        val cardNoOpInteraction = remember { MutableInteractionSource() }
        val invDensity = 1f / density.density
        val effectiveStyle = when {
            triggerStyle == MorphTriggerStyle.CircleGlass && aW > aH * 1.45f -> MorphTriggerStyle.PillCapsule
            else -> triggerStyle
        }
        val startW = when (effectiveStyle) {
            MorphTriggerStyle.BareIcon -> with(density) { 48.dp.toPx() }.coerceAtMost(targetWPx)
            else -> aW
        }
        val startH = when (effectiveStyle) {
            MorphTriggerStyle.BareIcon -> with(density) { 34.dp.toPx() }.coerceAtMost(targetHPx)
            else -> aH
        }
        val startL = (anchorCx - startW * 0.5f).coerceIn(edgePadPx, (rootWPx - edgePadPx - startW).coerceAtLeast(edgePadPx))
        val startT = (anchorCy - startH * 0.5f).coerceIn(topSafePx, (rootHPx - bottomSafePx - startH).coerceAtLeast(topSafePx))
        val startContentScale = if (effectiveStyle == MorphTriggerStyle.BareIcon) 0.76f else 0.80f
        val rowCardDriftYPx = with(density) { (-12.dp).toPx() }
        val openNudgePx = with(density) { 10.dp.toPx() }

        fun resolveTargetLeft(curTargetW: Float): Float = when {
            preferHorizontalCenter -> {
                ((rootWPx - curTargetW) * 0.5f).coerceIn(edgePadPx, (rootWPx - curTargetW - edgePadPx).coerceAtLeast(edgePadPx))
            }
            triggerStyle == MorphTriggerStyle.RowCard -> {
                (anchorCx - curTargetW * 0.5f).coerceIn(edgePadPx, (rootWPx - curTargetW - edgePadPx).coerceAtLeast(edgePadPx))
            }
            else -> {
                val rawLeft = aL + aW + openNudgePx - curTargetW
                rawLeft.coerceIn(edgePadPx, (rootWPx - curTargetW - edgePadPx).coerceAtLeast(edgePadPx))
            }
        }

        fun resolveTargetTop(curTargetH: Float): Float {
            val curUsableH = (rootHPx - topSafePx - bottomSafePx).coerceAtLeast(curTargetH)
            val curMaxTop = (rootHPx - bottomSafePx - curTargetH).coerceAtLeast(topSafePx)
            val curCenteredTop = (topSafePx + (curUsableH - curTargetH) * 0.5f).coerceIn(topSafePx, curMaxTop)
            return when {
                preferVerticalCenter -> curCenteredTop
                preferHorizontalCenter && (aT - topSafePx) > nearTopEdgePx -> {
                    val minCoveringTop = (anchorCy - curTargetH * 0.86f).coerceIn(topSafePx, curMaxTop)
                    val maxCoveringTop = (anchorCy - curTargetH * 0.14f).coerceIn(topSafePx, curMaxTop)
                    if (minCoveringTop <= maxCoveringTop) {
                        curCenteredTop.coerceIn(minCoveringTop, maxCoveringTop)
                    } else {
                        curCenteredTop
                    }
                }
                else -> {
                    val spaceBelow = (rootHPx - bottomSafePx) - aT
                    val spaceAbove = (aT + aH) - topSafePx
                    val openDownward = spaceBelow >= curTargetH || spaceBelow >= spaceAbove
                    if (openDownward) {
                        (aT - openNudgePx).coerceIn(topSafePx, curMaxTop)
                    } else {
                        (aT + aH + openNudgePx - curTargetH).coerceIn(topSafePx, curMaxTop)
                    }
                }
            }
        }

        // Zero-recomposition 120Hz clean iOS 26 Liquid Glass Popover container
        LiquidGlassDynamicMorphCard(
            backdrop = backdrop,
            shapeProvider = {
                val t = progressAnim.value
                val isExp = latestVisible.value
                val tx = morphWidthProgress(t, isExp)
                val ty = morphHeightProgress(t, isExp)
                val curTargetW = animatedTargetWPxState.value
                val curTargetH = animatedTargetHPxState.value
                val curWDp = lerp(startW, curTargetW, tx).coerceAtLeast(startW) * invDensity
                val curHDp = lerp(startH, curTargetH, ty).coerceAtLeast(startH) * invDensity
                val capsuleR = when (effectiveStyle) {
                    MorphTriggerStyle.RowCard -> min(min(curWDp, curHDp) * 0.5f, 14f)
                    else -> min(curWDp, curHDp) * 0.5f
                }
                val radiusBlend = ((t.coerceIn(0f, 1f) - 0.08f) / 0.58f).coerceIn(0f, 1f)
                cachedRoundedCornerShape(lerp(capsuleR, expandedCornerRadius.value, radiusBlend))
            },
            surfaceAlphaProvider = {
                val clampedT = progressAnim.value.coerceIn(0f, 1f)
                val factor = when {
                    effectiveStyle == MorphTriggerStyle.BareIcon -> clampedT * clampedT
                    latestVisible.value -> {
                        val p = (clampedT / 0.72f).coerceIn(0f, 1f)
                        p * (2f - p)
                    }
                    else -> clampedT * clampedT
                }
                val minAlpha = when (effectiveStyle) {
                    MorphTriggerStyle.BareIcon -> 0.04f
                    MorphTriggerStyle.RowCard -> 0.14f
                    else -> if (colors.isDark) 0.20f else 0.22f
                }
                if (colors.isDark) lerp(minAlpha, 0.78f, factor) else lerp(minAlpha, 0.80f, factor)
            },
            morphSheenProgressProvider = if (effectiveStyle == MorphTriggerStyle.RowCard) {
                null
            } else {
                { progressAnim.value.coerceIn(0f, 1f) }
            },
            blurRadius = 13.dp,
            refractionHeight = 16.dp,
            refractionAmount = 26.dp,
            isActivelyMorphing = isMorphAnimating,
            layerBlock = {
                val clampedT = progressAnim.value.coerceIn(0f, 1f)
                alpha = when (effectiveStyle) {
                    MorphTriggerStyle.BareIcon -> {
                        if (latestVisible.value) {
                            val p = ((clampedT - 0.04f) / 0.22f).coerceIn(0f, 1f)
                            p * p * (3f - 2f * p)
                        } else {
                            // Dissolve cleanly into translucent glass wisp before shrinking to a point
                            val p = ((clampedT - 0.08f) / 0.34f).coerceIn(0f, 1f)
                            p * p
                        }
                    }
                    MorphTriggerStyle.RowCard -> {
                        if (latestVisible.value) {
                            (clampedT / 0.14f).coerceIn(0f, 1f)
                        } else {
                            val p = (clampedT / 0.24f).coerceIn(0f, 1f)
                            p * p
                        }
                    }
                    else -> {
                        if (latestVisible.value) {
                            (clampedT / 0.06f).coerceIn(0f, 1f)
                        } else {
                            (clampedT / 0.06f).coerceIn(0f, 1f)
                        }
                    }
                }
            },
            modifier = Modifier
                .layout { measurable, _ ->
                    val t = progressAnim.value
                    val isExp = latestVisible.value
                    val tx = morphWidthProgress(t, isExp)
                    val ty = morphHeightProgress(t, isExp)
                    val curTargetW = animatedTargetWPxState.value
                    val curTargetH = animatedTargetHPxState.value
                    val curTargetLeft = resolveTargetLeft(curTargetW)
                    val curTargetTop = resolveTargetTop(curTargetH)
                    val wB = lerp(startW, curTargetW, tx).coerceAtLeast(startW)
                    val hB = lerp(startH, curTargetH, ty).coerceAtLeast(startH)
                    val bLeft = if (pivotX >= 0.5f) {
                        lerp(startL + startW, curTargetLeft + curTargetW, tx) - wB
                    } else {
                        lerp(startL, curTargetLeft, tx)
                    }
                    val bTop = if (pivotY >= 0.5f) {
                        lerp(startT + startH, curTargetTop + curTargetH, ty) - hB
                    } else {
                        lerp(startT, curTargetTop, ty)
                    }
                    val uWPx = wB.roundToInt().coerceAtLeast(1)
                    val uHPx = hB.roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(uWPx, uHPx))
                    layout(uWPx, uHPx) {
                        placeable.place(bLeft.roundToInt(), bTop.roundToInt())
                    }
                }
                .clickable(
                    enabled = visible,
                    interactionSource = cardNoOpInteraction,
                    indication = null,
                    onClick = {}
                )
        ) {
            // Content laid out at target size with pure GPU 120fps scale + fade reveal (zero per-frame content blur!)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .wrapContentSize(align = contentAlign, unbounded = true)
                    .size(width = targetWDp, height = targetHDp)
                    .blockChildPointerEvents(!visible)
                    .graphicsLayer {
                        val rawT = progressAnim.value
                        val clampedT = rawT.coerceIn(0f, 1f)
                        val isExp = latestVisible.value
                        val collapseProgress = ((1f - clampedT) / 0.38f).coerceIn(0f, 1f)
                        alpha = if (isExp) {
                            val p = ((clampedT - 0.06f) / 0.36f).coerceIn(0f, 1f)
                            p * (2f - p)
                        } else {
                            val rem = 1f - collapseProgress
                            rem * rem
                        }
                        transformOrigin = contentOrigin
                        val overshoot = if (isExp && rawT > 1f) (rawT - 1f) * 0.22f else 0f
                        if (effectiveStyle == MorphTriggerStyle.RowCard) {
                            scaleX = (if (isExp) lerp(0.92f, 1f, clampedT) else lerp(0.94f, 1f, clampedT)) + overshoot * 0.5f
                            scaleY = (if (isExp) lerp(0.84f, 1f, clampedT) else lerp(0.88f, 1f, clampedT)) + overshoot
                            translationY = rowCardDriftYPx * (1f - clampedT)
                        } else {
                            val uniformScale = if (isExp) {
                                lerp(startContentScale, 1f, clampedT) + overshoot
                            } else {
                                lerp(startContentScale + 0.04f, 1f, clampedT)
                            }
                            scaleX = uniformScale
                            scaleY = uniformScale
                        }
                    },
                content = content
            )
        }
    }
}

/**
 * Analytically exact Apple iOS G2-continuous smooth rounded rectangle (Squircle):
 * - C0 position, C1 tangent, and strict G2 curvature continuity (kappa = 0 at straight edges,
 *   kappa = 1/r at central circular arc joins) matching iOS `CALayerCornerCurve.continuous`.
 * - Works cleanly with `.clip()`, `.border()`, and `.shadow()` on Android hardware layers.
 */
class SquircleShape(
    private val cornerRadius: Dp,
    private val cornerSmoothing: Float = 0.65f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, w.coerceAtLeast(0f), h.coerceAtLeast(0f)))
        }
        val halfMin = min(w, h) * 0.5f
        val r = with(density) { cornerRadius.toPx() }.coerceIn(0f, halfMin)
        if (r <= 0.01f) {
            return Outline.Rectangle(Rect(0f, 0f, w, h))
        }
        val smoothing = cornerSmoothing.coerceIn(0f, 1f)
        val p = min(r * (1f + smoothing), halfMin)
        val effectiveSmoothing = ((p / r) - 1f).coerceIn(0f, 1f)
        if (effectiveSmoothing < 0.005f) {
            return Outline.Rounded(RoundRect(0f, 0f, w, h, r, r))
        }

        val alphaRad = (PI * 0.25 * effectiveSmoothing).toFloat()
        val halfAlpha = alphaRad * 0.5f
        val alphaDeg = 45f * effectiveSmoothing
        val betaDeg = 90f * (1f - effectiveSmoothing)

        val sinA = sin(alphaRad)
        val cosA = cos(alphaRad)
        val sinHalf = sin(halfAlpha)
        val cosHalf = cos(halfAlpha)
        val tanHalf = tan(halfAlpha)

        val dEdge = r * (1f - cosA)
        val dArc = r * (1f - sinA)
        val tInt = r * (1f - tanHalf)
        val g2Delta = (3f * r * sinHalf) / (4f * cosHalf * cosHalf * cosHalf)
        val t1 = min(tInt + g2Delta, p)

        val path = Path().apply {
            // Top straight edge -> Top-Right G2 continuous corner
            moveTo(p, 0f)
            lineTo(w - p, 0f)
            cubicTo(w - t1, 0f, w - tInt, 0f, w - dArc, dEdge)
            if (betaDeg > 0.05f) {
                arcTo(
                    rect = Rect(w - 2f * r, 0f, w, 2f * r),
                    startAngleDegrees = 270f + alphaDeg,
                    sweepAngleDegrees = betaDeg,
                    forceMoveTo = false,
                )
            }
            cubicTo(w, tInt, w, t1, w, p)

            // Right straight edge -> Bottom-Right G2 continuous corner
            lineTo(w, h - p)
            cubicTo(w, h - t1, w, h - tInt, w - dEdge, h - dArc)
            if (betaDeg > 0.05f) {
                arcTo(
                    rect = Rect(w - 2f * r, h - 2f * r, w, h),
                    startAngleDegrees = alphaDeg,
                    sweepAngleDegrees = betaDeg,
                    forceMoveTo = false,
                )
            }
            cubicTo(w - tInt, h, w - t1, h, w - p, h)

            // Bottom straight edge -> Bottom-Left G2 continuous corner
            lineTo(p, h)
            cubicTo(t1, h, tInt, h, dArc, h - dEdge)
            if (betaDeg > 0.05f) {
                arcTo(
                    rect = Rect(0f, h - 2f * r, 2f * r, h),
                    startAngleDegrees = 90f + alphaDeg,
                    sweepAngleDegrees = betaDeg,
                    forceMoveTo = false,
                )
            }
            cubicTo(0f, h - tInt, 0f, h - t1, 0f, h - p)

            // Left straight edge -> Top-Left G2 continuous corner
            lineTo(0f, p)
            cubicTo(0f, t1, 0f, tInt, dEdge, dArc)
            if (betaDeg > 0.05f) {
                arcTo(
                    rect = Rect(0f, 0f, 2f * r, 2f * r),
                    startAngleDegrees = 180f + alphaDeg,
                    sweepAngleDegrees = betaDeg,
                    forceMoveTo = false,
                )
            }
            cubicTo(tInt, 0f, t1, 0f, p, 0f)
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SquircleShape) return false
        return cornerRadius == other.cornerRadius && cornerSmoothing == other.cornerSmoothing
    }

    override fun hashCode(): Int = 31 * cornerRadius.hashCode() + cornerSmoothing.hashCode()
}
