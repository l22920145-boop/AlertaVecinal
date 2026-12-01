package com.alertavecinal.app
import com.alertavecinal.app.domain.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.Assert.*
class FakeRepository : IncidentRepository {
    var saved: ReportDraft? = null
    override fun observe() = flowOf(emptyList<IncidentReport>())
    override suspend fun create(draft: ReportDraft) { saved=draft }
    override suspend fun syncNearby(center: Coordinates,radiusKm:Int) {}
    override suspend fun vote(id:String) {}
    override suspend fun changeStatus(id:String,status:Status) {}
}
class DomainTest {
    @Test fun createValidReport() = runTest { val repo=FakeRepository(); CreateReportUseCase(repo)(ReportDraft(" Bache ","Afecta la calle",Category.BACHE,Coordinates(17.06,-96.72),"photo.jpg")); assertEquals("Bache",repo.saved?.title) }
    @Test fun rejectInvalidReport() = runTest { val repo=FakeRepository(); try { CreateReportUseCase(repo)(ReportDraft("", "Afecta la calle",Category.BACHE,Coordinates(17.06,-96.72),"photo.jpg")); fail("Debía rechazar título") } catch(e:IllegalArgumentException) { assertNull(repo.saved) } }
    @Test fun filterByRadiusAndCategory() { val center=Coordinates(17.06,-96.72); val a=IncidentReport("1","u","Bache","Calle",Category.BACHE,center); val b=a.copy(id="2",coordinates=Coordinates(18.0,-96.72));val c=a.copy(id="3",category=Category.AGUA);assertEquals(listOf(a),GetNearbyIncidentsUseCase()(listOf(a,b,c),center,UserPreferences(5,setOf(Category.BACHE)))) }
}
