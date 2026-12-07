package com.aditv.remote.data.model

/**
 * Discovered or saved Android TV device reachable via Android TV Remote Service v2.
 */
data class TvDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = DEFAULT_REMOTE_PORT,
    val pairingPort: Int = DEFAULT_PAIRING_PORT,
    val isPaired: Boolean = false,
    val isSimulated: Boolean = false,
) {
    val endpointLabel: String
        get() = "$host:$port"

    companion object {
        const val DEFAULT_REMOTE_PORT = 6466
        const val DEFAULT_PAIRING_PORT = 6467
    }
}

enum class TransportMode {
    LIVE_LAN,
    LOOPBACK_DEMO,
}

/**
 * Standard Android KeyEvent codes used by RemoteKeyInject in Android TV Remote Protocol v2.
 */
enum class RemoteKeyCode(val keyCode: Int, val label: String) {
    DPAD_UP(19, "Up"),
    DPAD_DOWN(20, "Down"),
    DPAD_LEFT(21, "Left"),
    DPAD_RIGHT(22, "Right"),
    DPAD_CENTER(23, "OK"),
    BACK(4, "Back"),
    HOME(3, "Home"),
    SEARCH(84, "Search"),
    ASSIST(219, "Assistant"),
    VOICE_ASSIST(231, "Voice Assist"),
    VOLUME_UP(24, "Vol +"),
    VOLUME_DOWN(25, "Vol -"),
    VOLUME_MUTE(164, "Mute"),
    CHANNEL_UP(166, "Ch +"),
    CHANNEL_DOWN(167, "Ch -"),
    MEDIA_PLAY_PAUSE(85, "Play/Pause"),
    TV_INPUT(178, "Input"),
    POWER(26, "Power"),
}

/**
 * Key action direction in Android TV Remote Protocol v2 RemoteKeyInject.
 */
enum class RemoteDirection(val protoValue: Int) {
    START_LONG(1),
    END_LONG(2),
    SHORT(3),
}

/**
 * Customizable Android TV app or deep-link launch shortcut.
 */
data class AppShortcut(
    val id: String,
    val label: String,
    val target: String,
    val isDefault: Boolean = false,
) {
    companion object {
        val DEFAULT_SHORTCUTS = listOf(
            AppShortcut(
                id = "default_youtube",
                label = "YouTube",
                target = "https://www.youtube.com",
                isDefault = true,
            ),
            AppShortcut(
                id = "default_netflix",
                label = "Netflix",
                target = "https://www.netflix.com",
                isDefault = true,
            ),
            AppShortcut(
                id = "default_prime",
                label = "Prime Video",
                target = "com.amazon.amazonvideo.livingroom",
                isDefault = true,
            ),
            AppShortcut(
                id = "default_plex",
                label = "Plex",
                target = "com.plexapp.android",
                isDefault = true,
            ),
        )

        /**
         * Normalizes a bare Android TV package name into a market launch URI while
         * preserving explicit deep-link schemes (`https://`, `market://`, `android-app://`, etc.).
         */
        fun normalizeAppLaunchUri(rawTarget: String): String {
            val trimmed = rawTarget.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.contains("://")) {
                trimmed
            } else {
                "market://launch?id=$trimmed"
            }
        }
    }
}

/**
 * Ordered step inside a chained [RemoteMacro].
 */
sealed interface MacroStep {
    fun summaryLabel(): String

    data class KeyStep(
        val keyCode: RemoteKeyCode,
        val direction: RemoteDirection = RemoteDirection.SHORT,
        val repeatCount: Int = 1,
    ) : MacroStep {
        override fun summaryLabel(): String {
            return if (repeatCount > 1) "${keyCode.label} ×$repeatCount" else keyCode.label
        }
    }

    data class AppLinkStep(
        val target: String,
        val label: String = "",
    ) : MacroStep {
        override fun summaryLabel(): String = label.ifBlank { target }
    }

    data class DelayStep(
        val durationMs: Long,
    ) : MacroStep {
        override fun summaryLabel(): String = "${durationMs}ms"
    }
}

/**
 * Persisted sequence of remote commands, app launches, and delays.
 */
data class RemoteMacro(
    val id: String,
    val name: String,
    val steps: List<MacroStep>,
    val isWakeCapable: Boolean = false,
    val isPreset: Boolean = false,
) {
    companion object {
        val DEFAULT_PRESETS = listOf(
            RemoteMacro(
                id = "preset_home_youtube",
                name = "Home + YouTube",
                steps = listOf(
                    MacroStep.KeyStep(RemoteKeyCode.HOME),
                    MacroStep.DelayStep(350L),
                    MacroStep.AppLinkStep(target = "https://www.youtube.com", label = "YouTube"),
                ),
                isWakeCapable = false,
                isPreset = true,
            ),
            RemoteMacro(
                id = "preset_wake_mute",
                name = "Wake & Mute",
                steps = listOf(
                    MacroStep.KeyStep(RemoteKeyCode.POWER),
                    MacroStep.DelayStep(500L),
                    MacroStep.KeyStep(RemoteKeyCode.VOLUME_MUTE),
                ),
                isWakeCapable = true,
                isPreset = true,
            ),
            RemoteMacro(
                id = "preset_vol_down_3",
                name = "Vol Down -3",
                steps = listOf(
                    MacroStep.KeyStep(RemoteKeyCode.VOLUME_DOWN, repeatCount = 3),
                ),
                isWakeCapable = false,
                isPreset = true,
            ),
        )
    }
}

data class MacroExecutionState(
    val macroId: String,
    val macroName: String,
    val currentStepIndex: Int,
    val totalSteps: Int,
    val currentStepLabel: String,
)

/**
 * Live connection & pairing lifecycle state exposed by [com.aditv.remote.data.remote.TvRemoteClient].
 */
sealed interface ConnectionState {
    data class Disconnected(
        val reason: String? = null,
        val lastDevice: TvDevice? = null,
    ) : ConnectionState

    data object Scanning : ConnectionState

    data class Connecting(
        val device: TvDevice,
        val reconnectAttempt: Int = 0,
        val maxReconnectAttempts: Int = 0,
        val nextRetryDelayMs: Long = 0L,
        val waitingForNetwork: Boolean = false,
    ) : ConnectionState

    data class PairingRequired(
        val device: TvDevice,
        val errorMessage: String? = null,
        val isSubmitting: Boolean = false,
        val isCertMismatchRepair: Boolean = false,
    ) : ConnectionState

    data class Connected(
        val device: TvDevice,
        val volumeLevel: Int = 34,
        val isMuted: Boolean = false,
        val channelNumber: Int = 12,
        val isImeActive: Boolean = false,
        val imeCounter: Int = 1,
        val fieldCounter: Int = 1,
        val activeAppLabel: String? = null,
    ) : ConnectionState
}
