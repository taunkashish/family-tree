package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.service.TreePresentation
import com.example.ui.components.MemberAvatar
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun TreeCanvasScreen(
    tree: TreePresentation,
    allMembers: List<MemberProfile>,
    languageMode: LanguageMode,
    onToggleLanguage: (LanguageMode) -> Unit,
    onSelectAnchor: (String) -> Unit,
    onSelectNode: (String) -> Unit,
    onToggleBranchCollapse: (String) -> Unit,
    onExpandAllBranches: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onAddNewMember: () -> Unit,
    onAddRelativeToSelected: (String) -> Unit,
    onCompareSelectedWithAnchor: (String, String) -> Unit,
    onLoadSampleFamily: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (tree.nodes.isEmpty()) {
        EmptyTreeState(
            onAddFirstMember = onAddNewMember,
            onLoadSampleFamily = onLoadSampleFamily,
            modifier = modifier
        )
        return
    }

    var scale by remember { mutableFloatStateOf(0.85f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var hasAutoFitted by remember { mutableStateOf(false) }
    var anchorMenuExpanded by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val zoomDetail = when {
        scale >= 0.78f -> TreeZoomDetail.FULL
        scale >= 0.44f -> TreeZoomDetail.COMPACT
        else -> TreeZoomDetail.MINIMAL
    }

    val cardWidthDp = when (zoomDetail) {
        TreeZoomDetail.FULL -> TreePresentation.CARD_WIDTH_DP.dp
        TreeZoomDetail.COMPACT -> 170.dp
        TreeZoomDetail.MINIMAL -> 152.dp
    }
    val cardHeightDp = when (zoomDetail) {
        TreeZoomDetail.FULL -> TreePresentation.CARD_HEIGHT_DP.dp
        TreeZoomDetail.COMPACT -> 78.dp
        TreeZoomDetail.MINIMAL -> 66.dp
    }
    val cardWidthPx = with(density) { cardWidthDp.toPx() }
    val cardHeightPx = with(density) { cardHeightDp.toPx() }
    val fullHalfHeightPx = with(density) { (TreePresentation.CARD_HEIGHT_DP / 2f).dp.toPx() }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outline
    val dotColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val viewportW = with(density) { maxWidth.toPx() }
        val viewportH = with(density) { maxHeight.toPx() }

        fun fitTreeToViewport() {
            val contentW = with(density) { (tree.contentMaxXDp - tree.contentMinXDp).dp.toPx() }
                .coerceAtLeast(1f)
            val contentH = with(density) { (tree.contentMaxYDp - tree.contentMinYDp).dp.toPx() }
                .coerceAtLeast(1f)
            val topReserve = with(density) { 86.dp.toPx() }
            val bottomReserve = with(density) { 150.dp.toPx() }
            val horizPad = with(density) { 36.dp.toPx() }
            val availW = (viewportW - horizPad).coerceAtLeast(120f)
            val availH = (viewportH - topReserve - bottomReserve).coerceAtLeast(120f)

            val fitScale = min(availW / contentW, availH / contentH).coerceIn(0.24f, 1.0f)
            val minXPx = with(density) { tree.contentMinXDp.dp.toPx() }
            val minYPx = with(density) { tree.contentMinYDp.dp.toPx() }

            scale = fitScale
            panX = (viewportW - contentW * fitScale) / 2f - minXPx * fitScale
            panY = topReserve + (availH - contentH * fitScale) / 2f - minYPx * fitScale
        }

        // Auto-frame the tree once on initial render or when switching anchor
        LaunchedEffect(tree.anchorMember?.id, viewportW, viewportH, tree.totalMemberCount == 0) {
            if (!hasAutoFitted && viewportW > 0f && viewportH > 0f) {
                fitTreeToViewport()
                hasAutoFitted = true
            }
        }

        // Interactive Pan & Pinch-Around-Centroid Zoom Canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val oldScale = scale
                        val newScale = (oldScale * zoom).coerceIn(0.22f, 2.0f)
                        val ratio = newScale / oldScale
                        scale = newScale
                        panX = centroid.x - (centroid.x - panX) * ratio + pan.x
                        panY = centroid.y - (centroid.y - panY) * ratio + pan.y
                    }
                }
        ) {
            // Subtle Heritage Dot Matrix (fades gently at birds-eye zoom)
            val gridAlpha = ((scale - 0.25f) / 0.6f).coerceIn(0f, 0.5f)
            if (gridAlpha > 0.05f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = with(density) { 28.dp.toPx() } * scale
                    if (step >= 12f) {
                        val startX = ((panX % step) + step) % step
                        val startY = ((panY % step) + step) % step
                        var x = startX
                        while (x < size.width) {
                            var y = startY
                            while (y < size.height) {
                                drawCircle(
                                    color = dotColor.copy(alpha = gridAlpha),
                                    radius = 1.6f,
                                    center = Offset(x, y)
                                )
                                y += step
                            }
                            x += step
                        }
                    }
                }
            }

            // Transformed dp-space Tree World
            val worldW = tree.canvasWidthDp.dp
            val worldH = tree.canvasHeightDp.dp
            val strokeCompensation = (1f / scale).coerceIn(0.85f, 2.6f)

            Box(
                modifier = Modifier
                    .size(worldW, worldH)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = panX,
                        translationY = panY,
                        transformOrigin = TransformOrigin(0f, 0f)
                    )
            ) {
                val nodeById = remember(tree.nodes) { tree.nodes.associateBy { it.member.id } }

                // 1. Orthogonal Union Hub Branches & Extra Edges Canvas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseStroke = 2.6.dp.toPx() * strokeCompensation
                    val hiStroke = 4.2.dp.toPx() * strokeCompensation
                    val spouseDash = PathEffect.dashPathEffect(
                        floatArrayOf(10.dp.toPx(), 6.dp.toPx()),
                        0f
                    )
                    val siblingDash = PathEffect.dashPathEffect(
                        floatArrayOf(6.dp.toPx(), 6.dp.toPx()),
                        0f
                    )

                    // Extra non-hub edges (cross links, unshared siblings, custom relations)
                    for (edge in tree.extraEdges) {
                        val fromNode = nodeById[edge.fromMemberId] ?: continue
                        val toNode = nodeById[edge.toMemberId] ?: continue
                        val start = Offset(fromNode.xDp.dp.toPx(), fromNode.yDp.dp.toPx())
                        val end = Offset(toNode.xDp.dp.toPx(), toNode.yDp.dp.toPx())
                        val color = when {
                            edge.isHighlighted -> primaryColor
                            edge.isSpouseLink -> tertiaryColor.copy(alpha = 0.8f)
                            edge.isSiblingLink -> secondaryColor.copy(alpha = 0.65f)
                            else -> outlineColor.copy(alpha = 0.65f)
                        }
                        val width = if (edge.isHighlighted) hiStroke else baseStroke
                        val effect = when {
                            edge.isSpouseLink -> spouseDash
                            edge.isSiblingLink -> siblingDash
                            else -> null
                        }

                        if (abs(start.y - end.y) < 16f) {
                            // Subtle arch above horizontal non-adjacent sibling/extra edge
                            val midX = (start.x + end.x) / 2f
                            val archY = start.y - 44.dp.toPx()
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                quadraticTo(midX, archY, end.x, end.y)
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(width = width, cap = StrokeCap.Round, pathEffect = effect)
                            )
                        } else {
                            val midY = (start.y + end.y) / 2f
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                lineTo(start.x, midY)
                                lineTo(end.x, midY)
                                lineTo(end.x, end.y)
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(
                                    width = width,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = effect
                                )
                            )
                        }
                    }

                    // Couple Union Hubs (Mom ─●─ Dad) + Orthogonal Child Brackets
                    for (hub in tree.unionHubs) {
                        val hubX = hub.hubXDp.dp.toPx()
                        val hubY = hub.hubYDp.dp.toPx()
                        val busY = hub.busYDp.dp.toPx()
                        val parentCoords = hub.parentMemberIds.mapNotNull { id ->
                            nodeById[id]?.let { Offset(it.xDp.dp.toPx(), it.yDp.dp.toPx()) }
                        }

                        // Horizontal spouse connector across co-parents
                        if (parentCoords.size >= 2) {
                            val leftX = parentCoords.minOf { it.x }
                            val rightX = parentCoords.maxOf { it.x }
                            drawLine(
                                color = if (hub.isSpouseHighlighted) primaryColor else tertiaryColor,
                                start = Offset(leftX, hubY),
                                end = Offset(rightX, hubY),
                                strokeWidth = if (hub.isSpouseHighlighted) hiStroke else baseStroke,
                                cap = StrokeCap.Round,
                                pathEffect = spouseDash
                            )
                        }

                        // Orthogonal drop stem + horizontal bus + child drops
                        if (hub.childBranches.isNotEmpty() && !hub.isCollapsed) {
                            val stemStartY = if (parentCoords.size >= 2) hubY else hubY + cardHeightPx / 2f
                            drawLine(
                                color = if (hub.isStemHighlighted) primaryColor else secondaryColor.copy(alpha = 0.72f),
                                start = Offset(hubX, stemStartY),
                                end = Offset(hubX, busY),
                                strokeWidth = if (hub.isStemHighlighted) hiStroke else baseStroke,
                                cap = StrokeCap.Round
                            )

                            val minBusX = min(hubX, hub.childBranches.minOf { it.childXDp.dp.toPx() })
                            val maxBusX = kotlin.math.max(hubX, hub.childBranches.maxOf { it.childXDp.dp.toPx() })

                            // Base horizontal bus line
                            if (maxBusX - minBusX > 1f) {
                                drawLine(
                                    color = secondaryColor.copy(alpha = 0.65f),
                                    start = Offset(minBusX, busY),
                                    end = Offset(maxBusX, busY),
                                    strokeWidth = baseStroke,
                                    cap = StrokeCap.Round
                                )
                            }

                            // Highlighted overlay segment on bus for highlighted children
                            val hiChildren = hub.childBranches.filter { it.isHighlighted }
                            if (hiChildren.isNotEmpty()) {
                                val hiMinX = min(hubX, hiChildren.minOf { it.childXDp.dp.toPx() })
                                val hiMaxX = kotlin.math.max(hubX, hiChildren.maxOf { it.childXDp.dp.toPx() })
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(hiMinX, busY),
                                    end = Offset(hiMaxX, busY),
                                    strokeWidth = hiStroke,
                                    cap = StrokeCap.Round
                                )
                            }

                            // Individual vertical drops straight into each child card top center
                            for (branch in hub.childBranches) {
                                val cx = branch.childXDp.dp.toPx()
                                val childTopTargetY = (branch.childTopYDp.dp.toPx() + fullHalfHeightPx - cardHeightPx / 2f)
                                drawLine(
                                    color = if (branch.isHighlighted) primaryColor else secondaryColor.copy(alpha = 0.72f),
                                    start = Offset(cx, busY),
                                    end = Offset(cx, childTopTargetY),
                                    strokeWidth = if (branch.isHighlighted) hiStroke else baseStroke,
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        // Heritage marriage union dot at hub center
                        if (parentCoords.size >= 2) {
                            val dotRadius = 7.dp.toPx() * strokeCompensation.coerceAtMost(1.8f)
                            drawCircle(
                                color = if (hub.isSpouseHighlighted) primaryColor else tertiaryColor,
                                radius = dotRadius,
                                center = Offset(hubX, hubY)
                            )
                            drawCircle(
                                color = surfaceColor,
                                radius = dotRadius * 0.45f,
                                center = Offset(hubX, hubY)
                            )
                        }
                    }
                }

                // 2. Relation Pills on Union Hubs & Child Drops (adaptive to zoom level)
                for (hub in tree.unionHubs) {
                    val hubXPx = with(density) { hub.hubXDp.dp.toPx() }
                    val hubYPx = with(density) { hub.hubYDp.dp.toPx() }
                    val busYPx = with(density) { hub.busYDp.dp.toPx() }

                    // Spouse badge above the marriage line (hidden in minimal birds-eye unless highlighted)
                    if (hub.spouseLabel != null && (zoomDetail != TreeZoomDetail.MINIMAL || hub.isSpouseHighlighted)) {
                        EdgeLabelPill(
                            text = hub.spouseLabel,
                            isHighlighted = hub.isSpouseHighlighted,
                            isSpouse = true,
                            largeText = zoomDetail == TreeZoomDetail.COMPACT,
                            centerXPx = hubXPx,
                            centerYPx = hubYPx - with(density) { 20.dp.toPx() }
                        )
                    }

                    // Child relation pills cleanly centered on each vertical drop
                    if (!hub.isCollapsed) {
                        for (branch in hub.childBranches) {
                            if (zoomDetail == TreeZoomDetail.MINIMAL && !branch.isHighlighted) continue
                            val cxPx = with(density) { branch.childXDp.dp.toPx() }
                            val pillYPx = busYPx + with(density) { 26.dp.toPx() }
                            EdgeLabelPill(
                                text = branch.labelOnBranch,
                                isHighlighted = branch.isHighlighted,
                                isSpouse = false,
                                largeText = zoomDetail != TreeZoomDetail.FULL,
                                centerXPx = cxPx,
                                centerYPx = pillYPx
                            )
                        }
                    }

                    // Collapsible branch toggle chip (+N / -)
                    if (hub.canCollapse) {
                        val toggleYPx = if (hub.parentMemberIds.size >= 2) {
                            hubYPx + with(density) { 24.dp.toPx() }
                        } else {
                            hubYPx + cardHeightPx / 2f + with(density) { 18.dp.toPx() }
                        }
                        val pillW = with(density) { 48.dp.toPx() }
                        val pillH = with(density) { 48.dp.toPx() }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (hubXPx - pillW / 2f).roundToInt(),
                                        y = (toggleYPx - pillH / 2f).roundToInt()
                                    )
                                }
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clickable { onToggleBranchCollapse(hub.branchKey) }
                                .testTag("branch_toggle_${hub.branchKey}")
                        ) {
                            Surface(
                                shape = if (hub.isCollapsed) RoundedCornerShape(999.dp) else CircleShape,
                                color = if (hub.isCollapsed) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.4.dp,
                                    if (hub.isCollapsed) MaterialTheme.colorScheme.tertiary else outlineColor
                                ),
                                shadowElevation = 3.dp
                            ) {
                                if (hub.isCollapsed) {
                                    Text(
                                        text = "+${hub.hiddenDescendantCount}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Remove,
                                        contentDescription = "Collapse branch",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(4.dp)
                                            .size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Extra edge pills (shown when not in minimal zoom or highlighted)
                for (edge in tree.extraEdges) {
                    if (zoomDetail == TreeZoomDetail.MINIMAL && !edge.isHighlighted) continue
                    val fromNode = nodeById[edge.fromMemberId] ?: continue
                    val toNode = nodeById[edge.toMemberId] ?: continue
                    val midXPx = with(density) { ((fromNode.xDp + toNode.xDp) / 2f).dp.toPx() }
                    val midYPx = with(density) {
                        val base = (fromNode.yDp + toNode.yDp) / 2f
                        (if (abs(fromNode.yDp - toNode.yDp) < 12f) base - 24f else base).dp.toPx()
                    }
                    EdgeLabelPill(
                        text = edge.labelOnEdge,
                        isHighlighted = edge.isHighlighted,
                        isSpouse = edge.isSpouseLink,
                        largeText = zoomDetail != TreeZoomDetail.FULL,
                        centerXPx = midXPx,
                        centerYPx = midYPx
                    )
                }

                // 4. Member Node Cards (centered precisely at dp coordinates)
                for (node in tree.nodes) {
                    val cxPx = with(density) { node.xDp.dp.toPx() }
                    val cyPx = with(density) { node.yDp.dp.toPx() }

                    TreeMemberNodeCard(
                        node = node,
                        zoomDetail = zoomDetail,
                        onSelect = { onSelectNode(node.member.id) },
                        onOpenProfile = { onOpenProfile(node.member.id) },
                        modifier = Modifier
                            .width(cardWidthDp)
                            .height(cardHeightDp)
                            .offset {
                                IntOffset(
                                    x = (cxPx - cardWidthPx / 2f).roundToInt(),
                                    y = (cyPx - cardHeightPx / 2f).roundToInt()
                                )
                            }
                    )
                }
            }
        }

        // Top Floating Control Bar (Anchor Perspective + Expand All + Language + Fit Tree)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { anchorMenuExpanded = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("anchor_perspective_selector")
                    ) {
                        Icon(
                            Icons.Default.AccountTree,
                            contentDescription = "Anchor perspective",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (tree.visibleMemberCount < tree.totalMemberCount) {
                                    "Showing ${tree.visibleMemberCount}/${tree.totalMemberCount}"
                                } else {
                                    "Viewing from"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = tree.anchorMember?.fullName ?: "Select Me",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = anchorMenuExpanded,
                        onDismissRequest = { anchorMenuExpanded = false }
                    ) {
                        allMembers.forEach { member ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (member.nickName.isNotBlank()) {
                                            "${member.fullName} (${member.nickName})"
                                        } else member.fullName
                                    )
                                },
                                onClick = {
                                    anchorMenuExpanded = false
                                    onSelectAnchor(member.id)
                                    hasAutoFitted = false
                                }
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (tree.effectiveCollapsedBranchKeys.isNotEmpty()) {
                        AssistChip(
                            onClick = {
                                onExpandAllBranches()
                                hasAutoFitted = false
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.UnfoldMore,
                                    contentDescription = "Expand all branches",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("All") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("expand_all_branches_chip")
                        )
                    }

                    AssistChip(
                        onClick = {
                            val next = if (languageMode == LanguageMode.HINGLISH) {
                                LanguageMode.ENGLISH
                            } else LanguageMode.HINGLISH
                            onToggleLanguage(next)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Translate,
                                contentDescription = "Language",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(languageMode.displayName) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            labelColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.testTag("language_toggle_chip")
                    )

                    FilledTonalIconButton(
                        onClick = { fitTreeToViewport() },
                        modifier = Modifier.testTag("reset_tree_zoom_button")
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Fit Entire Tree")
                    }
                }
            }
        }

        // Bottom Selected Node Summary Strip + Zoom Level Indicator + Add Member FAB
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    val modeText = when (zoomDetail) {
                        TreeZoomDetail.FULL -> "Detail"
                        TreeZoomDetail.COMPACT -> "Compact"
                        TreeZoomDetail.MINIMAL -> "Overview"
                    }
                    Text(
                        text = "$modeText • ${(scale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                ExtendedFloatingActionButton(
                    onClick = onAddNewMember,
                    icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                    text = { Text("Add Member") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_member_fab")
                )
            }

            AnimatedVisibility(visible = tree.selectedMember != null) {
                val sel = tree.selectedMember
                val rel = tree.selectedRelationToAnchor
                if (sel != null) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MemberAvatar(member = sel, size = 48.dp, isHighlighted = true)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (sel.nickName.isNotBlank()) {
                                        "${sel.fullName} (${sel.nickName})"
                                    } else sel.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (rel != null) {
                                    Text(
                                        text = if (rel.hopCount == 0) {
                                            "Current Anchor (Me)"
                                        } else {
                                            "${rel.label} • ${rel.hopCount} ${if (rel.hopCount == 1) "hop" else "hops"}"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val anchorId = tree.anchorMember?.id
                                if (anchorId != null && anchorId != sel.id) {
                                    FilledTonalIconButton(
                                        onClick = { onCompareSelectedWithAnchor(anchorId, sel.id) },
                                        modifier = Modifier.testTag("quick_compare_selected_button")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.CompareArrows,
                                            contentDescription = "Compare"
                                        )
                                    }
                                }
                                FilledTonalIconButton(
                                    onClick = { onAddRelativeToSelected(sel.id) },
                                    modifier = Modifier.testTag("quick_add_relative_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Add Relative")
                                }
                                Button(
                                    onClick = { onOpenProfile(sel.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("open_selected_profile_button")
                                ) {
                                    Text("Profile")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgeLabelPill(
    text: String,
    isHighlighted: Boolean,
    isSpouse: Boolean,
    largeText: Boolean,
    centerXPx: Float,
    centerYPx: Float
) {
    val density = LocalDensity.current
    val pillBoxW = with(density) { 128.dp.toPx() }
    val pillBoxH = with(density) { 28.dp.toPx() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(128.dp)
            .height(28.dp)
            .offset {
                IntOffset(
                    x = (centerXPx - pillBoxW / 2f).roundToInt(),
                    y = (centerYPx - pillBoxH / 2f).roundToInt()
                )
            }
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = when {
                isHighlighted -> MaterialTheme.colorScheme.primaryContainer
                isSpouse -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f)
                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
            },
            border = BorderStroke(
                1.dp,
                when {
                    isHighlighted -> MaterialTheme.colorScheme.primary
                    isSpouse -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                }
            ),
            shadowElevation = if (isHighlighted) 3.dp else 1.dp
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (largeText) 13.sp else 11.sp,
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium
                ),
                color = when {
                    isHighlighted -> MaterialTheme.colorScheme.onPrimaryContainer
                    isSpouse -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}
