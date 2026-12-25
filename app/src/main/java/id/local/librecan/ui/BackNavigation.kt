package id.local.librecan.ui

object AppTabs {
    const val DEVICES = 0
    const val MONITOR = 1
    const val HISTORY = 2
    const val SETTINGS = 3
}

data class BackNavState(
    val currentTab: Int = AppTabs.DEVICES,
    val tabHistory: List<Int> = emptyList(),
    val lastExitPromptMs: Long? = null
)

sealed interface BackAction {
    data class CloseUpdateScreen(val newState: BackNavState) : BackAction
    data object BlockDuringDownload : BackAction
    data class NavigateToTab(val newState: BackNavState) : BackAction
    data class ShowExitPrompt(val newState: BackNavState) : BackAction
    data object ExitApp : BackAction
}

/**
 * Pure state machine for in-app Back navigation and double-back exit confirmation.
 *
 * Priority on Back press:
 * 1. Close detail overlays (e.g., Updates & Changelog), blocking accidental exit while downloading.
 * 2. Retrace visited tabs in deduplicated LIFO history order.
 * 3. If history is empty and user is on a secondary tab (History/Settings) or Monitor while disconnected,
 *    step back to the contextual root tab (Monitor when connected, Devices when disconnected).
 * 4. Once at root, first Back shows a Toast confirmation; second Back within 2 seconds exits.
 */
object BackNavigation {
    const val DOUBLE_BACK_EXIT_WINDOW_MS = 2_000L

    fun homeTab(isConnected: Boolean): Int =
        if (isConnected) AppTabs.MONITOR else AppTabs.DEVICES

    fun navigateToTab(
        state: BackNavState,
        targetTab: Int,
        recordHistory: Boolean = true,
        clearHistory: Boolean = false
    ): BackNavState {
        val validTarget = targetTab.coerceIn(AppTabs.DEVICES, AppTabs.SETTINGS)
        if (validTarget == state.currentTab) {
            return state.copy(
                tabHistory = if (clearHistory) emptyList() else state.tabHistory,
                lastExitPromptMs = null
            )
        }
        val existingIndex = state.tabHistory.indexOf(validTarget)
        val nextHistory = when {
            clearHistory -> emptyList()
            existingIndex >= 0 -> state.tabHistory.take(existingIndex)
            recordHistory -> state.tabHistory.filter { it != state.currentTab } + state.currentTab
            else -> state.tabHistory
        }
        return BackNavState(
            currentTab = validTarget,
            tabHistory = nextHistory,
            lastExitPromptMs = null
        )
    }

    fun onBackPressed(
        state: BackNavState,
        updateScreenVisible: Boolean,
        updateDownloading: Boolean,
        isConnected: Boolean,
        nowMs: Long
    ): BackAction {
        if (updateScreenVisible) {
            return if (updateDownloading) {
                BackAction.BlockDuringDownload
            } else {
                BackAction.CloseUpdateScreen(state.copy(lastExitPromptMs = null))
            }
        }

        val cleanedHistory = state.tabHistory.dropLastWhile { it == state.currentTab }
        if (cleanedHistory.isNotEmpty()) {
            val previousTab = cleanedHistory.last().coerceIn(AppTabs.DEVICES, AppTabs.SETTINGS)
            return BackAction.NavigateToTab(
                BackNavState(
                    currentTab = previousTab,
                    tabHistory = cleanedHistory.dropLast(1),
                    lastExitPromptMs = null
                )
            )
        }

        val rootTab = homeTab(isConnected)
        val shouldStepToRoot = when (state.currentTab) {
            AppTabs.HISTORY, AppTabs.SETTINGS -> true
            AppTabs.MONITOR -> !isConnected
            else -> false
        }
        if (shouldStepToRoot && state.currentTab != rootTab) {
            return BackAction.NavigateToTab(
                BackNavState(
                    currentTab = rootTab,
                    tabHistory = emptyList(),
                    lastExitPromptMs = null
                )
            )
        }

        val lastPrompt = state.lastExitPromptMs
        if (lastPrompt != null && (nowMs - lastPrompt) in 0L..DOUBLE_BACK_EXIT_WINDOW_MS) {
            return BackAction.ExitApp
        }

        return BackAction.ShowExitPrompt(
            state.copy(
                tabHistory = emptyList(),
                lastExitPromptMs = nowMs
            )
        )
    }
}
