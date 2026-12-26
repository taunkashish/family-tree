package com.example.data.repository

import com.example.data.graph.FamilyGraphStore
import com.example.data.local.CustomRelationEntity
import com.example.data.local.FamilyDao
import com.example.data.local.MemberEntity
import com.example.data.local.RelationEdgeEntity
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import java.util.UUID

data class GraphSnapshot(
    val members: List<MemberProfile>,
    val edges: List<KinEdge>,
    val customRelations: List<CustomRelationDef>
)

class FamilyRepository(
    private val dao: FamilyDao,
    val graphStore: FamilyGraphStore
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        String::class.java
    )
    private val translationsAdapter = moshi.adapter<Map<String, String>>(mapType)

    val snapshotFlow: Flow<GraphSnapshot> = combine(
        dao.observeMembers(),
        dao.observeRelations(),
        dao.observeCustomRelations()
    ) { memberEntities, relationEntities, customEntities ->
        GraphSnapshot(
            members = memberEntities.map { it.toDomain() },
            edges = relationEntities.map { it.toDomain() },
            customRelations = customEntities.map { it.toDomain() }
        )
    }.onEach { snapshot ->
        graphStore.replaceAll(snapshot.members, snapshot.edges, snapshot.customRelations)
    }

    suspend fun ensureLoaded() {
        val members = dao.getAllMembersOnce().map { it.toDomain() }
        val edges = dao.getAllRelationsOnce().map { it.toDomain() }
        val customs = dao.getAllCustomRelationsOnce().map { it.toDomain() }
        graphStore.replaceAll(members, edges, customs)
    }

    suspend fun upsertMember(member: MemberProfile) {
        dao.upsertMember(member.toEntity())
        graphStore.upsertMember(member)
    }

    suspend fun deleteMember(memberId: String) {
        dao.deleteRelationsForMember(memberId)
        dao.deleteMember(memberId)
        graphStore.removeMember(memberId)
    }

    suspend fun addBidirectionalRelation(
        fromMemberId: String,
        toMemberId: String,
        type: PrimitiveRelationType,
        customRelationId: String? = null,
        elderOrderHint: ElderOrderHint = ElderOrderHint.UNKNOWN,
        notes: String = ""
    ) {
        if (fromMemberId == toMemberId) return
        val existingForward = dao.getAllRelationsOnce().filter {
            it.fromMemberId == fromMemberId &&
                it.toMemberId == toMemberId &&
                it.relationType == type.name &&
                it.customRelationId == customRelationId
        }
        val inverseType = FamilyGraphStore.inverseOf(type)
        val existingInverse = dao.getAllRelationsOnce().filter {
            it.fromMemberId == toMemberId &&
                it.toMemberId == fromMemberId &&
                it.relationType == inverseType.name &&
                it.customRelationId == customRelationId
        }

        val forwardEdge = KinEdge(
            id = existingForward.firstOrNull()?.id ?: UUID.randomUUID().toString(),
            fromMemberId = fromMemberId,
            toMemberId = toMemberId,
            relationType = type,
            customRelationId = customRelationId,
            elderOrderHint = elderOrderHint,
            notes = notes
        )
        val inverseEdge = KinEdge(
            id = existingInverse.firstOrNull()?.id ?: UUID.randomUUID().toString(),
            fromMemberId = toMemberId,
            toMemberId = fromMemberId,
            relationType = inverseType,
            customRelationId = customRelationId,
            elderOrderHint = FamilyGraphStore.inverseHint(elderOrderHint),
            notes = notes
        )
        dao.upsertRelations(listOf(forwardEdge.toEntity(), inverseEdge.toEntity()))
        graphStore.addEdges(listOf(forwardEdge, inverseEdge))
    }

    suspend fun removeRelationPair(
        fromMemberId: String,
        toMemberId: String,
        type: PrimitiveRelationType,
        customRelationId: String?
    ) {
        val inverseType = FamilyGraphStore.inverseOf(type)
        val toDelete = dao.getAllRelationsOnce().filter {
            (it.fromMemberId == fromMemberId && it.toMemberId == toMemberId &&
                it.relationType == type.name && it.customRelationId == customRelationId) ||
                (it.fromMemberId == toMemberId && it.toMemberId == fromMemberId &&
                    it.relationType == inverseType.name && it.customRelationId == customRelationId)
        }.map { it.id }
        if (toDelete.isNotEmpty()) {
            dao.deleteRelationsByIds(toDelete)
        }
        graphStore.removeEdgePair(fromMemberId, toMemberId, type, customRelationId)
    }

    suspend fun upsertCustomRelation(def: CustomRelationDef) {
        dao.upsertCustomRelation(def.toEntity())
        graphStore.upsertCustomRelation(def)
    }

    suspend fun replaceEntireSnapshot(snapshot: GraphSnapshot) {
        dao.replaceAllData(
            members = snapshot.members.map { it.toEntity() },
            relations = snapshot.edges.map { it.toEntity() },
            customRelations = snapshot.customRelations.map { it.toEntity() }
        )
        graphStore.replaceAll(snapshot.members, snapshot.edges, snapshot.customRelations)
    }

    private fun MemberEntity.toDomain() = MemberProfile(
        id = id,
        fullName = fullName,
        nickName = nickName,
        gender = Gender.entries.firstOrNull { it.name == gender } ?: Gender.OTHER,
        birthDate = birthDate,
        location = location,
        phone = phone,
        email = email,
        notes = notes,
        photoPath = photoPath,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun MemberProfile.toEntity() = MemberEntity(
        id = id,
        fullName = fullName,
        nickName = nickName,
        gender = gender.name,
        birthDate = birthDate,
        location = location,
        phone = phone,
        email = email,
        notes = notes,
        photoPath = photoPath,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun RelationEdgeEntity.toDomain() = KinEdge(
        id = id,
        fromMemberId = fromMemberId,
        toMemberId = toMemberId,
        relationType = PrimitiveRelationType.entries.firstOrNull { it.name == relationType }
            ?: PrimitiveRelationType.CUSTOM,
        customRelationId = customRelationId,
        elderOrderHint = ElderOrderHint.entries.firstOrNull { it.name == elderOrderHint }
            ?: ElderOrderHint.UNKNOWN,
        notes = notes
    )

    private fun KinEdge.toEntity() = RelationEdgeEntity(
        id = id,
        fromMemberId = fromMemberId,
        toMemberId = toMemberId,
        relationType = relationType.name,
        customRelationId = customRelationId,
        elderOrderHint = elderOrderHint.name,
        notes = notes
    )

    private fun CustomRelationEntity.toDomain() = CustomRelationDef(
        id = id,
        code = code,
        hinglishLabel = hinglishLabel,
        englishLabel = englishLabel,
        inverseHinglishLabel = inverseHinglishLabel,
        inverseEnglishLabel = inverseEnglishLabel,
        maleVariantHinglish = maleVariantHinglish,
        femaleVariantHinglish = femaleVariantHinglish,
        translations = try {
            translationsAdapter.fromJson(translationsJson) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    )

    private fun CustomRelationDef.toEntity() = CustomRelationEntity(
        id = id,
        code = code,
        hinglishLabel = hinglishLabel,
        englishLabel = englishLabel,
        inverseHinglishLabel = inverseHinglishLabel,
        inverseEnglishLabel = inverseEnglishLabel,
        maleVariantHinglish = maleVariantHinglish,
        femaleVariantHinglish = femaleVariantHinglish,
        translationsJson = translationsAdapter.toJson(translations)
    )
}
