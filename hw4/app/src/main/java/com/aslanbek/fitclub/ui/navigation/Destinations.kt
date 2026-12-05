package com.aslanbek.fitclub.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.ui.graphics.vector.ImageVector

enum class TopLevelDestination(val route: String, val label: String, val icon: ImageVector) {
    SCHEDULE("schedule", "Schedule", Icons.Filled.CalendarMonth),
    BOOKINGS("bookings", "Bookings", Icons.Filled.EventAvailable),
    EXERCISES("exercises", "Exercises", Icons.Filled.FitnessCenter),
    ACTIVITY("activity", "Activity", Icons.Filled.History),
    PROGRESS("progress", "Progress", Icons.Filled.Insights)
}

object Routes {
    const val WORKOUT_ID = "workoutId"
    const val NO_WORKOUT = -1
    const val WORKOUT_DETAILS = "workout/{$WORKOUT_ID}"

    const val WORKOUT_FORM = "workout_form?$WORKOUT_ID={$WORKOUT_ID}"

    fun workoutDetails(workoutId: Int): String = "workout/$workoutId"

    fun newWorkout(): String = "workout_form"

    fun editWorkout(workoutId: Int): String = "workout_form?$WORKOUT_ID=$workoutId"

    const val EXERCISE_ID = "exerciseId"
    const val EXERCISE_DETAILS = "exercise/{$EXERCISE_ID}"

    fun exerciseDetails(exerciseId: Int): String = "exercise/$exerciseId"
}
