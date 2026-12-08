package org.fossify.gallery.activities

import android.os.Bundle
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.gallery.R
import org.fossify.gallery.dialogs.TransferConflictDialog
import org.fossify.gallery.extensions.showInAppMessage
import org.fossify.gallery.helpers.OnNameTaken
import org.fossify.gallery.helpers.TransferConflict
import org.fossify.gallery.helpers.TransferConflicts
import org.fossify.gallery.helpers.retriesFor
import org.fossify.gallery.jobs.PCloudTransferService
import org.fossify.gallery.jobs.SmbTransferService

// Where a transfer's result notification leads when files were left out because their name was
// taken. Every file that is waiting is asked about in turn (TransferConflictDialog); the answers
// go back to the transfer they came from as new jobs, written over or numbered, all at once when
// the asking is through. A file skipped is let go. Backing out of the dialog keeps the one on
// screen and those after it for the next tap: the notification is gone by then, but the files
// are not, and a later transfer that finds a name taken leads here again with them still in line.
//
// Like ReceiveSharedMediaActivity it has no layout of its own, so that the dialog stands over
// whatever was on screen and nothing is left behind it once the answers are in
class TransferConflictActivity : SimpleActivity() {
    private val answers = ArrayList<Pair<TransferConflict, OnNameTaken>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureBackgroundThread {
            val conflicts = TransferConflicts.all(this)
            runOnUiThread {
                if (conflicts.isEmpty()) {
                    showInAppMessage(R.string.transfer_conflict_none)
                    finish()
                } else {
                    ask(conflicts, 0)
                }
            }
        }
    }

    private fun ask(conflicts: List<TransferConflict>, index: Int) {
        if (index >= conflicts.size || isFinishing) {
            settle()
            return
        }

        TransferConflictDialog(this, conflicts[index], index, conflicts.size, onCancel = ::settle) { onTaken, sameForRest ->
            val answered = if (sameForRest) conflicts.drop(index) else listOf(conflicts[index])
            answered.forEach { answers.add(it to onTaken) }
            ask(conflicts, index + answered.size)
        }
    }

    // Lets go of every conflict that was answered and queues what the answers ask for, then
    // leaves. Each queued job is the same kind of transfer the files came from, so it ends in the
    // same notification -- and a name taken again since leads back here
    private fun settle() {
        if (isFinishing) {
            return
        }

        val answered = answers.toList()
        val retries = retriesFor(answered)
        ensureBackgroundThread {
            TransferConflicts.remove(this, answered.map { it.first.id })
            runOnUiThread {
                retries.forEach { retry ->
                    when (retry.service) {
                        TransferConflict.Service.PCLOUD -> PCloudTransferService.enqueue(
                            this,
                            PCloudTransferService.Job(PCloudTransferService.Kind.valueOf(retry.kind), retry.sources, retry.destinationFolder, retry.isCopy, retry.onTaken)
                        )

                        TransferConflict.Service.SMB -> SmbTransferService.enqueue(
                            this,
                            SmbTransferService.Job(SmbTransferService.Kind.valueOf(retry.kind), retry.sources, retry.destinationFolder, retry.isCopy, retry.onTaken)
                        )
                    }
                }

                if (retries.isNotEmpty()) {
                    showInAppMessage(R.string.transfer_conflict_retrying)
                }

                finish()
            }
        }
    }
}
