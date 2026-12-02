package com.alertavecinal.app.di

import androidx.room.Room
import com.alertavecinal.app.data.*
import com.alertavecinal.app.domain.*
import com.alertavecinal.app.presentation.MainViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val cloudModule = module {
    single { SupabaseApi() }
    single { SupabaseAuthRepository(androidContext(), get()) }
    single<AuthRepository> { get<SupabaseAuthRepository>() }
}
val databaseModule = module {
    single { Room.databaseBuilder(androidContext(), AppDatabase::class.java, "alertavecinal.db").build() }
    single { get<AppDatabase>().incidents() }
    single<PreferencesRepository> { DataStorePreferences(androidContext()) }
}
val locationModule = module { single<LocationTracker> { GpsTracker(androidContext()) } }
val repositoryModule = module {
    single { HybridIncidentRepository(androidContext(), get(), get(), get()) }
    single<IncidentRepository> { get<HybridIncidentRepository>() }
    factory { CreateReportUseCase(get()) }
    factory { GetNearbyIncidentsUseCase() }
    viewModel { MainViewModel(get(), get(), get(), get(), get(), get()) }
}
