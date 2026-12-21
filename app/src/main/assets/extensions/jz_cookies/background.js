const NATIVE_APP = "jz_cookies";
let port = null;
let reconnectTimer = null;

function connectPort() {
  if (port) return;
  try {
    port = browser.runtime.connectNative(NATIVE_APP);
    port.onMessage.addListener(handleMessage);
    port.onDisconnect.addListener(() => {
      port = null;
      scheduleReconnect();
    });
    try {
      port.postMessage({ type: "ready", ok: true });
    } catch (e) {}
  } catch (e) {
    port = null;
    scheduleReconnect();
  }
}

function scheduleReconnect() {
  if (reconnectTimer) return;
  reconnectTimer = setTimeout(() => {
    reconnectTimer = null;
    connectPort();
  }, 400);
}

function safePost(msg) {
  try {
    if (!port) connectPort();
    if (port) port.postMessage(msg);
  } catch (e) {
    try {
      browser.runtime.sendNativeMessage(NATIVE_APP, msg);
    } catch (e2) {}
  }
}

function addCookiesToMap(merged, list) {
  if (!Array.isArray(list)) return;
  for (const c of list) {
    if (c && c.name) {
      const existing = merged.get(c.name);
      if (!existing || (!existing.value && c.value)) {
        merged.set(c.name, {
          name: String(c.name),
          value: String(c.value ?? ""),
          domain: String(c.domain ?? ""),
          path: String(c.path ?? "/"),
          httpOnly: Boolean(c.httpOnly),
          secure: Boolean(c.secure)
        });
      }
    }
  }
}

function parseDocCookieHeader(merged, header) {
  if (!header || typeof header !== "string") return;
  const parts = header.split(";");
  for (const part of parts) {
    const idx = part.indexOf("=");
    if (idx <= 0) continue;
    const name = part.slice(0, idx).trim();
    const value = part.slice(idx + 1).trim();
    if (name && !merged.has(name)) {
      merged.set(name, {
        name: name,
        value: value,
        domain: "",
        path: "/",
        httpOnly: false,
        secure: true
      });
    }
  }
}

async function queryTabsSafe() {
  try {
    const active = await browser.tabs.query({ active: true });
    if (Array.isArray(active) && active.length > 0) return active;
  } catch (e) {}
  try {
    const all = await browser.tabs.query({});
    if (Array.isArray(all) && all.length > 0) return all;
  } catch (e) {}
  return [];
}

async function handleGetCookies(msg) {
  const urls = Array.isArray(msg.urls) ? msg.urls : [];
  const domains = Array.isArray(msg.domains) ? msg.domains : [];
  const merged = new Map();

  // 1) Query by exact URL (normal + all partitions for Firefox dFPI)
  for (const rawUrl of urls) {
    if (!rawUrl || typeof rawUrl !== "string") continue;
    try {
      addCookiesToMap(merged, await browser.cookies.getAll({ url: rawUrl }));
    } catch (e) {}
    try {
      addCookiesToMap(
        merged,
        await browser.cookies.getAll({ url: rawUrl, partitionKey: {} })
      );
    } catch (e) {}
  }

  // 2) Query by domain (normal + leading dot + all partitions)
  for (const rawDomain of domains) {
    if (!rawDomain || typeof rawDomain !== "string") continue;
    const clean = rawDomain.replace(/^\./, "");
    const variants = [clean, "." + clean];
    for (const d of variants) {
      try {
        addCookiesToMap(merged, await browser.cookies.getAll({ domain: d }));
      } catch (e) {}
      try {
        addCookiesToMap(
          merged,
          await browser.cookies.getAll({ domain: d, partitionKey: {} })
        );
      } catch (e) {}
    }
  }

  // 3) Fallback: query document.cookie via active tab content script & executeScript
  if (merged.size === 0 || (domains.includes("facebook.com") && !merged.has("c_user"))) {
    const tabs = await queryTabsSafe();
    for (const tab of tabs) {
      if (!tab || typeof tab.id !== "number") continue;
      try {
        const res = await browser.tabs.sendMessage(tab.id, {
          action: "extractDocCookies"
        });
        if (res && res.cookie) {
          parseDocCookieHeader(merged, res.cookie);
        }
      } catch (e) {}
      try {
        const results = await browser.tabs.executeScript(tab.id, {
          code: "String(document.cookie || '');"
        });
        if (Array.isArray(results)) {
          for (const r of results) {
            if (typeof r === "string") parseDocCookieHeader(merged, r);
          }
        }
      } catch (e) {}
    }
  }

  // 4) Last-resort: scan all cookies matching any requested domain substring
  if (merged.size === 0 && domains.length > 0) {
    try {
      const allCookies = await browser.cookies.getAll({});
      if (Array.isArray(allCookies)) {
        const matched = allCookies.filter((c) => {
          const cd = String((c && c.domain) || "").toLowerCase();
          return domains.some((d) => cd.includes(String(d).toLowerCase().replace(/^\./, "")));
        });
        addCookiesToMap(merged, matched);
      }
    } catch (e) {}
  }

  return {
    id: msg.id,
    ok: true,
    cookies: Array.from(merged.values())
  };
}

async function handleSetCookies(msg) {
  const url = String(msg.url || "");
  const domain = msg.domain ? String(msg.domain) : "";
  const list = Array.isArray(msg.cookies) ? msg.cookies : [];
  let count = 0;
  for (const c of list) {
    if (!c || !c.name) continue;
    try {
      const details = {
        url: url,
        name: String(c.name),
        value: String(c.value ?? ""),
        path: String(c.path || "/"),
        secure: c.secure !== false,
        httpOnly: Boolean(c.httpOnly)
      };
      if (domain) {
        details.domain = domain.startsWith(".") ? domain : "." + domain;
      }
      await browser.cookies.set(details);
      count++;
    } catch (e) {
      try {
        await browser.cookies.set({
          url: url,
          name: String(c.name),
          value: String(c.value ?? ""),
          path: String(c.path || "/"),
          secure: true
        });
        count++;
      } catch (e2) {}
    }
  }
  return {
    id: msg.id,
    ok: true,
    count: count
  };
}

async function handleExtract2FA(msg) {
  const tabs = await queryTabsSafe();
  let best = "";
  const preferLonger = (candidate) => {
    const clean = String(candidate || "").trim().replace(/\s+/g, " ");
    if (!clean) return;
    const compLen = clean.replace(/[\s\-]+/g, "").length;
    const bestLen = best.replace(/[\s\-]+/g, "").length;
    if (
      compLen >= 12 &&
      (compLen > bestLen ||
        (compLen === bestLen &&
          clean.indexOf(" ") >= 0 &&
          best.indexOf(" ") < 0))
    ) {
      best = clean;
    }
  };

  for (const tab of tabs) {
    if (!tab || typeof tab.id !== "number") continue;
    // Try content script first
    try {
      const res = await browser.tabs.sendMessage(tab.id, {
        action: "extract2FA"
      });
      if (res && res.key) preferLonger(res.key);
    } catch (e) {}

    // Also run executeScript across all frames for dynamic iframes/SPAs
    if (!best) {
      try {
        const js = `
          (function(){
            try {
              function pick(raw){
                if(!raw) return '';
                var t = String(raw).trim().replace(/\\s+/g,' ');
                if(t.length < 12 || t.length > 64 || /[a-z_]/.test(t)) return '';
                var c = t.replace(/[\\s\\-]+/g,'');
                return /^[A-Z0-9]{12,32}$/.test(c) ? t : '';
              }
              var best = '', bestLen = 0;
              var els = document.querySelectorAll('code, span, div, p, strong, b, input, textarea');
              for (var i = 0; i < els.length; i++) {
                var el = els[i];
                if (el.children && el.children.length > 10) continue;
                var txt = (el.value !== undefined && el.value !== null) ? String(el.value) : (el.innerText || el.textContent || '');
                var f = pick(txt);
                if (f) {
                  var cl = f.replace(/[\\s\\-]+/g,'').length;
                  if (cl > bestLen || (cl === bestLen && f.indexOf(' ') >= 0 && best.indexOf(' ') < 0)) {
                    bestLen = cl; best = f;
                  }
                }
              }
              if (!best && document.body) {
                var g = (document.body.innerText || '').match(/\\b(?:[A-Z2-7]{4}[\\s\\-]?){3,8}\\b/g) || [];
                for (var j = 0; j < g.length; j++) {
                  var cg = pick(g[j]);
                  if (cg) {
                    var l = cg.replace(/[\\s\\-]+/g,'').length;
                    if (l > bestLen) { bestLen = l; best = cg; }
                  }
                }
              }
              return best;
            } catch(e) { return ''; }
          })();
        `;
        const results = await browser.tabs.executeScript(tab.id, {
          code: js,
          allFrames: true
        });
        if (Array.isArray(results)) {
          for (const r of results) {
            if (typeof r === "string") preferLonger(r);
          }
        }
      } catch (e) {}
    }
    if (best) break;
  }

  return {
    id: msg.id,
    ok: true,
    key: best
  };
}

async function handleExtractFbUidFromPage(msg) {
  const tabs = await queryTabsSafe();
  for (const tab of tabs) {
    if (!tab || typeof tab.id !== "number") continue;
    try {
      const res = await browser.tabs.sendMessage(tab.id, {
        action: "extractFbUid"
      });
      if (res && res.uid && res.uid !== "0") {
        return { id: msg.id, ok: true, uid: String(res.uid) };
      }
    } catch (e) {}
    try {
      const results = await browser.tabs.executeScript(tab.id, {
        code: `(function(){try{var m=(document.cookie||'').match(/(?:^|;\\s*)(?:c_user|i_user)=(\\d+)/);if(m&&m[1])return m[1];var h=document.documentElement?document.documentElement.innerHTML:'';var m2=h.match(/"(?:USER_ID|actorID)"\\s*:\\s*"(\\d{5,})"/);if(m2&&m2[1])return m2[1];}catch(e){}return '';})();`
      });
      if (Array.isArray(results)) {
        for (const r of results) {
          if (r && r !== "0") {
            return { id: msg.id, ok: true, uid: String(r) };
          }
        }
      }
    } catch (e) {}
  }
  return { id: msg.id, ok: true, uid: "" };
}

async function handleMessage(msg) {
  if (!msg || typeof msg !== "object") return;
  try {
    if (msg.action === "getCookies") {
      safePost(await handleGetCookies(msg));
    } else if (msg.action === "setCookies") {
      safePost(await handleSetCookies(msg));
    } else if (msg.action === "extract2FA") {
      safePost(await handleExtract2FA(msg));
    } else if (msg.action === "extractFbUid") {
      safePost(await handleExtractFbUidFromPage(msg));
    } else if (msg.action === "ping") {
      safePost({ id: msg.id, ok: true, pong: true });
    }
  } catch (err) {
    safePost({
      id: msg.id,
      ok: false,
      error: String(err && err.message ? err.message : err)
    });
  }
}

// Forward messages from content_script.js (e.g. 1-tap 2FA key copy) to native Kotlin
try {
  browser.runtime.onMessage.addListener((msg) => {
    if (msg && msg.type === "jz_copied_2fa" && msg.text) {
      safePost({
        type: "jz_copied_2fa",
        text: String(msg.text)
      });
    }
  });
} catch (e) {}

connectPort();
