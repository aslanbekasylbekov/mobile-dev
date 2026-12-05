package com.aslanbek.fitclub.data.remote

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface WgerApi {

    @GET("exercisecategory/")
    suspend fun getCategories(): PageDto<CategoryDto>

    @GET("exerciseinfo/")
    suspend fun getExercises(
        @Query("category") categoryId: Int?,
        @Query("limit") limit: Int,
        @Query("offset") offset: Int,
        @Query("language__code") languageCode: String = "en"
    ): PageDto<ExerciseInfoDto>

    @GET("exerciseinfo/{id}/")
    suspend fun getExercise(@Path("id") id: Int): ExerciseInfoDto
}
