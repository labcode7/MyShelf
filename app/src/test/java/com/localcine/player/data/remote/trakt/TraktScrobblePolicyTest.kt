package com.localcine.player.data.remote.trakt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TraktScrobblePolicyTest {

    @Test
    fun `triggers watched completion at or above configured threshold`() {
        assertFalse(TraktScrobblePolicy.shouldMarkWatched(84.9f, thresholdPercent = 85))
        assertTrue(TraktScrobblePolicy.shouldMarkWatched(85.0f, thresholdPercent = 85))
        assertTrue(TraktScrobblePolicy.shouldMarkWatched(99.5f, thresholdPercent = 90))
    }

    @Test
    fun `clamps effective stop progress cleanly`() {
        assertEquals(85f, TraktScrobblePolicy.effectiveStopProgress(85f, 85), 0.01f)
        assertEquals(100f, TraktScrobblePolicy.effectiveStopProgress(110f, 85), 0.01f)
        assertEquals(42f, TraktScrobblePolicy.effectiveStopProgress(42f, 85), 0.01f)
    }
}
