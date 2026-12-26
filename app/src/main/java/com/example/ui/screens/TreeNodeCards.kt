package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.service.TreeNodeModel
import com.example.ui.components.MemberAvatar

enum class TreeZoomDetail {
    FULL,
    COMPACT,
    MINIMAL
}

@Composable
fun TreeMemberNodeCard(
    node: TreeNodeModel,
    zoomDetail: TreeZoomDetail,
    onSelect: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        node.isSelected -> MaterialTheme.colorScheme.primary
        node.isAnchor -> MaterialTheme.colorScheme.secondary
        node.isHighlighted -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        node.isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        node.isAnchor -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
        node.isHighlighted -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    }

    Card(
        shape = RoundedCornerShape(
            when (zoomDetail) {
                TreeZoomDetail.FULL -> 16.dp
                TreeZoomDetail.COMPACT -> 18.dp
                TreeZoomDetail.MINIMAL -> 32.dp
            }
        ),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = when {
                node.isSelected -> if (zoomDetail == TreeZoomDetail.MINIMAL) 4.dp else 2.5.dp
                node.isHighlighted -> if (zoomDetail == TreeZoomDetail.MINIMAL) 3.dp else 1.8.dp
                else -> 1.4.dp
            },
            color = borderColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (node.isSelected) 6.dp else 2.dp
        ),
        modifier = modifier
            .clickable {
                if (node.isSelected) onOpenProfile() else onSelect()
            }
            .testTag("tree_node_${node.member.id}")
    ) {
        when (zoomDetail) {
            TreeZoomDetail.FULL -> FullNodeContent(node)
            TreeZoomDetail.COMPACT -> CompactNodeContent(node)
            TreeZoomDetail.MINIMAL -> MinimalNodeContent(node)
        }
    }
}

@Composable
private fun FullNodeContent(node: TreeNodeModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MemberAvatar(
                member = node.member,
                size = 40.dp,
                isHighlighted = node.isSelected || node.isAnchor
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.member.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (node.member.nickName.isNotBlank()) {
                    Text(
                        text = "\"${node.member.nickName}\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        node.relationFromAnchor?.let { rel ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (node.isAnchor) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f)
                }
            ) {
                Text(
                    text = if (node.isAnchor) "Me (Anchor)" else rel.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (node.isAnchor) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (node.member.birthDate.isNotBlank()) {
                Icon(
                    Icons.Default.Cake,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = node.member.birthDate.take(10),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (node.member.location.isNotBlank()) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = node.member.location,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (node.member.phone.isNotBlank()) {
                Icon(
                    Icons.Default.Phone,
                    contentDescription = "Has contact",
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun CompactNodeContent(node: TreeNodeModel) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MemberAvatar(
            member = node.member,
            size = 44.dp,
            isHighlighted = node.isSelected || node.isAnchor
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = node.member.fullName.substringBefore(" "),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            node.relationFromAnchor?.let { rel ->
                Text(
                    text = if (node.isAnchor) "Me" else rel.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    color = if (node.isAnchor) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MinimalNodeContent(node: TreeNodeModel) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        MemberAvatar(
            member = node.member,
            size = 42.dp,
            isHighlighted = node.isSelected || node.isAnchor
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = node.member.nickName.ifBlank { node.member.fullName.substringBefore(" ") },
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (node.isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyTreeState(
    onAddFirstMember: () -> Unit,
    onLoadSampleFamily: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_heritage_empty_1796741315101),
            contentDescription = "Vanshavali heritage family tree illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .height(210.dp)
                .clip(RoundedCornerShape(24.dp))
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Begin Your Vanshavali",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Add yourself or an elder to start mapping parents, spouses, siblings, and extended Hinglish kinship automatically.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onAddFirstMember,
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .testTag("empty_add_first_member_button")
        ) {
            Icon(Icons.Default.Person, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add First Member (Me)")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onLoadSampleFamily,
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .testTag("load_sample_family_button")
        ) {
            Text("Load Sample Extended Family")
        }
    }
}
