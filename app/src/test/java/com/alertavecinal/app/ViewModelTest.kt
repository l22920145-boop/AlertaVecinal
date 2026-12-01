
package com.alertavecinal.app

import com.alertavecinal.app.domain.*
import com.alertavecinal.app.presentation.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Test
import org.junit.Before
import org.junit.After
import org.junit.Assert.*
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loginUpdatesSessionAndLocateUpdatesCenter() =
        runTest(dispatcher) {

            val store = ViewModelStore()

            try {
                val auth = object : AuthRepository {
                    override val user =
                        MutableStateFlow<String?>(null)

                    override suspend fun signIn(
                        email: String,
                        password: String
                    ) {
                        user.value = "uid"
                    }

                    override suspend fun signUp(
                        email: String,
                        password: String
                    ) {
                        user.value = "uid"
                    }

                    override fun signOut() {
                        user.value = null
                    }
                }

                val prefs = object : PreferencesRepository {
                    override val preferences =
                        MutableStateFlow(UserPreferences())

                    override suspend fun save(
                        prefs: UserPreferences
                    ) {
                        preferences.value = prefs
                    }
                }

                val loc = object : LocationTracker {
                    override suspend fun current() =
                        Coordinates(17.06, -96.72)
                }

                val repo = FakeRepository()

                val vm = ViewModelProvider(
                    store,
                    object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(
                            modelClass: Class<T>
                        ): T = MainViewModel(
                            auth,
                            repo,
                            prefs,
                            loc,
                            CreateReportUseCase(repo),
                            GetNearbyIncidentsUseCase()
                        ) as T
                    }
                )[MainViewModel::class.java]

                vm.login(
                    "test@example.com",
                    "123456",
                    false
                )

                runCurrent()

                assertEquals("uid", vm.user.value)

                vm.locate()

                runCurrent()

                assertEquals(
                    Coordinates(17.06, -96.72),
                    vm.center.value
                )

            } finally {
                store.clear()
                runCurrent()
            }
        }
}
