package com.example

import com.example.engine.TwoFactorKeyExtractor
import com.example.model.CookieInputParser
import com.example.model.CookieSiteTarget
import com.example.model.DeviceProfileCatalog
import com.example.model.IdentityGenerator
import com.example.model.ProxyParser
import com.example.model.ProxyScheme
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
    assertEquals(24, DeviceProfileCatalog.browsers.size)
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "chrome" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "firefox" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "edge" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "opera" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "opera_gx" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "brave" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "vivaldi" })
    assertTrue(DeviceProfileCatalog.browsers.any { it.id == "safari" })
    assertEquals(20, DeviceProfileCatalog.phones.size)

    val profile = DeviceProfileCatalog.buildProfile("chrome", "s25_ultra")
    assertEquals("Chrome • S25 Ultra", profile.name)
    assertTrue(profile.mobileUserAgent.contains("Chrome/"))

    val ffProfile = DeviceProfileCatalog.buildProfile("firefox", "s25_ultra")
    assertEquals("Firefox • S25 Ultra", ffProfile.name)
    assertTrue(ffProfile.mobileUserAgent.contains("Firefox/"))

    val iphoneChrome = DeviceProfileCatalog.buildProfile("chrome", "iphone_16_pro_max")
    assertEquals("iPhone", iphoneChrome.platform)
    assertTrue(iphoneChrome.mobileUserAgent.contains("iPhone;"))
    assertTrue(iphoneChrome.mobileUserAgent.contains("CriOS/"))

    val iphoneEdge = DeviceProfileCatalog.buildProfile("edge", "iphone_16_pro_max")
    assertTrue(iphoneEdge.mobileUserAgent.contains("EdgiOS/"))

    val safariOnAndroid = DeviceProfileCatalog.buildProfile("safari", "s25_ultra")
    assertEquals("iPhone", safariOnAndroid.platform)
    assertTrue(safariOnAndroid.mobileUserAgent.contains("iPhone;"))

    val ipad = DeviceProfileCatalog.buildProfile("safari", "ipad_pro_m4")
    assertEquals("iPad", ipad.platform)
    assertTrue(ipad.mobileUserAgent.contains("iPad;"))
  }

  @Test
  fun deviceProfileCatalog_preservesCustomUserAgentOnMobileAndDesktop() {
    val ua = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
    val profile = DeviceProfileCatalog.buildProfile("custom", "s24_ultra", ua)
    assertTrue(profile.isCustom)
    assertEquals(ua, profile.mobileUserAgent)
    assertEquals(ua, profile.desktopUserAgent)
    assertEquals("iPhone", profile.platform)
    assertEquals("Apple Computer, Inc.", profile.vendor)
  }

  @Test
  fun sanitizeDefaultUserAgent_removesWebViewMarkers() {
    val raw = "Mozilla/5.0 (Linux; Android 14; SM-S928B Build/UP1A.231005.007; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36"
    val clean = DeviceProfileCatalog.sanitizeDefaultUserAgent(raw)
    assertFalse(clean.contains("; wv"))
    assertFalse(clean.contains("Version/4.0"))
    assertTrue(clean.contains("SM-S928B"))
    assertTrue(clean.contains("Chrome/131.0.6778.135 Mobile Safari/537.36"))
  }

  @Test
  fun proxyParser_parsesHttpHttpsAndSocks5() {
    val p1 = ProxyParser.parseSingle("192.168.1.10:8080:user1:pass1")
    assertNotNull(p1)
    assertEquals(ProxyScheme.HTTP, p1!!.scheme)
    assertEquals("192.168.1.10", p1.host)
    assertEquals(8080, p1.port)
    assertEquals("user1", p1.username)
    assertEquals("pass1", p1.password)

    val p2 = ProxyParser.parseSingle("socks5://u2:p2@proxy.example.com:1080")
    assertNotNull(p2)
    assertEquals(ProxyScheme.SOCKS5, p2!!.scheme)
    assertEquals("proxy.example.com", p2.host)
    assertEquals(1080, p2.port)

    val p3 = ProxyParser.parseSingle("10.0.0.5:3128@user3:pass3", ProxyScheme.SOCKS5)
    assertNotNull(p3)
    assertEquals(ProxyScheme.SOCKS5, p3!!.scheme)
    assertEquals("10.0.0.5", p3.host)
    assertEquals(3128, p3.port)
    assertEquals("user3", p3.username)
    assertEquals("pass3", p3.password)

    val p4 = ProxyParser.parseSingle("45.10.20.30 9000 usr4 pwd4")
    assertNotNull(p4)
    assertEquals("45.10.20.30", p4!!.host)
    assertEquals(9000, p4.port)
    assertEquals("usr4", p4.username)
    assertEquals("pwd4", p4.password)
  }

  @Test
  fun cookieInputParser_and_identityGenerator_workCorrectly() {
    val cookies = CookieInputParser.parseToMap("sessionid=abc123; csrftoken=xyz; ds_user_id=999")
    assertEquals("abc123", cookies["sessionid"])
    assertEquals("xyz", cookies["csrftoken"])
    assertEquals("999", cookies["ds_user_id"])

    val igSet = CookieInputParser.parseRich("sessionid=abc123; ds_user_id=999")
    assertEquals(CookieSiteTarget.INSTAGRAM, igSet.detectedTarget)

    val fbSet = CookieInputParser.parseRich("c_user=100089123456; xs=tok123; datr=abc")
    assertEquals(CookieSiteTarget.FACEBOOK, fbSet.detectedTarget)
    assertEquals("100089123456", fbSet.cookieMap["c_user"])

    val customJson = """[{"name":"sid","value":"v1","domain":".example.org","path":"/"}]"""
    val customSet = CookieInputParser.parseRich(customJson)
    assertEquals(CookieSiteTarget.CURRENT_SITE, customSet.detectedTarget)
    assertEquals("example.org", customSet.customDomain)

    val id1 = IdentityGenerator.randomVirtualIdentity("chrome_s24_ultra")
    val id2 = IdentityGenerator.randomVirtualIdentity("chrome_s24_ultra")
    assertTrue(id1.virtualMac.matches(Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")))
    assertTrue(id2.deviceSerial.startsWith("JZ"))
  }

  @Test
  fun accountsCenter_usesResponsiveViewportInDesktopMode() {
    val ig2fa = "https://accountscenter.instagram.com/password_and_security/two_factor/?theme=dark"
    val fb2fa = "https://accountscenter.facebook.com/password_and_security/two_factor"
    val metaAuth = "https://auth.meta.com/"
    val igHome = "https://www.instagram.com/"

    assertTrue(com.example.engine.WebViewPrivacyController.isAccountsCenterUrl(ig2fa))
    assertTrue(com.example.engine.WebViewPrivacyController.isAccountsCenterUrl(fb2fa))
    assertTrue(com.example.engine.WebViewPrivacyController.isAccountsCenterUrl(metaAuth))
    assertFalse(com.example.engine.WebViewPrivacyController.isAccountsCenterUrl(igHome))

    val js2fa = com.example.engine.WebViewPrivacyController.buildViewportZoomJs(true, ig2fa)
    assertTrue(js2fa.contains("width=device-width, initial-scale=1.0, minimum-scale=1.0, maximum-scale=1.0, user-scalable=no"))
    assertFalse(js2fa.contains("initial-scale=0.35"))

    assertEquals(100, com.example.engine.WebViewPrivacyController.DEFAULT_DESKTOP_ZOOM_PERCENT)

    val jsDesktopDefault = com.example.engine.WebViewPrivacyController.buildViewportZoomJs(true, igHome)
    assertTrue(jsDesktopDefault.contains("width=1024, initial-scale=1.0, minimum-scale=0.30, maximum-scale=3.0, user-scalable=yes"))

    val jsDesktop = com.example.engine.WebViewPrivacyController.buildViewportZoomJs(true, igHome, 50)
    assertTrue(jsDesktop.contains("width=720"))
    assertTrue(jsDesktop.contains("initial-scale=0.50, minimum-scale=0.50, maximum-scale=0.50, user-scalable=no"))
    assertFalse(jsDesktop.contains("initial-scale=0.35"))
  }
}
