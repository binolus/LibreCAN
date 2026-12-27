package id.local.librecan.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import id.local.librecan.update.GitHubUpdateChecker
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

internal data class CategorizedChanges(
    val features: List<String>,
    val fixes: List<String>,
    val optimizations: List<String>
) {
    val total: Int get() = features.size + fixes.size + optimizations.size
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

internal fun categorizeBullets(blocks: List<ChangelogBlock>): CategorizedChanges {
    val features = mutableListOf<String>()
    val fixes = mutableListOf<String>()
    val optimizations = mutableListOf<String>()
    for (b in blocks) {
        if (b !is ChangelogBlock.Bullet) continue
        val lower = b.text.lowercase(Locale.US)
        when {
            lower.contains("fix") ||
                lower.contains("perbaik") ||
                lower.contains("bug") ||
                lower.contains("clipping") ||
                lower.contains("double-count") ||
                lower.contains("hilang") ||
                lower.contains("crash") -> fixes.add(b.text)

            lower.contains("optim") ||
                lower.contains("cleaner") ||
                lower.contains("lebih bersih") ||
                lower.contains("sembunyikan") ||
                lower.contains("hide ") ||
                lower.contains("ringkas") ||
                lower.contains("hapus label") ||
                lower.contains("removed") -> optimizations.add(b.text)

            else -> features.add(b.text)
        }
    }
    return CategorizedChanges(features = features, fixes = fixes, optimizations = optimizations)
}

internal fun countNewerReleases(releases: List<ReleaseEntry>, currentVersion: String): List<ReleaseEntry> =
    releases.filter { GitHubUpdateChecker.isRemoteVersionNewer(it.versionTag, currentVersion) }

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
 * Morphe-inspired update & changelog screen with version summary pills,
 * expandable grouped timeline cards, floating bottom pill actions, and animated download ring.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val newerReleases = remember(state.releaseHistory, appVersion) {
        countNewerReleases(state.releaseHistory, appVersion)
    }

    // Aggregate category counts across all newer releases (or latest release if already up to date)
    val summaryStats = remember(newerReleases, state.releaseHistory, lang) {
        val targetList = if (newerReleases.isNotEmpty()) newerReleases else state.releaseHistory.take(1)
        var feat = 0
        var fix = 0
        var opt = 0
        targetList.forEach { entry ->
            val localized = ChangelogLocalizer.localize(entry.versionTag, entry.releaseNotes, lang)
            val cat = categorizeBullets(parseMarkdownBlocks(localized))
            feat += cat.features.size
            fix += cat.fixes.size
            opt += cat.optimizations.size
        }
        Triple(feat, fix, opt)
    }

    Column(modifier = modifier.fillMaxSize().background(c.canvas)) {
        // Morphe-style header with back control, app mark, title & version subtitle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accentTint)
                    .border(1.dp, c.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "LC",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.accent
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (stage) {
                        UpdateStage.DOWNLOADING -> if (isId) "Mengunduh pembaruan" else "Downloading update"
                        UpdateStage.INSTALLING -> if (isId) "Siap dipasang" else "Ready to install"
                        else -> if (hasNewer) {
                            if (isId) "Pembaruan tersedia" else "An update is available"
                        } else {
                            if (isId) "Sudah versi terbaru" else "You're up to date"
                        }
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.ink
                )
                Text(
                    text = "LibreCAN · $targetVersion",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }
        }
        HorizontalDivider(color = c.divider)

        // Animated body + floating bottom pills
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
                        val (featCount, fixCount, optCount) = summaryStats
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 148.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Morphe-style summary card
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (hasNewer) c.accentTint else c.surfaceSoft)
                                    .border(
                                        1.dp,
                                        if (hasNewer) c.accent.copy(alpha = 0.35f) else c.divider,
                                        RoundedCornerShape(20.dp)
                                    )
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (hasNewer) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        VersionChip(text = "v$appVersion", highlighted = false)
                                        Text(
                                            text = "->",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = c.inkSecondary
                                        )
                                        VersionChip(text = targetVersion, highlighted = true)
                                    }
                                    Text(
                                        text = if (isId) {
                                            "${newerReleases.size} rilis baru"
                                        } else {
                                            val plural = if (newerReleases.size == 1) "release" else "releases"
                                            "${newerReleases.size} new $plural"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.ink
                                    )
                                } else {
                                    VersionChip(text = "v$appVersion", highlighted = true)
                                    Text(
                                        text = if (isId) "Kamu sudah memakai versi paling baru" else "You are running the latest version",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.inkSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                if (featCount + fixCount + optCount > 0) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (featCount > 0) {
                                            CategoryStatPill(
                                                label = if (isId) "$featCount fitur" else "$featCount ${if (featCount == 1) "feature" else "features"}",
                                                containerColor = c.accent,
                                                contentColor = c.onAccent
                                            )
                                        }
                                        if (fixCount > 0) {
                                            CategoryStatPill(
                                                label = if (isId) "$fixCount perbaikan" else "$fixCount ${if (fixCount == 1) "fix" else "fixes"}",
                                                containerColor = c.warn.copy(alpha = 0.16f),
                                                contentColor = c.warn
                                            )
                                        }
                                        if (optCount > 0) {
                                            CategoryStatPill(
                                                label = if (isId) "$optCount optimasi" else "$optCount ${if (optCount == 1) "optimization" else "optimizations"}",
                                                containerColor = c.ok.copy(alpha = 0.16f),
                                                contentColor = c.ok
                                            )
                                        }
                                    }
                                }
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
                                    val isNewerEntry = GitHubUpdateChecker.isRemoteVersionNewer(entry.versionTag, appVersion)
                                    MorpheTimelineReleaseCard(
                                        entry = entry,
                                        lang = lang,
                                        isFirst = idx == 0,
                                        isLast = idx == state.releaseHistory.lastIndex,
                                        isLatest = idx == 0,
                                        isInstalled = isInstalled,
                                        defaultExpanded = idx == 0 || isNewerEntry
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Morphe-style bottom action pills (overlaying scroll area cleanly)
            if (stage == UpdateStage.DETAILS || stage == UpdateStage.ERROR || stage == UpdateStage.INSTALLING) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(c.canvas.copy(alpha = 0.94f))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (stage) {
                        UpdateStage.DETAILS -> {
                            val info = state.updateInfo
                            OutlinedButton(
                                onClick = onOpenRepo,
                                shape = RoundedCornerShape(100.dp),
                                border = BorderStroke(1.dp, c.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = c.canvas,
                                    contentColor = c.ink
                                ),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("GitHub  ($repoSlug)", fontWeight = FontWeight.Medium)
                            }
                            if (info?.isNewer == true && !info.apkDownloadUrl.isNullOrBlank()) {
                                Button(
                                    onClick = onDownload,
                                    shape = RoundedCornerShape(100.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = c.accent,
                                        contentColor = c.onAccent
                                    ),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Unduh ${info.versionTag}" else "Download ${info.versionTag}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                Button(
                                    onClick = onRetry,
                                    shape = RoundedCornerShape(100.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = c.accentTint,
                                        contentColor = c.accent
                                    ),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = if (isId) "Cek Pembaruan Lagi" else "Check Again",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        UpdateStage.ERROR -> {
                            Button(
                                onClick = onRetry,
                                shape = RoundedCornerShape(100.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text(if (isId) "Coba Lagi" else "Retry") }
                        }
                        UpdateStage.INSTALLING -> {
                            Button(
                                onClick = onBack,
                                shape = RoundedCornerShape(100.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text(if (isId) "Selesai" else "Done") }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionChip(text: String, highlighted: Boolean) {
    val c = LocalLibreCanColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (highlighted) c.accent else c.inkSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(if (highlighted) c.canvas else c.panel)
            .border(
                1.dp,
                if (highlighted) c.accent.copy(alpha = 0.45f) else c.divider,
                RoundedCornerShape(100.dp)
            )
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun CategoryStatPill(
    label: String,
    containerColor: Color,
    contentColor: Color
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = contentColor,
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(containerColor)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
private fun MorpheTimelineReleaseCard(
    entry: ReleaseEntry,
    lang: AppLang,
    isFirst: Boolean,
    isLast: Boolean,
    isLatest: Boolean,
    isInstalled: Boolean,
    defaultExpanded: Boolean
) {
    val c = LocalLibreCanColors.current
    val isId = lang == AppLang.ID
    val nodeColor = if (isLatest || isInstalled) c.accent else c.inkTertiary
    var expanded by remember(entry.versionTag) { mutableStateOf(defaultExpanded) }

    val localizedNotes = remember(entry.versionTag, entry.releaseNotes, lang) {
        ChangelogLocalizer.localize(entry.versionTag, entry.releaseNotes, lang)
    }
    val blocks = remember(localizedNotes) { parseMarkdownBlocks(localizedNotes) }
    val categorized = remember(blocks) { categorizeBullets(blocks) }
    val footerParagraphs = remember(blocks) { blocks.filterIsInstance<ChangelogBlock.Paragraph>() }

    val summaryParts = buildList {
        if (entry.publishedAt.isNotBlank()) add(entry.publishedAt)
        if (categorized.features.isNotEmpty()) {
            add(if (isId) "${categorized.features.size} fitur" else "${categorized.features.size} ${if (categorized.features.size == 1) "feature" else "features"}")
        }
        if (categorized.fixes.isNotEmpty()) {
            add(if (isId) "${categorized.fixes.size} perbaikan" else "${categorized.fixes.size} ${if (categorized.fixes.size == 1) "fix" else "fixes"}")
        }
        if (categorized.optimizations.isNotEmpty()) {
            add(if (isId) "${categorized.optimizations.size} optimasi" else "${categorized.optimizations.size} ${if (categorized.optimizations.size == 1) "optimization" else "optimizations"}")
        }
    }.joinToString(" · ")

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left timeline rail
        Box(modifier = Modifier.width(18.dp).fillMaxHeight()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val nodeY = 18.dp.toPx()
                if (!isFirst) {
                    drawLine(c.divider, Offset(cx, 0f), Offset(cx, nodeY - 7.dp.toPx()), 2.dp.toPx())
                }
                if (!isLast) {
                    drawLine(c.divider, Offset(cx, nodeY + 7.dp.toPx()), Offset(cx, size.height), 2.dp.toPx())
                }
                if (isLatest) {
                    drawCircle(nodeColor.copy(alpha = 0.22f), 9.dp.toPx(), Offset(cx, nodeY))
                }
                drawCircle(nodeColor, 5.5.dp.toPx(), Offset(cx, nodeY))
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Release header row (tappable to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = entry.versionTag,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ink
                        )
                        if (isLatest) {
                            Text(
                                text = if (isId) "Terbaru" else "Latest",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(c.accentTint)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (isInstalled) {
                            Text(
                                text = if (isId) "Terpasang" else "Installed",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.ok,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(c.ok.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (summaryParts.isNotBlank()) {
                        Text(
                            text = summaryParts,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkTertiary
                        )
                    }
                }
                Canvas(modifier = Modifier.size(18.dp)) {
                    val path = Path().apply {
                        if (expanded) {
                            moveTo(size.width * 0.2f, size.height * 0.62f)
                            lineTo(size.width * 0.5f, size.height * 0.34f)
                            lineTo(size.width * 0.8f, size.height * 0.62f)
                        } else {
                            moveTo(size.width * 0.2f, size.height * 0.38f)
                            lineTo(size.width * 0.5f, size.height * 0.66f)
                            lineTo(size.width * 0.8f, size.height * 0.38f)
                        }
                    }
                    drawPath(
                        path,
                        color = c.inkSecondary,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (categorized.total == 0 && footerParagraphs.isEmpty()) {
                        Text(
                            text = if (isId) "Tidak ada catatan rilis." else "No release notes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkTertiary
                        )
                    } else {
                        if (categorized.features.isNotEmpty()) {
                            ChangeGroupCard(
                                title = if (isId) "Baru" else "New",
                                count = categorized.features.size,
                                accentColor = c.accent,
                                items = categorized.features
                            )
                        }
                        if (categorized.fixes.isNotEmpty()) {
                            ChangeGroupCard(
                                title = if (isId) "Perbaikan" else "Fixes",
                                count = categorized.fixes.size,
                                accentColor = c.warn,
                                items = categorized.fixes
                            )
                        }
                        if (categorized.optimizations.isNotEmpty()) {
                            ChangeGroupCard(
                                title = if (isId) "Optimasi" else "Optimizations",
                                count = categorized.optimizations.size,
                                accentColor = c.ok,
                                items = categorized.optimizations
                            )
                        }
                        footerParagraphs.forEach { p ->
                            Text(
                                text = rememberFormattedMarkdownText(p.text),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.inkSecondary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangeGroupCard(
    title: String,
    count: Int,
    accentColor: Color,
    items: List<String>
) {
    val c = LocalLibreCanColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceSoft)
            .border(1.dp, c.divider, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.ink
                )
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = c.inkSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.panel)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        items.forEachIndexed { idx, bullet ->
            HorizontalDivider(color = c.divider.copy(alpha = 0.7f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = rememberFormattedMarkdownText(bullet),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary,
                    modifier = Modifier.weight(1f)
                )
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
