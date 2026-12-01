package com.alertavecinal.app.domain

import kotlinx.coroutines.flow.Flow
import kotlin.math.*

enum class Category(val label: String) { BACHE("Bache"), AGUA("Fuga de agua"), BASURA("Basura"), LUZ("Alumbrado"), OTRO("Otro") }
enum class Status(val label: String) { PENDIENTE("Pendiente"), REVISION("En revisión"), RESUELTO("Resuelto") }
data class Coordinates(val latitude: Double, val longitude: Double)
data class IncidentReport(val id: String, val authorId: String, val title: String, val description: String,
    val category: Category, val coordinates: Coordinates, val status: Status = Status.PENDIENTE,
    val photo: String = "", val votes: Int = 0, val createdAt: Long = 0, val pending: Boolean = false)
data class UserPreferences(val radiusKm: Int = 5, val categories: Set<Category> = Category.entries.toSet(), val dark: Boolean = false)
data class ReportDraft(val title: String, val description: String, val category: Category, val coordinates: Coordinates, val photo: String)
interface IncidentRepository {
    fun observe(): Flow<List<IncidentReport>>
    suspend fun create(draft: ReportDraft)
    suspend fun syncNearby(center: Coordinates, radiusKm: Int)
    suspend fun vote(id: String)
    suspend fun changeStatus(id: String, status: Status)
}
interface PreferencesRepository { val preferences: Flow<UserPreferences>; suspend fun save(prefs: UserPreferences) }
interface AuthRepository { val user: Flow<String?>; suspend fun signIn(email: String, password: String); suspend fun signUp(email: String, password: String); fun signOut() }
interface LocationTracker { suspend fun current(): Coordinates }
class CreateReportUseCase(private val repository: IncidentRepository) {
    suspend operator fun invoke(draft: ReportDraft) {
        require(draft.title.trim().length in 3..100) { "Título: de 3 a 100 caracteres" }
        require(draft.description.trim().length in 5..1000) { "Descripción: de 5 a 1000 caracteres" }
        require(draft.coordinates.latitude in -90.0..90.0 && draft.coordinates.longitude in -180.0..180.0) { "Ubicación inválida" }
        require(draft.photo.isNotBlank()) { "Agrega una fotografía" }
        repository.create(draft.copy(title = draft.title.trim(), description = draft.description.trim()))
    }
}
class GetNearbyIncidentsUseCase {
    operator fun invoke(reports: List<IncidentReport>, center: Coordinates, prefs: UserPreferences): List<IncidentReport> =
        reports.filter { it.category in prefs.categories && distance(center, it.coordinates) <= prefs.radiusKm }.sortedByDescending { it.createdAt }
    fun distance(a: Coordinates, b: Coordinates): Double {
        val dLat = Math.toRadians(b.latitude-a.latitude); val dLon = Math.toRadians(b.longitude-a.longitude)
        val h = sin(dLat/2).pow(2) + cos(Math.toRadians(a.latitude))*cos(Math.toRadians(b.latitude))*sin(dLon/2).pow(2)
        return 6371 * 2 * asin(sqrt(h.coerceIn(0.0,1.0)))
    }
}
