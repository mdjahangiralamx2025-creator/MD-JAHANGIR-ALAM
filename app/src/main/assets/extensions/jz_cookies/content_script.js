(function () {
  if (window.__jzContentLoaded) return;
  window.__jzContentLoaded = true;

  function extractKeyPreserveSpaces(raw) {
    if (!raw) return "";
    var t = String(raw).trim().replace(/\s+/g, " ");
    if (t.length < 12 || t.length > 64) return "";
    if (/[a-z_]/.test(t)) return "";
    var c = t.replace(/[\s\-]+/g, "");
    if (/^[A-Z0-9]{12,32}$/.test(c)) return t;
    return "";
  }

  function extractTwoFactorKey() {
    try {
      var best = "";
      var bestLen = 0;
      var els = document.querySelectorAll("code, span, div, p, strong, b, input, textarea");
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (el.children && el.children.length > 10) continue;
        var txt =
          el.value !== undefined && el.value !== null
            ? String(el.value)
            : el.innerText || el.textContent || "";
        var formatted = extractKeyPreserveSpaces(txt);
        if (formatted) {
          var compactLen = formatted.replace(/[\s\-]+/g, "").length;
          if (
            compactLen > bestLen ||
            (compactLen === bestLen &&
              formatted.indexOf(" ") >= 0 &&
              best.indexOf(" ") < 0)
          ) {
            bestLen = compactLen;
            best = formatted;
          }
        }
      }
      if (!best && document.body) {
        var bodyTxt = document.body.innerText || "";
        var grouped =
          bodyTxt.match(/\b(?:[A-Z2-7]{4}[\s\-]?){3,8}\b/g) || [];
        for (var j = 0; j < grouped.length; j++) {
          var cg = extractKeyPreserveSpaces(grouped[j]);
          if (cg) {
            var len = cg.replace(/[\s\-]+/g, "").length;
            if (len > bestLen) {
              bestLen = len;
              best = cg;
            }
          }
        }
      }
      return best;
    } catch (e) {
      return "";
    }
  }

  function extractFbUidFromPage() {
    try {
      var m = (document.cookie || "").match(/(?:^|;\s*)(?:c_user|i_user)=(\d+)/);
      if (m && m[1]) return m[1];
      var html = document.documentElement
        ? document.documentElement.innerHTML
        : "";
      var m2 = html.match(/"(?:USER_ID|actorID)"\s*:\s*"(\d{5,})"/);
      if (m2 && m2[1]) return m2[1];
    } catch (e) {}
    return "";
  }

  function extractDocumentCookies() {
    try {
      return String(document.cookie || "");
    } catch (e) {
      return "";
    }
  }

  function notifyCopy(txt) {
    try {
      if (!txt) return;
      browser.runtime.sendMessage({
        type: "jz_copied_2fa",
        text: String(txt)
      });
    } catch (e) {}
  }

  // Handle commands forwarded from background.js
  try {
    browser.runtime.onMessage.addListener(function (msg, sender, sendResponse) {
      if (!msg || typeof msg !== "object") return false;
      if (msg.action === "extract2FA") {
        sendResponse({ key: extractTwoFactorKey(), url: location.href });
        return false;
      }
      if (msg.action === "extractDocCookies") {
        sendResponse({ cookie: extractDocumentCookies(), url: location.href });
        return false;
      }
      if (msg.action === "extractFbUid") {
        sendResponse({ uid: extractFbUidFromPage(), url: location.href });
        return false;
      }
      return false;
    });
  } catch (e) {}

  // One-tap copy when tapping a visible 2FA secret key on security / Accounts Center pages
  try {
    var hrefLower = (location.href || "").toLowerCase();
    var isSecurityHost =
      hrefLower.indexOf("two_factor") >= 0 ||
      hrefLower.indexOf("accountscenter") >= 0 ||
      hrefLower.indexOf("security") >= 0;
    if (isSecurityHost) {
      document.addEventListener(
        "click",
        function (ev) {
          try {
            var target = ev.target;
            for (var depth = 0; depth < 4 && target; depth++, target = target.parentElement) {
              var raw =
                target.value !== undefined && target.value !== null
                  ? String(target.value)
                  : target.textContent || "";
              var cleaned = extractKeyPreserveSpaces(raw);
              if (cleaned) {
                notifyCopy(cleaned);
                break;
              }
            }
          } catch (e) {}
        },
        true
      );
    }
  } catch (e) {}
})();
