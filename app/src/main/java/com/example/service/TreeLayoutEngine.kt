package com.example.service

import com.example.data.graph.FamilyGraphStore
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.max

/**
 * UI-ready tree layout computed exclusively inside the Service Layer.
 * All coordinates and dimensions are in density-independent `dp` units
 * (never raw pixels) so cards never overlap across phone/tablet densities.
 */
data class TreeNodeModel(
    val member: MemberProfile,
    val generationIndex: Int,
    val xDp: Float,
    val yDp: Float,
    val relationFromAnchor: InferredRelationResult?,
    val isAnchor: Boolean,
    val isSelected: Boolean,
    val isHighlighted: Boolean,
    val ownsBranchKey: String? = null,
    val isBranchCollapsed: Boolean = false,
    val hiddenDescendantCount: Int = 0
)

data class UnionChildBranch(
    val childMemberId: String,
    val childXDp: Float,
    val childTopYDp: Float,
    val labelOnBranch: String,
    val isHighlighted: Boolean
)

data class TreeUnionHubModel(
    val branchKey: String,
    val parentMemberIds: List<String>,
    val hubXDp: Float,
    val hubYDp: Float,
    val busYDp: Float,
    val spouseLabel: String?,
    val isSpouseHighlighted: Boolean,
    val isStemHighlighted: Boolean,
    val childBranches: List<UnionChildBranch>,
    val isCollapsed: Boolean,
    val hiddenDescendantCount: Int,
    val canCollapse: Boolean
)

data class TreeEdgeModel(
    val edgeId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val relationType: PrimitiveRelationType,
    val labelOnEdge: String,
    val isHighlighted: Boolean,
    val isSpouseLink: Boolean,
    val isSiblingLink: Boolean
)

data class TreePresentation(
    val nodes: List<TreeNodeModel>,
    val unionHubs: List<TreeUnionHubModel>,
    val extraEdges: List<TreeEdgeModel>,
    val canvasWidthDp: Float,
    val canvasHeightDp: Float,
    val contentMinXDp: Float,
    val contentMinYDp: Float,
    val contentMaxXDp: Float,
    val contentMaxYDp: Float,
    val anchorMember: MemberProfile?,
    val selectedMember: MemberProfile?,
    val selectedRelationToAnchor: InferredRelationResult?,
    val totalMemberCount: Int,
    val visibleMemberCount: Int,
    val effectiveCollapsedBranchKeys: Set<String>
) {
    companion object {
        const val CARD_WIDTH_DP = 192f
        const val CARD_HEIGHT_DP = 116f
        const val COUPLE_GAP_DP = 88f
        const val UNIT_GAP_DP = 56f
        const val ROW_STEP_DP = 246f
        const val MIN_CENTER_GAP_DP = CARD_WIDTH_DP + 36f
        const val PADDING_DP = 96f

        fun empty() = TreePresentation(
            nodes = emptyList(),
            unionHubs = emptyList(),
            extraEdges = emptyList(),
            canvasWidthDp = 800f,
            canvasHeightDp = 600f,
            contentMinXDp = 0f,
            contentMinYDp = 0f,
            contentMaxXDp = 800f,
            contentMaxYDp = 600f,
            anchorMember = null,
            selectedMember = null,
            selectedRelationToAnchor = null,
            totalMemberCount = 0,
            visibleMemberCount = 0,
            effectiveCollapsedBranchKeys = emptySet()
        )
    }
}

class TreeLayoutEngine(
    private val graphStore: FamilyGraphStore,
    private val inferenceEngine: KinshipInferenceEngine
) {
    private data class FamilyUnit(
        val branchKey: String,
        val memberIds: List<String>,
        val generation: Int,
        val childrenIds: MutableList<String> = mutableListOf()
    )

    fun buildPresentation(
        anchorId: String?,
        selectedId: String?,
        language: LanguageMode,
        requestedCollapsedKeys: Set<String>
    ): TreePresentation {
        val allMembers = graphStore.getAllMembers()
        if (allMembers.isEmpty()) return TreePresentation.empty()

        val resolvedAnchorId = anchorId?.takeIf { graphStore.getMember(it) != null } ?: allMembers.first().id
        val focusId = selectedId?.takeIf { graphStore.getMember(it) != null } ?: resolvedAnchorId

        // 1. Compute highlighted nodes & edges (focus neighbors + shortest path from anchor -> focus)
        val highlightedNodeIds = HashSet<String>()
        val highlightedEdgeKeys = HashSet<String>()
        val protectedPathIds = HashSet<String>()
        protectedPathIds.add(resolvedAnchorId)
        protectedPathIds.add(focusId)
        highlightedNodeIds.add(focusId)
        for (edge in graphStore.getNeighbors(focusId)) {
            highlightedNodeIds.add(edge.toMemberId)
            highlightedEdgeKeys.add(canonicalEdgeKey(edge.fromMemberId, edge.toMemberId))
        }
        val anchorToFocusPath = if (focusId != resolvedAnchorId) {
            inferenceEngine.inferRelation(resolvedAnchorId, focusId, language).pathMemberIds
        } else emptyList()
        anchorToFocusPath.forEach {
            highlightedNodeIds.add(it)
            protectedPathIds.add(it)
        }
        for (i in 0 until anchorToFocusPath.size - 1) {
            highlightedEdgeKeys.add(canonicalEdgeKey(anchorToFocusPath[i], anchorToFocusPath[i + 1]))
        }

        // 2. Compute generational depth relative to anchor
        val generations = computeGenerations(allMembers, resolvedAnchorId)

        // 3. Build full family units (couples grouped together) and parent -> child ownership
        val memberToUnitKey = HashMap<String, String>()
        val unitsByKey = LinkedHashMap<String, FamilyUnit>()
        val sortedByGenAndName = allMembers.sortedWith(
            compareBy<MemberProfile> { generations[it.id] ?: 0 }
                .thenBy { it.fullName.lowercase() }
        )

        val assignedToUnit = HashSet<String>()
        for (member in sortedByGenAndName) {
            if (assignedToUnit.contains(member.id)) continue
            val gen = generations[member.id] ?: 0
            val groupIds = mutableListOf(member.id)
            assignedToUnit.add(member.id)

            val spouses = graphStore.getNeighbors(member.id)
                .filter { it.relationType == PrimitiveRelationType.SPOUSE_OF }
                .map { it.toMemberId }
                .distinct()
                .filter { !assignedToUnit.contains(it) && (generations[it] ?: gen) == gen }

            for (spouseId in spouses) {
                assignedToUnit.add(spouseId)
                groupIds.add(spouseId)
            }

            // Deterministic key: smallest member id in the couple/single unit
            val branchKey = groupIds.minOrNull() ?: member.id
            val unit = FamilyUnit(branchKey = branchKey, memberIds = groupIds, generation = gen)
            unitsByKey[branchKey] = unit
            groupIds.forEach { memberToUnitKey[it] = branchKey }
        }

        // Assign each member to a single primary parent unit for tree layout hierarchy
        val childToParentUnitKey = HashMap<String, String>()
        for (member in sortedByGenAndName) {
            val parentIds = graphStore.getNeighbors(member.id)
                .filter { it.relationType == PrimitiveRelationType.CHILD_OF }
                .map { it.toMemberId }
                .distinct()
            if (parentIds.isEmpty()) continue

            // Prefer parent unit containing the most parents of this child (i.e. both mom & dad!)
            val bestUnitKey = parentIds
                .mapNotNull { memberToUnitKey[it] }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: continue

            val memberUnitKey = memberToUnitKey[member.id]
            if (bestUnitKey != memberUnitKey) {
                childToParentUnitKey[member.id] = bestUnitKey
                unitsByKey[bestUnitKey]?.childrenIds?.add(member.id)
            }
        }

        // Also keep sibling units sorted by birth date / name
        unitsByKey.values.forEach { unit ->
            unit.childrenIds.sortWith(
                compareBy<String> { graphStore.getMember(it)?.birthDate?.ifBlank { "9999" } ?: "9999" }
                    .thenBy { graphStore.getMember(it)?.fullName?.lowercase() ?: "" }
            )
        }

        // 4. Resolve effective collapsed branches (auto-expand any branch protecting anchor/focus path)
        val descendantCache = HashMap<String, Set<String>>()
        fun getDescendants(branchKey: String, visiting: MutableSet<String> = HashSet()): Set<String> {
            descendantCache[branchKey]?.let { return it }
            if (!visiting.add(branchKey)) return emptySet()
            val unit = unitsByKey[branchKey] ?: return emptySet()
            val acc = LinkedHashSet<String>()
            for (childId in unit.childrenIds) {
                acc.add(childId)
                val childUnitKey = memberToUnitKey[childId]
                if (childUnitKey != null && childUnitKey != branchKey) {
                    val childUnit = unitsByKey[childUnitKey]
                    childUnit?.memberIds?.forEach { acc.add(it) }
                    acc.addAll(getDescendants(childUnitKey, visiting))
                }
            }
            visiting.remove(branchKey)
            descendantCache[branchKey] = acc
            return acc
        }

        val effectiveCollapsed = HashSet<String>()
        for (reqKey in requestedCollapsedKeys) {
            val unit = unitsByKey[reqKey] ?: continue
            if (unit.childrenIds.isEmpty()) continue
            val desc = getDescendants(reqKey)
            // Keep collapsed only if anchor & selected path are NOT hidden inside
            val hidesProtected = desc.any { protectedPathIds.contains(it) }
            if (!hidesProtected) {
                effectiveCollapsed.add(reqKey)
            }
        }

        // Determine visible members after applying collapses
        val hiddenMemberIds = HashSet<String>()
        for (key in effectiveCollapsed) {
            hiddenMemberIds.addAll(getDescendants(key))
        }
        val visibleMembers = allMembers.filter { !hiddenMemberIds.contains(it.id) }
        val visibleMemberIds = visibleMembers.map { it.id }.toSet()

        // 5. Compute subtree widths bottom-up and assign dp coordinates top-down
        val unitOwnWidth = HashMap<String, Float>()
        unitsByKey.values.forEach { unit ->
            val visibleCount = unit.memberIds.count { visibleMemberIds.contains(it) }.coerceAtLeast(1)
            unitOwnWidth[unit.branchKey] = visibleCount * TreePresentation.CARD_WIDTH_DP +
                (visibleCount - 1) * TreePresentation.COUPLE_GAP_DP
        }

        val visibleChildrenUnits = HashMap<String, List<String>>()
        for (unit in unitsByKey.values) {
            if (effectiveCollapsed.contains(unit.branchKey)) {
                visibleChildrenUnits[unit.branchKey] = emptyList()
            } else {
                val childUnits = unit.childrenIds
                    .filter { visibleMemberIds.contains(it) }
                    .mapNotNull { memberToUnitKey[it] }
                    .distinct()
                    .filter { it != unit.branchKey }
                visibleChildrenUnits[unit.branchKey] = childUnits
            }
        }

        // Identify root units (units whose members have no visible parent unit)
        val hasParentUnit = HashSet<String>()
        for ((parentKey, childKeys) in visibleChildrenUnits) {
            if (parentKey in unitsByKey) {
                childKeys.forEach { hasParentUnit.add(it) }
            }
        }
        val rootUnits = unitsByKey.values
            .filter { unit ->
                unit.memberIds.any { visibleMemberIds.contains(it) } && !hasParentUnit.contains(unit.branchKey)
            }
            .sortedWith(compareBy<FamilyUnit> { it.generation }.thenBy { it.branchKey })

        val subtreeWidthCache = HashMap<String, Float>()
        fun calcSubtreeWidth(unitKey: String, visiting: MutableSet<String> = HashSet()): Float {
            subtreeWidthCache[unitKey]?.let { return it }
            if (!visiting.add(unitKey)) return unitOwnWidth[unitKey] ?: TreePresentation.CARD_WIDTH_DP
            val ownW = unitOwnWidth[unitKey] ?: TreePresentation.CARD_WIDTH_DP
            val children = visibleChildrenUnits[unitKey].orEmpty()
            val childrenW = if (children.isEmpty()) 0f else {
                children.sumOf { calcSubtreeWidth(it, visiting).toDouble() }.toFloat() +
                    (children.size - 1) * TreePresentation.UNIT_GAP_DP
            }
            visiting.remove(unitKey)
            return max(ownW, childrenW).also { subtreeWidthCache[unitKey] = it }
        }

        val coordinatesDp = HashMap<String, Pair<Float, Float>>()
        val placedUnits = HashSet<String>()

        fun placeUnit(unitKey: String, slotStartX: Float) {
            if (!placedUnits.add(unitKey)) return
            val unit = unitsByKey[unitKey] ?: return
            val visibleUnitMembers = unit.memberIds.filter { visibleMemberIds.contains(it) }
            if (visibleUnitMembers.isEmpty()) return

            val slotWidth = calcSubtreeWidth(unitKey)
            val ownW = unitOwnWidth[unitKey] ?: TreePresentation.CARD_WIDTH_DP
            val unitStartX = slotStartX + (slotWidth - ownW) / 2f
            val y = TreePresentation.PADDING_DP + unit.generation * TreePresentation.ROW_STEP_DP

            var memberX = unitStartX + TreePresentation.CARD_WIDTH_DP / 2f
            for (memberId in visibleUnitMembers) {
                coordinatesDp[memberId] = memberX to y
                memberX += TreePresentation.CARD_WIDTH_DP + TreePresentation.COUPLE_GAP_DP
            }

            val childKeys = visibleChildrenUnits[unitKey].orEmpty()
            if (childKeys.isNotEmpty()) {
                val childrenW = childKeys.sumOf { calcSubtreeWidth(it).toDouble() }.toFloat() +
                    (childKeys.size - 1) * TreePresentation.UNIT_GAP_DP
                var childCursorX = slotStartX + (slotWidth - childrenW) / 2f
                for (childKey in childKeys) {
                    val cw = calcSubtreeWidth(childKey)
                    placeUnit(childKey, childCursorX)
                    childCursorX += cw + TreePresentation.UNIT_GAP_DP
                }
            }
        }

        var rootCursorX = TreePresentation.PADDING_DP
        for (root in rootUnits) {
            if (placedUnits.contains(root.branchKey)) continue
            val rw = calcSubtreeWidth(root.branchKey)
            placeUnit(root.branchKey, rootCursorX)
            rootCursorX += rw + TreePresentation.UNIT_GAP_DP * 1.4f
        }

        // Place any remaining unplaced visible members cleanly in their generation row
        for (member in visibleMembers) {
            if (!coordinatesDp.containsKey(member.id)) {
                val gen = generations[member.id] ?: 0
                val y = TreePresentation.PADDING_DP + gen * TreePresentation.ROW_STEP_DP
                coordinatesDp[member.id] = rootCursorX to y
                rootCursorX += TreePresentation.MIN_CENTER_GAP_DP
            }
        }

        // 6. Anti-overlap sweep per generation row (strictly guarantees zero overlapping cards)
        val membersByRow = visibleMembers.groupBy { generations[it.id] ?: 0 }
        for ((_, rowMembers) in membersByRow) {
            val sortedRow = rowMembers.sortedBy { coordinatesDp[it.id]?.first ?: 0f }
            var lastX: Float? = null
            for (member in sortedRow) {
                val (cx, cy) = coordinatesDp[member.id] ?: continue
                if (lastX != null && cx - lastX < TreePresentation.MIN_CENTER_GAP_DP) {
                    val fixedX = lastX + TreePresentation.MIN_CENTER_GAP_DP
                    coordinatesDp[member.id] = fixedX to cy
                    lastX = fixedX
                } else {
                    lastX = cx
                }
            }
        }

        // Normalize minimum X/Y to start cleanly at PADDING_DP
        val rawMinX = coordinatesDp.values.minOfOrNull { it.first } ?: TreePresentation.PADDING_DP
        val rawMinY = coordinatesDp.values.minOfOrNull { it.second } ?: TreePresentation.PADDING_DP
        val shiftX = TreePresentation.PADDING_DP + TreePresentation.CARD_WIDTH_DP / 2f - rawMinX
        val shiftY = TreePresentation.PADDING_DP + TreePresentation.CARD_HEIGHT_DP / 2f - rawMinY
        coordinatesDp.keys.toList().forEach { id ->
            val (x, y) = coordinatesDp[id] ?: return@forEach
            coordinatesDp[id] = (x + shiftX) to (y + shiftY)
        }

        val contentMinX = (coordinatesDp.values.minOfOrNull { it.first } ?: 0f) - TreePresentation.CARD_WIDTH_DP / 2f
        val contentMaxX = (coordinatesDp.values.maxOfOrNull { it.first } ?: 0f) + TreePresentation.CARD_WIDTH_DP / 2f
        val contentMinY = (coordinatesDp.values.minOfOrNull { it.second } ?: 0f) - TreePresentation.CARD_HEIGHT_DP / 2f
        val contentMaxY = (coordinatesDp.values.maxOfOrNull { it.second } ?: 0f) + TreePresentation.CARD_HEIGHT_DP / 2f
        val canvasWidthDp = max(760f, contentMaxX + TreePresentation.PADDING_DP)
        val canvasHeightDp = max(620f, contentMaxY + TreePresentation.PADDING_DP)

        // 7. Build TreeUnionHubModels (Couple Marriage Line + Orthogonal Child Bus)
        val representedEdgeKeys = HashSet<String>()
        val unionHubs = mutableListOf<TreeUnionHubModel>()

        for (unit in unitsByKey.values) {
            val visParents = unit.memberIds.filter { visibleMemberIds.contains(it) }
            if (visParents.isEmpty()) continue
            val isCollapsed = effectiveCollapsed.contains(unit.branchKey)
            val allChildIds = unit.childrenIds
            val visChildren = if (isCollapsed) emptyList() else allChildIds.filter { visibleMemberIds.contains(it) }
            val hasCouple = visParents.size >= 2
            val hiddenCount = if (isCollapsed) getDescendants(unit.branchKey).size else 0

            if (!hasCouple && allChildIds.isEmpty()) continue

            val parentCoords = visParents.mapNotNull { coordinatesDp[it] }
            if (parentCoords.isEmpty()) continue
            val minPX = parentCoords.minOf { it.first }
            val maxPX = parentCoords.maxOf { it.first }
            val hubX = (minPX + maxPX) / 2f
            val hubY = parentCoords.first().second
            val busY = hubY + TreePresentation.CARD_HEIGHT_DP / 2f + 56f

            // Mark spouse edges as represented by this hub
            var spouseHighlighted = false
            var spouseLabel: String? = null
            if (hasCouple) {
                for (i in 0 until visParents.size - 1) {
                    val pA = visParents[i]
                    val pB = visParents[i + 1]
                    val key = canonicalEdgeKey(pA, pB)
                    representedEdgeKeys.add(key)
                    if (highlightedEdgeKeys.contains(key)) spouseHighlighted = true
                }
                spouseLabel = when {
                    visParents.contains(resolvedAnchorId) -> {
                        val other = visParents.first { it != resolvedAnchorId }
                        inferenceEngine.inferRelation(resolvedAnchorId, other, language).label
                    }
                    else -> if (language == LanguageMode.HINGLISH) "Pati-Patni" else "Spouses"
                }
            }

            // Build child orthogonal drop branches
            val childBranches = mutableListOf<UnionChildBranch>()
            var anyChildHighlighted = false
            for (childId in visChildren) {
                val cCoord = coordinatesDp[childId] ?: continue
                var childHighlighted = false
                for (parentId in visParents) {
                    val key = canonicalEdgeKey(parentId, childId)
                    representedEdgeKeys.add(key)
                    if (highlightedEdgeKeys.contains(key)) childHighlighted = true
                }
                if (childHighlighted) anyChildHighlighted = true

                val label = when {
                    resolvedAnchorId == childId ->
                        inferenceEngine.inferRelation(childId, visParents.first(), language).label
                    visParents.contains(resolvedAnchorId) ->
                        inferenceEngine.inferRelation(resolvedAnchorId, childId, language).label
                    else -> {
                        val relFromAnchor = inferenceEngine.inferRelation(resolvedAnchorId, childId, language)
                        if (relFromAnchor.hopCount in 1..2) relFromAnchor.label
                        else inferenceEngine.inferRelation(visParents.first(), childId, language).label
                    }
                }

                childBranches.add(
                    UnionChildBranch(
                        childMemberId = childId,
                        childXDp = cCoord.first,
                        childTopYDp = cCoord.second - TreePresentation.CARD_HEIGHT_DP / 2f,
                        labelOnBranch = label,
                        isHighlighted = childHighlighted
                    )
                )
            }

            unionHubs.add(
                TreeUnionHubModel(
                    branchKey = unit.branchKey,
                    parentMemberIds = visParents,
                    hubXDp = hubX,
                    hubYDp = hubY,
                    busYDp = busY,
                    spouseLabel = spouseLabel,
                    isSpouseHighlighted = spouseHighlighted,
                    isStemHighlighted = anyChildHighlighted,
                    childBranches = childBranches,
                    isCollapsed = isCollapsed,
                    hiddenDescendantCount = hiddenCount,
                    canCollapse = allChildIds.isNotEmpty()
                )
            )
        }

        // 8. Build extra edges (unrepresented siblings, cross-links, custom relations)
        val seenPairs = HashSet<String>()
        val extraEdges = mutableListOf<TreeEdgeModel>()
        for (edge in graphStore.getAllEdges()) {
            if (!visibleMemberIds.contains(edge.fromMemberId) || !visibleMemberIds.contains(edge.toMemberId)) continue
            val pairKey = canonicalEdgeKey(edge.fromMemberId, edge.toMemberId)
            if (!seenPairs.add(pairKey)) continue
            if (representedEdgeKeys.contains(pairKey)) continue

            // Skip redundant sibling line when both siblings share the same visible parent union hub
            if (edge.relationType == PrimitiveRelationType.SIBLING_OF) {
                val pA = childToParentUnitKey[edge.fromMemberId]
                val pB = childToParentUnitKey[edge.toMemberId]
                if (pA != null && pA == pB && !effectiveCollapsed.contains(pA)) {
                    continue
                }
            }

            val label = when {
                edge.relationType == PrimitiveRelationType.CUSTOM ->
                    graphStore.getCustomRelation(edge.customRelationId)?.let {
                        if (language == LanguageMode.HINGLISH) it.hinglishLabel else it.englishLabel
                    } ?: "Custom"
                edge.fromMemberId == resolvedAnchorId ->
                    inferenceEngine.inferRelation(resolvedAnchorId, edge.toMemberId, language).label
                edge.toMemberId == resolvedAnchorId ->
                    inferenceEngine.inferRelation(resolvedAnchorId, edge.fromMemberId, language).label
                else -> inferenceEngine.inferRelation(edge.fromMemberId, edge.toMemberId, language).label
            }

            extraEdges.add(
                TreeEdgeModel(
                    edgeId = edge.id,
                    fromMemberId = edge.fromMemberId,
                    toMemberId = edge.toMemberId,
                    relationType = edge.relationType,
                    labelOnEdge = label,
                    isHighlighted = highlightedEdgeKeys.contains(pairKey),
                    isSpouseLink = edge.relationType == PrimitiveRelationType.SPOUSE_OF,
                    isSiblingLink = edge.relationType == PrimitiveRelationType.SIBLING_OF
                )
            )
        }

        // 9. Build final TreeNodeModels
        val nodeModels = visibleMembers.map { member ->
            val (x, y) = coordinatesDp[member.id] ?: (TreePresentation.PADDING_DP to TreePresentation.PADDING_DP)
            val unitKey = memberToUnitKey[member.id]
            val unit = unitKey?.let { unitsByKey[it] }
            val ownsBranch = unit != null && unit.childrenIds.isNotEmpty() && unit.memberIds.first() == member.id
            val isCollapsed = ownsBranch && effectiveCollapsed.contains(unit!!.branchKey)
            val hiddenCount = if (isCollapsed) getDescendants(unit!!.branchKey).size else 0

            TreeNodeModel(
                member = member,
                generationIndex = generations[member.id] ?: 0,
                xDp = x,
                yDp = y,
                relationFromAnchor = inferenceEngine.inferRelation(resolvedAnchorId, member.id, language),
                isAnchor = member.id == resolvedAnchorId,
                isSelected = member.id == focusId,
                isHighlighted = highlightedNodeIds.contains(member.id),
                ownsBranchKey = if (ownsBranch) unit?.branchKey else null,
                isBranchCollapsed = isCollapsed,
                hiddenDescendantCount = hiddenCount
            )
        }

        val anchorMember = graphStore.getMember(resolvedAnchorId)
        val selectedMember = graphStore.getMember(focusId)
        val selectedRel = selectedMember?.let {
            inferenceEngine.inferRelation(resolvedAnchorId, it.id, language)
        }

        return TreePresentation(
            nodes = nodeModels,
            unionHubs = unionHubs,
            extraEdges = extraEdges,
            canvasWidthDp = canvasWidthDp,
            canvasHeightDp = canvasHeightDp,
            contentMinXDp = contentMinX,
            contentMinYDp = contentMinY,
            contentMaxXDp = contentMaxX,
            contentMaxYDp = contentMaxY,
            anchorMember = anchorMember,
            selectedMember = selectedMember,
            selectedRelationToAnchor = selectedRel,
            totalMemberCount = allMembers.size,
            visibleMemberCount = visibleMembers.size,
            effectiveCollapsedBranchKeys = effectiveCollapsed
        )
    }

    private fun computeGenerations(members: List<MemberProfile>, anchorId: String): Map<String, Int> {
        val generations = HashMap<String, Int>()
        val queue = ArrayDeque<String>()
        generations[anchorId] = 0
        queue.add(anchorId)

        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            val currGen = generations[curr] ?: 0
            for (edge in graphStore.getNeighbors(curr)) {
                if (!generations.containsKey(edge.toMemberId)) {
                    val delta = when (edge.relationType) {
                        PrimitiveRelationType.CHILD_OF -> -1
                        PrimitiveRelationType.PARENT_OF -> 1
                        else -> 0
                    }
                    generations[edge.toMemberId] = currGen + delta
                    queue.add(edge.toMemberId)
                }
            }
        }
        members.forEach { if (!generations.containsKey(it.id)) generations[it.id] = 0 }
        val minGen = generations.values.minOrNull() ?: 0
        return generations.mapValues { it.value - minGen }
    }

    private fun canonicalEdgeKey(a: String, b: String): String =
        if (a < b) "$a|$b" else "$b|$a"
}
