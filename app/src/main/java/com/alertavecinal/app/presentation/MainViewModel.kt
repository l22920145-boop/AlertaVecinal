package com.alertavecinal.app.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alertavecinal.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
sealed interface UiEvent { data class Message(val text: String): UiEvent }
sealed interface UiState { data object Idle: UiState; data object Busy: UiState; data class Error(val message: String): UiState; data class Success(val message: String): UiState }
class MainViewModel(private val auth: AuthRepository, private val repo: IncidentRepository, private val prefsRepo: PreferencesRepository, private val tracker: LocationTracker, private val createReport: CreateReportUseCase, private val nearby: GetNearbyIncidentsUseCase): ViewModel() {
    val user = auth.user.stateIn(viewModelScope,SharingStarted.Eagerly,null)
    val preferences = prefsRepo.preferences.stateIn(viewModelScope,SharingStarted.Eagerly,UserPreferences())
    private val _center = MutableStateFlow<Coordinates?>(null); val center = _center.asStateFlow()
    private val _state = MutableStateFlow<UiState>(UiState.Idle); val state = _state.asStateFlow()
    val reports = combine(repo.observe(),center,preferences) { items, pos, prefs -> if (pos == null) emptyList() else nearby(items,pos,prefs) }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    init { viewModelScope.launch { combine(user,center,preferences.map { it.radiusKm }.distinctUntilChanged()) { uid,pos,r -> Triple(uid,pos,r) }.collectLatest { (uid,pos,r) ->
        if (uid != null && pos != null) { while (currentCoroutineContext().isActive) { try { repo.syncNearby(pos,r); delay(15000) } catch (e: CancellationException) { throw e } catch (e: Exception) { delay(15000) } } }
    } } }
    private fun runAction(success: String, action: suspend () -> Unit) { viewModelScope.launch { _state.value=UiState.Busy; try { action(); _state.value=UiState.Success(success) } catch(e: CancellationException) { throw e } catch(e: Exception) { _state.value=UiState.Error(e.localizedMessage ?: "Operación no disponible") } } }
    fun login(email:String,password:String,register:Boolean) = runAction("Sesión iniciada") { if(register) auth.signUp(email.trim(),password) else auth.signIn(email.trim(),password) }
    fun logout() { auth.signOut(); _center.value=null; _state.value=UiState.Idle }
    fun locate() = runAction("Ubicación actualizada") { _center.value=tracker.current() }
    fun create(title:String,description:String,category:Category,photo:String,onSaved:()->Unit) = runAction("Guardado en Room; sincronización programada") { createReport(ReportDraft(title,description,category,requireNotNull(center.value){"Obtén tu ubicación"},photo)); onSaved() }
    fun vote(id:String) = runAction("Confirmación registrada") { repo.vote(id) }
    fun status(id:String,status:Status) = runAction("Estado actualizado") { repo.changeStatus(id,status) }
    fun save(prefs:UserPreferences) = runAction("Preferencias guardadas") { prefsRepo.save(prefs) }
    fun error(message:String) { _state.value=UiState.Error(message) }
    fun clear() { _state.value=UiState.Idle }
}
