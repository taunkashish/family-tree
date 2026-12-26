package com.example.service

import com.example.data.graph.FamilyGraphStore
import com.example.domain.model.CustomRelationDef
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import java.util.ArrayDeque

enum class AgeRelation {
    ELDER,
    YOUNGER,
    UNKNOWN
}

enum class KinStepKind {
    PARENT,
    CHILD,
    SPOUSE,
    SIBLING,
    CUSTOM
}

data class KinStep(
    val fromId: String,
    val toId: String,
    val kind: KinStepKind,
    val customRelationId: String? = null,
    val elderOrderHint: ElderOrderHint = ElderOrderHint.UNKNOWN
)

data class InferredRelationResult(
    val fromMemberId: String,
    val toMemberId: String,
    val label: String,
    val hinglishLabel: String,
    val englishLabel: String,
    val hopCount: Int,
    val generationDelta: Int,
    val isDirect: Boolean,
    val pathMemberIds: List<String>,
    val pathEdgeDescriptions: List<String>,
    val ageAmbiguous: Boolean = false
)

data class RelationDistanceResult(
    val connected: Boolean,
    val hopCount: Int,
    val generationDelta: Int,
    val pathMemberIds: List<String>
)

data class ProfileComparisonResult(
    val memberA: MemberProfile,
    val memberB: MemberProfile,
    val relationAIsOfB: InferredRelationResult,
    val relationBIsOfA: InferredRelationResult,
    val distance: RelationDistanceResult,
    val ageDifferenceYears: Int?
)

data class KinshipDictionaryEntry(
    val hinglish: String,
    val english: String,
    val category: String,
    val meaning: String,
    val isCustom: Boolean = false
)

class KinshipInferenceEngine(private val graphStore: FamilyGraphStore) {

    fun inferRelation(
        fromMemberId: String,
        toMemberId: String,
        language: LanguageMode
    ): InferredRelationResult {
        if (fromMemberId == toMemberId) {
            val selfHinglish = "Aap (Self)"
            val selfEnglish = "Self"
            return InferredRelationResult(
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                label = if (language == LanguageMode.HINGLISH) selfHinglish else selfEnglish,
                hinglishLabel = selfHinglish,
                englishLabel = selfEnglish,
                hopCount = 0,
                generationDelta = 0,
                isDirect = true,
                pathMemberIds = listOf(fromMemberId),
                pathEdgeDescriptions = emptyList()
            )
        }

        val steps = findShortestKinPath(fromMemberId, toMemberId)
        if (steps == null) {
            return InferredRelationResult(
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                label = if (language == LanguageMode.HINGLISH) "Door ka Rishta / Unlinked" else "Not Connected",
                hinglishLabel = "Unlinked",
                englishLabel = "Not Connected",
                hopCount = -1,
                generationDelta = 0,
                isDirect = false,
                pathMemberIds = emptyList(),
                pathEdgeDescriptions = emptyList()
            )
        }

        val pathIds = mutableListOf(fromMemberId)
        steps.forEach { pathIds.add(it.toId) }

        val genDelta = steps.sumOf {
            when (it.kind) {
                KinStepKind.PARENT -> 1
                KinStepKind.CHILD -> -1
                else -> 0
            }
        }

        val resolved = resolveStepsToLabels(steps)
        val descriptions = steps.map { step ->
            val fromName = graphStore.getMember(step.fromId)?.fullName ?: "?"
            val toName = graphStore.getMember(step.toId)?.fullName ?: "?"
            val kindName = when (step.kind) {
                KinStepKind.PARENT -> "Parent"
                KinStepKind.CHILD -> "Child"
                KinStepKind.SPOUSE -> "Spouse"
                KinStepKind.SIBLING -> "Sibling"
                KinStepKind.CUSTOM -> graphStore.getCustomRelation(step.customRelationId)?.hinglishLabel ?: "Custom"
            }
            "$fromName -> $toName ($kindName)"
        }

        return InferredRelationResult(
            fromMemberId = fromMemberId,
            toMemberId = toMemberId,
            label = if (language == LanguageMode.HINGLISH) resolved.hinglish else resolved.english,
            hinglishLabel = resolved.hinglish,
            englishLabel = resolved.english,
            hopCount = steps.size,
            generationDelta = genDelta,
            isDirect = steps.size == 1,
            pathMemberIds = pathIds,
            pathEdgeDescriptions = descriptions,
            ageAmbiguous = resolved.ageAmbiguous
        )
    }

    fun getRelationDistance(fromMemberId: String, toMemberId: String): RelationDistanceResult {
        if (fromMemberId == toMemberId) {
            return RelationDistanceResult(true, 0, 0, listOf(fromMemberId))
        }
        val steps = findShortestKinPath(fromMemberId, toMemberId)
            ?: return RelationDistanceResult(false, -1, 0, emptyList())
        val pathIds = mutableListOf(fromMemberId)
        steps.forEach { pathIds.add(it.toId) }
        val genDelta = steps.sumOf {
            when (it.kind) {
                KinStepKind.PARENT -> 1
                KinStepKind.CHILD -> -1
                else -> 0
            }
        }
        return RelationDistanceResult(true, steps.size, genDelta, pathIds)
    }

    fun compareProfiles(
        memberAId: String,
        memberBId: String,
        language: LanguageMode
    ): ProfileComparisonResult? {
        val memberA = graphStore.getMember(memberAId) ?: return null
        val memberB = graphStore.getMember(memberBId) ?: return null
        // B's relation from A's perspective = "B is A's <relation>"
        val bIsOfA = inferRelation(fromMemberId = memberAId, toMemberId = memberBId, language = language)
        // A's relation from B's perspective = "A is B's <relation>"
        val aIsOfB = inferRelation(fromMemberId = memberBId, toMemberId = memberAId, language = language)
        val distance = getRelationDistance(memberAId, memberBId)
        val ageA = extractBirthYear(memberA.birthDate)
        val ageB = extractBirthYear(memberB.birthDate)
        val ageDiff = if (ageA != null && ageB != null) kotlin.math.abs(ageA - ageB) else null

        return ProfileComparisonResult(
            memberA = memberA,
            memberB = memberB,
            relationAIsOfB = aIsOfB,
            relationBIsOfA = bIsOfA,
            distance = distance,
            ageDifferenceYears = ageDiff
        )
    }

    /**
     * BFS over normalized primitive transitions:
     * - Direct edges (CHILD_OF -> PARENT step, PARENT_OF -> CHILD step, SPOUSE_OF -> SPOUSE, SIBLING_OF -> SIBLING, CUSTOM)
     * - Implicit shared-parent sibling transition (A -> CHILD_OF -> P -> PARENT_OF -> B) treated as 1 SIBLING hop
     */
    private fun findShortestKinPath(startId: String, targetId: String): List<KinStep>? {
        if (graphStore.getMember(startId) == null || graphStore.getMember(targetId) == null) return null

        val queue = ArrayDeque<String>()
        val visited = HashSet<String>()
        val parentStep = HashMap<String, KinStep>()

        queue.add(startId)
        visited.add(startId)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current == targetId) {
                val path = mutableListOf<KinStep>()
                var cursor = targetId
                while (cursor != startId) {
                    val step = parentStep[cursor] ?: break
                    path.add(step)
                    cursor = step.fromId
                }
                path.reverse()
                return path
            }

            val transitions = expandTransitions(current)
            for (step in transitions) {
                if (visited.add(step.toId)) {
                    parentStep[step.toId] = step
                    queue.add(step.toId)
                }
            }
        }
        return null
    }

    private fun expandTransitions(memberId: String): List<KinStep> {
        val directEdges = graphStore.getNeighbors(memberId)
        val steps = mutableListOf<KinStep>()
        val directSiblingIds = HashSet<String>()

        for (edge in directEdges) {
            val kind = when (edge.relationType) {
                PrimitiveRelationType.CHILD_OF -> KinStepKind.PARENT // edge: memberId is CHILD_OF toId => toId is PARENT
                PrimitiveRelationType.PARENT_OF -> KinStepKind.CHILD // edge: memberId is PARENT_OF toId => toId is CHILD
                PrimitiveRelationType.SPOUSE_OF -> KinStepKind.SPOUSE
                PrimitiveRelationType.SIBLING_OF -> {
                    directSiblingIds.add(edge.toMemberId)
                    KinStepKind.SIBLING
                }
                PrimitiveRelationType.CUSTOM -> KinStepKind.CUSTOM
            }
            steps.add(
                KinStep(
                    fromId = memberId,
                    toId = edge.toMemberId,
                    kind = kind,
                    customRelationId = edge.customRelationId,
                    elderOrderHint = edge.elderOrderHint
                )
            )
        }

        // Implicit siblings via shared parents
        for (parentEdge in directEdges.filter { it.relationType == PrimitiveRelationType.CHILD_OF }) {
            val parentId = parentEdge.toMemberId
            for (siblingEdge in graphStore.getNeighbors(parentId)) {
                if (siblingEdge.relationType == PrimitiveRelationType.PARENT_OF &&
                    siblingEdge.toMemberId != memberId &&
                    !directSiblingIds.contains(siblingEdge.toMemberId)
                ) {
                    directSiblingIds.add(siblingEdge.toMemberId)
                    steps.add(
                        KinStep(
                            fromId = memberId,
                            toId = siblingEdge.toMemberId,
                            kind = KinStepKind.SIBLING
                        )
                    )
                }
            }
        }

        // Order deterministic priority: direct primitive blood/spouse first, custom last
        return steps.sortedBy {
            when (it.kind) {
                KinStepKind.SPOUSE -> 0
                KinStepKind.PARENT -> 1
                KinStepKind.CHILD -> 2
                KinStepKind.SIBLING -> 3
                KinStepKind.CUSTOM -> 4
            }
        }
    }

    private data class LabelPair(
        val hinglish: String,
        val english: String,
        val ageAmbiguous: Boolean = false
    )

    private fun resolveStepsToLabels(steps: List<KinStep>): LabelPair {
        val target = graphStore.getMember(steps.last().toId)
        val targetGender = target?.gender ?: Gender.OTHER
        val signature = steps.map { it.kind }

        // Handle any custom step explicitly
        if (steps.size == 1 && steps[0].kind == KinStepKind.CUSTOM) {
            val def = graphStore.getCustomRelation(steps[0].customRelationId)
            if (def != null) {
                val hinglish = when (targetGender) {
                    Gender.MALE -> def.maleVariantHinglish.ifBlank { def.hinglishLabel }
                    Gender.FEMALE -> def.femaleVariantHinglish.ifBlank { def.hinglishLabel }
                    Gender.OTHER -> def.hinglishLabel
                }
                return LabelPair(hinglish, def.englishLabel)
            }
        }

        return when (signature) {
            // 1 Hop: Primitives
            listOf(KinStepKind.PARENT) -> when (targetGender) {
                Gender.MALE -> LabelPair("Papa / Father", "Father")
                Gender.FEMALE -> LabelPair("Mummy / Mother", "Mother")
                Gender.OTHER -> LabelPair("Parent", "Parent")
            }

            listOf(KinStepKind.CHILD) -> when (targetGender) {
                Gender.MALE -> LabelPair("Beta", "Son")
                Gender.FEMALE -> LabelPair("Beti", "Daughter")
                Gender.OTHER -> LabelPair("Child", "Child")
            }

            listOf(KinStepKind.SPOUSE) -> when (targetGender) {
                Gender.MALE -> LabelPair("Pati / Husband", "Husband")
                Gender.FEMALE -> LabelPair("Patni / Wife", "Wife")
                Gender.OTHER -> LabelPair("Spouse", "Spouse")
            }

            listOf(KinStepKind.SIBLING) -> {
                val ref = graphStore.getMember(steps[0].fromId)
                val age = compareRelativeAge(target, ref, steps[0].elderOrderHint)
                when (targetGender) {
                    Gender.MALE -> when (age) {
                        AgeRelation.ELDER -> LabelPair("Bada Bhai", "Elder Brother")
                        AgeRelation.YOUNGER -> LabelPair("Chhota Bhai", "Younger Brother")
                        AgeRelation.UNKNOWN -> LabelPair("Bhai", "Brother", ageAmbiguous = true)
                    }
                    Gender.FEMALE -> when (age) {
                        AgeRelation.ELDER -> LabelPair("Didi / Badi Behan", "Elder Sister")
                        AgeRelation.YOUNGER -> LabelPair("Chhoti Behan", "Younger Sister")
                        AgeRelation.UNKNOWN -> LabelPair("Behan", "Sister", ageAmbiguous = true)
                    }
                    Gender.OTHER -> LabelPair("Sibling", "Sibling")
                }
            }

            // 2 Hops: Grandparents & Grandchildren
            listOf(KinStepKind.PARENT, KinStepKind.PARENT) -> {
                val parent = graphStore.getMember(steps[0].toId)
                when (parent?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Dada", "Paternal Grandfather")
                        Gender.FEMALE -> LabelPair("Dadi", "Paternal Grandmother")
                        Gender.OTHER -> LabelPair("Dada / Dadi", "Paternal Grandparent")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Nana", "Maternal Grandfather")
                        Gender.FEMALE -> LabelPair("Nani", "Maternal Grandmother")
                        Gender.OTHER -> LabelPair("Nana / Nani", "Maternal Grandparent")
                    }
                    else -> LabelPair("Grandparent", "Grandparent")
                }
            }

            listOf(KinStepKind.CHILD, KinStepKind.CHILD) -> {
                val child = graphStore.getMember(steps[0].toId)
                when (child?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Pota", "Grandson (Son's side)")
                        Gender.FEMALE -> LabelPair("Poti", "Granddaughter (Son's side)")
                        Gender.OTHER -> LabelPair("Pota / Poti", "Grandchild")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Nati / Dhevta", "Grandson (Daughter's side)")
                        Gender.FEMALE -> LabelPair("Natin / Dhevti", "Granddaughter (Daughter's side)")
                        Gender.OTHER -> LabelPair("Nati / Natin", "Grandchild")
                    }
                    else -> LabelPair("Grandchild", "Grandchild")
                }
            }

            // 2 Hops: Paternal & Maternal Uncles / Aunts (Chacha, Taya, Bua, Mama, Masi)
            listOf(KinStepKind.PARENT, KinStepKind.SIBLING) -> {
                val parent = graphStore.getMember(steps[0].toId)
                val age = compareRelativeAge(target, parent, steps[1].elderOrderHint)
                when (parent?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> when (age) {
                            AgeRelation.ELDER -> LabelPair("Taya", "Paternal Elder Uncle")
                            AgeRelation.YOUNGER -> LabelPair("Chacha", "Paternal Younger Uncle")
                            AgeRelation.UNKNOWN -> LabelPair("Chacha / Taya", "Paternal Uncle", ageAmbiguous = true)
                        }
                        Gender.FEMALE -> LabelPair("Bua", "Paternal Aunt")
                        Gender.OTHER -> LabelPair("Chacha / Bua", "Paternal Aunt/Uncle")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Mama", "Maternal Uncle")
                        Gender.FEMALE -> LabelPair("Masi", "Maternal Aunt")
                        Gender.OTHER -> LabelPair("Mama / Masi", "Maternal Aunt/Uncle")
                    }
                    else -> LabelPair("Uncle / Aunt", "Uncle / Aunt")
                }
            }

            // 2 Hops: Nephews & Nieces
            listOf(KinStepKind.SIBLING, KinStepKind.CHILD) -> {
                val sibling = graphStore.getMember(steps[0].toId)
                when (sibling?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Bhatija", "Nephew (Brother's Son)")
                        Gender.FEMALE -> LabelPair("Bhatiji", "Niece (Brother's Daughter)")
                        Gender.OTHER -> LabelPair("Bhatija / Bhatiji", "Nephew / Niece")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Bhanja", "Nephew (Sister's Son)")
                        Gender.FEMALE -> LabelPair("Bhanji", "Niece (Sister's Daughter)")
                        Gender.OTHER -> LabelPair("Bhanja / Bhanji", "Nephew / Niece")
                    }
                    else -> LabelPair("Nephew / Niece", "Nephew / Niece")
                }
            }

            // 2 Hops: Sibling's Spouse (Bhabhi, Jija G)
            listOf(KinStepKind.SIBLING, KinStepKind.SPOUSE) -> {
                val sibling = graphStore.getMember(steps[0].toId)
                when (sibling?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.FEMALE -> LabelPair("Bhabhi", "Sister-in-law (Brother's Wife)")
                        else -> LabelPair("Brother's Spouse", "Sibling's Spouse")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Jija G", "Brother-in-law (Sister's Husband)")
                        else -> LabelPair("Sister's Spouse", "Sibling's Spouse")
                    }
                    else -> LabelPair("In-law", "Sibling-in-law")
                }
            }

            // 2 Hops: Spouse's Sibling (Sala, Saali, Devar, Jeth, Nanad)
            listOf(KinStepKind.SPOUSE, KinStepKind.SIBLING) -> {
                val spouse = graphStore.getMember(steps[0].toId)
                val age = compareRelativeAge(target, spouse, steps[1].elderOrderHint)
                when (spouse?.gender) {
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Sala", "Brother-in-law (Wife's Brother)")
                        Gender.FEMALE -> LabelPair("Saali", "Sister-in-law (Wife's Sister)")
                        Gender.OTHER -> LabelPair("Sala / Saali", "Spouse's Sibling")
                    }
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> when (age) {
                            AgeRelation.ELDER -> LabelPair("Jeth", "Brother-in-law (Husband's Elder Brother)")
                            AgeRelation.YOUNGER -> LabelPair("Devar", "Brother-in-law (Husband's Younger Brother)")
                            AgeRelation.UNKNOWN -> LabelPair("Devar / Jeth", "Brother-in-law", ageAmbiguous = true)
                        }
                        Gender.FEMALE -> LabelPair("Nanad", "Sister-in-law (Husband's Sister)")
                        Gender.OTHER -> LabelPair("Devar / Nanad", "Spouse's Sibling")
                    }
                    else -> LabelPair("Sibling-in-law", "Sibling-in-law")
                }
            }

            // 2 Hops: Parents-in-law (Sasur, Saas)
            listOf(KinStepKind.SPOUSE, KinStepKind.PARENT) -> when (targetGender) {
                Gender.MALE -> LabelPair("Sasur", "Father-in-law")
                Gender.FEMALE -> LabelPair("Saas", "Mother-in-law")
                Gender.OTHER -> LabelPair("Parent-in-law", "Parent-in-law")
            }

            // 2 Hops: Children-in-law (Damad, Bahu)
            listOf(KinStepKind.CHILD, KinStepKind.SPOUSE) -> when (targetGender) {
                Gender.MALE -> LabelPair("Damad", "Son-in-law")
                Gender.FEMALE -> LabelPair("Bahu", "Daughter-in-law")
                Gender.OTHER -> LabelPair("Child-in-law", "Child-in-law")
            }

            // 3 Hops: Aunt/Uncle's Spouse (Chachi, Tayi, Fufa G, Mami, Masad)
            listOf(KinStepKind.PARENT, KinStepKind.SIBLING, KinStepKind.SPOUSE) -> {
                val parent = graphStore.getMember(steps[0].toId)
                val uncleAunt = graphStore.getMember(steps[1].toId)
                val age = compareRelativeAge(uncleAunt, parent, steps[1].elderOrderHint)
                when (parent?.gender) {
                    Gender.MALE -> when (uncleAunt?.gender) {
                        Gender.MALE -> when (age) {
                            AgeRelation.ELDER -> LabelPair("Tayi", "Paternal Elder Aunt (Taya's Wife)")
                            AgeRelation.YOUNGER -> LabelPair("Chachi", "Paternal Younger Aunt (Chacha's Wife)")
                            AgeRelation.UNKNOWN -> LabelPair("Chachi / Tayi", "Paternal Aunt", ageAmbiguous = true)
                        }
                        Gender.FEMALE -> LabelPair("Fufa G", "Paternal Uncle (Bua's Husband)")
                        else -> LabelPair("Uncle / Aunt", "Uncle / Aunt")
                    }
                    Gender.FEMALE -> when (uncleAunt?.gender) {
                        Gender.MALE -> LabelPair("Mami", "Maternal Aunt (Mama's Wife)")
                        Gender.FEMALE -> LabelPair("Masad", "Maternal Uncle (Masi's Husband)")
                        else -> LabelPair("Uncle / Aunt", "Uncle / Aunt")
                    }
                    else -> LabelPair("Uncle / Aunt", "Uncle / Aunt")
                }
            }

            // 3 Hops: Cousins
            listOf(KinStepKind.PARENT, KinStepKind.SIBLING, KinStepKind.CHILD) -> {
                val parent = graphStore.getMember(steps[0].toId)
                val uncleAunt = graphStore.getMember(steps[1].toId)
                val isSisterOrBrother = when (targetGender) {
                    Gender.MALE -> "Bhai" to "Cousin Brother"
                    Gender.FEMALE -> "Behan" to "Cousin Sister"
                    Gender.OTHER -> "Cousin" to "Cousin"
                }
                val prefix = when (parent?.gender) {
                    Gender.MALE -> when (uncleAunt?.gender) {
                        Gender.MALE -> when (compareRelativeAge(uncleAunt, parent, steps[1].elderOrderHint)) {
                            AgeRelation.ELDER -> "Tayara"
                            AgeRelation.YOUNGER -> "Chachera"
                            AgeRelation.UNKNOWN -> "Chachera"
                        }
                        Gender.FEMALE -> "Fufera"
                        else -> "Cousin"
                    }
                    Gender.FEMALE -> when (uncleAunt?.gender) {
                        Gender.MALE -> "Mamera"
                        Gender.FEMALE -> "Mausera"
                        else -> "Cousin"
                    }
                    else -> "Cousin"
                }
                LabelPair("$prefix ${isSisterOrBrother.first}", isSisterOrBrother.second)
            }

            // 3 Hops: Spouse's Sibling's Spouse (Devrani, Jethani, Nandoi, Salhaj, Sadhu)
            listOf(KinStepKind.SPOUSE, KinStepKind.SIBLING, KinStepKind.SPOUSE) -> {
                val spouse = graphStore.getMember(steps[0].toId)
                val spouseSibling = graphStore.getMember(steps[1].toId)
                val age = compareRelativeAge(spouseSibling, spouse, steps[1].elderOrderHint)
                when (spouse?.gender) {
                    Gender.MALE -> when (spouseSibling?.gender) {
                        Gender.MALE -> when (age) {
                            AgeRelation.ELDER -> LabelPair("Jethani", "Co-Sister-in-law (Jeth's Wife)")
                            AgeRelation.YOUNGER -> LabelPair("Devrani", "Co-Sister-in-law (Devar's Wife)")
                            AgeRelation.UNKNOWN -> LabelPair("Devrani / Jethani", "Co-Sister-in-law", ageAmbiguous = true)
                        }
                        Gender.FEMALE -> LabelPair("Nandoi", "Brother-in-law (Nanad's Husband)")
                        else -> LabelPair("In-law", "In-law")
                    }
                    Gender.FEMALE -> when (spouseSibling?.gender) {
                        Gender.MALE -> LabelPair("Salhaj", "Sister-in-law (Sala's Wife)")
                        Gender.FEMALE -> LabelPair("Sadhu", "Co-Brother-in-law (Saali's Husband)")
                        else -> LabelPair("In-law", "In-law")
                    }
                    else -> LabelPair("In-law", "In-law")
                }
            }

            // 3 Hops: Spouse's Aunt/Uncle (Chacha Sasur, Taya Sasur, Bua Saas, Mama Sasur, Masi Saas)
            listOf(KinStepKind.SPOUSE, KinStepKind.PARENT, KinStepKind.SIBLING) -> {
                val parentInLaw = graphStore.getMember(steps[1].toId)
                val age = compareRelativeAge(target, parentInLaw, steps[2].elderOrderHint)
                when (parentInLaw?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> when (age) {
                            AgeRelation.ELDER -> LabelPair("Taya Sasur", "Elder Uncle-in-law")
                            AgeRelation.YOUNGER -> LabelPair("Chacha Sasur", "Younger Uncle-in-law")
                            AgeRelation.UNKNOWN -> LabelPair("Chacha / Taya Sasur", "Uncle-in-law", ageAmbiguous = true)
                        }
                        Gender.FEMALE -> LabelPair("Bua Saas", "Paternal Aunt-in-law")
                        Gender.OTHER -> LabelPair("In-law Uncle/Aunt", "In-law Uncle/Aunt")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Mama Sasur", "Maternal Uncle-in-law")
                        Gender.FEMALE -> LabelPair("Masi Saas", "Maternal Aunt-in-law")
                        Gender.OTHER -> LabelPair("In-law Uncle/Aunt", "In-law Uncle/Aunt")
                    }
                    else -> LabelPair("Uncle / Aunt-in-law", "Uncle / Aunt-in-law")
                }
            }

            // 4 Hops: Spouse's Aunt/Uncle's Spouse (Chachi Saas, Tayi Saas, Fufa Sasur, Mami Saas, Masad Sasur)
            listOf(KinStepKind.SPOUSE, KinStepKind.PARENT, KinStepKind.SIBLING, KinStepKind.SPOUSE) -> {
                val parentInLaw = graphStore.getMember(steps[1].toId)
                val uncleAuntInLaw = graphStore.getMember(steps[2].toId)
                val age = compareRelativeAge(uncleAuntInLaw, parentInLaw, steps[2].elderOrderHint)
                when (parentInLaw?.gender) {
                    Gender.MALE -> when (uncleAuntInLaw?.gender) {
                        Gender.MALE -> when (age) {
                            AgeRelation.ELDER -> LabelPair("Tayi Saas", "Elder Aunt-in-law (Taya Sasur's Wife)")
                            AgeRelation.YOUNGER -> LabelPair("Chachi Saas", "Younger Aunt-in-law (Chacha Sasur's Wife)")
                            AgeRelation.UNKNOWN -> LabelPair("Chachi / Tayi Saas", "Aunt-in-law", ageAmbiguous = true)
                        }
                        Gender.FEMALE -> LabelPair("Fufa Sasur", "Uncle-in-law (Bua Saas's Husband)")
                        else -> LabelPair("In-law", "In-law")
                    }
                    Gender.FEMALE -> when (uncleAuntInLaw?.gender) {
                        Gender.MALE -> LabelPair("Mami Saas", "Maternal Aunt-in-law (Mama Sasur's Wife)")
                        Gender.FEMALE -> LabelPair("Masad Sasur", "Maternal Uncle-in-law (Masi Saas's Husband)")
                        else -> LabelPair("In-law", "In-law")
                    }
                    else -> LabelPair("In-law", "In-law")
                }
            }

            // 3 Hops: Co-in-laws (Samdhi / Samdhan)
            listOf(KinStepKind.CHILD, KinStepKind.SPOUSE, KinStepKind.PARENT) -> when (targetGender) {
                Gender.MALE -> LabelPair("Samdhi", "Child's Father-in-law")
                Gender.FEMALE -> LabelPair("Samdhan", "Child's Mother-in-law")
                Gender.OTHER -> LabelPair("Samdhi / Samdhan", "Co-in-law")
            }

            // 3 Hops: Grandparents-in-law
            listOf(KinStepKind.SPOUSE, KinStepKind.PARENT, KinStepKind.PARENT) -> {
                val parentInLaw = graphStore.getMember(steps[1].toId)
                when (parentInLaw?.gender) {
                    Gender.MALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Dada Sasur", "Grandfather-in-law")
                        Gender.FEMALE -> LabelPair("Dadi Saas", "Grandmother-in-law")
                        Gender.OTHER -> LabelPair("Grandparent-in-law", "Grandparent-in-law")
                    }
                    Gender.FEMALE -> when (targetGender) {
                        Gender.MALE -> LabelPair("Nana Sasur", "Maternal Grandfather-in-law")
                        Gender.FEMALE -> LabelPair("Nani Saas", "Maternal Grandmother-in-law")
                        Gender.OTHER -> LabelPair("Grandparent-in-law", "Grandparent-in-law")
                    }
                    else -> LabelPair("Grandparent-in-law", "Grandparent-in-law")
                }
            }

            // Generic readable chain fallback for deeper or mixed paths
            else -> buildFallbackChainLabel(steps)
        }
    }

    private fun buildFallbackChainLabel(steps: List<KinStep>): LabelPair {
        val partsHinglish = mutableListOf<String>()
        val partsEnglish = mutableListOf<String>()
        var i = 0
        while (i < steps.size) {
            // Try collapsing any 2-step sub-pair at the tail or head for readability
            if (i + 1 < steps.size) {
                val pair = steps.subList(i, i + 2)
                val pairResolved = when (pair.map { it.kind }) {
                    listOf(KinStepKind.PARENT, KinStepKind.SIBLING),
                    listOf(KinStepKind.SIBLING, KinStepKind.SPOUSE),
                    listOf(KinStepKind.SPOUSE, KinStepKind.SIBLING),
                    listOf(KinStepKind.SPOUSE, KinStepKind.PARENT),
                    listOf(KinStepKind.CHILD, KinStepKind.SPOUSE),
                    listOf(KinStepKind.SIBLING, KinStepKind.CHILD) -> resolveStepsToLabels(pair)
                    else -> null
                }
                if (pairResolved != null) {
                    partsHinglish.add(pairResolved.hinglish)
                    partsEnglish.add(pairResolved.english)
                    i += 2
                    continue
                }
            }
            val single = resolveStepsToLabels(listOf(steps[i]))
            partsHinglish.add(single.hinglish.substringBefore(" / "))
            partsEnglish.add(single.english)
            i++
        }
        return LabelPair(
            hinglish = partsHinglish.joinToString(" -> "),
            english = partsEnglish.joinToString("'s ")
        )
    }

    fun compareRelativeAge(
        candidate: MemberProfile?,
        reference: MemberProfile?,
        edgeHint: ElderOrderHint
    ): AgeRelation {
        val cDate = normalizeDateForCompare(candidate?.birthDate.orEmpty())
        val rDate = normalizeDateForCompare(reference?.birthDate.orEmpty())
        if (cDate != null && rDate != null && cDate != rDate) {
            // Earlier birth date => older person
            return if (cDate < rDate) AgeRelation.ELDER else AgeRelation.YOUNGER
        }
        return when (edgeHint) {
            ElderOrderHint.SOURCE_ELDER -> AgeRelation.YOUNGER // edge source was elder -> target is younger
            ElderOrderHint.TARGET_ELDER -> AgeRelation.ELDER // edge target was elder -> candidate is elder
            ElderOrderHint.UNKNOWN -> AgeRelation.UNKNOWN
        }
    }

    private fun normalizeDateForCompare(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val isoRegex = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")
        val slashDmy = Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$""")
        val yearOnly = Regex("""^(\d{4})$""")
        isoRegex.matchEntire(trimmed)?.let { m ->
            val y = m.groupValues[1]
            val mo = m.groupValues[2].padStart(2, '0')
            val d = m.groupValues[3].padStart(2, '0')
            return "$y-$mo-$d"
        }
        slashDmy.matchEntire(trimmed)?.let { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            val y = m.groupValues[3]
            return "$y-$mo-$d"
        }
        yearOnly.matchEntire(trimmed)?.let { m ->
            return "${m.groupValues[1]}-01-01"
        }
        return null
    }

    private fun extractBirthYear(raw: String): Int? {
        val normalized = normalizeDateForCompare(raw) ?: return null
        return normalized.take(4).toIntOrNull()
    }

    fun getBuiltInDictionary(customRelations: List<CustomRelationDef>): List<KinshipDictionaryEntry> {
        val builtIns = listOf(
            KinshipDictionaryEntry("Papa / Mummy", "Father / Mother", "Immediate", "Direct parents"),
            KinshipDictionaryEntry("Beta / Beti", "Son / Daughter", "Immediate", "Direct children"),
            KinshipDictionaryEntry("Pati / Patni", "Husband / Wife", "Immediate", "Spouse"),
            KinshipDictionaryEntry("Bada Bhai / Chhota Bhai", "Elder / Younger Brother", "Immediate", "Male sibling by age"),
            KinshipDictionaryEntry("Didi / Chhoti Behan", "Elder / Younger Sister", "Immediate", "Female sibling by age"),
            KinshipDictionaryEntry("Bhabhi", "Sister-in-law", "Sibling In-Laws", "Brother's wife"),
            KinshipDictionaryEntry("Jija G", "Brother-in-law", "Sibling In-Laws", "Sister's husband"),
            KinshipDictionaryEntry("Sala / Saali", "Brother / Sister-in-law", "Spouse's Family", "Wife's brother or sister"),
            KinshipDictionaryEntry("Devar / Jeth", "Younger / Elder Brother-in-law", "Spouse's Family", "Husband's younger or elder brother"),
            KinshipDictionaryEntry("Devrani / Jethani", "Co-Sister-in-law", "Spouse's Family", "Devar's or Jeth's wife"),
            KinshipDictionaryEntry("Nanad / Nandoi", "Sister-in-law & Husband", "Spouse's Family", "Husband's sister & her husband"),
            KinshipDictionaryEntry("Chacha / Chachi", "Paternal Younger Uncle & Aunt", "Paternal Extended", "Father's younger brother & wife"),
            KinshipDictionaryEntry("Taya / Tayi", "Paternal Elder Uncle & Aunt", "Paternal Extended", "Father's elder brother & wife"),
            KinshipDictionaryEntry("Bua / Fufa G", "Paternal Aunt & Uncle", "Paternal Extended", "Father's sister & her husband"),
            KinshipDictionaryEntry("Mama / Mami", "Maternal Uncle & Aunt", "Maternal Extended", "Mother's brother & his wife"),
            KinshipDictionaryEntry("Masi / Masad", "Maternal Aunt & Uncle", "Maternal Extended", "Mother's sister & her husband"),
            KinshipDictionaryEntry("Dada / Dadi", "Paternal Grandparents", "Grandparents", "Father's father & mother"),
            KinshipDictionaryEntry("Nana / Nani", "Maternal Grandparents", "Grandparents", "Mother's father & mother"),
            KinshipDictionaryEntry("Chacha Sasur / Chachi Saas", "Younger Uncle / Aunt-in-law", "Extended In-Laws", "Spouse's Chacha & Chachi"),
            KinshipDictionaryEntry("Taya Sasur / Tayi Saas", "Elder Uncle / Aunt-in-law", "Extended In-Laws", "Spouse's Taya & Tayi"),
            KinshipDictionaryEntry("Bua Saas / Fufa Sasur", "Paternal Aunt / Uncle-in-law", "Extended In-Laws", "Spouse's Bua & Fufa G"),
            KinshipDictionaryEntry("Mama Sasur / Mami Saas", "Maternal Uncle / Aunt-in-law", "Extended In-Laws", "Spouse's Mama & Mami"),
            KinshipDictionaryEntry("Sasur / Saas", "Father / Mother-in-law", "Spouse's Family", "Spouse's parents"),
            KinshipDictionaryEntry("Damad / Bahu", "Son / Daughter-in-law", "Children's Spouses", "Daughter's husband / Son's wife"),
            KinshipDictionaryEntry("Bhatija / Bhatiji", "Nephew / Niece", "Extended", "Brother's son or daughter"),
            KinshipDictionaryEntry("Bhanja / Bhanji", "Nephew / Niece", "Extended", "Sister's son or daughter")
        )
        val customs = customRelations.map {
            KinshipDictionaryEntry(
                hinglish = it.hinglishLabel,
                english = it.englishLabel,
                category = "Custom",
                meaning = "Inverse: ${it.inverseHinglishLabel} (${it.inverseEnglishLabel})",
                isCustom = true
            )
        }
        return customs + builtIns
    }
}
