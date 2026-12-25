package id.local.librecan.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.local.librecan.protocol.AppLang
import id.local.librecan.ui.theme.LocalLibreCanColors
import id.local.librecan.update.ChangelogLocalizer
import id.local.librecan.update.ReleaseEntry
import id.local.librecan.update.UpdateInfo
import java.util.Locale

data class UpdateUiState(
    val visible: Boolean = false,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val installTriggered: Boolean = false,
    val error: String? = null,
    val updateInfo: UpdateInfo? = null,
    val releaseHistory: List<ReleaseEntry> = emptyList(),
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

private enum class UpdateStage { LOADING, DETAILS, DOWNLOADING, INSTALLING, ERROR }

internal sealed interface ChangelogBlock {
    data class Heading(val text: String) : ChangelogBlock
    data class Bullet(val text: String) : ChangelogBlock
    data class Paragraph(val text: String) : ChangelogBlock
}

internal val INLINE_MD_REGEX = Regex("""`([^`]+)`|\*\*(.+?)\*\*|(https?://[^\s)]+)|(?<!\*)\*(?!\s)([^*]+?)(?<!\s)\*(?!\*)""")
private val HORIZONTAL_RULE_REGEX = Regex("""^([-*_])(?:\s*\1){2,}$""")
private val HTML_COMMENT_REGEX = Regex("""^<!--.*-->$""")

internal fun parseMarkdownBlocks(raw: String): List<ChangelogBlock> {
    val result = mutableListOf<ChangelogBlock>()
    raw.lines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@forEach
        if (HORIZONTAL_RULE_REGEX.matches(trimmed) || HTML_COMMENT_REGEX.matches(trimmed)) return@forEach
        when {
            trimmed.startsWith("#") -> {
                val heading = trimmed.trimStart('#').trim()
                if (heading.isNotEmpty()) result.add(ChangelogBlock.Heading(heading))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                val item = trimmed.drop(2).trim()
                if (item.isNotEmpty()) result.add(ChangelogBlock.Bullet(item))
            }
            else -> result.add(ChangelogBlock.Paragraph(trimmed))
        }
    }
    return result
}

@Composable
private fun rememberFormattedMarkdownText(text: String): AnnotatedString {
    val c = LocalLibreCanColors.current
    return remember(text, c) {
        buildAnnotatedString {
            var cursor = 0
            for (match in INLINE_MD_REGEX.findAll(text)) {
                if (match.range.first > cursor) {
                    append(text.substring(cursor, match.range.first))
                }
                val codeText = match.groups[1]?.value
                val boldText = match.groups[2]?.value
                val urlText = match.groups[3]?.value
                val italicText = match.groups[4]?.value
                when {
                    codeText != null -> {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                background = c.panel,
                                color = c.ink
                            )
                        ) { append(" $codeText ") }
                    }
                    boldText != null -> {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = c.ink)) {
                            append(boldText)
                        }
                    }
                    urlText != null -> {
                        val cleanUrl = urlText.trimEnd('.', ',', ';')
                        withLink(
                            LinkAnnotation.Url(
                                url = cleanUrl,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = c.accent,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            )
                        ) {
                            append(cleanUrl)
                        }
                        if (cleanUrl.length < urlText.length) {
                            append(urlText.substring(cleanUrl.length))
                        }
                    }
                    italicText != null -> {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = c.ink)) {
                            append(italicText)
                        }
                    }
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }
}

/**
 * Real-link style update & changelog screen (timeline + animated download ring + inline markdown),
 * styled with LibreCAN's DJI DESIGN.md tokens and zero extra icon dependencies.
 */
@Composable
fun UpdateScreen(
    state: UpdateUiState,
    appVersion: String,
    repoSlug: String,
    lang: AppLang,
    onRetry: () -> Unit,
    onDownload: () -> Unit,
    onOpenRepo: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    val stage = when {
        state.isDownloading -> UpdateStage.DOWNLOADING
        state.installTriggered -> UpdateStage.INSTALLING
        state.isChecking -> UpdateStage.LOADING
        state.error != null -> UpdateStage.ERROR
        else -> UpdateStage.DETAILS
    }
    val hasNewer = state.updateInfo?.isNewer == true
    val targetVersion = state.updateInfo?.versionTag ?: "v$appVersion"

    Column(modifier = modifier.fillMaxSize().background(c.canvas)) {
        // Top header with back control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(enabled = stage != UpdateStage.DOWNLOADING, onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.62f, size.height * 0.22f)
                        lineTo(size.width * 0.28f, size.height * 0.50f)
                        lineTo(size.width * 0.62f, size.height * 0.78f)
                    }
                    drawPath(
                        path,
                        color = if (stage != UpdateStage.DOWNLOADING) c.ink else c.inkTertiary,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (stage) {
                        UpdateStage.DOWNLOADING -> if (isId) "Mengunduh Pembaruan" else "Downloading Update"
                        UpdateStage.INSTALLING -> if (isId) "Siap Dipasang" else "Ready to Install"
                        else -> if (hasNewer) {
                            if (isId) "Pembaruan Tersedia" else "Update Available"
                        } else {
                            if (isId) "Pembaruan & Changelog" else "Updates & Changelog"
                        }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = c.ink
                )
                Text(
                    text = "$repoSlug  |  $targetVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.accent,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable(onClick = onOpenRepo)
                )
            }
        }
        HorizontalDivider(color = c.divider)

        // Animated body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = stage,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "updateBody"
            ) { current ->
                when (current) {
                    UpdateStage.LOADING -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(color = c.accent)
                                Text(
                                    text = if (isId) "Memeriksa rilis terbaru di GitHub..." else "Checking GitHub Releases...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }

                    UpdateStage.DOWNLOADING -> {
                        DownloadRingStage(
                            downloadedBytes = state.downloadedBytes,
                            totalBytes = state.totalBytes,
                            targetTag = targetVersion,
                            isId = isId
                        )
                    }

                    UpdateStage.INSTALLING -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(c.ok.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(34.dp)) {
                                        val check = Path().apply {
                                            moveTo(size.width * 0.2f, size.height * 0.52f)
                                            lineTo(size.width * 0.42f, size.height * 0.74f)
                                            lineTo(size.width * 0.82f, size.height * 0.28f)
                                        }
                                        drawPath(
                                            check,
                                            color = c.ok,
                                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isId) "Paket Siap Dipasang" else "Package Ready",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = c.ink
                                )
                                Text(
                                    text = if (isId) {
                                        "Installer Android sudah dibuka. Tekan Install untuk memperbarui LibreCAN."
                                    } else {
                                        "Android package installer opened. Tap Install to upgrade LibreCAN in place."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    UpdateStage.ERROR -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (isId) "Gagal Memeriksa Update" else "Update Check Failed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.error
                                )
                                Text(
                                    text = state.error ?: (if (isId) "Tidak dapat menjangkau GitHub." else "Could not reach GitHub."),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    UpdateStage.DETAILS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (hasNewer) c.accentTint else c.surfaceSoft)
                                    .border(1.dp, if (hasNewer) c.accent else c.divider, RoundedCornerShape(8.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (hasNewer) {
                                        "v$appVersion  ->  $targetVersion"
                                    } else {
                                        if (isId) "Sudah versi terbaru (v$appVersion)" else "Up to date (v$appVersion)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (hasNewer) c.accent else c.ink
                                )
                                Text(
                                    text = if (hasNewer) {
                                        if (isId) "Rilis bertanda tangan baru siap diunduh dari GitHub."
                                        else "A newer signed release is ready to download from GitHub."
                                    } else {
                                        if (isId) "Kamu sudah memakai versi LibreCAN paling baru."
                                        else "You are running the latest LibreCAN release."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.inkSecondary
                                )
                            }

                            if (state.releaseHistory.isEmpty()) {
                                Text(
                                    text = if (isId) "Belum ada rilis yang dipublikasikan." else "No published releases found yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkSecondary
                                )
                            } else {
                                state.releaseHistory.forEachIndexed { idx, entry ->
                                    val isInstalled = entry.versionTag.removePrefix("v").removePrefix("V") == appVersion
                                    ChangelogTimelineNode(
                                        entry = entry,
                                        lang = lang,
                                        isFirst = idx == 0,
                                        isLast = idx == state.releaseHistory.lastIndex,
                                        isInstalled = isInstalled,
                                        installedLabel = if (isId) "Terpasang" else "Installed"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Footer actions
        HorizontalDivider(color = c.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.canvas)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (stage) {
                UpdateStage.DETAILS -> {
                    val info = state.updateInfo
                    if (info?.isNewer == true && !info.apkDownloadUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(100.dp),
                            border = BorderStroke(1.dp, c.cardBorder),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(if (isId) "Nanti" else "Later", color = c.ink) }
                        Button(
                            onClick = onDownload,
                            shape = RoundedCornerShape(100.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (isId) "Update ke ${info.versionTag}" else "Update to ${info.versionTag}")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(100.dp),
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (isId) "Cek Lagi" else "Check Again", color = c.accent)
                        }
                    }
                }
                UpdateStage.ERROR -> {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(if (isId) "Coba Lagi" else "Retry") }
                }
                UpdateStage.INSTALLING -> {
                    Button(
                        onClick = onBack,
                        shape = RoundedCornerShape(100.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(if (isId) "Selesai" else "Done") }
                }
                UpdateStage.DOWNLOADING -> {
                    Text(
                        text = if (isId) "Mengunduh APK rilis bertanda tangan dari GitHub..." else "Downloading signed release APK from GitHub...",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }
                UpdateStage.LOADING -> {
                    Text(
                        text = if (isId) "Mengambil riwayat rilis..." else "Fetching release history...",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadRingStage(
    downloadedBytes: Long,
    totalBytes: Long,
    targetTag: String,
    isId: Boolean
) {
    val c = LocalLibreCanColors.current
    val rawProgress = if (totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 200f),
        label = "dlProgress"
    )
    val infinite = rememberInfiniteTransition(label = "ringSpin")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitAngle"
    )

    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 10.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = c.divider,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    if (totalBytes > 0L) {
                        drawArc(
                            color = c.accent,
                            startAngle = -90f,
                            sweepAngle = (360f * animatedProgress).coerceAtLeast(8f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    } else {
                        drawArc(
                            color = c.accent,
                            startAngle = orbitAngle,
                            sweepAngle = 95f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (totalBytes > 0L) "${(animatedProgress * 100).toInt()}%" else "...",
                        style = MaterialTheme.typography.displayLarge,
                        color = c.ink
                    )
                    Text(
                        text = targetTag,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkSecondary
                    )
                }
            }
            val dlMb = downloadedBytes / (1024.0 * 1024.0)
            val totalMb = totalBytes / (1024.0 * 1024.0)
            Text(
                text = if (totalBytes > 0L) {
                    "%.2f MB / %.2f MB".format(Locale.US, dlMb, totalMb)
                } else {
                    "%.2f MB %s".format(Locale.US, dlMb, if (isId) "diunduh" else "downloaded")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkSecondary
            )
        }
    }
}

@Composable
private fun ChangelogTimelineNode(
    entry: ReleaseEntry,
    lang: AppLang,
    isFirst: Boolean,
    isLast: Boolean,
    isInstalled: Boolean,
    installedLabel: String
) {
    val c = LocalLibreCanColors.current
    val nodeColor = if (isFirst || isInstalled) c.accent else c.inkTertiary
    val localizedNotes = remember(entry.versionTag, entry.releaseNotes, lang) {
        ChangelogLocalizer.localize(entry.versionTag, entry.releaseNotes, lang)
    }
    val blocks = remember(localizedNotes) { parseMarkdownBlocks(localizedNotes) }

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.width(18.dp).fillMaxHeight()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val nodeY = 16.dp.toPx()
                if (!isFirst) {
                    drawLine(c.divider, Offset(cx, 0f), Offset(cx, nodeY - 6.dp.toPx()), 2.dp.toPx())
                }
                if (!isLast) {
                    drawLine(c.divider, Offset(cx, nodeY + 6.dp.toPx()), Offset(cx, size.height), 2.dp.toPx())
                }
                if (isFirst) {
                    drawCircle(nodeColor.copy(alpha = 0.22f), 9.dp.toPx(), Offset(cx, nodeY))
                }
                drawCircle(nodeColor, 5.dp.toPx(), Offset(cx, nodeY))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.surfaceSoft)
                .border(1.dp, c.divider, RoundedCornerShape(8.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = entry.versionTag,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.ink
                    )
                    if (isInstalled) {
                        Text(
                            text = installedLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(c.accentTint)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (entry.publishedAt.isNotBlank()) {
                    Text(
                        text = entry.publishedAt,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkTertiary
                    )
                }
            }

            if (blocks.isEmpty()) {
                Text(
                    text = if (lang == AppLang.ID) "Tidak ada catatan rilis." else "No release notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkTertiary
                )
            } else {
                blocks.forEach { block ->
                    when (block) {
                        is ChangelogBlock.Heading -> Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accent,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        is ChangelogBlock.Bullet -> Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(c.accent)
                            )
                            Text(
                                text = rememberFormattedMarkdownText(block.text),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        is ChangelogBlock.Paragraph -> Text(
                            text = rememberFormattedMarkdownText(block.text),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkSecondary
                        )
                    }
                }
            }
        }
    }
}
