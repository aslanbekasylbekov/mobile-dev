package com.aslanbek.fitclub.model

data class ExerciseCategory(
    val id: Int,
    val name: String
)

data class ExerciseSummary(
    val id: Int,
    val name: String,
    val category: String,
    val primaryMuscles: List<String>,
    val equipment: List<String>,
    val imageUrl: String?
)

data class ExercisePage(
    val exercises: List<ExerciseSummary>,
    val totalCount: Int,
    val nextOffset: Int?
)

data class ExerciseDetails(
    val id: Int,
    val name: String,
    val category: String,
    val description: String,
    val aliases: List<String>,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val equipment: List<String>,
    val imageUrls: List<String>,
    val author: String?
)
