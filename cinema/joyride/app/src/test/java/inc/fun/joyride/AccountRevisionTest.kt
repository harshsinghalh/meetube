package inc.`fun`.joyride

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AccountRevisionTest {
    @Test fun aLateRefreshCannotUndoSignOutOrReplaceAnotherAccount() {
        val changes = AccountRevision()
        var saved = ""
        repeat(10_000) {
            val stale = changes.current()
            changes.invalidate { saved = "" }
            if (it % 2 == 0) changes.save(changes.current()) { saved = "new" }
            assertThrows(IllegalStateException::class.java) {
                changes.save(stale) { saved = "old" }
            }
            assertEquals(if (it % 2 == 0) "new" else "", saved)
        }
    }

    @Test fun requiresBoundedPrintableBearerData() {
        for (v in listOf("", "two words", "ok\r\n", "x".repeat(65537), 42, JSONObject.NULL)) {
            assertThrows(IllegalArgumentException::class.java) {
                ChatCredentials.exchanged(JSONObject().put("access_token", v))
            }
        }
    }
}
