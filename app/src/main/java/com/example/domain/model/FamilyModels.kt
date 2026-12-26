package com.example.domain.model

enum class Gender(val displayLabel: String) {
    MALE("Male"),
    FEMALE("Female"),
    OTHER("Other")
}

enum class PrimitiveRelationType(
    val hinglishLabel: String,
    val englishLabel: String
) {
    PARENT_OF("Parent", "Parent"),
    CHILD_OF("Child", "Child"),
    SPOUSE_OF("Spouse", "Spouse"),
    SIBLING_OF("Sibling", "Sibling"),
    CUSTOM("Custom", "Custom")
}

/**
 * Used when comparing age-sensitive relations (Chacha vs Taya, Devar vs Jeth,
 * Chacha Sasur vs Taya Sasur) if birth dates are absent or identical.
 */
enum class ElderOrderHint {
    UNKNOWN,
    SOURCE_ELDER,
    TARGET_ELDER
}

enum class LanguageMode(val displayName: String) {
    HINGLISH("Hinglish"),
    ENGLISH("English")
}

data class MemberProfile(
    val id: String,
    val fullName: String,
    val nickName: String = "",
    val gender: Gender = Gender.OTHER,
    val birthDate: String = "", // yyyy-MM-dd or yyyy
    val location: String = "",
    val phone: String = "",
    val email: String = "",
    val notes: String = "",
    val photoPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class KinEdge(
    val id: String,
    val fromMemberId: String,
    val toMemberId: String,
    val relationType: PrimitiveRelationType,
    val customRelationId: String? = null,
    val elderOrderHint: ElderOrderHint = ElderOrderHint.UNKNOWN,
    val notes: String = ""
)

data class CustomRelationDef(
    val id: String,
    val code: String,
    val hinglishLabel: String,
    val englishLabel: String,
    val inverseHinglishLabel: String,
    val inverseEnglishLabel: String,
    val maleVariantHinglish: String = "",
    val femaleVariantHinglish: String = "",
    val translations: Map<String, String> = emptyMap()
)
