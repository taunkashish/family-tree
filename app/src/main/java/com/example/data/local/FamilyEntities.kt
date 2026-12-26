package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "members")
data class MemberEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val nickName: String,
    val gender: String,
    val birthDate: String,
    val location: String,
    val phone: String,
    val email: String,
    val notes: String,
    val photoPath: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "primitive_relations")
data class RelationEdgeEntity(
    @PrimaryKey val id: String,
    val fromMemberId: String,
    val toMemberId: String,
    val relationType: String,
    val customRelationId: String?,
    val elderOrderHint: String,
    val notes: String
)

@Entity(tableName = "custom_relation_defs")
data class CustomRelationEntity(
    @PrimaryKey val id: String,
    val code: String,
    val hinglishLabel: String,
    val englishLabel: String,
    val inverseHinglishLabel: String,
    val inverseEnglishLabel: String,
    val maleVariantHinglish: String,
    val femaleVariantHinglish: String,
    val translationsJson: String
)
