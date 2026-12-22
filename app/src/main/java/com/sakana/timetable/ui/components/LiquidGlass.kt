package com.sakana.timetable.ui.components

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun rememberSpringPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.64f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "spring_press_scale"
    )
}

/**
 * Ambient luminous aurora mesh backdrop canvas rendered beneath the Backdrop layer,
 * giving all floating Liquid Glass cards and pills true optical depth and chromatic refraction.
 */
@Composable
fun AuroraBackdropCanvas(modifier: Modifier = Modifier) {
    val colors = TimetableTheme.colors
    val infinite = rememberInfiniteTransition(label = "aurora_drift")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvasBackground)
    ) {
        val w = size.width
        val h = size.height

        // Top-left Mist Sea Teal soft orb
        val tealCenter = Offset(
            x = w * (0.18f + 0.08f * cos(phase)),
            y = h * (0.14f + 0.05f * sin(phase)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.auroraTeal, Color.Transparent),
                center = tealCenter,
                radius = w * 0.72f,
            ),
            radius = w * 0.72f,
            center = tealCenter,
        )

        // Top-right Koi Coral luminous orb
        val coralCenter = Offset(
            x = w * (0.86f + 0.06f * sin(phase * 0.8f)),
            y = h * (0.24f + 0.06f * cos(phase * 0.9f)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.auroraCoral, Color.Transparent),
                center = coralCenter,
                radius = w * 0.65f,
            ),
            radius = w * 0.65f,
            center = coralCenter,
        )

        // Bottom-center airy sea-sky reflection orb
        val skyCenter = Offset(
            x = w * (0.48f + 0.09f * sin(phase + 1.2f)),
            y = h * (0.84f + 0.04f * cos(phase)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.auroraSky, Color.Transparent),
                center = skyCenter,
                radius = w * 0.78f,
            ),
            radius = w * 0.78f,
            center = skyCenter,
        )
    }
}

/**
 * Core iOS 26 Liquid Glass container powered by Kyant0/AndroidLiquidGlass (Backdrop).
 * Automatically uses AGSL RuntimeShader lens refraction, dispersion, specular rim Highlight,
 * and concave InnerShadow when [backdrop] is provided, with an ultra-clean translucent fallback.
 */
@Composable
fun LiquidGlassSurface(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 13.dp,
    refractionAmount: Dp = 22.dp,
    chromaticAberration: Boolean = true,
    strongTint: Boolean = false,
    crystalClear: Boolean = false,
    enableOuterShadow: Boolean = !crystalClear,
    shimmerBorder: Boolean = false,
    elevation: Dp = 12.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = TimetableTheme.colors
    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null
    val isPressed = interactionSource?.collectIsPressedAsState()?.value ?: false
    val pressScaleState = interactionSource?.let { rememberSpringPressScale(it, pressedScale = 0.955f) }
    val pressGlowState = interactionSource?.let {
        animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = if (isPressed) {
                tween(80, easing = FastOutSlowInEasing)
            } else {
                spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
            },
            label = "glass_glow"
        )
    }

    val shimmerAngle = if (shimmerBorder) {
        val infinite = rememberInfiniteTransition(label = "shimmer_rim")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_angle"
        ).value
    } else {
        0f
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

    val borderBrush = if (shimmerBorder) {
        val rad = shimmerAngle * (PI.toFloat() / 180f)
        Brush.linearGradient(
            colors = listOf(
                MistSeaTeal.copy(alpha = 0.85f),
                KoiCoral.copy(alpha = 0.92f),
                Color.White.copy(alpha = if (colors.isDark) 0.50f else 0.90f),
                MistSeaTeal.copy(alpha = 0.75f),
            ),
            start = Offset(100f + 160f * cos(rad), 100f + 160f * sin(rad)),
            end = Offset(100f - 160f * cos(rad), 100f - 160f * sin(rad)),
        )
    } else if (colors.isDark) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (crystalClear) 0.19f else 0.14f),
                Color.White.copy(alpha = 0.045f),
                Color.White.copy(alpha = 0.02f),
                Color.White.copy(alpha = 0.10f),
            )
        )
    } else {
        Brush.linearGradient(
            0.00f to Color.White.copy(alpha = 0.88f),
            0.42f to Color.Black.copy(alpha = 0.09f),
            1.00f to Color.Black.copy(alpha = 0.16f),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }

    val borderWidth = when {
        shimmerBorder -> 1.35.dp
        colors.isDark -> 0.65.dp
        else -> 0.85.dp
    }

    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val surfaceTint = remember(colors.isDark, strongTint, crystalClear) {
            if (crystalClear) {
                if (colors.isDark) Color(0x2210161B) else Color(0x9EFDFEFF)
            } else if (colors.isDark) {
                if (strongTint) Color(0x64141B22) else Color(0x36141B22)
            } else {
                if (strongTint) Color(0xA6F7F9FC) else Color(0x7CF1F5F8)
            }
        }
        val topSheen = remember(colors.isDark, crystalClear) {
            Brush.verticalGradient(
                0.00f to Color.White.copy(alpha = if (colors.isDark) 0.06f else 0.30f),
                0.35f to Color.Transparent,
                0.82f to Color.Transparent,
                1.00f to if (colors.isDark) Color.White.copy(alpha = 0.02f) else Color.Black.copy(alpha = 0.04f),
            )
        }

        val backdropMod = Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                colorControls(
                    brightness = if (colors.isDark) 0.02f else 0.01f,
                    contrast = 1.025f,
                    saturation = if (colors.isDark) 1.12f else 1.08f,
                )
                blur(blurRadius.toPx())
                lens(
                    refractionHeight = refractionHeight.toPx(),
                    refractionAmount = refractionAmount.toPx(),
                    depthEffect = true,
                    chromaticAberration = chromaticAberration,
                )
            },
            highlight = {
                Highlight(
                    width = 0.65.dp,
                    blurRadius = 0.55.dp,
                    alpha = 0.88f,
                    style = HighlightStyle.Default(
                        color = Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.58f),
                        blendMode = if (colors.isDark) BlendMode.Plus else BlendMode.SrcOver,
                        angle = 45f,
                        falloff = 1.55f,
                    )
                )
            },
            shadow = if (enableOuterShadow) {
                {
                    Shadow(
                        radius = elevation.coerceIn(8.dp, 18.dp),
                        offset = DpOffset(0.dp, 5.dp),
                        color = Color.Black.copy(alpha = if (colors.isDark) 0.34f else 0.10f),
                    )
                }
            } else null,
            innerShadow = {
                if (colors.isDark) {
                    InnerShadow(
                        radius = 9.dp,
                        offset = DpOffset(0.dp, 1.2.dp),
                        color = Color.White.copy(alpha = 0.045f),
                        blendMode = BlendMode.Plus,
                    )
                } else {
                    InnerShadow(
                        radius = 8.5.dp,
                        offset = DpOffset(0.dp, 1.2.dp),
                        color = Color.Black.copy(alpha = 0.055f),
                    )
                }
            },
            onDrawSurface = {
                drawRect(surfaceTint)
                drawRect(topSheen)
                val glow = pressGlowState?.value ?: 0f
                if (glow > 0.005f) {
                    drawRect(Color.White.copy(alpha = (if (colors.isDark) 0.14f else 0.32f) * glow))
                }
            }
        )

        Box(
            modifier = modifier
                .then(scaleModifier)
                .then(backdropMod)
                .clip(shape)
                .border(width = borderWidth, brush = borderBrush, shape = shape)
                .then(clickModifier),
            content = content,
        )
    } else {
        val fallbackTint = if (strongTint) colors.glassTintStrong else colors.glassTint
        val sheen = remember(colors.isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (colors.isDark) 0.08f else 0.50f),
                    Color.Transparent,
                    Color.Black.copy(alpha = if (colors.isDark) 0.14f else 0.04f),
                )
            )
        }
        Box(
            modifier = modifier
                .then(scaleModifier)
                .then(
                    if (enableOuterShadow) {
                        Modifier.shadow(
                            elevation = elevation,
                            shape = shape,
                            ambientColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.12f),
                            spotColor = Color.Black.copy(alpha = if (colors.isDark) 0.45f else 0.14f),
                        )
                    } else Modifier
                )
                .clip(shape)
                .background(fallbackTint)
                .background(sheen)
                .then(
                    if (pressGlowState != null) {
                        Modifier.drawBehind {
                            val glow = pressGlowState.value
                            if (glow > 0.005f) {
                                drawRect(Color.White.copy(alpha = (if (colors.isDark) 0.12f else 0.28f) * glow))
                            }
                        }
                    } else Modifier
                )
                .border(width = borderWidth, brush = borderBrush, shape = shape)
                .then(clickModifier),
            content = content,
        )
    }
}

@Composable
fun LiquidGlassCircleButton(
    backdrop: Backdrop?,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    iconTint: Color = TimetableTheme.colors.labelPrimary,
    crystalClear: Boolean = false,
) {
    LiquidGlassSurface(
        backdrop = backdrop,
        shape = CircleShape,
        blurRadius = if (crystalClear) 3.dp else 4.5.dp,
        refractionHeight = 12.dp,
        refractionAmount = 22.dp,
        crystalClear = crystalClear,
        elevation = 8.dp,
        onClick = onClick,
        modifier = modifier.size(size),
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

@Composable
fun LiquidGlassPillButton(
    backdrop: Backdrop?,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
) {
    val colors = TimetableTheme.colors
    val fg = accentColor ?: colors.labelPrimary
    LiquidGlassSurface(
        backdrop = backdrop,
        shape = CircleShape,
        blurRadius = 4.dp,
        refractionHeight = 10.dp,
        refractionAmount = 18.dp,
        strongTint = accentColor == null,
        elevation = 8.dp,
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (accentColor != null) {
                        Modifier.background(accentColor.copy(alpha = if (colors.isDark) 0.22f else 0.14f))
                    } else Modifier
                )
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Smooth rolling number transition (inspired by Motion Primitives / Number Flow).
 */
@Composable
fun AnimatedCounterText(
    count: Int,
    modifier: Modifier = Modifier,
    prefix: String = "",
    suffix: String = "",
    style: TextStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold),
    color: Color = TimetableTheme.colors.labelPrimary,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (prefix.isNotEmpty()) {
            Text(text = prefix, style = style, color = color)
        }
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith
                        (slideOutVertically { -it / 2 } + fadeOut())
                } else {
                    (slideInVertically { -it / 2 } + fadeIn()) togetherWith
                        (slideOutVertically { it / 2 } + fadeOut())
                }.using(SizeTransform(clip = false))
            },
            label = "rolling_number"
        ) { target ->
            Text(text = target.toString(), style = style, color = color)
        }
        if (suffix.isNotEmpty()) {
            Text(text = suffix, style = style, color = color)
        }
    }
}

/**
 * Luminous rotating liquid AI thinking orb (Mist Sea Teal <-> Koi Coral).
 */
@Composable
fun AiThinkingOrb(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val infinite = rememberInfiniteTransition(label = "ai_orb")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "orb_rot"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orb_pulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val r = (this.size.minDimension / 2f) * pulse
        rotate(angle) {
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(MistSeaTeal, KoiCoral, Color(0xFF7AD7E2), MistSeaTeal)
                ),
                radius = r * 0.92f,
                style = Stroke(width = this.size.minDimension * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(KoiCoral.copy(alpha = 0.55f), MistSeaTeal.copy(alpha = 0.15f), Color.Transparent)
                ),
                radius = r * 0.72f
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Floating 4-Tab iOS 26 Liquid Glass Pill Bottom Navigation Bar
// with AGSL Magnifying Droplet Lens + Finger Scrubbing + Spring Physics
// -----------------------------------------------------------------------------

data class GlassNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val badgeCount: Int = 0,
    val showLiveDot: Boolean = false,
)

private const val NAV_PILL_LENS_SHADER = """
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

    float tY = clamp(-sd / refractionHeight, 0.0, 1.0);
    float dY = (6.75 * tY * (1.0 - tY) * (1.0 - tY)) * refractionAmount;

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
    color.r += red.r / 3.5; color.a += red.a / 7.0;
    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5; color.g += orange.g / 7.0; color.a += orange.a / 7.0;
    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5; color.g += yellow.g / 3.5; color.a += yellow.a / 7.0;
    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5; color.a += green.a / 7.0;
    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5; color.b += cyan.b / 3.0; color.a += cyan.a / 7.0;
    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0; color.a += blue.a / 7.0;
    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0; color.b += purple.b / 3.0; color.a += purple.a / 7.0;
    return color;
}
"""

private fun BackdropEffectScope.inwardPinchLens(
    refractionHeight: Float,
    refractionAmount: Float,
    horizHeight: Float,
    horizAmount: Float,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (refractionHeight <= 0.5f || refractionAmount <= 0.5f) return
    padding = max(padding, max(refractionAmount, horizAmount * 0.35f))
    val radius = min(size.width, size.height) * 0.5f
    val shader = obtainRuntimeShader("TimetableNavPillLens", NAV_PILL_LENS_SHADER)
    shader.setFloatUniform("size", size.width, size.height)
    shader.setFloatUniform("offset", -padding, -padding)
    shader.setFloatUniform("cornerRadii", floatArrayOf(radius, radius, radius, radius))
    shader.setFloatUniform("refractionHeight", refractionHeight)
    shader.setFloatUniform("refractionAmount", refractionAmount)
    shader.setFloatUniform("horizHeight", horizHeight.coerceAtLeast(1f))
    shader.setFloatUniform("horizAmount", horizAmount.coerceAtLeast(0f))
    shader.setFloatUniform("depthEffect", 0.35f)
    shader.setFloatUniform("chromaticAberration", 0.70f)
    val lensEffect = RenderEffect.createRuntimeShaderEffect(shader, "content")
    renderEffect = renderEffect?.let { RenderEffect.createChainEffect(lensEffect, it) } ?: lensEffect
}

@Composable
fun LiquidGlassBottomNavBar(
    backdrop: Backdrop,
    items: List<GlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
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

    val smoothVelocity by animateFloatAsState(
        targetValue = if (isPressedOrDragging) rawDragVelocity else 0f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 300f),
        label = "nav_vel"
    )

    LaunchedEffect(selectedIndex) {
        if (!isPressedOrDragging) {
            activePreviewIndex = selectedIndex
            pillFractionAnim.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val pressProgress by animateFloatAsState(
        targetValue = if (isPressedOrDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 340f),
        label = "nav_press"
    )

    val dockShape = CircleShape
    val dockHorizontalInset = 6.dp
    val dockVerticalInset = 5.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val dockModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { dockShape },
                effects = {
                    vibrancy()
                    colorControls(
                        brightness = if (colors.isDark) 0.03f else 0.02f,
                        contrast = 1.03f,
                        saturation = 1.12f,
                    )
                    blur(10.dp.toPx())
                    lens(
                        refractionHeight = 16.dp.toPx(),
                        refractionAmount = 26.dp.toPx(),
                        depthEffect = true,
                        chromaticAberration = true,
                    )
                },
                highlight = {
                    Highlight(
                        width = 0.75.dp,
                        blurRadius = 0.6.dp,
                        alpha = 0.92f,
                        style = HighlightStyle.Default(
                            color = Color.White.copy(alpha = if (colors.isDark) 0.25f else 0.70f),
                            blendMode = if (colors.isDark) BlendMode.Plus else BlendMode.SrcOver,
                            angle = 45f,
                            falloff = 1.5f,
                        )
                    )
                },
                shadow = {
                    Shadow(
                        radius = 18.dp,
                        offset = DpOffset(0.dp, 8.dp),
                        color = Color.Black.copy(alpha = if (colors.isDark) 0.46f else 0.14f),
                    )
                },
                onDrawSurface = {
                    drawRect(if (colors.isDark) Color(0x5212181E) else Color(0xA8F7FAFC))
                }
            )
        } else {
            Modifier
                .shadow(16.dp, dockShape, ambientColor = Color.Black.copy(alpha = 0.16f))
                .clip(dockShape)
                .background(if (colors.isDark) Color(0xDC141C22) else Color(0xEAF7FAFC))
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .then(dockModifier)
                .clip(dockShape)
                .border(
                    width = 0.85.dp,
                    brush = Brush.linearGradient(
                        if (colors.isDark) {
                            listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.12f))
                        } else {
                            listOf(Color.White.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.16f))
                        }
                    ),
                    shape = dockShape
                )
                .pointerInput(items.size) {
                    val count = items.size.coerceAtLeast(1)
                    val insetPx = with(density) { dockHorizontalInset.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val innerWidth = (size.width - insetPx * 2f).coerceAtLeast(1f)
                        val slotWidth = innerWidth / count
                        fun xToSlot(x: Float): Float = ((x - insetPx) / slotWidth - 0.5f).coerceIn(0f, (count - 1).toFloat())
                        fun xToIndex(x: Float): Int = ((x - insetPx) / slotWidth).toInt().coerceIn(0, count - 1)

                        var currentX = down.position.x
                        var dragged = false
                        var targetIdx = xToIndex(currentX)
                        isPressedOrDragging = true
                        isScrubbingPill = true
                        livePillSlot = if (targetIdx == latestSelected) latestSelected.toFloat() else xToSlot(currentX)
                        activePreviewIndex = targetIdx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) break
                            val dx = change.positionChange().x
                            if (abs(dx) > 1.5f) {
                                dragged = true
                                currentX = change.position.x
                                livePillSlot = xToSlot(currentX)
                                rawDragVelocity = (dx / slotWidth).coerceIn(-0.45f, 0.45f)
                                dragMoveStamp++
                                val hovered = livePillSlot.roundToInt().coerceIn(0, count - 1)
                                if (hovered != activePreviewIndex) {
                                    activePreviewIndex = hovered
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                change.consume()
                            }
                        }

                        val finalIdx = if (dragged) livePillSlot.roundToInt().coerceIn(0, count - 1) else targetIdx
                        isScrubbingPill = false
                        isPressedOrDragging = false
                        rawDragVelocity = 0f
                        activePreviewIndex = finalIdx
                        scope.launch {
                            pillFractionAnim.snapTo(livePillSlot)
                            pillFractionAnim.animateTo(
                                targetValue = finalIdx.toFloat(),
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                        if (finalIdx != latestSelected) {
                            latestOnSelect(finalIdx)
                        }
                    }
                }
        ) {
            val count = items.size.coerceAtLeast(1)
            val innerWidth = maxWidth - dockHorizontalInset * 2
            val slotWidth = innerWidth / count
            val currentSlot = if (isScrubbingPill) livePillSlot else pillFractionAnim.value
            val clampedSlot = currentSlot.coerceIn(0f, (count - 1).toFloat())

            val stretchX = 1f + abs(smoothVelocity) * 0.22f + pressProgress * 0.05f
            val stretchY = (1f - abs(smoothVelocity) * 0.10f + pressProgress * 0.04f).coerceIn(0.88f, 1.08f)
            val pillOffsetPx = with(density) { (dockHorizontalInset + slotWidth * clampedSlot).toPx() }

            // Sliding AGSL Liquid Glass Droplet Pill
            val pillLensModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        val p = pressProgress
                        vibrancy()
                        blur(lerp(2.5f, 0.8f, p).dp.toPx())
                        inwardPinchLens(
                            refractionHeight = lerp(8f, 14f, p).dp.toPx(),
                            refractionAmount = lerp(10f, 22f, p).dp.toPx(),
                            horizHeight = lerp(12f, 22f, p).dp.toPx(),
                            horizAmount = lerp(10f, 24f, p).dp.toPx(),
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (colors.isDark) {
                                MistSeaTeal.copy(alpha = lerp(0.32f, 0.44f, pressProgress))
                            } else {
                                MistSeaTeal.copy(alpha = lerp(0.15f, 0.24f, pressProgress))
                            }
                        )
                    }
                )
            } else {
                Modifier
                    .clip(CircleShape)
                    .background(MistSeaTeal.copy(alpha = if (colors.isDark) 0.34f else 0.16f))
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(pillOffsetPx.roundToInt(), 0) }
                    .padding(vertical = dockVerticalInset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = stretchX
                        scaleY = stretchY
                    }
                    .then(pillLensModifier)
                    .clip(CircleShape)
                    .border(
                        width = 0.85.dp,
                        color = if (colors.isDark) Color.White.copy(alpha = 0.26f) else MistSeaTeal.copy(alpha = 0.34f),
                        shape = CircleShape
                    )
            )

            // Tab Icons & Labels
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = dockHorizontalInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { idx, item ->
                    val isSelected = idx == activePreviewIndex
                    val tint = if (isSelected) {
                        if (colors.isDark) Color.White else MistSeaTeal
                    } else {
                        colors.labelSecondary
                    }
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 0.96f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                        label = "tab_icon_scale"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.icon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            if (item.badgeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 7.dp, y = (-4).dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(KoiCoral),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (item.badgeCount > 9) "9+" else item.badgeCount.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            } else if (item.showLiveDot) {
                                Box(
                                    modifier = Modifier
                                        .offset(x = 4.dp, y = (-2).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(KoiCoral)
                                        .border(1.2.dp, Color.White, CircleShape)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = tint,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
