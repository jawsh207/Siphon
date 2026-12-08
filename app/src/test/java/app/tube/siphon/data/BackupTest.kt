package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTest {
    @Test fun manifests() {
        assertEquals(RestoreResult.Done, checkBackup("""{"app":"Siphon","databaseVersion":2,"createdAt":1}""", 2))
        assertEquals(RestoreResult.Done, checkBackup("""{"app":"Siphon","databaseVersion":1}""", 2))
        assertEquals(RestoreResult.TooNew, checkBackup("""{"app":"Siphon","databaseVersion":3}""", 2))
        assertEquals(RestoreResult.NotABackup, checkBackup("""{"app":"Other","databaseVersion":1}""", 2))
        assertEquals(RestoreResult.NotABackup, checkBackup("nonsense", 2))
    }
}
