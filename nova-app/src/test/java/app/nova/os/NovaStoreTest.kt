package app.nova.os

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaStoreTest {

    @Test
    fun filesStoreWritesReplacesAndLeavesNoTempFile() {
        val dir = Files.createTempDirectory("nova-store").toFile()
        try {
            val store = NovaStore.Files(dir.resolve("sub"))
            assertNull(store.read("a.txt"))
            store.write("a.txt", "eins")
            store.write("a.txt", "zwei")
            assertEquals("zwei", store.read("a.txt"))
            assertTrue(dir.resolve("sub").list()!!.toList() == listOf("a.txt"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
