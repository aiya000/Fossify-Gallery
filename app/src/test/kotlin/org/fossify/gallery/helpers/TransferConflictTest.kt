package org.fossify.gallery.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// What a copy or move onto pCloud or a share does with a name the destination already has: it is
// not written until the user says what to do, and then it is written over or beside as they said
class TransferConflictTest {
    private val taken = setOf("pcloud:/ToShare/IMG_0001.jpg", "pcloud:/ToShare/IMG_0001 (1).jpg")
    private val isTaken = { path: String -> path in taken }

    @Test
    fun `a free name is written as it is, whatever the answer`() {
        OnNameTaken.entries.forEach {
            assertEquals(NameDecision.Create("pcloud:/ToShare/IMG_0002.jpg"), decideName("pcloud:/ToShare", "IMG_0002.jpg", it, isTaken))
        }
    }

    // the default: nothing is written, and the file that is there is named for the question
    @Test
    fun `a taken name is not written until asked`() {
        try {
            decideName("pcloud:/ToShare", "IMG_0001.jpg", OnNameTaken.FAIL, isTaken)
            fail("a taken name was written without asking")
        } catch (e: NameTakenException) {
            assertEquals("pcloud:/ToShare/IMG_0001.jpg", e.existingPath)
        }
    }

    @Test
    fun `told to overwrite, it writes over the file that is there`() {
        assertEquals(NameDecision.Overwrite("pcloud:/ToShare/IMG_0001.jpg"), decideName("pcloud:/ToShare", "IMG_0001.jpg", OnNameTaken.OVERWRITE, isTaken))
    }

    @Test
    fun `told to number, it takes the lowest number that is free`() {
        assertEquals(NameDecision.Create("pcloud:/ToShare/IMG_0001 (2).jpg"), decideName("pcloud:/ToShare", "IMG_0001.jpg", OnNameTaken.NUMBER, isTaken))
    }

    private fun conflict(source: String, kind: String = "UPLOAD", folder: String = "pcloud:/ToShare", isCopy: Boolean = true, service: TransferConflict.Service = TransferConflict.Service.PCLOUD) =
        TransferConflict(source, service, kind, source, folder, isCopy, "$folder/${source.substringAfterLast('/')}")

    @Test
    fun `answers that are the same go back as one job, in the order they were answered`() {
        val retries = retriesFor(
            listOf(
                conflict("/sdcard/a.jpg") to OnNameTaken.OVERWRITE,
                conflict("/sdcard/b.jpg") to OnNameTaken.OVERWRITE
            )
        )

        assertEquals(1, retries.size)
        assertEquals(listOf("/sdcard/a.jpg", "/sdcard/b.jpg"), retries[0].sources)
        assertEquals(OnNameTaken.OVERWRITE, retries[0].onTaken)
    }

    // a skipped file is let go: nothing is queued for it
    @Test
    fun `a skipped file queues nothing`() {
        assertTrue(retriesFor(listOf(conflict("/sdcard/a.jpg") to OnNameTaken.FAIL)).isEmpty())
    }

    // each job goes back to the transfer it came from, so what differs in that keeps them apart
    @Test
    fun `different answers, folders, kinds or services are different jobs`() {
        val retries = retriesFor(
            listOf(
                conflict("/sdcard/a.jpg") to OnNameTaken.OVERWRITE,
                conflict("/sdcard/b.jpg") to OnNameTaken.NUMBER,
                conflict("/sdcard/c.jpg", folder = "pcloud:/Other") to OnNameTaken.OVERWRITE,
                conflict("/sdcard/d.jpg", isCopy = false) to OnNameTaken.OVERWRITE,
                conflict("/sdcard/e.jpg", kind = "FROM_DEVICE", folder = "smb:1:/ToShare", service = TransferConflict.Service.SMB) to OnNameTaken.OVERWRITE
            )
        )

        assertEquals(5, retries.size)
        retries.forEach { assertEquals(1, it.sources.size) }
    }
}
