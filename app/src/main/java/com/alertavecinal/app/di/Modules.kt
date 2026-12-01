package com.alertavecinal.app.di

import androidx.room.Room
import com.alertavecinal.app.data.*
import com.alertavecinal.app.domain.*
import com.alertavecinal.app.presentation.MainViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.storage.FirebaseStorage
import com.alertavecinal.app.BuildConfig
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module
val cloudModule = module {
    single { FirebaseAuth.getInstance().apply { if (BuildConfig.USE_EMULATORS) useEmulator("127.0.0.1",9099) } }
    single { FirebaseFirestore.getInstance().apply { if (BuildConfig.USE_EMULATORS) useEmulator("127.0.0.1",8080) } }
    single { FirebaseStorage.getInstance().apply { if (BuildConfig.USE_EMULATORS) useEmulator("127.0.0.1",9199) } }
}
val databaseModule = module {
    single { Room.databaseBuilder(androidContext(), AppDatabase::class.java,"alertavecinal.db").build() }
    single { get<AppDatabase>().incidents() }
    single<PreferencesRepository> { DataStorePreferences(androidContext()) }
}
val locationModule = module { single<LocationTracker> { GpsTracker(androidContext()) } }
val repositoryModule = module {
    single { HybridIncidentRepository(androidContext(),get(),get(),get(),get()) }
    single<IncidentRepository> { get<HybridIncidentRepository>() }
    single<AuthRepository> { FirebaseAuthRepository(get()) }
    factory { CreateReportUseCase(get()) }
    factory { GetNearbyIncidentsUseCase() }
    viewModel { MainViewModel(get(),get(),get(),get(),get(),get()) }
}
