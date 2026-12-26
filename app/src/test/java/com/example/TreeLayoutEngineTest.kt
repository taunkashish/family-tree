package com.example

import com.example.data.graph.FamilyGraphStore
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.example.service.KinshipInferenceEngine
import com.example.service.TreeLayoutEngine
import com.example.service.TreePresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID
import kotlin.math.abs

class TreeLayoutEngineTest {

    private fun buildExtendedFamily(): FamilyGraphStore {
        val store = FamilyGraphStore()
        val dada = MemberProfile("dada", "Harbans Lal", "", Gender.MALE, "1945-03-14")
        val dadi = MemberProfile("dadi", "Kamla Devi", "", Gender.FEMALE, "1949-07-22")
        val papa = MemberProfile("papa", "Rajesh Sharma", "", Gender.MALE, "1972-05-10")
        val mummy = MemberProfile("mummy", "Sunita Sharma", "", Gender.FEMALE, "1975-11-03")
        val chacha = MemberProfile("chacha", "Suresh Sharma", "", Gender.MALE, "1978-08-25")
        val chachi = MemberProfile("chachi", "Meera Sharma", "", Gender.FEMALE, "1981-02-18")
        val cousin = MemberProfile("cousin", "Kabir Sharma", "", Gender.MALE, "2006-04-01")
        val me = MemberProfile("me", "Aarav Sharma", "", Gender.MALE, "1997-06-15")
        val wife = MemberProfile("wife", "Neha Sharma", "", Gender.FEMALE, "1998-09-20")
        val son = MemberProfile("son", "Vivaan Sharma", "", Gender.MALE, "2023-01-12")
        val daughter = MemberProfile("daughter", "Amulya Sharma", "", Gender.FEMALE, "2025-02-01")

        val members = listOf(dada, dadi, papa, mummy, chacha, chachi, cousin, me, wife, son, daughter)
        val edges = mutableListOf<KinEdge>()
        fun link(from: String, to: String, type: PrimitiveRelationType) {
            edges.add(KinEdge(UUID.randomUUID().toString(), from, to, type))
            edges.add(KinEdge(UUID.randomUUID().toString(), to, from, FamilyGraphStore.inverseOf(type)))
        }

        link(dada.id, dadi.id, PrimitiveRelationType.SPOUSE_OF)
        link(papa.id, mummy.id, PrimitiveRelationType.SPOUSE_OF)
        link(chacha.id, chachi.id, PrimitiveRelationType.SPOUSE_OF)
        link(me.id, wife.id, PrimitiveRelationType.SPOUSE_OF)

        link(dada.id, papa.id, PrimitiveRelationType.PARENT_OF)
        link(dadi.id, papa.id, PrimitiveRelationType.PARENT_OF)
        link(dada.id, chacha.id, PrimitiveRelationType.PARENT_OF)
        link(dadi.id, chacha.id, PrimitiveRelationType.PARENT_OF)

        link(chacha.id, cousin.id, PrimitiveRelationType.PARENT_OF)
        link(chachi.id, cousin.id, PrimitiveRelationType.PARENT_OF)

        link(papa.id, me.id, PrimitiveRelationType.PARENT_OF)
        link(mummy.id, me.id, PrimitiveRelationType.PARENT_OF)

        link(me.id, son.id, PrimitiveRelationType.PARENT_OF)
        link(wife.id, son.id, PrimitiveRelationType.PARENT_OF)
        link(me.id, daughter.id, PrimitiveRelationType.PARENT_OF)
        link(wife.id, daughter.id, PrimitiveRelationType.PARENT_OF)

        store.replaceAll(members, edges, emptyList())
        return store
    }

    @Test
    fun `cards never overlap horizontally or vertically in dp space`() {
        val store = buildExtendedFamily()
        val engine = TreeLayoutEngine(store, KinshipInferenceEngine(store))
        val presentation = engine.buildPresentation("me", "me", LanguageMode.HINGLISH, emptySet())

        assertEquals(11, presentation.visibleMemberCount)
        assertTrue(presentation.unionHubs.isNotEmpty())

        val nodes = presentation.nodes
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val a = nodes[i]
                val b = nodes[j]
                val overlapsX = abs(a.xDp - b.xDp) < TreePresentation.CARD_WIDTH_DP + 16f
                val overlapsY = abs(a.yDp - b.yDp) < TreePresentation.CARD_HEIGHT_DP + 16f
                assertFalse(
                    "Cards ${a.member.fullName} and ${b.member.fullName} overlap at (${a.xDp},${a.yDp}) vs (${b.xDp},${b.yDp})",
                    overlapsX && overlapsY
                )
            }
        }
    }

    @Test
    fun `couple union hubs group spouses and drop children cleanly`() {
        val store = buildExtendedFamily()
        val engine = TreeLayoutEngine(store, KinshipInferenceEngine(store))
        val presentation = engine.buildPresentation("me", "son", LanguageMode.HINGLISH, emptySet())

        val meWifeHub = presentation.unionHubs.first {
            it.parentMemberIds.containsAll(listOf("me", "wife"))
        }
        assertEquals(2, meWifeHub.childBranches.size)
        assertTrue(meWifeHub.isStemHighlighted)
        assertTrue(meWifeHub.canCollapse)
    }

    @Test
    fun `collapsing branch hides descendants but protects selected node path`() {
        val store = buildExtendedFamily()
        val engine = TreeLayoutEngine(store, KinshipInferenceEngine(store))

        // Collapse chacha+chachi branch -> hides cousin
        val chachaBranchKey = listOf("chacha", "chachi").minOrNull()!!
        val collapsed = engine.buildPresentation("me", "me", LanguageMode.HINGLISH, setOf(chachaBranchKey))
        assertEquals(10, collapsed.visibleMemberCount)
        assertTrue(collapsed.nodes.none { it.member.id == "cousin" })
        assertTrue(collapsed.effectiveCollapsedBranchKeys.contains(chachaBranchKey))

        // When cousin is selected, branch auto-expands so highlighted path is always visible
        val focused = engine.buildPresentation("me", "cousin", LanguageMode.HINGLISH, setOf(chachaBranchKey))
        assertEquals(11, focused.visibleMemberCount)
        assertTrue(focused.nodes.any { it.member.id == "cousin" })
        assertFalse(focused.effectiveCollapsedBranchKeys.contains(chachaBranchKey))
    }
}
