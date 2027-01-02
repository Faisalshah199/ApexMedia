package com.apexmedia.player.engine.playback

import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.PlaybackMode

enum class PlayerBackAction {
    /** Minimize full-screen player into in-app floating mini-video / mini-player while media keeps playing (Tap 1). */
    MINIMIZE_PLAYER,
    /** Stop playback, save resume position, exit player cleanly to library (no PiP, no BG service). */
    STOP_AND_EXIT_TO_LIBRARY
}

enum class MainScreenBackAction {
    /** Stop active/minimized media completely, close floating window & mini-player, stop media service (Tap 2). */
    STOP_MEDIA_COMPLETELY,
    /** Show "Exit ApexMedia?" confirmation dialog (Tap 3, or Tap 1 when no media is playing). */
    SHOW_QUIT_CONFIRMATION,
    /** Pressing Back while the Exit confirmation dialog is already visible still exits cleanly. */
    EXIT_APP_IMMEDIATELY
}

data class QuitDialogState(
    val showKeepPlayingOption: Boolean,
    val hasActiveTransfer: Boolean,
    val transferWarningDetail: String?
)

/**
 * Pure deterministic policy governing the 3-step Back button hierarchy:
 * 1. In full-screen player while playing -> Minimize playing media (keep playing in mini-player / floating window).
 * 2. On main screen while media is playing/minimized -> Stop media completely & clear session.
 * 3. On main screen when media is stopped -> Show "Exit ApexMedia?" confirmation dialog.
 *    Inside confirmation dialog: Yes/Exit exits, Stay cancels, AND pressing Back again also exits cleanly.
 */
object BackAndQuitPolicy {

    /**
     * Resolves what Back inside the Video or Audio player should do when no sheet/dialog is open.
     */
    fun resolvePlayerBackAction(
        backBehaviorMode: BackBehaviorMode,
        isPlaying: Boolean,
        backgroundPlayEnabled: Boolean,
        playbackMode: PlaybackMode
    ): PlayerBackAction = when (backBehaviorMode) {
        BackBehaviorMode.ALWAYS_STOP -> PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY
        BackBehaviorMode.SMART_DEFAULT -> {
            // Default 3-step flow: Tap 1 minimizes playing media; if already paused/stopped, close cleanly
            if (isPlaying || playbackMode == PlaybackMode.BACKGROUND_AUDIO) {
                PlayerBackAction.MINIMIZE_PLAYER
            } else {
                PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY
            }
        }
        BackBehaviorMode.MINIMIZE_TO_BG -> PlayerBackAction.MINIMIZE_PLAYER
    }

    /**
     * Resolves what Back on the main library screen should do (after local dialogs/selection/subfolders).
     */
    fun resolveMainScreenBackAction(
        isQuitDialogOpen: Boolean,
        isFloatingVideoVisible: Boolean,
        isPlaying: Boolean,
        hasActiveMediaSession: Boolean
    ): MainScreenBackAction = when {
        // Pressing Back while the exit confirmation box is displayed still exits the app cleanly
        isQuitDialogOpen -> MainScreenBackAction.EXIT_APP_IMMEDIATELY
        // Tap 2: If media is playing (or floating mini-video / active minimized session is open), stop completely
        isPlaying || isFloatingVideoVisible || hasActiveMediaSession -> MainScreenBackAction.STOP_MEDIA_COMPLETELY
        // Tap 3 (or no media active): Prompt Exit confirmation dialog
        else -> MainScreenBackAction.SHOW_QUIT_CONFIRMATION
    }

    /**
     * PiP auto-enter on Home is strictly gated behind explicit Background Play opt-in.
     * Pressing Back NEVER auto-enters system PiP.
     */
    fun shouldAutoEnterPipOnHome(
        isInVideoPlayer: Boolean,
        isPlaying: Boolean,
        backgroundPlayEnabled: Boolean,
        playbackMode: PlaybackMode
    ): Boolean = isInVideoPlayer &&
        isPlaying &&
        backgroundPlayEnabled &&
        playbackMode != PlaybackMode.BACKGROUND_AUDIO

    /**
     * When the user presses Home while Background Play is OFF (and not explicitly in Background Audio/PiP),
     * pause playback cleanly so media does not silently continue running outside the app.
     */
    fun shouldPauseOnLeaveToHome(
        isPlaying: Boolean,
        backgroundPlayEnabled: Boolean,
        playbackMode: PlaybackMode
    ): Boolean = isPlaying &&
        !backgroundPlayEnabled &&
        playbackMode != PlaybackMode.BACKGROUND_AUDIO &&
        playbackMode != PlaybackMode.PIP

    fun buildQuitDialogState(
        isPlaying: Boolean,
        backgroundPlayEnabled: Boolean,
        playbackMode: PlaybackMode,
        isWifiDropRunning: Boolean,
        pendingWifiUploads: Int,
        isUpdateDownloading: Boolean
    ): QuitDialogState {
        val transfers = buildList {
            if (isWifiDropRunning) add("Wi-Fi Drop server")
            if (pendingWifiUploads > 0) add("$pendingWifiUploads pending Wi-Fi upload(s)")
            if (isUpdateDownloading) add("app update download")
        }
        val canKeepPlaying = isPlaying && (backgroundPlayEnabled || playbackMode == PlaybackMode.BACKGROUND_AUDIO)
        return QuitDialogState(
            showKeepPlayingOption = canKeepPlaying,
            hasActiveTransfer = transfers.isNotEmpty(),
            transferWarningDetail = if (transfers.isNotEmpty()) transfers.joinToString(", ") else null
        )
    }
}
