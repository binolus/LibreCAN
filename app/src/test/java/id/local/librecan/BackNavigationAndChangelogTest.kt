package id.local.librecan

import id.local.librecan.protocol.AppLang
import id.local.librecan.ui.AppTabs
import id.local.librecan.ui.BackAction
import id.local.librecan.ui.BackNavState
import id.local.librecan.ui.BackNavigation
import id.local.librecan.ui.ChangelogBlock
import id.local.librecan.ui.INLINE_MD_REGEX
import id.local.librecan.ui.parseMarkdownBlocks
import id.local.librecan.update.ChangelogLocalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackNavigationAndChangelogTest {

    // --- BackNavigation tests ---

    @Test
    fun backOnUpdateScreen_closesOverlayAndResetsExitPrompt() {
        val initial = BackNavState(
            currentTab = AppTabs.SETTINGS,
            tabHistory = listOf(AppTabs.DEVICES, AppTabs.MONITOR),
            lastExitPromptMs = 1_000L
        )
        val action = BackNavigation.onBackPressed(
            state = initial,
            updateScreenVisible = true,
            updateDownloading = false,
            isConnected = true,
            nowMs = 1_500L
        )
        assertTrue(action is BackAction.CloseUpdateScreen)
        val next = (action as BackAction.CloseUpdateScreen).newState
        assertEquals(AppTabs.SETTINGS, next.currentTab)
        assertEquals(listOf(AppTabs.DEVICES, AppTabs.MONITOR), next.tabHistory)
        assertNull(next.lastExitPromptMs)
    }

    @Test
    fun backDuringApkDownload_isBlocked() {
        val action = BackNavigation.onBackPressed(
            state = BackNavState(currentTab = AppTabs.SETTINGS),
            updateScreenVisible = true,
            updateDownloading = true,
            isConnected = false,
            nowMs = 5_000L
        )
        assertEquals(BackAction.BlockDuringDownload, action)
    }

    @Test
    fun tabHistory_retracesVisitedTabsAndDeduplicatesPingPong() {
        var state = BackNavState(currentTab = AppTabs.DEVICES)
        state = BackNavigation.navigateToTab(state, AppTabs.MONITOR)
        state = BackNavigation.navigateToTab(state, AppTabs.SETTINGS)
        state = BackNavigation.navigateToTab(state, AppTabs.MONITOR)
        state = BackNavigation.navigateToTab(state, AppTabs.SETTINGS)

        assertEquals(AppTabs.SETTINGS, state.currentTab)
        assertEquals(listOf(AppTabs.DEVICES, AppTabs.MONITOR), state.tabHistory)

        val step1 = BackNavigation.onBackPressed(state, false, false, isConnected = true, nowMs = 100L)
        assertTrue(step1 is BackAction.NavigateToTab)
        state = (step1 as BackAction.NavigateToTab).newState
        assertEquals(AppTabs.MONITOR, state.currentTab)
        assertEquals(listOf(AppTabs.DEVICES), state.tabHistory)

        val step2 = BackNavigation.onBackPressed(state, false, false, isConnected = true, nowMs = 200L)
        assertTrue(step2 is BackAction.NavigateToTab)
        state = (step2 as BackAction.NavigateToTab).newState
        assertEquals(AppTabs.DEVICES, state.currentTab)
        assertTrue(state.tabHistory.isEmpty())

        // At Devices with empty history (even while connected), must NOT loop back to Monitor
        val step3 = BackNavigation.onBackPressed(state, false, false, isConnected = true, nowMs = 300L)
        assertTrue(step3 is BackAction.ShowExitPrompt)
    }

    @Test
    fun emptyHistory_secondaryTabStepsToContextualRoot() {
        // Settings + connected -> Monitor
        val fromSettingsConnected = BackNavigation.onBackPressed(
            state = BackNavState(currentTab = AppTabs.SETTINGS),
            updateScreenVisible = false,
            updateDownloading = false,
            isConnected = true,
            nowMs = 1_000L
        )
        assertTrue(fromSettingsConnected is BackAction.NavigateToTab)
        val atMonitor = (fromSettingsConnected as BackAction.NavigateToTab).newState
        assertEquals(AppTabs.MONITOR, atMonitor.currentTab)

        // Monitor + connected + empty history -> root -> ShowExitPrompt
        val backAtConnectedMonitor = BackNavigation.onBackPressed(
            state = atMonitor,
            updateScreenVisible = false,
            updateDownloading = false,
            isConnected = true,
            nowMs = 1_200L
        )
        assertTrue(backAtConnectedMonitor is BackAction.ShowExitPrompt)

        // Monitor + disconnected + empty history -> Devices
        val backAtDisconnectedMonitor = BackNavigation.onBackPressed(
            state = BackNavState(currentTab = AppTabs.MONITOR),
            updateScreenVisible = false,
            updateDownloading = false,
            isConnected = false,
            nowMs = 1_400L
        )
        assertTrue(backAtDisconnectedMonitor is BackAction.NavigateToTab)
        assertEquals(AppTabs.DEVICES, (backAtDisconnectedMonitor as BackAction.NavigateToTab).newState.currentTab)

        // History + disconnected -> Devices
        val fromHistoryDisconnected = BackNavigation.onBackPressed(
            state = BackNavState(currentTab = AppTabs.HISTORY),
            updateScreenVisible = false,
            updateDownloading = false,
            isConnected = false,
            nowMs = 1_600L
        )
        assertTrue(fromHistoryDisconnected is BackAction.NavigateToTab)
        assertEquals(AppTabs.DEVICES, (fromHistoryDisconnected as BackAction.NavigateToTab).newState.currentTab)
    }

    @Test
    fun doubleBackExit_respectsTwoSecondWindowAndHandlesZeroTimestamp() {
        val root = BackNavState(currentTab = AppTabs.DEVICES)

        // First press at t = 0L (non-sentinel verification)
        val prompt0 = BackNavigation.onBackPressed(root, false, false, false, nowMs = 0L)
        assertTrue(prompt0 is BackAction.ShowExitPrompt)
        val afterPrompt0 = (prompt0 as BackAction.ShowExitPrompt).newState
        assertEquals(0L, afterPrompt0.lastExitPromptMs)

        // Exact boundary 2000ms -> exits
        val exactBoundary = BackNavigation.onBackPressed(afterPrompt0, false, false, false, nowMs = 2_000L)
        assertEquals(BackAction.ExitApp, exactBoundary)

        // Expired by 1ms (2001ms) -> prompts again instead of exiting
        val expired = BackNavigation.onBackPressed(afterPrompt0, false, false, false, nowMs = 2_001L)
        assertTrue(expired is BackAction.ShowExitPrompt)
        val afterSecondPrompt = (expired as BackAction.ShowExitPrompt).newState
        assertEquals(2_001L, afterSecondPrompt.lastExitPromptMs)

        // Within 2s of refreshed prompt -> exits
        val exitAfterRefresh = BackNavigation.onBackPressed(afterSecondPrompt, false, false, false, nowMs = 3_500L)
        assertEquals(BackAction.ExitApp, exitAfterRefresh)
    }

    @Test
    fun navigatingAfterExitPrompt_resetsExitTimer() {
        val root = BackNavState(currentTab = AppTabs.DEVICES)
        val prompted = (BackNavigation.onBackPressed(root, false, false, false, nowMs = 1_000L) as BackAction.ShowExitPrompt).newState
        val moved = BackNavigation.navigateToTab(prompted, AppTabs.HISTORY)
        assertNull(moved.lastExitPromptMs)

        val backToDevices = (BackNavigation.onBackPressed(moved, false, false, false, nowMs = 1_300L) as BackAction.NavigateToTab).newState
        assertEquals(AppTabs.DEVICES, backToDevices.currentTab)
        assertNull(backToDevices.lastExitPromptMs)

        // Back again at 1500ms must show prompt, NOT immediately exit
        val next = BackNavigation.onBackPressed(backToDevices, false, false, false, nowMs = 1_500L)
        assertTrue(next is BackAction.ShowExitPrompt)
    }

    @Test
    fun dirtyHistoryAndOutOfRangeTabs_areSanitized() {
        val clamped = BackNavigation.navigateToTab(BackNavState(currentTab = AppTabs.DEVICES), targetTab = 99)
        assertEquals(AppTabs.SETTINGS, clamped.currentTab)

        val dirty = BackNavState(
            currentTab = AppTabs.HISTORY,
            tabHistory = listOf(AppTabs.DEVICES, AppTabs.HISTORY, AppTabs.HISTORY)
        )
        val action = BackNavigation.onBackPressed(dirty, false, false, false, nowMs = 500L)
        assertTrue(action is BackAction.NavigateToTab)
        assertEquals(AppTabs.DEVICES, (action as BackAction.NavigateToTab).newState.currentTab)

        // Auto-reconnect / onGoScanner clearHistory path
        val afterClear = BackNavigation.navigateToTab(
            state = BackNavState(currentTab = AppTabs.MONITOR, tabHistory = listOf(AppTabs.DEVICES, AppTabs.SETTINGS)),
            targetTab = AppTabs.DEVICES,
            recordHistory = false,
            clearHistory = true
        )
        assertEquals(AppTabs.DEVICES, afterClear.currentTab)
        assertTrue(afterClear.tabHistory.isEmpty())
        assertNull(afterClear.lastExitPromptMs)
    }

    // --- ChangelogLocalizer & parseMarkdownBlocks tests ---

    @Test
    fun bilingualChangelog_selectsLanguageAndPreservesSharedFooter() {
        val raw = """
            ## Bahasa Indonesia
            ### Ringkasan Perubahan
            - **Navigasi Tombol Back Pintar**: Tidak langsung menutup aplikasi.
            - **Changelog Bilingual**: Otomatis mengikuti bahasa aplikasi.

            ## English
            ### Highlights
            - **Smart Back Navigation**: Retraces tabs before asking to exit.
            - **Bilingual Changelog**: Automatically follows app language.

            ---
            **Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.6.0...v1.7.0
        """.trimIndent()

        val idNotes = ChangelogLocalizer.localize("v1.7.0", raw, AppLang.ID)
        assertTrue(idNotes.contains("Ringkasan Perubahan"))
        assertTrue(idNotes.contains("Navigasi Tombol Back Pintar"))
        assertTrue(idNotes.contains("**Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.6.0...v1.7.0"))
        assertFalse(idNotes.contains("Smart Back Navigation"))
        assertFalse(idNotes.contains("Bahasa Indonesia"))

        val enNotes = ChangelogLocalizer.localize("v1.7.0", raw, AppLang.EN)
        assertTrue(enNotes.contains("Highlights"))
        assertTrue(enNotes.contains("Smart Back Navigation"))
        assertTrue(enNotes.contains("**Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.6.0...v1.7.0"))
        assertFalse(enNotes.contains("Navigasi Tombol Back Pintar"))
        assertFalse(enNotes.contains("## English"))
    }

    @Test
    fun bilingualChangelog_handlesTagVariantsEmojisHtmlCommentsAndCrlf() {
        val tagStyle = "### Ringkasan (ID)\r\n- Fitur satu\r\n\r\n### Highlights (EN)\r\n- Feature one\r\n\r\n**Full Changelog**: https://example.com/compare\r\n"
        val idOut = ChangelogLocalizer.localize("v1.8.0", tagStyle, AppLang.ID)
        val enOut = ChangelogLocalizer.localize("v1.8.0", tagStyle, AppLang.EN)
        assertTrue(idOut.contains("### Ringkasan"))
        assertTrue(idOut.contains("- Fitur satu"))
        assertTrue(idOut.contains("https://example.com/compare"))
        assertFalse(idOut.contains("Feature one"))

        assertTrue(enOut.contains("### Highlights"))
        assertTrue(enOut.contains("- Feature one"))
        assertTrue(enOut.contains("https://example.com/compare"))
        assertFalse(enOut.contains("Fitur satu"))

        val emojiStyle = "## \uD83C\uDDEE\uD83C\uDDE9 Bahasa Indonesia\n- Halo\n## \uD83C\uDDEC\uD83C\uDDE7 English\n- Hello"
        assertEquals("- Halo", ChangelogLocalizer.localize("v1.8.0", emojiStyle, AppLang.ID))
        assertEquals("- Hello", ChangelogLocalizer.localize("v1.8.0", emojiStyle, AppLang.EN))

        val commentStyle = """
            <!-- lang:en -->
            - English item
            <!-- lang:id -->
            - Item Indonesia
            <!-- lang:common -->
            **Full Changelog**: https://example.com/c
        """.trimIndent()
        val commentEn = ChangelogLocalizer.localize("v1.9.0", commentStyle, AppLang.EN)
        val commentId = ChangelogLocalizer.localize("v1.9.0", commentStyle, AppLang.ID)
        assertTrue(commentEn.contains("English item") && commentEn.contains("https://example.com/c"))
        assertFalse(commentEn.contains("Item Indonesia"))
        assertTrue(commentId.contains("Item Indonesia") && commentId.contains("https://example.com/c"))
        assertFalse(commentId.contains("English item"))
    }

    @Test
    fun nonLanguageHeadingsWithIdOrEnSubstrings_areNotSplitIncorrectly() {
        val singleLangNotes = """
            ### Android Fixes
            - Fixed Android BLE scan timeout.
            ### Screen & Open Controls
            - Added keep screen on.
            ### LibreCAN (ID / EN)
            - Dual language switch.
            ### Bahasa Indonesia - English
            - Shared section note.
        """.trimIndent()

        assertEquals(singleLangNotes, ChangelogLocalizer.localize("v2.0.0", singleLangNotes, AppLang.EN))
        assertEquals(singleLangNotes, ChangelogLocalizer.localize("v2.0.0", singleLangNotes, AppLang.ID))
    }

    @Test
    fun legacyEnOnlyReleases_useIndonesianFallbackAndAllowLiveBilingualOverride() {
        val legacyEnV160 = """
            ### Highlights
            - **Background Monitor & Alerts**: Optional foreground service.

            **Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.5.0...v1.6.0
        """.trimIndent()

        // EN keeps original GitHub text
        assertEquals(legacyEnV160, ChangelogLocalizer.localize("v1.6.0", legacyEnV160, AppLang.EN))

        // ID uses Indonesian fallback and preserves Full Changelog link
        val idFallback = ChangelogLocalizer.localize("v1.6.0", legacyEnV160, AppLang.ID)
        assertTrue(idFallback.contains("Pantau di Latar & Notifikasi"))
        assertTrue(idFallback.contains("https://github.com/binolus/LibreCAN/compare/v1.5.0...v1.6.0"))
        assertFalse(idFallback.contains("Background Monitor & Alerts"))

        // If v1.6.0 is edited live on GitHub to be bilingual, live ID section wins over bundled fallback
        val liveBilingualV160 = """
            ## Bahasa Indonesia
            - Catatan live terbaru dari GitHub.

            ## English
            - Live English note from GitHub.
        """.trimIndent()
        assertEquals("- Catatan live terbaru dari GitHub.", ChangelogLocalizer.localize("v1.6.0", liveBilingualV160, AppLang.ID))
        assertEquals("- Live English note from GitHub.", ChangelogLocalizer.localize("v1.6.0", liveBilingualV160, AppLang.EN))

        // Empty input stays empty
        assertEquals("", ChangelogLocalizer.localize("v1.6.0", "   ", AppLang.ID))

        // v1.5.0 legacy Indonesian fallback also preserves remote Full Changelog link
        val legacyEnV150 = "### Highlights\n- **4-Tab Navigation**: Separated Settings.\n\n**Full Changelog**: https://github.com/binolus/LibreCAN/commits/v1.5.0\r\n"
        val idV150 = ChangelogLocalizer.localize("v1.5.0", legacyEnV150, AppLang.ID)
        assertTrue(idV150.contains("Navigasi 4 Tab"))
        assertTrue(idV150.contains("https://github.com/binolus/LibreCAN/commits/v1.5.0"))
        assertFalse(idV150.contains("4-Tab Navigation"))
    }

    @Test
    fun parseMarkdownBlocks_ignoresHorizontalRulesAndHtmlComments() {
        val md = """
            <!-- lang:id -->
            ### Ringkasan
            - Item pertama
            ---
            ***
            ___
            - - -
            **Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.6.0...v1.7.0
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)
        assertEquals(3, blocks.size)
        assertEquals(ChangelogBlock.Heading("Ringkasan"), blocks[0])
        assertEquals(ChangelogBlock.Bullet("Item pertama"), blocks[1])
        assertEquals(
            ChangelogBlock.Paragraph("**Full Changelog**: https://github.com/binolus/LibreCAN/compare/v1.6.0...v1.7.0"),
            blocks[2]
        )
    }

    @Test
    fun returningToEarlierTab_unwindsHistoryAndAvoidsRootBounceLoop() {
        // Disconnected: Devices -> Monitor -> Devices -> Back must show exit prompt immediately (no Monitor bounce)
        var state = BackNavState(currentTab = AppTabs.DEVICES)
        state = BackNavigation.navigateToTab(state, AppTabs.MONITOR)
        state = BackNavigation.navigateToTab(state, AppTabs.DEVICES)
        assertEquals(AppTabs.DEVICES, state.currentTab)
        assertTrue(state.tabHistory.isEmpty())

        val backAtDevices = BackNavigation.onBackPressed(state, false, false, isConnected = false, nowMs = 500L)
        assertTrue(backAtDevices is BackAction.ShowExitPrompt)

        // Connected: Monitor (root) -> Settings -> Monitor -> Back must show exit prompt immediately (no Settings bounce)
        var connectedState = BackNavState(currentTab = AppTabs.MONITOR)
        connectedState = BackNavigation.navigateToTab(connectedState, AppTabs.SETTINGS)
        connectedState = BackNavigation.navigateToTab(connectedState, AppTabs.MONITOR)
        assertEquals(AppTabs.MONITOR, connectedState.currentTab)
        assertTrue(connectedState.tabHistory.isEmpty())

        val backAtMonitor = BackNavigation.onBackPressed(connectedState, false, false, isConnected = true, nowMs = 900L)
        assertTrue(backAtMonitor is BackAction.ShowExitPrompt)

        // Deep unwind: Devices -> Monitor -> History -> Settings -> Monitor unwinds to [Devices]
        var deep = BackNavState(currentTab = AppTabs.DEVICES)
        deep = BackNavigation.navigateToTab(deep, AppTabs.MONITOR)
        deep = BackNavigation.navigateToTab(deep, AppTabs.HISTORY)
        deep = BackNavigation.navigateToTab(deep, AppTabs.SETTINGS)
        deep = BackNavigation.navigateToTab(deep, AppTabs.MONITOR)
        assertEquals(AppTabs.MONITOR, deep.currentTab)
        assertEquals(listOf(AppTabs.DEVICES), deep.tabHistory)
    }

    @Test
    fun bilingualChangelog_handlesTaggedSiblingSubheadingsWithoutLeakingIntoOtherLanguage() {
        val raw = """
            ### Ringkasan (ID)
            - Fitur utama
            ### Catatan Teknis
            - Detail lokal

            ### Highlights (EN)
            - Main feature
            ### Technical Notes
            - Local details

            ### Checksums
            - SHA256: deadbeef
        """.trimIndent()

        val idOut = ChangelogLocalizer.localize("v1.8.0", raw, AppLang.ID)
        assertTrue(idOut.contains("Fitur utama"))
        assertTrue(idOut.contains("Catatan Teknis"))
        assertTrue(idOut.contains("Detail lokal"))
        assertTrue(idOut.contains("SHA256: deadbeef"))
        assertFalse(idOut.contains("Technical Notes"))
        assertFalse(idOut.contains("Local details"))

        val enOut = ChangelogLocalizer.localize("v1.8.0", raw, AppLang.EN)
        assertTrue(enOut.contains("Main feature"))
        assertTrue(enOut.contains("Technical Notes"))
        assertTrue(enOut.contains("Local details"))
        assertTrue(enOut.contains("SHA256: deadbeef"))
        assertFalse(enOut.contains("Catatan Teknis"))
        assertFalse(enOut.contains("Detail lokal"))
    }

    @Test
    fun bilingualChangelog_handlesBoldTrailingEmojisVersionLabelsAndPerLanguageChangelogLinks() {
        val boldAndTrailingEmoji = """
            ## **Bahasa Indonesia** 🇮🇩
            - Halo bold
            **Changelog Lengkap**: https://example.com/compare/id

            ## **English** 🇬🇧
            - Hello bold
            **Full Changelog**: https://example.com/compare/en
        """.trimIndent()

        val idOut = ChangelogLocalizer.localize("v1.9.0", boldAndTrailingEmoji, AppLang.ID)
        assertTrue(idOut.contains("- Halo bold"))
        assertTrue(idOut.contains("**Changelog Lengkap**: https://example.com/compare/id"))
        assertFalse(idOut.contains("Hello bold"))
        assertFalse(idOut.contains("https://example.com/compare/en"))

        val enOut = ChangelogLocalizer.localize("v1.9.0", boldAndTrailingEmoji, AppLang.EN)
        assertTrue(enOut.contains("- Hello bold"))
        assertTrue(enOut.contains("**Full Changelog**: https://example.com/compare/en"))
        assertFalse(enOut.contains("Halo bold"))
        assertFalse(enOut.contains("https://example.com/compare/id"))

        val versionLabelStyle = """
            ## Versi Indonesia
            - Catatan ID

            ## English Version
            - EN notes
        """.trimIndent()
        assertEquals("- Catatan ID", ChangelogLocalizer.localize("v1.9.1", versionLabelStyle, AppLang.ID))
        assertEquals("- EN notes", ChangelogLocalizer.localize("v1.9.1", versionLabelStyle, AppLang.EN))
    }

    @Test
    fun inlineMarkdownRegex_supportsItalicWithoutBreakingMultiplicationOrExistingGroups() {
        val toastLine = "Toast *\"Tekan kembali sekali lagi untuk keluar\"* dan **bold** (`code`) https://example.com/a"
        val matches = INLINE_MD_REGEX.findAll(toastLine).toList()
        assertEquals(4, matches.size)
        assertEquals("\"Tekan kembali sekali lagi untuk keluar\"", matches[0].groups[4]?.value)
        assertEquals("bold", matches[1].groups[2]?.value)
        assertEquals("code", matches[2].groups[1]?.value)
        assertEquals("https://example.com/a", matches[3].groups[3]?.value)

        // Spaced arithmetic asterisks must NOT be treated as italic
        val mathLine = "Power = 72 * 20 * 1 W"
        assertTrue(INLINE_MD_REGEX.findAll(mathLine).toList().isEmpty())
    }
}
