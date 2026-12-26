package com.example.data.graph

import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.KinEdge
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType

/**
 * In-memory Indexed Adjacency Graph:
 * - O(1) member profile lookup via HashMap
 * - O(1) neighbor edge list lookup via typed Adjacency List
 * - O(k) name/nickname lookup via NameSearchIndex
 */
class FamilyGraphStore {
    private val lock = Any()
    private val profilesById = HashMap<String, MemberProfile>()
    private val adjacency = HashMap<String, MutableList<KinEdge>>()
    private val customRelationsById = HashMap<String, CustomRelationDef>()
    private val nameIndex = NameSearchIndex()

    fun replaceAll(
        members: List<MemberProfile>,
        edges: List<KinEdge>,
        customRelations: List<CustomRelationDef>
    ) = synchronized(lock) {
        profilesById.clear()
        adjacency.clear()
        customRelationsById.clear()

        customRelations.forEach { customRelationsById[it.id] = it }
        members.forEach { member ->
            profilesById[member.id] = member
            adjacency[member.id] = mutableListOf()
        }
        edges.forEach { edge ->
            if (profilesById.containsKey(edge.fromMemberId) && profilesById.containsKey(edge.toMemberId)) {
                adjacency.getOrPut(edge.fromMemberId) { mutableListOf() }.add(edge)
            }
        }
        nameIndex.rebuild(members)
    }

    fun getAllMembers(): List<MemberProfile> = synchronized(lock) {
        profilesById.values.sortedBy { it.fullName.lowercase() }
    }

    fun getMember(id: String): MemberProfile? = synchronized(lock) {
        profilesById[id]
    }

    fun getNeighbors(memberId: String): List<KinEdge> = synchronized(lock) {
        adjacency[memberId]?.toList() ?: emptyList()
    }

    fun getAllEdges(): List<KinEdge> = synchronized(lock) {
        adjacency.values.flatten()
    }

    fun getCustomRelations(): List<CustomRelationDef> = synchronized(lock) {
        customRelationsById.values.sortedBy { it.hinglishLabel.lowercase() }
    }

    fun getCustomRelation(id: String?): CustomRelationDef? = synchronized(lock) {
        if (id == null) null else customRelationsById[id]
    }

    fun searchMembersByNameOrNickname(query: String): List<MemberProfile> = synchronized(lock) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return getAllMembers()

        val indexedIds = nameIndex.searchIds(trimmed)
        val resultIds = LinkedHashSet(indexedIds)
        // Fallback substring check for mid-word nickname/name matches
        for (member in profilesById.values) {
            if (member.fullName.lowercase().contains(trimmed) ||
                member.nickName.lowercase().contains(trimmed)
            ) {
                resultIds.add(member.id)
            }
        }
        resultIds.mapNotNull { profilesById[it] }
            .sortedBy { it.fullName.lowercase() }
    }

    fun upsertMember(member: MemberProfile) = synchronized(lock) {
        profilesById[member.id] = member
        adjacency.putIfAbsent(member.id, mutableListOf())
        nameIndex.indexMember(member)
    }

    fun removeMember(memberId: String) = synchronized(lock) {
        profilesById.remove(memberId)
        adjacency.remove(memberId)
        adjacency.values.forEach { list ->
            list.removeAll { it.toMemberId == memberId }
        }
        nameIndex.removeMember(memberId)
    }

    fun addEdges(newEdges: List<KinEdge>) = synchronized(lock) {
        for (edge in newEdges) {
            val list = adjacency.getOrPut(edge.fromMemberId) { mutableListOf() }
            list.removeAll {
                it.toMemberId == edge.toMemberId &&
                    it.relationType == edge.relationType &&
                    it.customRelationId == edge.customRelationId
            }
            list.add(edge)
        }
    }

    fun removeEdgePair(fromId: String, toId: String, type: PrimitiveRelationType, customId: String?) =
        synchronized(lock) {
            val inverseType = inverseOf(type)
            adjacency[fromId]?.removeAll {
                it.toMemberId == toId && it.relationType == type && it.customRelationId == customId
            }
            adjacency[toId]?.removeAll {
                it.toMemberId == fromId && it.relationType == inverseType && it.customRelationId == customId
            }
        }

    fun upsertCustomRelation(def: CustomRelationDef) = synchronized(lock) {
        customRelationsById[def.id] = def
    }

    companion object {
        fun inverseOf(type: PrimitiveRelationType): PrimitiveRelationType = when (type) {
            PrimitiveRelationType.PARENT_OF -> PrimitiveRelationType.CHILD_OF
            PrimitiveRelationType.CHILD_OF -> PrimitiveRelationType.PARENT_OF
            PrimitiveRelationType.SPOUSE_OF -> PrimitiveRelationType.SPOUSE_OF
            PrimitiveRelationType.SIBLING_OF -> PrimitiveRelationType.SIBLING_OF
            PrimitiveRelationType.CUSTOM -> PrimitiveRelationType.CUSTOM
        }

        fun inverseHint(hint: ElderOrderHint): ElderOrderHint = when (hint) {
            ElderOrderHint.UNKNOWN -> ElderOrderHint.UNKNOWN
            ElderOrderHint.SOURCE_ELDER -> ElderOrderHint.TARGET_ELDER
            ElderOrderHint.TARGET_ELDER -> ElderOrderHint.SOURCE_ELDER
        }
    }
}
