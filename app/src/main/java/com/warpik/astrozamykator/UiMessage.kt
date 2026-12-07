package com.warpik.astrozamykator

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.warpik.astrozamykator.data.EventBackup

/**
 * A snackbar message from the ViewModel. It holds resource ids, not text, so the message
 * is translated by the UI and the ViewModel needs no Context.
 */
sealed interface UiMessage {
    data class Text(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiMessage
    data class Count(@PluralsRes val id: Int, val count: Int) : UiMessage

    fun resolve(resources: Resources): String = when (this) {
        is Text -> resources.getString(id, *args.toTypedArray())
        is Count -> resources.getQuantityString(id, count, count)
    }

    companion object {
        fun from(error: EventBackup.InvalidBackupException): UiMessage = when (error.reason) {
            EventBackup.Reason.NOT_OURS -> Text(R.string.backup_error_not_ours)
            EventBackup.Reason.UNSUPPORTED_VERSION -> Text(R.string.backup_error_version, error.details)
            EventBackup.Reason.UNKNOWN_TYPE -> Text(R.string.backup_error_unknown_type, error.details)
            EventBackup.Reason.DUPLICATE_IDS -> Text(R.string.backup_error_duplicate_ids)
            EventBackup.Reason.DAMAGED -> Text(R.string.backup_error_damaged)
        }
    }
}
