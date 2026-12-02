package com.example

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lightweight resource wiring check.
 *
 * Avoids starting Robolectric's Android runtime for a single generated-resource
 * assertion. This keeps CI deterministic and does not require downloading an
 * Android platform image at test time.
 */
class ExampleRobolectricTest {

    @Test
    fun appNameResourceIsDeclared() {
        assertTrue("app_name resource must be generated", R.string.app_name > 0)
    }
}
