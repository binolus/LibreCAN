package id.local.librecan.update

import id.local.librecan.protocol.AppLang

/**
 * Selects the localized section (ID or EN) from bilingual GitHub Release notes while preserving
 * shared footer lines such as `**Full Changelog**: https://...`.
 *
 * Supports both Markdown language headings (e.g. `## Bahasa Indonesia` / `## English`,
 * `### Ringkasan (ID)` / `### Highlights (EN)`) and HTML comment markers
 * (`<!-- lang:id -->`, `<!-- lang:en -->`, `<!-- lang:common -->`).
 *
 * For legacy single-language releases (`v1.5.0`, `v1.6.0`) whose GitHub release body is English-only,
 * falls back to bundled Indonesian release notes when `AppLang.ID` is active. Any live bilingual
 * GitHub release body always takes precedence.
 */
object ChangelogLocalizer {

    private enum class Section { PREAMBLE, ID, EN, FOOTER }

    private val HTML_LANG_ID = Regex("""^<!--\s*lang\s*:\s*id\s*-->$""", RegexOption.IGNORE_CASE)
    private val HTML_LANG_EN = Regex("""^<!--\s*lang\s*:\s*en\s*-->$""", RegexOption.IGNORE_CASE)
    private val HTML_LANG_COMMON = Regex("""^<!--\s*lang\s*:\s*(common|all)\s*-->$""", RegexOption.IGNORE_CASE)
    private val FULL_CHANGELOG_LINE = Regex(
        """^\*{0,2}(full\s+changelog|changelog\s+lengkap)\*{0,2}\s*:.*$""",
        RegexOption.IGNORE_CASE
    )
    private val HORIZONTAL_RULE = Regex("""^([-*_])(?:\s*\1){2,}$""")

    private val TAG_SUFFIX_ID = Regex("""[\(\[]\s*(id|bahasa\s+indonesia|indonesia|indonesian)\s*[\)\]]\s*$""", RegexOption.IGNORE_CASE)
    private val TAG_PREFIX_ID = Regex("""^[\(\[]\s*(id|bahasa\s+indonesia|indonesia|indonesian)\s*[\)\]]\s*[-:|—–]?\s*""", RegexOption.IGNORE_CASE)
    private val TAG_SUFFIX_EN = Regex("""[\(\[]\s*(en|english|inggris|bahasa\s+inggris)\s*[\)\]]\s*$""", RegexOption.IGNORE_CASE)
    private val TAG_PREFIX_EN = Regex("""^[\(\[]\s*(en|english|inggris|bahasa\s+inggris)\s*[\)\]]\s*[-:|—–]?\s*""", RegexOption.IGNORE_CASE)

    private val LEADING_ID_LABEL = Regex("""^(?:(?:versi\s+)?(?:bahasa\s+)?indonesia|indonesian(?:\s+version)?|id)(?:\s*[-:|—–]\s*(.*))?$""", RegexOption.IGNORE_CASE)
    private val LEADING_EN_LABEL = Regex("""^(?:(?:versi\s+)?(?:bahasa\s+)?inggris|english(?:\s+version)?|en)(?:\s*[-:|—–]\s*(.*))?$""", RegexOption.IGNORE_CASE)

    private val SHARED_FOOTER_HEADING = Regex(
        """^(?:full\s+changelog|changelog\s+lengkap|links?|tautan|checksums?|sha256|downloads?|unduhan|assets?)$""",
        RegexOption.IGNORE_CASE
    )

    fun localize(versionTag: String, rawNotes: String, lang: AppLang): String {
        val trimmedRaw = rawNotes.trim()
        if (trimmedRaw.isEmpty()) return ""

        val parsed = parseBilingualSections(trimmedRaw)
        if (parsed.hasId && parsed.hasEn) {
            val chosen = if (lang == AppLang.ID) parsed.idLines else parsed.enLines
            return assembleSections(parsed.preambleLines, chosen, parsed.footerLines)
        }

        if (lang == AppLang.ID && !parsed.hasId) {
            val fallbackId = legacyIndonesianNotes(versionTag)
            if (fallbackId != null) {
                val remoteFooter = parsed.footerLines.ifEmpty {
                    trimmedRaw.lines().map { it.trim() }.filter { FULL_CHANGELOG_LINE.matches(it) }
                }
                val footer = remoteFooter.ifEmpty { defaultFooterForLegacyTag(versionTag) }
                return assembleSections(emptyList(), fallbackId.lines(), footer)
            }
        }

        return trimmedRaw
    }

    private data class BilingualParseResult(
        val preambleLines: List<String>,
        val idLines: List<String>,
        val enLines: List<String>,
        val footerLines: List<String>,
        val hasId: Boolean,
        val hasEn: Boolean
    )

    private data class LangHeaderMatch(
        val lang: AppLang,
        val headingLevel: Int?,
        val remainingTitle: String?
    )

    private fun parseBilingualSections(raw: String): BilingualParseResult {
        val preamble = mutableListOf<String>()
        val idLines = mutableListOf<String>()
        val enLines = mutableListOf<String>()
        val footer = mutableListOf<String>()
        val idChangelogLines = mutableListOf<String>()
        val enChangelogLines = mutableListOf<String>()

        var section = Section.PREAMBLE
        var langHeadingLevel: Int? = null
        var langHeadingIsPureContainer = false
        var seenId = false
        var seenEn = false

        fun targetBucket(): MutableList<String> = when (section) {
            Section.PREAMBLE -> preamble
            Section.ID -> idLines
            Section.EN -> enLines
            Section.FOOTER -> footer
        }

        for (rawLine in raw.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                val bucket = targetBucket()
                if (bucket.isNotEmpty() && bucket.last().isNotEmpty()) {
                    bucket.add("")
                }
                continue
            }

            if (HTML_LANG_COMMON.matches(trimmed)) {
                section = Section.FOOTER
                continue
            }

            val langMatch = detectLanguageMarker(trimmed)
            if (langMatch != null) {
                section = if (langMatch.lang == AppLang.ID) Section.ID else Section.EN
                if (langMatch.lang == AppLang.ID) seenId = true else seenEn = true
                if (langMatch.headingLevel != null) {
                    langHeadingLevel = langMatch.headingLevel
                    langHeadingIsPureContainer = langMatch.remainingTitle.isNullOrBlank()
                }
                val title = langMatch.remainingTitle
                if (!title.isNullOrBlank()) {
                    val hashes = "#".repeat((langMatch.headingLevel ?: 3).coerceIn(1, 6))
                    targetBucket().add("$hashes $title")
                }
                continue
            }

            if (FULL_CHANGELOG_LINE.matches(trimmed)) {
                when (section) {
                    Section.ID -> idChangelogLines.add(trimmed)
                    Section.EN -> enChangelogLines.add(trimmed)
                    Section.PREAMBLE, Section.FOOTER -> footer.add(trimmed)
                }
                continue
            }

            if (HORIZONTAL_RULE.matches(trimmed)) {
                continue
            }

            if (trimmed.startsWith("#")) {
                val level = trimmed.takeWhile { it == '#' }.length
                val headingText = trimmed.drop(level).trim()
                val inLangSection = section == Section.ID || section == Section.EN
                if (inLangSection && langHeadingLevel != null && level <= langHeadingLevel) {
                    val isSharedByHierarchy = (seenId && seenEn) && (level < langHeadingLevel!! || langHeadingIsPureContainer)
                    if (SHARED_FOOTER_HEADING.matches(headingText) || isSharedByHierarchy) {
                        section = Section.FOOTER
                    }
                }
            }

            targetBucket().add(trimmed)
        }

        if (idChangelogLines.isNotEmpty() && enChangelogLines.isNotEmpty()) {
            if (idLines.isNotEmpty() && idLines.last().isNotEmpty()) idLines.add("")
            idLines.addAll(idChangelogLines)
            if (enLines.isNotEmpty() && enLines.last().isNotEmpty()) enLines.add("")
            enLines.addAll(enChangelogLines)
        } else if (footer.none { FULL_CHANGELOG_LINE.matches(it) }) {
            val sharedLinks = idChangelogLines.ifEmpty { enChangelogLines }
            if (sharedLinks.isNotEmpty()) {
                if (footer.isNotEmpty() && footer.last().isNotEmpty()) footer.add("")
                footer.addAll(sharedLinks)
            }
        }

        val cleanId = trimBlankEdges(idLines)
        val cleanEn = trimBlankEdges(enLines)
        return BilingualParseResult(
            preambleLines = trimBlankEdges(preamble),
            idLines = cleanId,
            enLines = cleanEn,
            footerLines = trimBlankEdges(footer),
            hasId = seenId && cleanId.isNotEmpty(),
            hasEn = seenEn && cleanEn.isNotEmpty()
        )
    }

    private fun detectLanguageMarker(trimmedLine: String): LangHeaderMatch? {
        if (HTML_LANG_ID.matches(trimmedLine)) return LangHeaderMatch(AppLang.ID, null, null)
        if (HTML_LANG_EN.matches(trimmedLine)) return LangHeaderMatch(AppLang.EN, null, null)

        if (!trimmedLine.startsWith("#")) return null
        val level = trimmedLine.takeWhile { it == '#' }.length
        if (level !in 1..6) return null
        val rawTitle = trimmedLine.drop(level).trim()
        if (rawTitle.isEmpty()) return null

        // Strip leading/trailing emojis, flags, markdown emphasis, and decorative symbols
        val cleaned = rawTitle
            .dropWhile { ch -> !ch.isLetterOrDigit() && ch != '(' && ch != '[' }
            .dropLastWhile { ch -> !ch.isLetterOrDigit() && ch != ')' && ch != ']' }
            .trim()
        if (cleaned.isEmpty()) return null

        val idCandidate = matchSingleLanguageTitle(cleaned, AppLang.ID)
        val enCandidate = matchSingleLanguageTitle(cleaned, AppLang.EN)

        // Avoid misclassifying combined titles like "## LibreCAN (ID / EN)"
        if (idCandidate != null && enCandidate != null) return null
        if (idCandidate != null) return LangHeaderMatch(AppLang.ID, level, idCandidate.remainingTitle)
        if (enCandidate != null) return LangHeaderMatch(AppLang.EN, level, enCandidate.remainingTitle)
        return null
    }

    private data class TitleMatch(val remainingTitle: String?)

    private fun matchSingleLanguageTitle(cleaned: String, lang: AppLang): TitleMatch? {
        val suffixRegex = if (lang == AppLang.ID) TAG_SUFFIX_ID else TAG_SUFFIX_EN
        val prefixRegex = if (lang == AppLang.ID) TAG_PREFIX_ID else TAG_PREFIX_EN
        val leadingRegex = if (lang == AppLang.ID) LEADING_ID_LABEL else LEADING_EN_LABEL

        if (suffixRegex.containsMatchIn(cleaned)) {
            val rest = suffixRegex.replace(cleaned, "").trim().trimEnd('-', ':', '|', '—', '–').trim()
            val cleanedRest = if (rest.isEmpty() || leadingRegex.matches(rest)) null else rest
            return TitleMatch(cleanedRest)
        }
        if (prefixRegex.containsMatchIn(cleaned)) {
            val rest = prefixRegex.replace(cleaned, "").trim()
            val cleanedRest = if (rest.isEmpty() || leadingRegex.matches(rest)) null else rest
            return TitleMatch(cleanedRest)
        }
        val leadingMatch = leadingRegex.matchEntire(cleaned)
        if (leadingMatch != null) {
            val rest = leadingMatch.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val otherLeading = if (lang == AppLang.ID) LEADING_EN_LABEL else LEADING_ID_LABEL
            if (rest != null && otherLeading.matches(rest)) return null
            return TitleMatch(rest)
        }
        return null
    }

    private fun trimBlankEdges(lines: List<String>): List<String> {
        var start = 0
        var end = lines.size
        while (start < end && lines[start].isBlank()) start++
        while (end > start && lines[end - 1].isBlank()) end--
        return lines.subList(start, end)
    }

    private fun assembleSections(
        preamble: List<String>,
        body: List<String>,
        footer: List<String>
    ): String {
        val parts = listOf(preamble, body, footer)
            .map { trimBlankEdges(it) }
            .filter { it.isNotEmpty() }
            .map { it.joinToString("\n") }
        return parts.joinToString("\n\n").trim()
    }

    private fun normalizeVersionTag(tag: String): String =
        tag.trim().removePrefix("v").removePrefix("V")

    private fun defaultFooterForLegacyTag(tag: String): List<String> = when (normalizeVersionTag(tag)) {
        "1.6.0" -> listOf("**Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.5.0...v1.6.0")
        "1.5.0" -> listOf("**Full Changelog**: https://github.com/binolus/LibreCAN/commits/v1.5.0")
        else -> emptyList()
    }

    private fun legacyIndonesianNotes(tag: String): String? = when (normalizeVersionTag(tag)) {
        "1.6.0" -> """
            ### Ringkasan Perubahan
            - **Pantau di Latar & Notifikasi**: Layanan foreground opsional menjaga perekaman log BLE lokal tetap aktif saat layar mati, ditambah notifikasi saat pengisian selesai atau muncul gangguan.
            - **Batas Hardware Dinamis**: Menampilkan batas modul terdeteksi (`V`, `A`, `W`) di Monitor, menyinkronkan `powerLimitW` awal dari frame `FF`/`FC`, dan menyesuaikan skala sumbu `AFS` Kurva Kipas terhadap `maxCurrent`.
            - **Alias Perangkat & Label Preset Kustom**: Simpan nama lokal per alamat MAC charger dan label khusus untuk Preset 1-4.
            - **Estimasi Biaya Listrik Lokal**: Atur tarif `Rp/kWh` di Setelan untuk menghitung estimasi biaya pengisian per sesi dan per hari secara offline.
            - **Layar Tetap Menyala & Sambung Otomatis**: Cegah layar tidur saat memantau dan sambungkan ulang otomatis ke charger terakhir saat aplikasi dibuka.
            - **Diagnostik BLE Offline**: Salin ringkasan modul dan 25 frame hex RX terakhir (tanpa PIN/GPS) untuk pelaporan bug di GitHub Issues.
            - **Tautan GitHub & Changelog Klik Langsung**: Tombol **Buka Repositori GitHub** di Setelan dan URL yang dapat diklik langsung pada timeline changelog.
            - **Lisensi & Dokumentasi**: Berlisensi **GPL-3.0**, lengkap dengan README bilingual, tangkapan layar panduan Mode Terang, dan video pratinjau portrait 9:16.
        """.trimIndent()

        "1.5.0" -> """
            ### Ringkasan Perubahan
            - **Navigasi 4 Tab**: Memisahkan **Setelan** ke tab bawah tersendiri berisi tema, bahasa (ID/EN), default Kunci Baca-Saja, retensi SQLite, dan kartu **Pembaruan Aplikasi**.
            - **Editor Kurva Kipas Interaktif**: Grafik estimasi kurva kipas (`LFS` 20-200, `MFS` 200-255, `UFS` 2-20, `AFS` 0.1-3.0, Mode Hening `MUF` 50-200) dengan titik yang bisa digeser dan preset 1-tap.
            - **Kontrol Slider (Terapkan Saat OK)**: Slider tegangan, arus, Two-Stage, Batas Daya, Soft Start (`5-20 detik`), dan Tunda Mati dengan tombol halus `-` / `+` serta pratinjau daya langsung (`V x A`).
            - **Riwayat Lokal Harian & Per Jam (SQLite)**: Penyimpanan SQLite Android bawaan dengan total harian multi-sesi, rincian per jam (`00:00-23:59`), grafik per jam, log sampel, dan ekspor CSV via SAF.
            - **Perbaikan BLE & Protokol**: Memperbaiki offset konfigurasi `FF`/`FC`, auto-login PIN (default `0000` dengan deteksi prefix `FF`/`A0`), profil standar 72-90 V / 8-30 A, serta format rentang rapi (`-`).
        """.trimIndent()

        else -> null
    }
}
