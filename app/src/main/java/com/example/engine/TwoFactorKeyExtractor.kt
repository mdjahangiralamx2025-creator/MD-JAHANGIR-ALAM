package com.example.engine

import android.webkit.JavascriptInterface
import java.util.Locale

class JzWebClipboardBridge(
    private val onCopyRequested: (String) -> Unit
) {
    @JavascriptInterface
    fun copyTwoFactorKey(rawText: String?) {
        val text = rawText.orEmpty().trim()
        if (text.isNotEmpty()) {
            onCopyRequested(text)
        }
    }
}

object TwoFactorKeyExtractor {

    /**
     * Validates a 12-32 character uppercase 2FA setup key while preserving its exact spacing
     * as shown on Instagram (e.g. "P7MT HWBP PTIX NQFX").
     */
    fun cleanKeyCandidate(raw: String): String {
        val normalizedSpacing = raw.trim().replace(Regex("\\s+"), " ")
        if (normalizedSpacing.isEmpty() || normalizedSpacing.any { it.isLowerCase() }) return ""
        val stripped = normalizedSpacing.replace(Regex("[\\s\\-]+"), "")
        if (stripped.length !in 12..32) return ""
        return if (stripped.matches(Regex("^[A-Z0-9]{12,32}$"))) {
            normalizedSpacing.uppercase(Locale.US)
        } else {
            ""
        }
    }

    /**
     * Extracts a 12-32 character Instagram 2FA setup key preserving spaces.
     */
    const val JS_EXTRACT_2FA_KEY: String = """
        (function() {
          try {
            function extractKeyPreserveSpaces(raw) {
              if (!raw) return '';
              var t = String(raw).trim().replace(/\s+/g, ' ');
              if (t.length < 12 || t.length > 64) return '';
              if (/[a-z_]/.test(t)) return '';
              var c = t.replace(/[\s\-]+/g, '');
              if (/^[A-Z0-9]{12,32}$/.test(c)) return t;
              return '';
            }
            var best = '';
            var bestLen = 0;
            var els = document.querySelectorAll('code, span, div, p, strong, b, input, textarea');
            for (var i = 0; i < els.length; i++) {
              var el = els[i];
              if (el.children && el.children.length > 10) continue;
              var txt = (el.value !== undefined && el.value !== null) ? String(el.value) : (el.innerText || el.textContent || '');
              var formatted = extractKeyPreserveSpaces(txt);
              if (formatted) {
                var compactLen = formatted.replace(/[\s\-]+/g, '').length;
                if (compactLen > bestLen || (compactLen === bestLen && formatted.indexOf(' ') >= 0 && best.indexOf(' ') < 0)) {
                  bestLen = compactLen;
                  best = formatted;
                }
              }
            }
            if (!best && document.body) {
              var bodyTxt = document.body.innerText || '';
              var grouped = bodyTxt.match(/\b(?:[A-Z2-7]{4}[\s\-]?){3,8}\b/g) || [];
              for (var j = 0; j < grouped.length; j++) {
                var cg = extractKeyPreserveSpaces(grouped[j]);
                if (cg) {
                  var len = cg.replace(/[\s\-]+/g, '').length;
                  if (len > bestLen) {
                    bestLen = len;
                    best = cg;
                  }
                }
              }
            }
            return best;
          } catch (e) {
            return '';
          }
        })();
    """

    /**
     * Enables:
     * 1) Instagram's own "Copy key" button in Android WebView via navigator.clipboard.writeText bridge
     * 2) Direct 1-tap click-to-copy on any visible 12-32 character 2FA setup key preserving spaces
     */
    const val JS_INSTALL_2FA_COPY_BRIDGE: String = """
        (function() {
          try {
            if (!window.JzClipboardBridge) return;
            function findSpacedEquivalent(rawInput) {
              var clean = String(rawInput || '').trim().replace(/\s+/g, ' ');
              if (!clean || clean.indexOf(' ') >= 0) return clean;
              var compact = clean.replace(/[\s\-]+/g, '');
              if (!/^[A-Z0-9]{12,32}$/.test(compact)) return clean;
              try {
                var bodyTxt = document.body ? (document.body.innerText || '') : '';
                var matches = bodyTxt.match(/\b(?:[A-Z0-9]{2,8}[\s\-]+){2,7}[A-Z0-9]{2,8}\b/g) || [];
                for (var i = 0; i < matches.length; i++) {
                  var cand = matches[i].trim().replace(/\s+/g, ' ');
                  if (cand.replace(/[\s\-]+/g, '') === compact) {
                    return cand;
                  }
                }
              } catch (e) {}
              return clean;
            }
            if (!window.__jzClipboardPatched) {
              window.__jzClipboardPatched = true;
              try {
                var origWrite = navigator.clipboard && navigator.clipboard.writeText
                  ? navigator.clipboard.writeText.bind(navigator.clipboard)
                  : null;
                var safeClip = {
                  writeText: function(txt) {
                    try { window.JzClipboardBridge.copyTwoFactorKey(findSpacedEquivalent(txt)); } catch (e) {}
                    if (origWrite) {
                      try { return origWrite(txt).catch(function() { return Promise.resolve(); }); } catch (e) {}
                    }
                    return Promise.resolve();
                  }
                };
                if (!navigator.clipboard) {
                  Object.defineProperty(navigator, 'clipboard', { get: function() { return safeClip; }, configurable: true });
                } else {
                  try { navigator.clipboard.writeText = safeClip.writeText; } catch (e) {}
                }
              } catch (e) {}

              document.addEventListener('click', function(ev) {
                try {
                  var target = ev.target;
                  for (var depth = 0; depth < 4 && target; depth++, target = target.parentElement) {
                    var raw = (target.value !== undefined && target.value !== null)
                      ? String(target.value)
                      : (target.textContent || '');
                    raw = raw.trim().replace(/\s+/g, ' ');
                    if (raw.length >= 12 && raw.length <= 64 && !/[a-z_]/.test(raw)) {
                      var compact = raw.replace(/[\s\-]+/g, '');
                      if (/^[A-Z0-9]{12,32}$/.test(compact)) {
                        window.JzClipboardBridge.copyTwoFactorKey(findSpacedEquivalent(raw));
                        break;
                      }
                    }
                  }
                } catch (e) {}
              }, true);
            }

            var hrefLower = (window.location.href || '').toLowerCase();
            var isSecurityPage = hrefLower.indexOf('two_factor') >= 0 ||
              hrefLower.indexOf('accountscenter') >= 0 ||
              hrefLower.indexOf('security') >= 0;
            if (!isSecurityPage) return;

            function bindTapNodes() {
              var nodes = document.querySelectorAll('code, span, strong, b');
              var maxScan = Math.min(nodes.length, 300);
              for (var i = 0; i < maxScan; i++) {
                var n = nodes[i];
                if (n.dataset && n.dataset.jzKeyBound) continue;
                if (n.children && n.children.length > 0) continue;
                var t = (n.textContent || '').trim().replace(/\s+/g, ' ');
                if (t.length >= 12 && t.length <= 64 && !/[a-z_]/.test(t)) {
                  var comp = t.replace(/[\s\-]+/g, '');
                  if (/^[A-Z0-9]{12,32}$/.test(comp)) {
                    if (n.dataset) n.dataset.jzKeyBound = '1';
                    n.style.cursor = 'pointer';
                    n.style.textDecoration = 'underline dotted';
                  }
                }
              }
            }
            bindTapNodes();
            if (!window.__jzKeyObserverAttached && document.body && window.MutationObserver) {
              window.__jzKeyObserverAttached = true;
              var timer = null;
              var obs = new MutationObserver(function() {
                if (timer) return;
                timer = setTimeout(function() {
                  timer = null;
                  bindTapNodes();
                }, 600);
              });
              obs.observe(document.body, { childList: true, subtree: true });
            }
          } catch (e) {}
        })();
    """
}
