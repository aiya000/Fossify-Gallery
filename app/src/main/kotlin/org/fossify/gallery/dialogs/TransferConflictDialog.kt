package org.fossify.gallery.dialogs

import android.app.Activity
import androidx.appcompat.app.AlertDialog
import com.bumptech.glide.signature.ObjectKey
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getFilenameFromPath
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.gallery.R
import org.fossify.gallery.databinding.DialogTransferConflictBinding
import org.fossify.gallery.extensions.isPCloudPath
import org.fossify.gallery.extensions.isSmbPath
import org.fossify.gallery.extensions.loadImageBase
import org.fossify.gallery.extensions.smbLabel
import org.fossify.gallery.helpers.MediaStorage
import org.fossify.gallery.helpers.OnNameTaken
import org.fossify.gallery.helpers.ROUNDED_CORNERS_NONE
import org.fossify.gallery.helpers.TransferConflict
import org.fossify.gallery.helpers.smbConnectionIdOf

// Asks what to do with one file a transfer did not write because its name was taken: the file
// that is there and the one that was being copied side by side, and three answers -- write over
// it, write beside it with a number, or leave it. [onAnswer] gets the answer, with whether the
// rest that are waiting are to be answered the same way; skipping is FAIL, which queues nothing.
// [onCancel] is backing out, which leaves this one and the rest for the next time
class TransferConflictDialog(
    private val activity: Activity,
    conflict: TransferConflict,
    position: Int,
    total: Int,
    onCancel: () -> Unit,
    onAnswer: (onTaken: OnNameTaken, sameForRest: Boolean) -> Unit
) {
    init {
        val binding = DialogTransferConflictBinding.inflate(activity.layoutInflater)
        binding.conflictProgress.text = activity.getString(R.string.transfer_conflict_progress, position + 1, total)
        binding.conflictName.text = conflict.existingPath.getFilenameFromPath()
        binding.conflictWhere.text = activity.getString(R.string.transfer_conflict_where, placeOf(conflict.destinationFolder))
        // the box means nothing with nothing after this one
        binding.conflictSameForRest.beVisibleIf(position + 1 < total)

        // A file this app has no row for yet -- put there from elsewhere since the last scan --
        // has nothing to draw its thumbnail from, and the tile stays empty; the name says which
        // file it is all the same
        val signature = ObjectKey(conflict.id)
        activity.loadImageBase(conflict.existingPath, binding.conflictExistingImage, true, ROUNDED_CORNERS_NONE, signature)
        activity.loadImageBase(conflict.source, binding.conflictIncomingImage, true, ROUNDED_CORNERS_NONE, signature)

        var answered = false
        val answer = { onTaken: OnNameTaken ->
            answered = true
            onAnswer(onTaken, binding.conflictSameForRest.isChecked)
        }

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.overwrite) { _, _ -> answer(OnNameTaken.OVERWRITE) }
            .setNeutralButton(R.string.transfer_conflict_number) { _, _ -> answer(OnNameTaken.NUMBER) }
            .setNegativeButton(org.fossify.commons.R.string.skip) { _, _ -> answer(OnNameTaken.FAIL) }
            .apply {
                val title = String.format(activity.getString(org.fossify.commons.R.string.file_already_exists), conflict.existingPath.getFilenameFromPath())
                activity.setupDialogStuff(binding.root, this, 0, title) { alertDialog: AlertDialog ->
                    alertDialog.setOnDismissListener {
                        if (!answered) {
                            onCancel()
                        }
                    }
                }
            }
    }

    // where the folder is, named the way the app names a storage: "pCloud /ToShare"
    private fun placeOf(folder: String): String {
        val storage = when {
            folder.isPCloudPath() -> activity.getString(R.string.pcloud)
            folder.isSmbPath() -> smbConnectionIdOf(folder)?.let { activity.smbLabel(it) } ?: activity.getString(R.string.smb)
            else -> activity.getString(R.string.storage_local)
        }

        return "$storage ${MediaStorage.of(activity, folder).humanizedPath(folder)}"
    }
}
