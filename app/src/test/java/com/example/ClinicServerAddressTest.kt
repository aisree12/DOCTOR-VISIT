package com.example

import com.example.data.ClinicServerAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClinicServerAddressTest {
    @Test
    fun normalizesWorkerAddressAndTrailingSlash() {
        assertEquals(
            "https://clinic-a.workers.dev",
            ClinicServerAddress.normalize("  https://CLINIC-A.workers.dev/  ").getOrThrow()
        )
    }

    @Test
    fun rejectsInsecureHttp() {
        assertTrue(ClinicServerAddress.normalize("http://clinic-a.workers.dev").isFailure)
    }

    @Test
    fun rejectsApiPathAndQuery() {
        assertTrue(ClinicServerAddress.normalize("https://clinic-a.workers.dev/api").isFailure)
        assertTrue(ClinicServerAddress.normalize("https://clinic-a.workers.dev?x=1").isFailure)
    }

    @Test
    fun rejectsCredentialsInAddress() {
        assertTrue(ClinicServerAddress.normalize("https://user:pass@clinic-a.workers.dev").isFailure)
    }

    @Test
    fun createsStableDistinctLocalPartitionKeys() {
        val first = ClinicServerAddress.localPartitionKey("https://clinic-a.workers.dev")
        val same = ClinicServerAddress.localPartitionKey("https://clinic-a.workers.dev")
        val other = ClinicServerAddress.localPartitionKey("https://clinic-b.workers.dev")
        assertEquals(first, same)
        assertFalse(first == other)
        assertEquals(24, first.length)
    }
}
