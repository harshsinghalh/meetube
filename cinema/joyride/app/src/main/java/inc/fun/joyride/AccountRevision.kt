package inc.`fun`.joyride

/** Sign-in and the WebRTC worker use separate ChatLogin objects. An old response
 * must never put back credentials after a logout or newer account switch. */
internal class AccountRevision {
    private var revision = 0L

    @Synchronized fun current() = revision

    @Synchronized fun save(expected: Long, write: () -> Unit) {
        check(revision == expected) { "Account changed during sign-in" }
        write()
        revision++
    }

    @Synchronized fun invalidate(clear: () -> Unit) {
        revision++
        clear()
    }
}
