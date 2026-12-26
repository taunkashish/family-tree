package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FamilyDao {
    @Query("SELECT * FROM members ORDER BY fullName ASC")
    fun observeMembers(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM primitive_relations")
    fun observeRelations(): Flow<List<RelationEdgeEntity>>

    @Query("SELECT * FROM custom_relation_defs ORDER BY hinglishLabel ASC")
    fun observeCustomRelations(): Flow<List<CustomRelationEntity>>

    @Query("SELECT * FROM members")
    suspend fun getAllMembersOnce(): List<MemberEntity>

    @Query("SELECT * FROM primitive_relations")
    suspend fun getAllRelationsOnce(): List<RelationEdgeEntity>

    @Query("SELECT * FROM custom_relation_defs")
    suspend fun getAllCustomRelationsOnce(): List<CustomRelationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(member: MemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<MemberEntity>)

    @Query("DELETE FROM members WHERE id = :memberId")
    suspend fun deleteMember(memberId: String)

    @Query("DELETE FROM primitive_relations WHERE fromMemberId = :memberId OR toMemberId = :memberId")
    suspend fun deleteRelationsForMember(memberId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRelations(relations: List<RelationEdgeEntity>)

    @Query("DELETE FROM primitive_relations WHERE id IN (:edgeIds)")
    suspend fun deleteRelationsByIds(edgeIds: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomRelation(def: CustomRelationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomRelations(defs: List<CustomRelationEntity>)

    @Query("DELETE FROM members")
    suspend fun clearMembers()

    @Query("DELETE FROM primitive_relations")
    suspend fun clearRelations()

    @Query("DELETE FROM custom_relation_defs")
    suspend fun clearCustomRelations()

    @Transaction
    suspend fun replaceAllData(
        members: List<MemberEntity>,
        relations: List<RelationEdgeEntity>,
        customRelations: List<CustomRelationEntity>
    ) {
        clearRelations()
        clearMembers()
        clearCustomRelations()
        upsertCustomRelations(customRelations)
        upsertMembers(members)
        upsertRelations(relations)
    }
}
