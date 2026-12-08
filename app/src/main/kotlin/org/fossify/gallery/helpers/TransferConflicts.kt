package org.fossify.gallery.helpers

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// The conflicts no one has answered yet, kept in a file of the app's own so that they outlive the
// transfer that found them and the process too: the notification that leads to them can be tapped
// hours later, long after the service and any screen are gone.
//
// A conflict leaves once it is answered, whichever way. A share into the app keeps the staged copy
// of a file that is still waiting here, see ReceiveSharedMediaActivity
object TransferConflicts {
    private const val FILE_NAME = "transfer-conflicts.json"
    private val lock = Any()

    fun add(context: Context, conflicts: List<TransferConflict>) {
        if (conflicts.isEmpty()) {
            return
        }

        synchronized(lock) {
            // a file that conflicted again replaces its earlier entry rather than being asked twice
            val kept = read(context).filterNot { old -> conflicts.any { it.source == old.source && it.existingPath == old.existingPath } }
            write(context, kept + conflicts)
        }
    }

    fun all(context: Context): List<TransferConflict> = synchronized(lock) { read(context) }

    fun remove(context: Context, ids: Collection<String>) {
        synchronized(lock) {
            write(context, read(context).filterNot { it.id in ids })
        }
    }

    // the files a share into the app staged that a conflict still needs
    fun pendingSources(context: Context): Set<String> = all(context).mapTo(HashSet()) { it.source }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    private fun read(context: Context): List<TransferConflict> {
        val file = file(context)
        if (!file.exists()) {
            return emptyList()
        }

        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                TransferConflict(
                    id = json.getString("id"),
                    service = TransferConflict.Service.valueOf(json.getString("service")),
                    kind = json.getString("kind"),
                    source = json.getString("source"),
                    destinationFolder = json.getString("destinationFolder"),
                    isCopy = json.getBoolean("isCopy"),
                    existingPath = json.getString("existingPath")
                )
            }
        } catch (e: Exception) {
            // a file this app wrote and cannot read back holds nothing worth more than a crash
            logQuietFailure("read the transfer conflicts back, so they were dropped", e)
            file.delete()
            emptyList()
        }
    }

    private fun write(context: Context, conflicts: List<TransferConflict>) {
        val file = file(context)
        if (conflicts.isEmpty()) {
            file.delete()
            return
        }

        val array = JSONArray()
        conflicts.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("service", it.service.name)
                    .put("kind", it.kind)
                    .put("source", it.source)
                    .put("destinationFolder", it.destinationFolder)
                    .put("isCopy", it.isCopy)
                    .put("existingPath", it.existingPath)
            )
        }

        // written beside and moved into place, so that a process killed half way leaves the old list
        val partial = File(file.parentFile, "$FILE_NAME.part")
        partial.writeText(array.toString())
        partial.renameTo(file)
    }
}
