package com.aslanbek.fitclub.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.random.Random

class ClubClock(
    private val repository: FitClubRepository,
    private val scope: CoroutineScope,
    private val tickMillis: Long = 15_000L,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    private val random: Random = Random.Default
) {
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            runSafely { repository.initialize() }
            while (isActive) {
                delay(tickMillis)
                runSafely {
                    repository.advanceTime(now())
                    if (random.nextInt(100) < 60) repository.simulateOtherMembers(random)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun runSafely(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Club update failed", e)
        }
    }

    private companion object {
        const val TAG = "ClubClock"
    }
}
