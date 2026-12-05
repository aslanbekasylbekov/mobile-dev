package com.aslanbek.fitclub.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PageDto<T>(
    val count: Int = 0,
    val next: String? = null,
    val previous: String? = null,
    val results: List<T> = emptyList()
)

@Serializable
data class CategoryDto(
    val id: Int,
    val name: String = ""
)

@Serializable
data class MuscleDto(
    val id: Int,
    val name: String = "",
    @SerialName("name_en") val nameEn: String = "",
    @SerialName("is_front") val isFront: Boolean = true
)

@Serializable
data class EquipmentDto(
    val id: Int,
    val name: String = ""
)

@Serializable
data class ThumbnailsDto(
    val small: String? = null,
    val medium: String? = null
)

@Serializable
data class ExerciseImageDto(
    val id: Int,
    val image: String = "",
    @SerialName("is_main") val isMain: Boolean = false,
    val thumbnails: ThumbnailsDto? = null
)

@Serializable
data class AliasDto(
    val id: Int,
    val alias: String = ""
)

@Serializable
data class TranslationDto(
    val id: Int,
    val name: String = "",
    val description: String = "",
    val language: Int = 0,
    val aliases: List<AliasDto> = emptyList()
)

@Serializable
data class ExerciseInfoDto(
    val id: Int,
    val uuid: String = "",
    val category: CategoryDto? = null,
    val muscles: List<MuscleDto> = emptyList(),
    @SerialName("muscles_secondary") val musclesSecondary: List<MuscleDto> = emptyList(),
    val equipment: List<EquipmentDto> = emptyList(),
    val images: List<ExerciseImageDto> = emptyList(),
    val translations: List<TranslationDto> = emptyList(),
    @SerialName("license_author") val licenseAuthor: String? = null
)
