package com.aslanbek.fitclub.di

import android.content.Context
import com.aslanbek.fitclub.BuildConfig
import com.aslanbek.fitclub.data.ClubClock
import com.aslanbek.fitclub.data.ClubDataSource
import com.aslanbek.fitclub.data.DefaultFitClubRepository
import com.aslanbek.fitclub.data.ExerciseRepository
import com.aslanbek.fitclub.data.FitClubRepository
import com.aslanbek.fitclub.data.NetworkExerciseRepository
import com.aslanbek.fitclub.data.TrainerRatingService
import com.aslanbek.fitclub.data.local.FitClubDatabase
import com.aslanbek.fitclub.data.local.RoomClubDataSource
import com.aslanbek.fitclub.data.remote.WgerApi
import com.aslanbek.fitclub.data.remote.WgerNetwork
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

    private val wgerApi: WgerApi = WgerNetwork.createApi(client = WgerNetwork.createClient(enableLogging = BuildConfig.DEBUG))
    val exerciseRepository: ExerciseRepository = NetworkExerciseRepository(wgerApi)
}
