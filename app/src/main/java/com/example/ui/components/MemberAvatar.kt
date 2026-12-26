package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.Gender
import com.example.domain.model.MemberProfile
import java.io.File

@Composable
fun MemberAvatar(
    member: MemberProfile,
    size: Dp = 48.dp,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ringColor = when {
        isHighlighted -> MaterialTheme.colorScheme.primary
        member.gender == Gender.FEMALE -> MaterialTheme.colorScheme.tertiary
        member.gender == Gender.MALE -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline
    }
    val bgTint = when (member.gender) {
        Gender.FEMALE -> MaterialTheme.colorScheme.tertiaryContainer
        Gender.MALE -> MaterialTheme.colorScheme.secondaryContainer
        Gender.OTHER -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textTint = when (member.gender) {
        Gender.FEMALE -> MaterialTheme.colorScheme.onTertiaryContainer
        Gender.MALE -> MaterialTheme.colorScheme.onSecondaryContainer
        Gender.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val initials = member.fullName
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "?" }

    val photoFile = member.photoPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgTint)
            .border(BorderStroke(if (isHighlighted) 2.5.dp else 1.5.dp, ringColor), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (photoFile != null) {
            AsyncImage(
                model = photoFile,
                contentDescription = "${member.fullName} photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = textTint
            )
        }
    }
}
