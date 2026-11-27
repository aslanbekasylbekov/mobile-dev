package com.aslanbek.fitclub.di

import android.content.Context
import com.aslanbek.fitclub.data.ClubClock
import com.aslanbek.fitclub.data.ClubDataSource
import com.aslanbek.fitclub.data.DefaultFitClubRepository
import com.aslanbek.fitclub.data.FitClubRepository
import com.aslanbek.fitclub.data.TrainerRatingService
import com.aslanbek.fitclub.data.local.FitClubDatabase
import com.aslanbek.fitclub.data.local.RoomClubDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val database = FitClubDatabase.get(context)
    private val dataSource: ClubDataSource = RoomClubDataSource(database)
    val repository: FitClubRepository = DefaultFitClubRepository(dataSource, applicationScope)
    val ratingService = TrainerRatingService()
    val clock = ClubClock(repository, applicationScope)
}
