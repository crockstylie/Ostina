package fr.antoinehory.ostinati.ui.reader

import android.view.KeyEvent

/** Actions déclenchables par une pédale tourne-page Bluetooth HID standard. */
enum class PedalAction {
    NEXT_PAGE_OR_SCORE,
    PREVIOUS_PAGE_OR_SCORE,
    TOGGLE_PLAY_PAUSE
}

/**
 * Gestionnaire natif des pédales tourne-page Bluetooth HID (zéro SDK propriétaire).
 * Inclut un **cooldown anti-rebond de 300 ms** et un mapping configurable (Lot 6).
 */
class PedalKeyHandler(
    private val debounceCooldownMs: Long = DEFAULT_DEBOUNCE_COOLDOWN_MS,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    var nextKeyAction: PedalAction = PedalAction.NEXT_PAGE_OR_SCORE,
    var prevKeyAction: PedalAction = PedalAction.PREVIOUS_PAGE_OR_SCORE,
    var centerKeyAction: PedalAction = PedalAction.TOGGLE_PLAY_PAUSE
) {
    private var lastTriggerMs: Long = 0L

    fun mapKeyCode(keyCode: Int): PedalAction? = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_PAGE_DOWN,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_MEDIA_NEXT -> nextKeyAction

        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_PAGE_UP,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> prevKeyAction

        KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK -> centerKeyAction

        else -> null
    }

    /**
     * Retourne l'action à exécuter si l'événement est un `ACTION_DOWN` non-répété et hors
     * cooldown anti-rebond (`300 ms`), sinon `null`.
     */
    fun onKeyEvent(
        action: Int,
        keyCode: Int,
        repeatCount: Int = 0
    ): PedalAction? {
        if (action != KeyEvent.ACTION_DOWN || repeatCount > 0) return null
        val mapped = mapKeyCode(keyCode) ?: return null
        val current = nowMs()
        if (lastTriggerMs != 0L && current - lastTriggerMs < debounceCooldownMs) {
            return null
        }
        lastTriggerMs = current
        return mapped
    }

    companion object {
        const val DEFAULT_DEBOUNCE_COOLDOWN_MS = 300L
    }
}
