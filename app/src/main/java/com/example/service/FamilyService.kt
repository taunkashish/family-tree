package com.example.service

import android.net.Uri
import com.example.data.graph.FamilyGraphStore
import com.example.data.media.ThumbnailStorage
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.FamilyRepository
import com.example.data.repository.GraphSnapshot
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import java.util.UUID

data class MemberSearchHit(
    val member: MemberProfile,
    val relationFromReference: InferredRelationResult?,
    val matchedByRelationTerm: Boolean
)

data class ProfileDetailPresentation(
    val member: MemberProfile,
    val relationFromAnchor: InferredRelationResult?,
    val directRelations: List<DirectConnectionItem>,
    val extendedInferredRelations: List<InferredRelationResult>
)

data class DirectConnectionItem(
    val edge: KinEdge,
    val relatedMember: MemberProfile,
    val relationLabel: String,
    val rawTypeLabel: String
)

data class AutoLinkContext(
    val singleSpouseName: String? = null,
    val parentNames: List<String> = emptyList(),
    val siblingNames: List<String> = emptyList()
)

class FamilyService(
    private val repository: FamilyRepository,
    private val preferences: AppPreferencesRepository,
    private val thumbnailStorage: ThumbnailStorage
) {
    private val graphStore: FamilyGraphStore = repository.graphStore
    private val inferenceEngine = KinshipInferenceEngine(graphStore)
    private val treeLayoutEngine = TreeLayoutEngine(graphStore, inferenceEngine)
    private val jsonSerializer = FamilyJsonSerializer(thumbnailStorage)

    val snapshotFlow = repository.snapshotFlow
    val preferencesFlow = preferences.preferencesFlow

    suspend fun initialize() {
        repository.ensureLoaded()
    }

    suspend fun addOrUpdateMember(
        existingId: String?,
        fullName: String,
        nickName: String,
        gender: Gender,
        birthDate: String,
        location: String,
        phone: String,
        email: String,
        notes: String,
        pickedPhotoUri: Uri?,
        existingPhotoPath: String?,
        setAsAnchorIfFirst: Boolean = true
    ): MemberProfile {
        val id = existingId ?: UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val resolvedPhotoPath = when {
            pickedPhotoUri != null -> thumbnailStorage.savePickedPhotoThumbnail(id, pickedPhotoUri)
                ?: existingPhotoPath
            else -> existingPhotoPath
        }
        val previous = existingId?.let { graphStore.getMember(it) }
        val profile = MemberProfile(
            id = id,
            fullName = fullName.trim(),
            nickName = nickName.trim(),
            gender = gender,
            birthDate = birthDate.trim(),
            location = location.trim(),
            phone = phone.trim(),
            email = email.trim(),
            notes = notes.trim(),
            photoPath = resolvedPhotoPath,
            createdAt = previous?.createdAt ?: now,
            updatedAt = now
        )
        val isFirst = graphStore.getAllMembers().isEmpty()
        repository.upsertMember(profile)
        if (setAsAnchorIfFirst && isFirst) {
            preferences.setAnchorMemberId(profile.id)
        }
        return profile
    }

    suspend fun deleteMember(memberId: String, currentAnchorId: String?) {
        val existing = graphStore.getMember(memberId)
        thumbnailStorage.deleteThumbnail(existing?.photoPath)
        repository.deleteMember(memberId)
        if (currentAnchorId == memberId) {
            val next = graphStore.getAllMembers().firstOrNull()?.id
            preferences.setAnchorMemberId(next)
        }
    }

    /**
     * Links [sourceMemberId] --[relationType]--> [targetMemberId].
     * Example: source="Rajesh", relationType=PARENT_OF, target="Me" means Rajesh is Parent of Me.
     *
     * When [autoLinkFamilyContext] is true:
     * - Linking a child to one parent automatically links that parent's single spouse as the second parent,
     *   and propagates parents to existing siblings.
     * - Linking two siblings automatically propagates each sibling's existing parents to the other.
     */
    suspend fun addRelation(
        sourceMemberId: String,
        targetMemberId: String,
        relationType: PrimitiveRelationType,
        customRelationId: String? = null,
        elderOrderHint: ElderOrderHint = ElderOrderHint.UNKNOWN,
        notes: String = "",
        autoLinkFamilyContext: Boolean = true
    ) {
        if (sourceMemberId == targetMemberId) return
        repository.addBidirectionalRelation(
            fromMemberId = sourceMemberId,
            toMemberId = targetMemberId,
            type = relationType,
            customRelationId = customRelationId,
            elderOrderHint = elderOrderHint,
            notes = notes
        )
        if (!autoLinkFamilyContext) return

        when (relationType) {
            PrimitiveRelationType.CHILD_OF -> {
                // sourceMemberId is child of targetMemberId
                propagateParentChildContext(parentId = targetMemberId, childId = sourceMemberId)
            }
            PrimitiveRelationType.PARENT_OF -> {
                // sourceMemberId is parent of targetMemberId
                propagateParentChildContext(parentId = sourceMemberId, childId = targetMemberId)
            }
            PrimitiveRelationType.SIBLING_OF -> {
                propagateSiblingParents(memberAId = sourceMemberId, memberBId = targetMemberId)
            }
            else -> Unit
        }
    }

    private suspend fun propagateParentChildContext(parentId: String, childId: String) {
        // 1. If parent has a single spouse, link that spouse as co-parent of child
        val spouses = graphStore.getNeighbors(parentId)
            .filter { it.relationType == PrimitiveRelationType.SPOUSE_OF }
            .map { it.toMemberId }
            .distinct()
        val coParentId = spouses.singleOrNull()?.takeIf { it != childId }
        if (coParentId != null && !hasDirectEdge(coParentId, childId, PrimitiveRelationType.PARENT_OF)) {
            repository.addBidirectionalRelation(
                fromMemberId = coParentId,
                toMemberId = childId,
                type = PrimitiveRelationType.PARENT_OF
            )
        }

        // 2. If child has existing explicit siblings, propagate parent (and co-parent) to those siblings
        val childSiblings = graphStore.getNeighbors(childId)
            .filter { it.relationType == PrimitiveRelationType.SIBLING_OF }
            .map { it.toMemberId }
            .distinct()
        for (siblingId in childSiblings) {
            if (siblingId != parentId && !hasDirectEdge(parentId, siblingId, PrimitiveRelationType.PARENT_OF)) {
                repository.addBidirectionalRelation(
                    fromMemberId = parentId,
                    toMemberId = siblingId,
                    type = PrimitiveRelationType.PARENT_OF
                )
            }
            if (coParentId != null && siblingId != coParentId &&
                !hasDirectEdge(coParentId, siblingId, PrimitiveRelationType.PARENT_OF)
            ) {
                repository.addBidirectionalRelation(
                    fromMemberId = coParentId,
                    toMemberId = siblingId,
                    type = PrimitiveRelationType.PARENT_OF
                )
            }
        }
    }

    private suspend fun propagateSiblingParents(memberAId: String, memberBId: String) {
        val parentsOfA = graphStore.getNeighbors(memberAId)
            .filter { it.relationType == PrimitiveRelationType.CHILD_OF }
            .map { it.toMemberId }
            .distinct()
        val parentsOfB = graphStore.getNeighbors(memberBId)
            .filter { it.relationType == PrimitiveRelationType.CHILD_OF }
            .map { it.toMemberId }
            .distinct()

        for (parentId in parentsOfB) {
            if (parentId != memberAId && !hasDirectEdge(parentId, memberAId, PrimitiveRelationType.PARENT_OF)) {
                repository.addBidirectionalRelation(
                    fromMemberId = parentId,
                    toMemberId = memberAId,
                    type = PrimitiveRelationType.PARENT_OF
                )
            }
        }
        for (parentId in parentsOfA) {
            if (parentId != memberBId && !hasDirectEdge(parentId, memberBId, PrimitiveRelationType.PARENT_OF)) {
                repository.addBidirectionalRelation(
                    fromMemberId = parentId,
                    toMemberId = memberBId,
                    type = PrimitiveRelationType.PARENT_OF
                )
            }
        }
    }

    private fun hasDirectEdge(fromId: String, toId: String, type: PrimitiveRelationType): Boolean {
        return graphStore.getNeighbors(fromId).any {
            it.toMemberId == toId && it.relationType == type
        }
    }

    fun getAutoLinkContextMap(): Map<String, AutoLinkContext> {
        return graphStore.getAllMembers().associate { member ->
            val neighbors = graphStore.getNeighbors(member.id)
            val spouses = neighbors.filter { it.relationType == PrimitiveRelationType.SPOUSE_OF }
                .mapNotNull { graphStore.getMember(it.toMemberId)?.fullName }
                .distinct()
            val parents = neighbors.filter { it.relationType == PrimitiveRelationType.CHILD_OF }
                .mapNotNull { graphStore.getMember(it.toMemberId)?.fullName }
                .distinct()
            val siblings = neighbors.filter { it.relationType == PrimitiveRelationType.SIBLING_OF }
                .mapNotNull { graphStore.getMember(it.toMemberId)?.fullName }
                .distinct()
            member.id to AutoLinkContext(
                singleSpouseName = spouses.singleOrNull(),
                parentNames = parents,
                siblingNames = siblings
            )
        }
    }

    suspend fun removeRelation(edge: KinEdge) {
        repository.removeRelationPair(
            fromMemberId = edge.fromMemberId,
            toMemberId = edge.toMemberId,
            type = edge.relationType,
            customRelationId = edge.customRelationId
        )
    }

    suspend fun addCustomRelation(
        hinglishLabel: String,
        englishLabel: String,
        inverseHinglishLabel: String,
        inverseEnglishLabel: String,
        maleVariantHinglish: String = "",
        femaleVariantHinglish: String = "",
        extraTranslations: Map<String, String> = emptyMap()
    ): CustomRelationDef {
        val def = CustomRelationDef(
            id = UUID.randomUUID().toString(),
            code = hinglishLabel.trim().uppercase().replace(Regex("[^A-Z0-9]+"), "_"),
            hinglishLabel = hinglishLabel.trim(),
            englishLabel = englishLabel.trim().ifBlank { hinglishLabel.trim() },
            inverseHinglishLabel = inverseHinglishLabel.trim().ifBlank { hinglishLabel.trim() },
            inverseEnglishLabel = inverseEnglishLabel.trim().ifBlank { englishLabel.trim() },
            maleVariantHinglish = maleVariantHinglish.trim(),
            femaleVariantHinglish = femaleVariantHinglish.trim(),
            translations = extraTranslations
        )
        repository.upsertCustomRelation(def)
        return def
    }

    suspend fun setAnchorMember(memberId: String?) {
        preferences.setAnchorMemberId(memberId)
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        preferences.setLanguageMode(mode)
    }

    fun inferRelation(fromId: String, toId: String, language: LanguageMode): InferredRelationResult =
        inferenceEngine.inferRelation(fromId, toId, language)

    fun getRelationDistance(fromId: String, toId: String): RelationDistanceResult =
        inferenceEngine.getRelationDistance(fromId, toId)

    fun compareProfiles(memberAId: String, memberBId: String, language: LanguageMode): ProfileComparisonResult? =
        inferenceEngine.compareProfiles(memberAId, memberBId, language)

    /**
     * Searches by name, nickname, AND inferred relation label (e.g. searching "Devrani" from wife's profile!).
     */
    fun findMembers(
        query: String,
        referenceMemberId: String?,
        language: LanguageMode
    ): List<MemberSearchHit> {
        val trimmed = query.trim().lowercase()
        val allMembers = graphStore.getAllMembers()
        if (trimmed.isEmpty()) {
            return allMembers.map { m ->
                MemberSearchHit(
                    member = m,
                    relationFromReference = referenceMemberId?.let { refId ->
                        inferenceEngine.inferRelation(refId, m.id, language)
                    },
                    matchedByRelationTerm = false
                )
            }
        }

        val nameMatchedIds = graphStore.searchMembersByNameOrNickname(trimmed).map { it.id }.toSet()
        val hits = mutableListOf<MemberSearchHit>()

        for (member in allMembers) {
            val inferred = referenceMemberId?.let { refId ->
                inferenceEngine.inferRelation(refId, member.id, language)
            }
            val matchesRelation = inferred != null && (
                inferred.label.lowercase().contains(trimmed) ||
                    inferred.hinglishLabel.lowercase().contains(trimmed) ||
                    inferred.englishLabel.lowercase().contains(trimmed)
                )
            if (nameMatchedIds.contains(member.id) || matchesRelation) {
                hits.add(
                    MemberSearchHit(
                        member = member,
                        relationFromReference = inferred,
                        matchedByRelationTerm = matchesRelation && !nameMatchedIds.contains(member.id)
                    )
                )
            }
        }
        return hits.sortedWith(
            compareBy<MemberSearchHit> { !it.matchedByRelationTerm }
                .thenBy { it.relationFromReference?.hopCount?.let { h -> if (h < 0) 999 else h } ?: 999 }
                .thenBy { it.member.fullName.lowercase() }
        )
    }

    fun getProfileDetail(
        memberId: String,
        anchorId: String?,
        language: LanguageMode
    ): ProfileDetailPresentation? {
        val member = graphStore.getMember(memberId) ?: return null
        val directEdges = graphStore.getNeighbors(memberId)
        val directItems = directEdges.mapNotNull { edge ->
            val other = graphStore.getMember(edge.toMemberId) ?: return@mapNotNull null
            val inferred = inferenceEngine.inferRelation(memberId, other.id, language)
            val rawType = when (edge.relationType) {
                PrimitiveRelationType.CHILD_OF -> "Parent"
                PrimitiveRelationType.PARENT_OF -> "Child"
                PrimitiveRelationType.SPOUSE_OF -> "Spouse"
                PrimitiveRelationType.SIBLING_OF -> "Sibling"
                PrimitiveRelationType.CUSTOM ->
                    graphStore.getCustomRelation(edge.customRelationId)?.hinglishLabel ?: "Custom"
            }
            DirectConnectionItem(
                edge = edge,
                relatedMember = other,
                relationLabel = inferred.label,
                rawTypeLabel = rawType
            )
        }

        val extended = graphStore.getAllMembers()
            .filter { it.id != memberId }
            .map { other -> inferenceEngine.inferRelation(memberId, other.id, language) }
            .filter { it.hopCount >= 2 }
            .sortedBy { it.hopCount }

        return ProfileDetailPresentation(
            member = member,
            relationFromAnchor = anchorId?.let { inferenceEngine.inferRelation(it, memberId, language) },
            directRelations = directItems,
            extendedInferredRelations = extended
        )
    }

    fun getDictionary(): List<KinshipDictionaryEntry> =
        inferenceEngine.getBuiltInDictionary(graphStore.getCustomRelations())

    fun getCustomRelations(): List<CustomRelationDef> = graphStore.getCustomRelations()

    fun getAllMembers(): List<MemberProfile> = graphStore.getAllMembers()

    /**
     * Delegates density-independent dp tree layout, union hubs, and collapsible
     * branches to [TreeLayoutEngine].
     */
    fun buildTreePresentation(
        anchorId: String?,
        selectedId: String?,
        language: LanguageMode,
        collapsedBranchKeys: Set<String> = emptySet()
    ): TreePresentation = treeLayoutEngine.buildPresentation(
        anchorId = anchorId,
        selectedId = selectedId,
        language = language,
        requestedCollapsedKeys = collapsedBranchKeys
    )

    suspend fun exportToJson(anchorMemberId: String?): String {
        val snapshot = GraphSnapshot(
            members = graphStore.getAllMembers(),
            edges = graphStore.getAllEdges(),
            customRelations = graphStore.getCustomRelations()
        )
        return jsonSerializer.serialize(snapshot, anchorMemberId)
    }

    suspend fun importFromJson(json: String): DeserializedFamilyBundle {
        val bundle = jsonSerializer.deserialize(json)
        repository.replaceEntireSnapshot(bundle.snapshot)
        val anchor = bundle.anchorMemberId?.takeIf { id ->
            bundle.snapshot.members.any { it.id == id }
        } ?: bundle.snapshot.members.firstOrNull()?.id
        preferences.setAnchorMemberId(anchor)
        return bundle
    }

    suspend fun seedSampleExtendedFamily() {
        val now = System.currentTimeMillis()
        val dada = MemberProfile("m_dada", "Harbans Lal Sharma", "Bauji", Gender.MALE, "1945-03-14", "Jaipur", "+91 98290 11101", "", "Patriarch", null, now, now)
        val dadi = MemberProfile("m_dadi", "Kamla Devi Sharma", "Amma", Gender.FEMALE, "1949-07-22", "Jaipur", "", "", "", null, now, now)
        val papa = MemberProfile("m_papa", "Rajesh Sharma", "Raju", Gender.MALE, "1972-05-10", "Delhi", "+91 98110 22202", "", "", null, now, now)
        val mummy = MemberProfile("m_mummy", "Sunita Sharma", "Suni", Gender.FEMALE, "1975-11-03", "Delhi", "+91 98110 22203", "", "", null, now, now)
        val taya = MemberProfile("m_taya", "Mahesh Sharma", "Bade Papa", Gender.MALE, "1968-01-19", "Jaipur", "+91 98290 33304", "", "", null, now, now)
        val tayi = MemberProfile("m_tayi", "Kavita Sharma", "Badi Maa", Gender.FEMALE, "1971-04-12", "Jaipur", "", "", "", null, now, now)
        val chacha = MemberProfile("m_chacha", "Suresh Sharma", "Chachu", Gender.MALE, "1978-08-25", "Pune", "+91 98220 44405", "", "", null, now, now)
        val chachi = MemberProfile("m_chachi", "Meera Sharma", "Meeru", Gender.FEMALE, "1981-02-18", "Pune", "", "", "", null, now, now)
        val bua = MemberProfile("m_bua", "Rekha Verma", "Bua Ji", Gender.FEMALE, "1974-09-08", "Chandigarh", "", "", "", null, now, now)
        val fufa = MemberProfile("m_fufa", "Anil Verma", "Fufa Ji", Gender.MALE, "1971-12-01", "Chandigarh", "", "", "", null, now, now)

        val me = MemberProfile("m_me", "Aarav Sharma", "Aaru", Gender.MALE, "1997-06-15", "Bengaluru", "+91 99001 55506", "aarav@example.com", "Family tree anchor", null, now, now)
        val wife = MemberProfile("m_wife", "Neha Kapoor Sharma", "Nehu", Gender.FEMALE, "1998-09-20", "Bengaluru", "+91 99001 55507", "", "", null, now, now)
        val brother = MemberProfile("m_brother", "Rohan Sharma", "Chiku", Gender.MALE, "2000-04-02", "Mumbai", "+91 98200 66608", "", "", null, now, now)
        val bhabhi = MemberProfile("m_bhabhi", "Priya Joshi Sharma", "Pihu", Gender.FEMALE, "2001-01-29", "Mumbai", "", "", "", null, now, now)
        val sister = MemberProfile("m_sister", "Ananya Sharma", "Anu", Gender.FEMALE, "1995-02-11", "Gurugram", "", "", "", null, now, now)
        val jija = MemberProfile("m_jija", "Vikram Malhotra", "Vicky", Gender.MALE, "1993-10-14", "Gurugram", "", "", "", null, now, now)

        val members = listOf(dada, dadi, papa, mummy, taya, tayi, chacha, chachi, bua, fufa, me, wife, brother, bhabhi, sister, jija)
        val pairs = mutableListOf<KinEdge>()
        fun link(from: String, to: String, type: PrimitiveRelationType) {
            pairs.add(KinEdge(UUID.randomUUID().toString(), from, to, type))
            pairs.add(KinEdge(UUID.randomUUID().toString(), to, from, FamilyGraphStore.inverseOf(type)))
        }

        link(dada.id, dadi.id, PrimitiveRelationType.SPOUSE_OF)
        link(taya.id, tayi.id, PrimitiveRelationType.SPOUSE_OF)
        link(papa.id, mummy.id, PrimitiveRelationType.SPOUSE_OF)
        link(chacha.id, chachi.id, PrimitiveRelationType.SPOUSE_OF)
        link(bua.id, fufa.id, PrimitiveRelationType.SPOUSE_OF)
        link(me.id, wife.id, PrimitiveRelationType.SPOUSE_OF)
        link(brother.id, bhabhi.id, PrimitiveRelationType.SPOUSE_OF)
        link(sister.id, jija.id, PrimitiveRelationType.SPOUSE_OF)

        listOf(taya.id, papa.id, bua.id, chacha.id).forEach { childId ->
            link(dada.id, childId, PrimitiveRelationType.PARENT_OF)
            link(dadi.id, childId, PrimitiveRelationType.PARENT_OF)
        }
        listOf(sister.id, me.id, brother.id).forEach { childId ->
            link(papa.id, childId, PrimitiveRelationType.PARENT_OF)
            link(mummy.id, childId, PrimitiveRelationType.PARENT_OF)
        }

        repository.replaceEntireSnapshot(GraphSnapshot(members, pairs, emptyList()))
        preferences.setAnchorMemberId(me.id)
    }
}
