package com.aslanbek.fitclub.ui.util

import com.aslanbek.fitclub.model.RestoreResult

fun RestoreResult.toMessage(): String = when (this) {
    is RestoreResult.Restored -> "\"${workout.title}\" is back in the schedule"
    is RestoreResult.Conflict -> "Can't restore: $message"
    is RestoreResult.AlreadyStarted -> "\"${workout.title}\" has already started and can't be restored"
    RestoreResult.NotInTrash -> "This class is no longer in the trash"
}
