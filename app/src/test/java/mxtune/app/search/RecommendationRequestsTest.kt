package mxtune.app.search

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RecommendationRequestsTest {
    @Test
    fun limitsConcurrencyAndIsolatesIndividualFailures() = runBlocking {
        var active = 0
        var peak = 0
        val results = List(40) { index ->
            async {
                RecommendationEngine.request {
                    active++
                    peak = maxOf(peak, active)
                    yield()
                    active--
                    if (index % 2 == 0) throw IOException()
                    index
                }
            }
        }.awaitAll()
        assertEquals(4, peak)
        assertEquals((1..39 step 2).toList(), results.filterNotNull())
    }

    @Test
    fun cancellationIsNotReportedAsEmptyResults() {
        assertThrows(CancellationException::class.java) {
            runBlocking { RecommendationEngine.request<Unit> { throw CancellationException() } }
        }
    }
}
