package com.example.service

import com.example.data.media.ThumbnailStorage
import com.example.data.repository.GraphSnapshot
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class MemberExportDto(
    val id: String,
    val fullName: String,
    val nickName: String = "",
    val gender: String = Gender.OTHER.name,
    val birthDate: String = "",
    val location: String = "",
    val phone: String = "",
    val email: String = "",
    val notes: String = "",
    val photoBase64: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class RelationEdgeExportDto(
    val id: String,
    val fromMemberId: String,
    val toMemberId: String,
    val relationType: String,
    val customRelationId: String? = null,
    val elderOrderHint: String = ElderOrderHint.UNKNOWN.name,
    val notes: String = ""
)

@JsonClass(generateAdapter = true)
data class CustomRelationExportDto(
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

@JsonClass(generateAdapter = true)
data class FamilyTreeExportDto(
    val schemaVersion: Int = 1,
    val appName: String = "Vanshavali",
    val exportedAt: Long = System.currentTimeMillis(),
    val anchorMemberId: String? = null,
    val members: List<MemberExportDto> = emptyList(),
    val relations: List<RelationEdgeExportDto> = emptyList(),
    val customRelations: List<CustomRelationExportDto> = emptyList()
)

data class DeserializedFamilyBundle(
    val snapshot: GraphSnapshot,
    val anchorMemberId: String?
)

class FamilyJsonSerializer(
    private val thumbnailStorage: ThumbnailStorage? = null
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val adapter = moshi.adapter(FamilyTreeExportDto::class.java).indent("  ")

    fun serialize(snapshot: GraphSnapshot, anchorMemberId: String?): String {
        val dto = FamilyTreeExportDto(
            schemaVersion = 1,
            exportedAt = System.currentTimeMillis(),
            anchorMemberId = anchorMemberId,
            members = snapshot.members.map { member ->
                MemberExportDto(
                    id = member.id,
                    fullName = member.fullName,
                    nickName = member.nickName,
                    gender = member.gender.name,
                    birthDate = member.birthDate,
                    location = member.location,
                    phone = member.phone,
                    email = member.email,
                    notes = member.notes,
                    photoBase64 = thumbnailStorage?.encodeThumbnailToBase64(member.photoPath),
                    createdAt = member.createdAt,
                    updatedAt = member.updatedAt
                )
            },
            relations = snapshot.edges.map { edge ->
                RelationEdgeExportDto(
                    id = edge.id,
                    fromMemberId = edge.fromMemberId,
                    toMemberId = edge.toMemberId,
                    relationType = edge.relationType.name,
                    customRelationId = edge.customRelationId,
                    elderOrderHint = edge.elderOrderHint.name,
                    notes = edge.notes
                )
            },
            customRelations = snapshot.customRelations.map { custom ->
                CustomRelationExportDto(
                    id = custom.id,
                    code = custom.code,
                    hinglishLabel = custom.hinglishLabel,
                    englishLabel = custom.englishLabel,
                    inverseHinglishLabel = custom.inverseHinglishLabel,
                    inverseEnglishLabel = custom.inverseEnglishLabel,
                    maleVariantHinglish = custom.maleVariantHinglish,
                    femaleVariantHinglish = custom.femaleVariantHinglish,
                    translations = custom.translations
                )
            }
        )
        return adapter.toJson(dto)
    }

    fun deserialize(json: String): DeserializedFamilyBundle {
        val dto = adapter.fromJson(json)
            ?: throw IllegalArgumentException("Invalid Vanshavali JSON format")

        val members = dto.members.map { m ->
            val restoredPhotoPath = if (!m.photoBase64.isNullOrBlank()) {
                thumbnailStorage?.decodeBase64ToThumbnail(m.id, m.photoBase64)
            } else {
                null
            }
            MemberProfile(
                id = m.id,
                fullName = m.fullName,
                nickName = m.nickName,
                gender = Gender.entries.firstOrNull { it.name == m.gender } ?: Gender.OTHER,
                birthDate = m.birthDate,
                location = m.location,
                phone = m.phone,
                email = m.email,
                notes = m.notes,
                photoPath = restoredPhotoPath,
                createdAt = m.createdAt,
                updatedAt = m.updatedAt
            )
        }

        val edges = dto.relations.map { r ->
            KinEdge(
                id = r.id,
                fromMemberId = r.fromMemberId,
                toMemberId = r.toMemberId,
                relationType = PrimitiveRelationType.entries.firstOrNull { it.name == r.relationType }
                    ?: PrimitiveRelationType.CUSTOM,
                customRelationId = r.customRelationId,
                elderOrderHint = ElderOrderHint.entries.firstOrNull { it.name == r.elderOrderHint }
                    ?: ElderOrderHint.UNKNOWN,
                notes = r.notes
            )
        }

        val customs = dto.customRelations.map { c ->
            CustomRelationDef(
                id = c.id,
                code = c.code,
                hinglishLabel = c.hinglishLabel,
                englishLabel = c.englishLabel,
                inverseHinglishLabel = c.inverseHinglishLabel,
                inverseEnglishLabel = c.inverseEnglishLabel,
                maleVariantHinglish = c.maleVariantHinglish,
                femaleVariantHinglish = c.femaleVariantHinglish,
                translations = c.translations
            )
        }

        return DeserializedFamilyBundle(
            snapshot = GraphSnapshot(members = members, edges = edges, customRelations = customs),
            anchorMemberId = dto.anchorMemberId
        )
    }
}
