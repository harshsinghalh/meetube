package inc.`fun`.joyride

/** One explicit player tap may enter the normal Start flow, including initial
 * sign-in and accessibility setup. No grant, task, account or token is held.
 * A stale or restored intent must never reopen screen sharing. */
internal class PlayerLaunch {
    private var expires = 0L

    fun received(playerAction: Boolean, restored: Boolean, fromHistory: Boolean, now: Long) {
        expires = if (playerAction && !restored && !fromHistory) now + 180_000L else 0L
    }

    fun cancel() { expires = 0L }

    fun take(now: Long, ready: Boolean): Boolean {
        val valid = now < expires
        cancel()
        return valid && ready
    }

    companion object {
        const val ACTION = "lighting.joyride.PLAYER_START"
    }
}
