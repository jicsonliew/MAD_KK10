package my.edu.um.floodwatch.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serializes sync requests and reacts to effective offline-to-online transitions. */
internal class ConnectivitySyncCoordinator(
    systemOnline: StateFlow<Boolean>,
    simulatedOffline: StateFlow<Boolean>,
    scope: CoroutineScope,
    private val flush: suspend () -> Int
) : AutoCloseable {
    private val flushMutex = Mutex()
    private var wasEffectivelyOnline = systemOnline.value && !simulatedOffline.value

    private val connectivityJob: Job = combine(systemOnline, simulatedOffline) { online, simulated ->
        online && !simulated
    }
        .distinctUntilChanged()
        .onEach {
            val shouldFlush = it && !wasEffectivelyOnline
            wasEffectivelyOnline = it
            if (shouldFlush) {
                try {
                    flushNow()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A later connectivity transition or explicit request can retry the queue.
                }
            }
        }
        .launchIn(scope)

    suspend fun flushNow(): Int = flushMutex.withLock { flush() }

    override fun close() {
        connectivityJob.cancel()
    }
}
