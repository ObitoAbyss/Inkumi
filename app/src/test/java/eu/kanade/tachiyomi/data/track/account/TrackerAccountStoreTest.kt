package eu.kanade.tachiyomi.data.track.account

import eu.kanade.domain.track.service.TrackPreferences
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

// KMK -->
@Execution(ExecutionMode.CONCURRENT)
class TrackerAccountStoreTest {

    private class FakePreferenceStore : PreferenceStore {
        private val strings = mutableMapOf<String, MutableStateFlow<String>>()

        override fun getString(key: String, defaultValue: String): Preference<String> {
            val flow = strings.getOrPut(key) { MutableStateFlow(defaultValue) }
            return object : Preference<String> {
                override fun key(): String = key
                override fun get(): String = flow.value
                override fun set(value: String) {
                    flow.value = value
                }
                override fun isSet(): Boolean = flow.value != defaultValue
                override fun delete() {
                    flow.value = defaultValue
                }
                override fun defaultValue(): String = defaultValue
                override fun changes(): Flow<String> = flow.asStateFlow()
                override fun stateIn(scope: CoroutineScope): StateFlow<String> = flow.asStateFlow()
            }
        }

        override fun getLong(key: String, defaultValue: Long): Preference<Long> = constPref(key, defaultValue)
        override fun getInt(key: String, defaultValue: Int): Preference<Int> = constPref(key, defaultValue)
        override fun getFloat(key: String, defaultValue: Float): Preference<Float> = constPref(key, defaultValue)
        override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> = constPref(key, defaultValue)
        override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> = constPref(key, defaultValue)
        override fun <T> getObjectFromString(
            key: String,
            defaultValue: T,
            serializer: (T) -> String,
            deserializer: (String) -> T,
        ): Preference<T> = constPref(key, defaultValue)
        override fun <T> getObjectFromInt(
            key: String,
            defaultValue: T,
            serializer: (T) -> Int,
            deserializer: (Int) -> T,
        ): Preference<T> = constPref(key, defaultValue)

        private fun <T> constPref(key: String, defaultValue: T): Preference<T> = object : Preference<T> {
            private val flow = MutableStateFlow(defaultValue)
            override fun key(): String = key
            override fun get(): T = flow.value
            override fun set(value: T) {
                flow.value = value
            }
            override fun isSet(): Boolean = flow.value != defaultValue
            override fun delete() {
                flow.value = defaultValue
            }
            override fun defaultValue(): T = defaultValue
            override fun changes(): Flow<T> = flow.asStateFlow()
            override fun stateIn(scope: CoroutineScope): StateFlow<T> = flow.asStateFlow()
        }
        override fun getAll(): Map<String, *> = strings
    }

    private fun newStore(): TrackerAccountStore {
        val prefs = TrackPreferences(FakePreferenceStore())
        return TrackerAccountStore(prefs, Json { ignoreUnknownKeys = true })
    }

    @Test
    fun `first added account becomes default and switching default updates cleanly`() {
        val store = newStore()
        store.upsertAccount(2L, TrackerAccount(id = "u1", label = "Main", username = "alice", token = "t1"))
        store.upsertAccount(2L, TrackerAccount(id = "u2", label = "Alt", username = "bob", token = "t2"))

        store.defaultAccount(2L)?.id shouldBe "u1"
        store.accounts(2L).count { it.isDefault } shouldBe 1

        store.setDefaultAccount(2L, "u2")
        store.defaultAccount(2L)?.id shouldBe "u2"
        store.accountFor(2L, "u1")?.username shouldBe "alice"
    }

    @Test
    fun `removing default account promotes remaining account and clearing leaves empty list`() {
        val store = newStore()
        store.upsertAccount(1L, TrackerAccount(id = "u1", label = "Main", username = "alice"))
        store.upsertAccount(1L, TrackerAccount(id = "u2", label = "Alt", username = "bob"))

        store.removeAccount(1L, "u1")
        store.defaultAccount(1L)?.id shouldBe "u2"

        store.removeAccount(1L, "u2")
        store.accounts(1L) shouldBe emptyList()
    }

    @Test
    fun `accounts are isolated per tracker id`() {
        val store = newStore()
        store.upsertAccount(1L, TrackerAccount(id = "mal1", label = "MAL", username = "alice"))
        store.upsertAccount(2L, TrackerAccount(id = "al1", label = "AL", username = "bob"))

        store.accounts(1L).map { it.id } shouldBe listOf("mal1")
        store.accounts(2L).map { it.id } shouldBe listOf("al1")
    }
}
// KMK <--
