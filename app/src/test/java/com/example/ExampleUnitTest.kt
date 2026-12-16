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
    assertEquals(10, DeviceProfileCatalog.browsers.size)
    assertEquals(20, DeviceProfileCatalog.phones.size)
    val profile = DeviceProfileCatalog.buildProfile("firefox", "redmi_13_pro")
    assertEquals("Firefox • Redmi Note 13 Pro", profile.name)
    assertTrue(profile.mobileUserAgent.contains("Firefox/"))
  }
}
