package com.apexmedia.player.engine.playback

import com.apexmedia.player.core.model.BackBehaviorMode
import com.apexmedia.player.core.model.PlaybackMode

enum class PlayerBackAction {
    /** Stop playback, save resume position, exit player cleanly to library (no PiP, no BG service). */
    STOP_AND_EXIT_TO_LIBRARY,
    /** Keep media playing in background (with notification controls / PiP) and return/minimize cleanly. */
    KEEP_PLAYING_IN_BACKGROUND
}

data class QuitDialogState(
    val showKeepPlayingOption: Boolean,
    val hasActiveTransfer: Boolean,
    val transferWarningDetail: String?
)

/**
 * Pure deterministic policy governing Back button hierarchy, Background Play opt-in,
 * PiP auto-enter on Home, and the "Quit ApexMedia?" dialog with active transfer warnings.
 */
object BackAndQuitPolicy {

    /**
     * Resolves what Back inside the Video or Audio player should do when no sheet/dialog is open.
     *
     * Rules:
     * - If `ALWAYS_STOP` -> always stop playback, save resume, and return to library.
     * - If `SMART_DEFAULT` (default) -> when `backgroundPlayEnabled == false` and user hasn't
     *   explicitly activated Background Audio mode, stop playback & exit cleanly with NO PiP/BG service.
     *   When `backgroundPlayEnabled == true`, allow playback to continue in background.
     * - If `MINIMIZE_TO_BG` -> allow background continuation when `backgroundPlayEnabled` is ON,
     *   or minimize to PiP/background audio.
     */
    fun resolvePlayerBackAction(
        backBehaviorMode: BackBehaviorMode,
        backgroundPlayEnabled: Boolean,
        playbackMode: PlaybackMode
    ): PlayerBackAction = when (backBehaviorMode) {
        BackBehaviorMode.ALWAYS_STOP -> PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY
        BackBehaviorMode.SMART_DEFAULT -> {
            if (backgroundPlayEnabled || playbackMode == PlaybackMode.BACKGROUND_AUDIO) {
                PlayerBackAction.KEEP_PLAYING_IN_BACKGROUND
            } else {
                PlayerBackAction.STOP_AND_EXIT_TO_LIBRARY
            }
        }
        BackBehaviorMode.MINIMIZE_TO_BG -> PlayerBackAction.KEEP_PLAYING_IN_BACKGROUND
    }

    /**
     * PiP auto-enter on Home is strictly gated behind explicit Background Play opt-in.
     * Pressing Back NEVER auto-enters PiP.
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
     * pause playback cleanly so media does not silently continue running.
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
