package org.fossify.gallery.jobs

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import org.fossify.gallery.R
import org.fossify.gallery.activities.TransferConflictActivity

// What a transfer's result notification adds when files were left out because their name was
// taken: a line that says so and what a tap does, and the tap itself, which opens the question
// of what to do with them (TransferConflictActivity). The failure the notification counts them
// in stays in its title, so a glance still reads "failed"
fun NotificationCompat.Builder.leadToTransferConflicts(context: Context, taken: Int): NotificationCompat.Builder {
    if (taken <= 0) {
        return this
    }

    val text = context.resources.getQuantityString(R.plurals.transfer_names_taken_tap, taken, taken)
    val intent = Intent(context, TransferConflictActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    return setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
}
