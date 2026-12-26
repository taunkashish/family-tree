package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.graph.FamilyGraphStore
import com.example.data.local.VanshavaliDatabase
import com.example.data.media.ThumbnailStorage
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.FamilyRepository
import com.example.domain.model.Gender
import com.example.domain.model.LanguageMode
import com.example.domain.model.PrimitiveRelationType
import com.example.service.FamilyService
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FamilyServiceAutoLinkTest {

    private lateinit var db: VanshavaliDatabase
    private lateinit var service: FamilyService
    private lateinit var graphStore: FamilyGraphStore

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VanshavaliDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        graphStore = FamilyGraphStore()
        val repo = FamilyRepository(db.familyDao(), graphStore)
        val prefs = AppPreferencesRepository(context)
        val thumbs = ThumbnailStorage(context)
        service = FamilyService(repo, prefs, thumbs)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `adding child to mother auto-links father and adding sibling auto-links both parents`() = runTest {
        val me = service.addOrUpdateMember(
            null, "Me", "", Gender.MALE, "1990-01-01", "", "", "", "", null, null
        )
        val wife = service.addOrUpdateMember(
            null, "Wife", "", Gender.FEMALE, "1992-01-01", "", "", "", "", null, null
        )
        service.addRelation(wife.id, me.id, PrimitiveRelationType.SPOUSE_OF)

        // Add Son connected only to Mother (Wife)
        val son = service.addOrUpdateMember(
            null, "Son", "", Gender.MALE, "2018-05-05", "", "", "", "", null, null
        )
        service.addRelation(son.id, wife.id, PrimitiveRelationType.CHILD_OF, autoLinkFamilyContext = true)

        // Son should now be directly linked to BOTH Wife and Me
        val sonRelToMe = service.inferRelation(me.id, son.id, LanguageMode.HINGLISH)
        val sonRelToWife = service.inferRelation(wife.id, son.id, LanguageMode.HINGLISH)
        assertTrue(sonRelToMe.isDirect)
        assertTrue(sonRelToWife.isDirect)
        assertEquals("Beta", sonRelToMe.label)
        assertEquals("Beta", sonRelToWife.label)

        // Now add Amulya as Sister (SIBLING_OF) of Son
        val amulya = service.addOrUpdateMember(
            null, "Amulya", "", Gender.FEMALE, "2020-07-10", "", "", "", "", null, null
        )
        service.addRelation(amulya.id, son.id, PrimitiveRelationType.SIBLING_OF, autoLinkFamilyContext = true)

        // Amulya should now be directly linked to BOTH Me and Wife, as well as Son
        val amulyaToMe = service.inferRelation(me.id, amulya.id, LanguageMode.HINGLISH)
        val amulyaToWife = service.inferRelation(wife.id, amulya.id, LanguageMode.HINGLISH)
        assertTrue(amulyaToMe.isDirect)
        assertTrue(amulyaToWife.isDirect)
        assertEquals("Beti", amulyaToMe.label)
        assertEquals("Beti", amulyaToWife.label)
        assertEquals("Chhoti Behan", service.inferRelation(son.id, amulya.id, LanguageMode.HINGLISH).label)
    }
}
