package com.sakana.timetable.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.sakana.timetable.ai.ImportJsonParser
import com.sakana.timetable.ai.ParsedCourseDraft
import com.sakana.timetable.domain.WeekParser
import com.sakana.timetable.portal.PortalExtractionResult
import com.sakana.timetable.portal.PortalJsExtractor
import com.sakana.timetable.ui.components.AiThinkingOrb
import com.sakana.timetable.ui.components.AnchorBoundsPx
import com.sakana.timetable.ui.components.AppleGlassRow
import com.sakana.timetable.ui.components.ApplePrimaryButton
import com.sakana.timetable.ui.components.AppleSecondaryButton
import com.sakana.timetable.ui.components.AppleSectionCard
import com.sakana.timetable.ui.components.LiquidGlassAnchoredMorphPopover
import com.sakana.timetable.ui.components.LiquidGlassCircleButton
import com.sakana.timetable.ui.components.LiquidGlassSurface
import com.sakana.timetable.ui.components.LocalStableStatusBarTop
import com.sakana.timetable.ui.components.MorphTriggerStyle
import com.sakana.timetable.ui.components.toAnchorBoundsPx
import com.sakana.timetable.ui.theme.TimetableTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URI

private class PortalJsBridge(
    private val onResult: (String) -> Unit,
) {
    @JavascriptInterface
    fun onExtractResult(json: String) {
        onResult(json)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalWebImportScreen(
    initialUrl: String,
    maxWeek: Int,
    onSavePortalUrl: (String) -> Unit,
    onCommitCourses: (drafts: List<ParsedCourseDraft>, replaceExisting: Boolean, detectedSemesterName: String?) -> Unit,
    onFallbackToAiWithText: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val liveStatusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val stableStatusBarTop = LocalStableStatusBarTop.current
    val statusBarTop = if (stableStatusBarTop > 0.dp) stableStatusBarTop else liveStatusBarTop

    val bgColor = colors.background
    // Only captures pure-Compose empty-state content; never wraps AndroidView(WebView)
    // because double-recording WebView's hardware functor into an offscreen GraphicsLayer
    // can blank out sibling Compose headers on Android 14+ / HyperOS.
    val emptyStateBackdrop = rememberLayerBackdrop {
        drawRect(bgColor)
        drawContent()
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var urlInput by remember { mutableStateOf(initialUrl.trim()) }
    var currentUrl by remember { mutableStateOf(urlInput) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }

    var extractionResult by remember { mutableStateOf<PortalExtractionResult?>(null) }
    var previewDrafts by remember { mutableStateOf<List<ParsedCourseDraft>>(emptyList()) }
    var importBtnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var showPreviewPopover by remember { mutableStateOf(false) }

    val looksLikeTimetablePage = remember(currentUrl) {
        currentUrl.contains("xskbcx", ignoreCase = true) ||
            currentUrl.contains("kbcx", ignoreCase = true) ||
            currentUrl.contains("kb", ignoreCase = true)
    }

    fun normalizeAndLoad(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return
        val fullUrl = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        urlInput = fullUrl
        currentUrl = fullUrl
        onSavePortalUrl(fullUrl)
        focusManager.clearFocus()
        webViewRef?.loadUrl(fullUrl)
    }

    fun jumpToTimetablePage() {
        val origin = runCatching {
            val u = URI(currentUrl)
            if (u.scheme.isNullOrBlank() || u.host.isNullOrBlank()) null
            else "${u.scheme}://${u.host}" + if (u.port > 0) ":${u.port}" else ""
        }.getOrNull()
        if (origin.isNullOrBlank()) {
            onShowMessage("请先在顶部地址栏输入并打开你的学校教务网址")
            return
        }
        val target = "$origin/jwglxt/kbcx/xskbcx_cxXskbcxIndex.html"
        normalizeAndLoad(target)
        onShowMessage("正在前往个人课表查询页")
    }

    fun triggerExtract() {
        if (currentUrl.isBlank()) {
            onShowMessage("请先在顶部输入学校教务网址并打开个人课表页")
            return
        }
        val wv = webViewRef ?: return
        if (isExtracting) return
        isExtracting = true
        wv.evaluateJavascript(PortalJsExtractor.ASYNC_EXTRACT_JS, null)
    }

    BackHandler {
        when {
            showPreviewPopover -> showPreviewPopover = false
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    val headerSurface by animateColorAsState(
        targetValue = if (colors.isDark) Color(0xFF0D0D10) else Color(0xFFFFFFFF),
        animationSpec = tween(260),
        label = "portal_header_surface"
    )
    val urlBarBg = if (colors.isDark) Color.White.copy(alpha = 0.13f) else Color(0xFFECEEF3)
    val urlBarBorder = if (colors.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.14f)
    val trimmedInput = urlInput.trim()
    val shouldSubmitUrl = trimmedInput.isNotBlank() && (currentUrl.isBlank() || trimmedInput != currentUrl)
    val activeGlassBackdrop = if (currentUrl.isBlank()) emptyStateBackdrop else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Top Browser Address Bar — intentionally outside any layerBackdrop & isolated from WebView
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerSurface)
                    .padding(top = statusBarTop + 6.dp, bottom = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LiquidGlassCircleButton(
                        backdrop = null,
                        icon = Icons.Rounded.Close,
                        contentDescription = "关闭教务导课",
                        size = 38.dp,
                        iconSize = 19.dp,
                        onClick = onClose,
                    )

                    // High-contrast editable URL pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(urlBarBg)
                            .border(0.85.dp, urlBarBorder, CircleShape)
                            .padding(start = 12.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Language,
                            contentDescription = null,
                            tint = if (looksLikeTimetablePage || currentUrl.isBlank()) colors.accentBlue else colors.labelSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (urlInput.isEmpty()) {
                                Text(
                                    text = "输入学校教务网址，如 jwgl.xxx.edu.cn",
                                    color = colors.labelSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = colors.labelPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(colors.accentBlue),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go,
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { normalizeAndLoad(urlInput) }
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (urlInput.isNotEmpty()) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f))
                                    .clickable { urlInput = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "清空网址",
                                    tint = colors.labelSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }

                    if (shouldSubmitUrl) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.accentBlue)
                                .clickable { normalizeAndLoad(urlInput) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "前往网址",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    } else {
                        LiquidGlassCircleButton(
                            backdrop = null,
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "刷新页面",
                            size = 38.dp,
                            iconSize = 19.dp,
                            onClick = {
                                if (currentUrl.isNotBlank()) {
                                    webViewRef?.reload()
                                } else {
                                    onShowMessage("请先输入学校教务网址")
                                }
                            },
                        )
                    }
                }

                // Helpful status strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            currentUrl.isBlank() -> "支持新正方、强智及大多数高校教务系统，输入网址前往"
                            looksLikeTimetablePage -> "已进入课表页，请先选学期点查询，再点下方「导入课表」"
                            else -> "登录教务系统并进入「个人课表查询」页面"
                        },
                        color = if (looksLikeTimetablePage) colors.accentBlue else colors.labelSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (looksLikeTimetablePage) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        color = colors.accentBlue,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                    )
                } else {
                    HorizontalDivider(color = colors.divider.copy(alpha = 0.75f), thickness = 0.6.dp)
                }
            }

            // Main content body below the top bar
            if (currentUrl.isBlank()) {
                // Pure-Compose empty-state onboarding with built-in prominent URL input (no WebView mounted yet)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .layerBackdrop(emptyStateBackdrop)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 108.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppleSectionCard(
                        cornerRadius = 24.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "输入你的学校教务系统网址",
                                color = colors.labelPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )

                            // Prominent inline URL input synced with the top address bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(urlBarBg)
                                    .border(0.85.dp, urlBarBorder, RoundedCornerShape(13.dp))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = colors.accentBlue,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (urlInput.isEmpty()) {
                                        Text(
                                            text = "例如 jwgl.xxx.edu.cn",
                                            color = colors.labelSecondary,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = urlInput,
                                        onValueChange = { urlInput = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = colors.labelPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        cursorBrush = SolidColor(colors.accentBlue),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Go,
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = { normalizeAndLoad(urlInput) }
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            ApplePrimaryButton(
                                text = "打开教务网页",
                                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                containerColor = colors.accentBlue,
                                enabled = urlInput.isNotBlank(),
                                onClick = { normalizeAndLoad(urlInput) },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            HorizontalDivider(color = colors.divider.copy(alpha = 0.65f), thickness = 0.5.dp)

                            Text(
                                text = "1. 输入或粘贴学校教务网址并点击「打开教务网页」。\n2. 像在手机浏览器一样登录教务账号，打开「个人课表查询」页面。\n3. 点击底部「导入课表」，自动识别整学期课程。",
                                color = colors.labelSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp,
                            )
                            Text(
                                text = "原生适配新正方（jwglxt）、强智及通用高校教务网页；表格较宽时可点底部「横屏」切换方向。",
                                color = colors.accentBlue,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            } else {
                // Full-featured Android WebView (mounted only after a URL is entered, never inside layerBackdrop)
                AndroidView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                javaScriptCanOpenWindowsAutomatically = true
                                // Always use native Android mobile WebView UA (prevents ZFSoft WAF / session errors)
                            }

                            addJavascriptInterface(
                                PortalJsBridge { rawJson ->
                                    scope.launch(Dispatchers.Main) {
                                        isExtracting = false
                                        val parsed = PortalJsExtractor.parseExtractorJson(rawJson, maxWeek)
                                        extractionResult = parsed
                                        previewDrafts = parsed.courses
                                        showPreviewPopover = true
                                    }
                                },
                                "SakanaPortalBridge"
                            )

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val u = request?.url?.toString() ?: return false
                                    return !(u.startsWith("http://", true) || u.startsWith("https://", true))
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlInput = url
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        urlInput = url
                                        onSavePortalUrl(url)
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }

                            webViewRef = this
                            if (currentUrl.isNotBlank()) {
                                loadUrl(currentUrl)
                            }
                        }
                    },
                    update = { wv ->
                        webViewRef = wv
                    }
                )
            }
        }

        // Bottom Floating Liquid Glass Browser Toolbar
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            LiquidGlassSurface(
                backdrop = activeGlassBackdrop,
                shape = CircleShape,
                blurRadius = 8.dp,
                strongTint = true,
                elevation = 14.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ToolbarMiniAction(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = "后退",
                            enabled = canGoBack,
                            onClick = { webViewRef?.goBack() },
                        )
                        ToolbarMiniAction(
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            label = "前进",
                            enabled = canGoForward,
                            onClick = { webViewRef?.goForward() },
                        )
                        ToolbarMiniAction(
                            icon = Icons.Rounded.NearMe,
                            label = "课表页",
                            enabled = true,
                            onClick = { jumpToTimetablePage() },
                        )
                        ToolbarMiniAction(
                            icon = Icons.Rounded.ScreenRotation,
                            label = if (isLandscape) "竖屏" else "横屏",
                            enabled = true,
                            highlighted = isLandscape,
                            onClick = {
                                val next = !isLandscape
                                isLandscape = next
                                activity?.requestedOrientation = if (next) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                            },
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    // Big primary "导入课表" pill CTA
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned { importBtnCoords = it }
                            .clip(CircleShape)
                            .background(if (looksLikeTimetablePage) colors.accentCoral else colors.accentBlue)
                            .clickable(enabled = !isExtracting) { triggerExtract() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isExtracting) {
                            AiThinkingOrb(size = 18.dp)
                            Spacer(Modifier.width(7.dp))
                            Text("识别中...", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.Download, null, tint = Color.White, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("导入课表", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Liquid Glass Anchored Preview Popover (blooms directly from the "导入课表" button!)
        LiquidGlassAnchoredMorphPopover(
            visible = showPreviewPopover && extractionResult != null,
            anchorBounds = importBtnCoords.toAnchorBoundsPx(),
            backdrop = activeGlassBackdrop,
            expandedWidth = 350.dp,
            expandedHeight = if (previewDrafts.isNotEmpty()) 560.dp else 310.dp,
            expandedCornerRadius = 28.dp,
            preferHorizontalCenter = true,
            triggerStyle = MorphTriggerStyle.PillCapsule,
            onDismiss = { showPreviewPopover = false },
        ) {
            val res = extractionResult
            if (res != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    if (res.ok && previewDrafts.isNotEmpty()) {
                        val selectedCount = previewDrafts.count { it.selected }
                        val strategyBadge = when (res.strategy) {
                            "ZFSOFT_API" -> "新正方官方接口精准提取"
                            "ZFSOFT_DOM_GRID", "ZFSOFT_DOM_LIST" -> "新正方网页课表解析"
                            else -> "通用教务表格解析"
                        }
                        Column {
                            Text("识别到 ${previewDrafts.size} 门课程", color = colors.labelPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = strategyBadge + if (res.semesterHint.isNotBlank()) " · ${res.semesterHint}" else "",
                                color = colors.accentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            previewDrafts.forEach { draft ->
                                AppleGlassRow(
                                    onClick = {
                                        previewDrafts = previewDrafts.map {
                                            if (it.tempId == draft.tempId) it.copy(selected = !it.selected) else it
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            if (draft.selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                            null,
                                            tint = if (draft.selected) colors.accentBlue else colors.labelTertiary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Spacer(Modifier.width(9.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(draft.name, color = colors.labelPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${WeekParser.dayOfWeekShort(draft.dayOfWeek)} 第${draft.startSection}-${draft.endSection}节 · ${draft.weekRuleDisplay}" +
                                                    if (draft.location.isNotBlank()) " · ${draft.location}" else "" +
                                                    if (draft.teacher.isNotBlank()) " · ${draft.teacher}" else "",
                                                color = colors.labelSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AppleSecondaryButton(
                                text = "追加 ($selectedCount)",
                                textColor = colors.accentBlue,
                                verticalPadding = 11.dp,
                                onClick = {
                                    val chosen = previewDrafts.filter { it.selected }
                                    if (chosen.isNotEmpty()) {
                                        showPreviewPopover = false
                                        onCommitCourses(chosen, false, res.semesterHint.takeIf { it.isNotBlank() })
                                        onClose()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ApplePrimaryButton(
                                text = "覆盖导入 ($selectedCount)",
                                containerColor = colors.accentCoral,
                                verticalPadding = 11.dp,
                                onClick = {
                                    val chosen = previewDrafts.filter { it.selected }
                                    if (chosen.isNotEmpty()) {
                                        showPreviewPopover = false
                                        onCommitCourses(chosen, true, res.semesterHint.takeIf { it.isNotBlank() })
                                        onClose()
                                    }
                                },
                                modifier = Modifier.weight(1.2f),
                            )
                        }
                    } else {
                        Text("暂未直接识别到课表", color = colors.labelPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = res.errorMessage ?: "请先登录并进入教务系统的「个人课表查询」页面，点击“查询”让课表显示出来后再点导入。",
                            color = colors.labelSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        if (res.fallbackText.isNotBlank()) {
                            ApplePrimaryButton(
                                text = "交由 App 内 AI 智能解析此页文本",
                                icon = Icons.Rounded.AutoAwesome,
                                containerColor = colors.accentBlue,
                                onClick = {
                                    showPreviewPopover = false
                                    onFallbackToAiWithText(res.fallbackText)
                                    onClose()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AppleSecondaryButton(
                                text = "复制网页课表文本 + 提示词给 AI",
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(
                                        ClipData.newPlainText(
                                            "教务网页课表文本",
                                            "${ImportJsonParser.STANDARD_IMPORT_PROMPT}\n\n以下是教务网页提取内容：\n${res.fallbackText}"
                                        )
                                    )
                                    onShowMessage("已复制网页文本与解析提示词")
                                    showPreviewPopover = false
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarMiniAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = TimetableTheme.colors
    val tint = when {
        !enabled -> colors.labelTertiary.copy(alpha = 0.42f)
        highlighted -> colors.accentBlue
        else -> colors.labelPrimary
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = tint, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
