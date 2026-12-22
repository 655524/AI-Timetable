package com.sakana.timetable.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.sakana.timetable.ui.theme.KoiCoral
import com.sakana.timetable.ui.theme.MistSeaTeal
import com.sakana.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.launch

/**
 * First-launch & replayable 4-step iOS 26 Liquid Glass onboarding guide.
 * Explains school portal import, AI agent pairing (Cloudflare), and Android home screen widgets
 * in plain, beginner-friendly language.
 */
@Composable
fun OnboardingGuideOverlay(
    visible: Boolean,
    backdrop: Backdrop?,
    onFinish: () -> Unit,
    onJumpToPortalImport: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })

    LaunchedEffect(visible) {
        if (visible) {
            pagerState.scrollToPage(0)
        }
    }

    val scrimAlpha = if (colors.isDark) 0.58f else 0.34f
    val veilBg = if (colors.isDark) Color(0xD916171C) else Color(0xEBFAFBFD)
    val glassDivider = if (colors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinish,
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(220)) + scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                ),
                exit = fadeOut(tween(170)) + scaleOut(targetScale = 0.95f, animationSpec = tween(170)),
            ) {
                LiquidGlassSurface(
                    backdrop = backdrop,
                    shape = SquircleShape(30.dp),
                    blurRadius = 18.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 22.dp,
                    strongTint = true,
                    elevation = 24.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 392.dp)
                        .heightIn(max = 610.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(veilBg)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                    ) {
                        // Top bar: step badge + skip button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val badgeText = when (pagerState.currentPage) {
                                0 -> "新手引导"
                                1 -> "步骤 1 / 3"
                                2 -> "步骤 2 / 3"
                                else -> "步骤 3 / 3"
                            }
                            val isAccentCoral = pagerState.currentPage == 2
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isAccentCoral) colors.accentCoralSoftBg else colors.accentBlueSoftBg)
                                    .padding(horizontal = 11.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = badgeText,
                                    color = if (isAccentCoral) colors.accentCoral else colors.accentBlueSoftText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            Text(
                                text = "跳过",
                                color = colors.labelSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onFinish)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // 4 Swipeable Pages
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        ) { page ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                when (page) {
                                    0 -> OnboardingWelcomePage()
                                    1 -> OnboardingPortalStepPage()
                                    2 -> OnboardingAiStepPage()
                                    else -> OnboardingWidgetStepPage()
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = glassDivider, thickness = 0.6.dp)
                        Spacer(Modifier.height(12.dp))

                        // Animated Pill Dot Indicator
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(4) { index ->
                                val selected = pagerState.currentPage == index
                                val dotWidth by animateDpAsState(
                                    targetValue = if (selected) 22.dp else 7.dp,
                                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
                                    label = "onboarding_dot_$index",
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.5.dp)
                                        .height(7.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                selected && index == 3 -> colors.accentCoral
                                                selected -> colors.accentBlue
                                                else -> colors.labelTertiary.copy(alpha = 0.35f)
                                            }
                                        )
                                        .clickable {
                                            scope.launch { pagerState.animateScrollToPage(index) }
                                        }
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Contextual Bottom Action Bar
                        when (pagerState.currentPage) {
                            0 -> {
                                ApplePrimaryButton(
                                    text = "开始 1 分钟上手",
                                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                    containerColor = colors.accentBlue,
                                    verticalPadding = 13.dp,
                                    onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            1, 2 -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AppleSecondaryButton(
                                        text = "上一步",
                                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                        verticalPadding = 12.dp,
                                        onClick = {
                                            scope.launch {
                                                pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                            }
                                        },
                                        modifier = Modifier.weight(0.78f),
                                    )
                                    ApplePrimaryButton(
                                        text = "下一步",
                                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                        containerColor = colors.accentBlue,
                                        verticalPadding = 12.dp,
                                        onClick = {
                                            scope.launch {
                                                pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(3))
                                            }
                                        },
                                        modifier = Modifier.weight(1.22f),
                                    )
                                }
                            }

                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AppleSecondaryButton(
                                        text = "先逛逛课表",
                                        verticalPadding = 12.dp,
                                        onClick = onFinish,
                                        modifier = Modifier.weight(0.86f),
                                    )
                                    ApplePrimaryButton(
                                        text = "立即去教务导课",
                                        icon = Icons.Rounded.School,
                                        containerColor = colors.accentCoral,
                                        verticalPadding = 12.dp,
                                        onClick = onJumpToPortalImport,
                                        modifier = Modifier.weight(1.14f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingWelcomePage() {
    val colors = TimetableTheme.colors

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(SquircleShape(20.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(MistSeaTeal, KoiCoral),
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp),
            )
        }

        Text(
            text = "欢迎使用「课表」",
            color = colors.labelPrimary,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "不只是看课表，更是一张能让 AI 帮你管理的课表",
            color = colors.labelSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
    }

    Spacer(Modifier.height(2.dp))

    OnboardingFeatureTile(
        icon = Icons.Rounded.School,
        iconTint = colors.accentCoral,
        iconBg = colors.accentCoralSoftBg,
        title = "一键教务导课",
        subtitle = "登录学校教务网，自动抓整学期课程",
    )
    OnboardingFeatureTile(
        icon = Icons.Rounded.AutoAwesome,
        iconTint = colors.accentBlue,
        iconBg = colors.accentBlueSoftBg,
        title = "AI 对话改课",
        subtitle = "跟 Muse / Claude / ChatGPT 说句话，自动增删调课",
    )
    OnboardingFeatureTile(
        icon = Icons.Rounded.Widgets,
        iconTint = colors.accentBlue,
        iconBg = colors.accentBlueSoftBg,
        title = "桌面小组件",
        subtitle = "不打开 App，回桌面一眼看下节课倒计时",
    )

    Text(
        text = "只需 3 个简单步骤，1 分钟就能全部配好",
        color = colors.labelTertiary,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
    )
}

@Composable
private fun OnboardingPortalStepPage() {
    val colors = TimetableTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "第一步：导入学校课表",
            color = colors.labelPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "无需手动一节节录入，打开教务网页就能一键抓取",
            color = colors.labelSecondary,
            fontSize = 12.5.sp,
        )
    }

    // Mini UI schematic pointing out the top-right "+" -> "教务系统登录导课" entry
    AppleGlassRow(
        cornerRadius = 16.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "课表页右上角入口示意",
                    color = colors.labelSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accentCoral)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("点这里", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.accentCoralSoftBg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.School, null, tint = colors.accentCoral, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("教务系统登录导课", color = colors.labelPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("就在「添加新课程」弹层的最上方", color = colors.accentCoral, fontSize = 11.sp)
                }
            }
        }
    }

    OnboardingNumberStep(
        number = 1,
        accent = colors.accentBlue,
        text = "点课表页右上角「+」，点击最上方的「教务系统登录导课」",
    )
    OnboardingNumberStep(
        number = 2,
        accent = colors.accentBlue,
        text = "选学校（或输入教务网址）登录，打开自己的个人课表页面",
    )
    OnboardingNumberStep(
        number = 3,
        accent = colors.accentCoral,
        text = "点击底部橙色按钮「导入课表」，自动识别并保存",
    )

    OnboardingTipBanner(
        icon = Icons.Rounded.Lightbulb,
        tint = colors.accentBlue,
        bg = colors.accentBlueSoftBg,
        text = "表格太宽时点底部「横屏」查看；导完后若周次不对，点右上角 ⚙「偏好与外观」改一下「第1周周一」日期。教务进不去也可切到底部「导入」页用截图/PDF 识别。",
    )
}

@Composable
private fun OnboardingAiStepPage() {
    val colors = TimetableTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "第二步：把课表连给你的 AI",
            color = colors.labelPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "支持 Muse、Claude、ChatGPT、Gemini、Cursor 等各类 AI",
            color = colors.labelSecondary,
            fontSize = 12.5.sp,
        )
    }

    // Mini chat preview showing how natural AI editing feels
    AppleGlassRow(
        cornerRadius = 16.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp, 13.dp, 4.dp, 13.dp))
                        .background(colors.accentBlue)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = "“明天下午加一节模电实验在思齐楼 209”",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp, 13.dp, 13.dp, 4.dp))
                        .background(colors.accentCoralSoftBg)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentCoral, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "已写入云端，手机课表与小组件已自动更新",
                            color = colors.labelPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    OnboardingNumberStep(
        number = 1,
        accent = colors.accentBlue,
        text = "切到底部「AI 接入」，找到或新建 AI 凭据，点击「接入套件」",
    )
    OnboardingNumberStep(
        number = 2,
        accent = colors.accentBlue,
        text = "切到「AI 技能」点一键复制，直接整段发给你的 AI 助手",
    )
    OnboardingNumberStep(
        number = 3,
        accent = colors.accentCoral,
        text = "让 AI 带你配好免费的 Cloudflare 云端同步，将地址和密钥填回「配置 Cloudflare 云端」即完成",
    )

    OnboardingTipBanner(
        icon = Icons.Rounded.Shield,
        tint = colors.accentCoral,
        bg = colors.accentCoralSoftBg,
        text = "在 Cloudflare 绑好 D1（DB）后，记得关闭 Git 自动部署（Settings → Builds），避免以后升级 App 代码把绑定覆盖清空。",
    )
}

@Composable
private fun OnboardingWidgetStepPage() {
    val colors = TimetableTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "第三步：放到手机桌面",
            color = colors.labelPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "提供两款深浅色自适应桌面小组件，改课后自动刷新",
            color = colors.labelSecondary,
            fontSize = 12.5.sp,
        )
    }

    // Miniature preview of the 2 actual Android home screen widgets
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 4x2 Today Widget mini preview
        AppleGlassRow(
            cornerRadius = 16.dp,
            modifier = Modifier.weight(1.18f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("今日课表 · 4×2", color = colors.labelPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.Rounded.Refresh, null, tint = colors.accentBlue, modifier = Modifier.size(13.dp))
                }
                MiniWidgetCourseRow(barColor = colors.accentBlue, title = "模拟电子技术", sub = "08:00 · C5-219")
                MiniWidgetCourseRow(barColor = colors.accentCoral, title = "大学物理实验", sub = "13:45 · C2-403")
            }
        }

        // 2x2 Next Class Countdown Widget mini preview
        AppleGlassRow(
            cornerRadius = 16.dp,
            modifier = Modifier.weight(0.82f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accentCoral)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text("2×2 倒计时", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "15 分钟后",
                    color = colors.accentCoral,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = "概率统计",
                    color = colors.labelPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "敏学楼 104",
                    color = colors.labelSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    OnboardingFeatureTile(
        icon = Icons.Rounded.TouchApp,
        iconTint = colors.accentBlue,
        iconBg = colors.accentBlueSoftBg,
        title = "如何添加到手机桌面",
        subtitle = "桌面双指捏合 → 添加小部件 → 翻到底部「安卓小部件」→ 找到「课表」拖出来即可",
    )

    OnboardingTipBanner(
        icon = Icons.Rounded.Lightbulb,
        tint = colors.accentBlue,
        bg = colors.accentBlueSoftBg,
        text = "随时想重看本教程？点课表页右上角 ⚙「偏好与外观」→「新手使用教程」即可重新打开。",
    )
}

@Composable
private fun OnboardingFeatureTile(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
) {
    val colors = TimetableTheme.colors
    AppleGlassRow(
        cornerRadius = 15.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = colors.labelPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = colors.labelSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun OnboardingNumberStep(
    number: Int,
    accent: Color,
    text: String,
) {
    val colors = TimetableTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            color = colors.labelPrimary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OnboardingTipBanner(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    text: String,
) {
    val colors = TimetableTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(bg)
            .border(0.6.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(13.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = colors.labelPrimary,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MiniWidgetCourseRow(
    barColor: Color,
    title: String,
    sub: String,
) {
    val colors = TimetableTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (colors.isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(22.dp)
                .clip(CircleShape)
                .background(barColor)
        )
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.labelPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = colors.labelSecondary, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
