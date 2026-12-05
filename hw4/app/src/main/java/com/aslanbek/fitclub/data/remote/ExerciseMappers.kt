package com.aslanbek.fitclub.data.remote

import com.aslanbek.fitclub.model.ExerciseCategory
import com.aslanbek.fitclub.model.ExerciseDetails
import com.aslanbek.fitclub.model.ExerciseSummary

const val ENGLISH_LANGUAGE_ID = 2

fun CategoryDto.toModel() = ExerciseCategory(id = id, name = name)

fun ExerciseInfoDto.preferredTranslation(): TranslationDto? =
    translations.firstOrNull { it.language == ENGLISH_LANGUAGE_ID && it.name.isNotBlank() }
        ?: translations.firstOrNull { it.name.isNotBlank() }

fun ExerciseInfoDto.toSummary(): ExerciseSummary? {
    val translation = preferredTranslation() ?: return null
    val mainImage = sortedImages().firstOrNull()
    return ExerciseSummary(
        id = id,
        name = translation.name.trim(),
        category = category?.name.orEmpty(),
        primaryMuscles = muscles.map { it.displayName() },
        equipment = equipment.map { it.name },
        imageUrl = mainImage?.let { it.thumbnails?.medium ?: it.image }?.takeIf { it.isNotBlank() }
    )
}

fun ExerciseInfoDto.toDetails(): ExerciseDetails? {
    val translation = preferredTranslation() ?: return null
    return ExerciseDetails(
        id = id,
        name = translation.name.trim(),
        category = category?.name.orEmpty(),
        description = HtmlText.toPlainText(translation.description),
        aliases = translation.aliases.map { it.alias.trim() }.filter { it.isNotEmpty() },
        primaryMuscles = muscles.map { it.displayName() },
        secondaryMuscles = musclesSecondary.map { it.displayName() },
        equipment = equipment.map { it.name },
        imageUrls = sortedImages().map { it.image }.filter { it.isNotBlank() },
        author = licenseAuthor?.takeIf { it.isNotBlank() }
    )
}

private fun MuscleDto.displayName(): String = nameEn.ifBlank { name }

private fun ExerciseInfoDto.sortedImages(): List<ExerciseImageDto> = images.sortedByDescending { it.isMain }
