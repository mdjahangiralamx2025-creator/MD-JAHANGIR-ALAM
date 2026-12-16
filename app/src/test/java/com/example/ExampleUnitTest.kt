package com.example

import com.example.engine.TwoFactorKeyExtractor
import com.example.model.DeviceProfileCatalog
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun twoFactorKey_preservesExactSpaces() {
    val input = "  P7MT   HWBP   PTIX NQFX  "
    assertEquals("P7MT HWBP PTIX NQFX", TwoFactorKeyExtractor.cleanKeyCandidate(input))
  }

  @Test
  fun deviceProfileCatalog_buildsValidBrowserPhonePair() {
    val profile = DeviceProfileCatalog.buildProfile("firefox", "redmi_13")
    assertEquals("Firefox • Redmi 13", profile.name)
    assertTrue(profile.mobileUserAgent.contains("Firefox/"))
  }
}
