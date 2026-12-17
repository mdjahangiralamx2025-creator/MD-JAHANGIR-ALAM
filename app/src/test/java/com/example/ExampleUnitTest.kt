package com.example

import com.example.engine.ExtensionManager
import com.example.engine.TwoFactorKeyExtractor
import com.example.model.DeviceProfileCatalog
import com.example.model.ExtensionContentRule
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

  @Test
  fun extensionPatternMatcher_matchesInstagramAndAllUrls() {
    assertTrue(ExtensionManager.patternMatchesUrl("<all_urls>", "https://www.instagram.com/"))
    assertTrue(ExtensionManager.patternMatchesUrl("*://*.instagram.com/*", "https://www.instagram.com/accounts/emailsignup/"))
    assertTrue(ExtensionManager.patternMatchesUrl("*://*.instagram.com/*", "https://accountscenter.instagram.com/"))
    assertFalse(ExtensionManager.patternMatchesUrl("*://*.instagram.com/*", "https://google.com/"))

    val rule = ExtensionContentRule(
      matches = listOf("*://*.instagram.com/*"),
      excludeMatches = listOf("*://www.instagram.com/accounts/login/*")
    )
    assertTrue(ExtensionManager.ruleMatchesUrl(rule, "https://www.instagram.com/accounts/emailsignup/"))
    assertFalse(ExtensionManager.ruleMatchesUrl(rule, "https://www.instagram.com/accounts/login/"))
  }

  @Test
  fun extensionPatternMatcher_matchesRecaptchaAndCaptchaIframes() {
    assertTrue(
      ExtensionManager.patternMatchesUrl(
        "*://*.google.com/recaptcha/*",
        "https://www.google.com/recaptcha/api2/bframe?hl=en&v=xyz"
      )
    )
    assertTrue(
      ExtensionManager.patternMatchesUrl(
        "*://*.google.com/recaptcha/*",
        "https://google.com/recaptcha/enterprise/anchor"
      )
    )
    assertTrue(
      ExtensionManager.patternMatchesUrl(
        "*://*.recaptcha.net/*",
        "https://www.recaptcha.net/recaptcha/api2/anchor?k=123"
      )
    )
    assertTrue(
      ExtensionManager.patternMatchesUrl(
        "*://*.hcaptcha.com/*",
        "https://newassets.hcaptcha.com/captcha/v1/123/static/hcaptcha.html"
      )
    )
    assertFalse(
      ExtensionManager.patternMatchesUrl(
        "*://*.google.com/recaptcha/*",
        "https://www.google.com/search?q=test"
      )
    )
  }
}
