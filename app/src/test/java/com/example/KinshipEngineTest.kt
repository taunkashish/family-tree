package com.example

import com.example.data.graph.FamilyGraphStore
import com.example.data.repository.GraphSnapshot
import com.example.domain.model.ElderOrderHint
import com.example.domain.model.Gender
import com.example.domain.model.KinEdge
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemberProfile
import com.example.domain.model.PrimitiveRelationType
import com.example.service.FamilyJsonSerializer
import com.example.service.KinshipInferenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class KinshipEngineTest {

    private fun buildSampleGraph(): FamilyGraphStore {
        val store = FamilyGraphStore()
        val dada = MemberProfile("dada", "Harbans", "", Gender.MALE, "1945-01-01")
        val papa = MemberProfile("papa", "Rajesh", "", Gender.MALE, "1972-05-10")
        val taya = MemberProfile("taya", "Mahesh", "", Gender.MALE, "1968-01-19")
        val tayi = MemberProfile("tayi", "Kavita", "", Gender.FEMALE, "1970-02-01")
        val chacha = MemberProfile("chacha", "Suresh", "", Gender.MALE, "1978-08-25")
        val chachi = MemberProfile("chachi", "Meera", "", Gender.FEMALE, "1980-04-12")
        val bua = MemberProfile("bua", "Rekha", "", Gender.FEMALE, "1974-09-08")
        val fufa = MemberProfile("fufa", "Anil", "", Gender.MALE, "1971-12-01")

        val me = MemberProfile("me", "Aarav", "Aaru", Gender.MALE, "1997-06-15")
        val wife = MemberProfile("wife", "Neha", "Nehu", Gender.FEMALE, "1998-09-20")
        val wifeDad = MemberProfile("w_dad", "Karan", "", Gender.MALE, "1969-03-03")
        val wifeChacha = MemberProfile("w_chacha", "Vikas", "", Gender.MALE, "1975-07-07")
        val wifeTaya = MemberProfile("w_taya", "Dev", "", Gender.MALE, "1965-02-02")
        val sala = MemberProfile("sala", "Kabir", "", Gender.MALE, "2001-01-01")

        val brother = MemberProfile("bro", "Rohan", "Chiku", Gender.MALE, "2000-04-02")
        val bhabhi = MemberProfile("bhabhi", "Priya", "Pihu", Gender.FEMALE, "2001-01-29")

        val members = listOf(dada, papa, taya, tayi, chacha, chachi, bua, fufa, me, wife, wifeDad, wifeChacha, wifeTaya, sala, brother, bhabhi)
        val edges = mutableListOf<KinEdge>()
        fun link(from: String, to: String, type: PrimitiveRelationType) {
            edges.add(KinEdge(UUID.randomUUID().toString(), from, to, type))
            edges.add(KinEdge(UUID.randomUUID().toString(), to, from, FamilyGraphStore.inverseOf(type)))
        }

        listOf(taya.id, papa.id, bua.id, chacha.id).forEach { link(dada.id, it, PrimitiveRelationType.PARENT_OF) }
        link(taya.id, tayi.id, PrimitiveRelationType.SPOUSE_OF)
        link(chacha.id, chachi.id, PrimitiveRelationType.SPOUSE_OF)
        link(bua.id, fufa.id, PrimitiveRelationType.SPOUSE_OF)

        link(papa.id, me.id, PrimitiveRelationType.PARENT_OF)
        link(papa.id, brother.id, PrimitiveRelationType.PARENT_OF)
        link(brother.id, bhabhi.id, PrimitiveRelationType.SPOUSE_OF)

        link(me.id, wife.id, PrimitiveRelationType.SPOUSE_OF)
        link(wifeDad.id, wife.id, PrimitiveRelationType.PARENT_OF)
        link(wifeDad.id, sala.id, PrimitiveRelationType.PARENT_OF)
        link(wifeDad.id, wifeChacha.id, PrimitiveRelationType.SIBLING_OF)
        link(wifeDad.id, wifeTaya.id, PrimitiveRelationType.SIBLING_OF)

        store.replaceAll(members, edges, emptyList())
        return store
    }

    @Test
    fun `infers Hinglish extended and in-law relations accurately`() {
        val store = buildSampleGraph()
        val engine = KinshipInferenceEngine(store)

        assertEquals("Bhabhi", engine.inferRelation("me", "bhabhi", LanguageMode.HINGLISH).label)
        assertEquals("Chacha", engine.inferRelation("me", "chacha", LanguageMode.HINGLISH).label)
        assertEquals("Chachi", engine.inferRelation("me", "chachi", LanguageMode.HINGLISH).label)
        assertEquals("Taya", engine.inferRelation("me", "taya", LanguageMode.HINGLISH).label)
        assertEquals("Tayi", engine.inferRelation("me", "tayi", LanguageMode.HINGLISH).label)
        assertEquals("Bua", engine.inferRelation("me", "bua", LanguageMode.HINGLISH).label)
        assertEquals("Fufa G", engine.inferRelation("me", "fufa", LanguageMode.HINGLISH).label)
        assertEquals("Sala", engine.inferRelation("me", "sala", LanguageMode.HINGLISH).label)
        assertEquals("Chacha Sasur", engine.inferRelation("me", "w_chacha", LanguageMode.HINGLISH).label)
        assertEquals("Taya Sasur", engine.inferRelation("me", "w_taya", LanguageMode.HINGLISH).label)

        // From wife's profile, brother's wife (younger brother of husband) is Devrani!
        assertEquals("Devrani", engine.inferRelation("wife", "bhabhi", LanguageMode.HINGLISH).label)
        // From wife's profile, husband's younger brother is Devar!
        assertEquals("Devar", engine.inferRelation("wife", "bro", LanguageMode.HINGLISH).label)
    }

    @Test
    fun `uses elderOrderHint fallback when birth dates are missing`() {
        val store = FamilyGraphStore()
        val papa = MemberProfile("papa", "Rajesh", "", Gender.MALE, "")
        val elderUncle = MemberProfile("taya", "Mahesh", "", Gender.MALE, "")
        val me = MemberProfile("me", "Aarav", "", Gender.MALE, "")

        val edges = listOf(
            KinEdge("1", "papa", "me", PrimitiveRelationType.PARENT_OF),
            KinEdge("2", "me", "papa", PrimitiveRelationType.CHILD_OF),
            KinEdge("3", "papa", "taya", PrimitiveRelationType.SIBLING_OF, elderOrderHint = ElderOrderHint.TARGET_ELDER),
            KinEdge("4", "taya", "papa", PrimitiveRelationType.SIBLING_OF, elderOrderHint = ElderOrderHint.SOURCE_ELDER)
        )
        store.replaceAll(listOf(papa, elderUncle, me), edges, emptyList())
        val engine = KinshipInferenceEngine(store)

        assertEquals("Taya", engine.inferRelation("me", "taya", LanguageMode.HINGLISH).label)
    }

    @Test
    fun `name search index matches both fullName and nickName`() {
        val store = buildSampleGraph()
        val byNick = store.searchMembersByNameOrNickname("Chiku")
        assertEquals(1, byNick.size)
        assertEquals("bro", byNick.first().id)

        val byName = store.searchMembersByNameOrNickname("Neha")
        assertEquals(1, byName.size)
        assertEquals("wife", byName.first().id)
    }

    @Test
    fun `json serialization roundtrips members and relations`() {
        val store = buildSampleGraph()
        val serializer = FamilyJsonSerializer(null)
        val snapshot = GraphSnapshot(
            members = store.getAllMembers(),
            edges = store.getAllEdges(),
            customRelations = emptyList()
        )
        val json = serializer.serialize(snapshot, "me")
        assertTrue(json.contains("Vanshavali"))
        val restored = serializer.deserialize(json)
        assertEquals("me", restored.anchorMemberId)
        assertEquals(snapshot.members.size, restored.snapshot.members.size)
        assertEquals(snapshot.edges.size, restored.snapshot.edges.size)
    }
}
