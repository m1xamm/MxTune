package mxtune.app.history

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import android.widget.Toast
import androidx.annotation.MainThread
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mxtune.app.R

internal class ListeningHistory private constructor(private val context: Context) {
    companion object {
        private var instance: ListeningHistory? = null

        @Synchronized
        fun get(context: Context): ListeningHistory =
            instance ?: ListeningHistory(context.applicationContext).also { instance = it }
    }

    interface Observer {
        fun finishSession()
        fun startSession()
    }

    private val observers = mutableSetOf<Observer>()
    private val prefs = context.getSharedPreferences("history_options", Context.MODE_PRIVATE)
    private val settings = MutableStateFlow(
        HistoryOptions(
            enabled = prefs.getBoolean("enabled", true),
            privateMode = prefs.getBoolean("private", false),
            retention = HistoryPeriod.entries.find { it.name == prefs.getString("retention", null) } ?: HistoryPeriod.All,
            threshold = ListenThreshold.entries.find { it.name == prefs.getString("threshold", null) }
                ?: ListenThreshold.ThirtySeconds,
        ),
    )
    val options: StateFlow<HistoryOptions> = settings

    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + worker)
    private val database by lazy { ListeningDatabase(context) }
    private val revision = MutableStateFlow(0L)
    private var expiredBefore = Long.MIN_VALUE
    private val calendar = flow {
        while (true) {
            val zone = ZoneId.systemDefault()
            emit(LocalDate.now(zone) to zone)
            delay(60_000L)
        }
    }.distinctUntilChanged()

    val summary = observe(HistoryPeriod.Week, details = false)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000, 0), ListeningStats())

    init {
        scope.launch { access { expire() } }
    }

    @MainThread
    fun observeSessions(observer: Observer) {
        observers.add(observer)
    }

    @MainThread
    fun stopObserving(observer: Observer) {
        observers.remove(observer)
    }

    @MainThread
    fun update(options: HistoryOptions) {
        val previous = settings.value
        if (options == previous) return
        val reset = options.recording != previous.recording
        if (reset) observers.forEach { it.finishSession() }
        settings.value = options
        prefs.edit()
            .putBoolean("enabled", options.enabled)
            .putBoolean("private", options.privateMode)
            .putString("retention", options.retention.name)
            .putString("threshold", options.threshold.name)
            .apply()
        if (options.retention != previous.retention) {
            write { expire(options.retention) }
        }
        if (reset) observers.forEach { it.startSession() }
    }

    @MainThread
    fun clear(period: HistoryPeriod) {
        observers.forEach { it.finishSession() }
        val zone = ZoneId.systemDefault()
        val start = period.start(LocalDate.now(zone), zone)
        write { database.clear(start) }
        observers.forEach { it.startSession() }
    }

    @MainThread
    fun record(sessionId: String, listen: RecentListen) {
        if (!options.value.recording || listen.listenedMs <= 0L) return
        write {
            expire()
            if (listen.startedAt >= expiredBefore) database.save(sessionId, listen)
        }
    }

    fun stats(period: HistoryPeriod): Flow<ListeningStats> = observe(period, details = true)

    suspend fun exportListens(): List<ListenRecord> = withContext(worker) { database.allListens() }

    suspend fun restoreListens(records: List<ListenRecord>) {
        withContext(worker) {
            database.mergeListens(records)
            val zone = ZoneId.systemDefault()
            val start = options.value.retention.start(LocalDate.now(zone), zone)
            database.expire(start)
            expiredBefore = start
            revision.value++
        }
    }

    private fun observe(period: HistoryPeriod, details: Boolean) =
        combine(revision, calendar) { _, (today, zone) ->
            access {
                expire()
                database.stats(period, today, zone, details)
            } ?: ListeningStats()
        }.flowOn(worker)

    private fun expire(period: HistoryPeriod = options.value.retention) {
        val zone = ZoneId.systemDefault()
        val start = period.start(LocalDate.now(zone), zone)
        if (expiredBefore != start) {
            database.expire(start)
            expiredBefore = start
        }
    }

    private fun write(action: () -> Unit) {
        scope.launch {
            access {
                action()
                revision.value++
            }
        }
    }

    private fun <T> access(action: () -> T): T? = try {
        action()
    } catch (error: SQLiteException) {
        Log.e("ListeningHistory", "Database operation failed", error)
        scope.launch(Dispatchers.Main) {
            Toast.makeText(context, R.string.history_database_error, Toast.LENGTH_SHORT).show()
        }
        null
    }
}
