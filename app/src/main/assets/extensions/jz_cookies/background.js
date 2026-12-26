(function () {
  const NATIVE_APP = "jz_cookies";
  const LANG_KEYS = new Set(["lang", "ig_lang", "locale"]);

  let port = null;
  function getPort() {
    if (!port) {
      try {
        port = browser.runtime.connectNative(NATIVE_APP);
        port.onMessage.addListener(handleNativeMessage);
        port.onDisconnect.addListener(() => {
          port = null;
        });
      } catch (e) {
        port = null;
      }
    }
    return port;
  }

  function safePost(msg) {
    try {
      const p = getPort();
      if (p) p.postMessage(msg);
    } catch (e) {}
  }

  async function collectCookiesForDomains(domains) {
    const map = {};
    for (const domain of domains) {
      if (!domain) continue;
      let list = [];
      try {
        list = await browser.cookies.getAll({ domain: domain });
      } catch (e) {
        list = [];
      }
      if ((!list || list.length === 0) && !domain.startsWith("http")) {
        try {
          list = await browser.cookies.getAll({ url: "https://" + domain.replace(/^\./, "") + "/" });
        } catch (e) {
          list = [];
        }
      }
      if (Array.isArray(list)) {
        for (const c of list) {
          if (c && c.name) {
            map[c.name] = c.value || "";
          }
        }
      }
    }
    return map;
  }

  async function collectAllCookiesFallback() {
    const map = {};
    try {
      const list = await browser.cookies.getAll({});
      if (Array.isArray(list)) {
        for (const c of list) {
          if (c && c.name && c.domain) {
            map[c.name] = c.value || "";
          }
        }
      }
    } catch (e) {}
    return map;
  }

  async function handleGetCookies(req) {
    const reqId = req.reqId || "";
    const urlStr = req.url || "";
    let host = "";
    try {
      host = new URL(urlStr).hostname.toLowerCase();
    } catch (e) {}

    const igDomains = ["instagram.com", ".instagram.com"];
    const fbDomains = ["facebook.com", ".facebook.com"];
    let domains = [];
    let siteLabel = "Browser";

    if (host.includes("facebook.com") || host.includes("fb.com")) {
      siteLabel = "Facebook";
      domains = fbDomains;
    } else if (host.includes("instagram.com")) {
      siteLabel = "Instagram";
      domains = igDomains;
    } else if (host) {
      siteLabel = host.replace(/^www\./, "");
      domains = [host, "." + siteLabel];
    } else {
      domains = [...igDomains, ...fbDomains];
    }

    let map = await collectCookiesForDomains(domains);
    if (Object.keys(map).length === 0 && host) {
      map = await collectCookiesForDomains([...igDomains, ...fbDomains]);
    }
    if (Object.keys(map).length === 0 && urlStr.startsWith("http")) {
      map = await collectAllCookiesFallback();
    }

    const keys = Object.keys(map);
    const header = keys.map((k) => `${k}=${map[k]}`).join("; ");
    const fbUid = map["c_user"] || map["i_user"] || "";
    const igUid = map["ds_user_id"] || "";
    const hasSessionId = Boolean(map["sessionid"]) || (Boolean(fbUid) && Boolean(map["xs"]));
    let hint = siteLabel;
    if (fbUid || map["xs"]) hint = "Facebook";
    else if (map["sessionid"] || igUid) hint = "Instagram";

    safePost({
      type: "cookies_result",
      reqId: reqId,
      header: header,
      count: keys.length,
      hasSessionId: hasSessionId,
      dsUserId: fbUid || igUid,
      fbUid: fbUid,
      hint: hint
    });
  }

  async function handleSetCookies(req) {
    const reqId = req.reqId || "";
    const entries = Array.isArray(req.entries) ? req.entries : [];
    const targetUrl = req.targetUrl || "https://www.instagram.com/";
    let added = 0;

    for (const entry of entries) {
      if (!entry || !entry.name) continue;
      try {
        const cookieObj = {
          url: entry.url || targetUrl,
          name: String(entry.name),
          value: String(entry.value || ""),
          path: entry.path || "/",
          secure: true
        };
        if (entry.domain) {
          cookieObj.domain = String(entry.domain);
        }
        await browser.cookies.set(cookieObj);
        added++;
      } catch (e) {
        try {
          await browser.cookies.set({
            url: entry.url || targetUrl,
            name: String(entry.name),
            value: String(entry.value || ""),
            path: entry.path || "/"
          });
          added++;
        } catch (e2) {}
      }
    }

    safePost({
      type: "set_cookies_done",
      reqId: reqId,
      count: added,
      targetUrl: targetUrl
    });
  }

  async function handleClearCookies(req) {
    const reqId = req.reqId || "";
    try {
      const all = await browser.cookies.getAll({});
      if (Array.isArray(all)) {
        for (const c of all) {
          if (!c || !c.name || !c.domain) continue;
          if (LANG_KEYS.has(String(c.name).toLowerCase())) continue;
          const cleanDom = c.domain.startsWith(".") ? c.domain.slice(1) : c.domain;
          const proto = c.secure ? "https://" : "http://";
          const url = `${proto}${cleanDom}${c.path || "/"}`;
          try {
            await browser.cookies.remove({
              url: url,
              name: c.name,
              storeId: c.storeId
            });
          } catch (e) {}
        }
      }
    } catch (e) {}
    safePost({ type: "clear_cookies_done", reqId: reqId });
  }

  async function forwardToActiveTab(message) {
    try {
      const tabs = await browser.tabs.query({ active: true });
      if (tabs && tabs.length > 0 && tabs[0].id !== undefined) {
        return await browser.tabs.sendMessage(tabs[0].id, message);
      }
    } catch (e) {}
    return null;
  }

  async function handleNativeMessage(req) {
    if (!req || !req.type) return;
    switch (req.type) {
      case "get_cookies":
        await handleGetCookies(req);
        break;
      case "set_cookies":
        await handleSetCookies(req);
        break;
      case "clear_cookies":
        await handleClearCookies(req);
        break;
      case "apply_viewport":
        await forwardToActiveTab(req);
        break;
      case "extract_2fa": {
        const res = await forwardToActiveTab({ type: "extract_2fa" });
        safePost({
          type: "extract_2fa_result",
          reqId: req.reqId || "",
          value: (res && res.value) ? String(res.value) : ""
        });
        break;
      }
      case "extract_fb_uid": {
        const res = await forwardToActiveTab({ type: "extract_fb_uid" });
        safePost({
          type: "extract_fb_uid_result",
          reqId: req.reqId || "",
          value: (res && res.value) ? String(res.value) : ""
        });
        break;
      }
      default:
        break;
    }
  }

  // Forward clipboard/2FA tap events from content script straight to Kotlin native bridge
  browser.runtime.onMessage.addListener((msg) => {
    if (msg && msg.type === "copy_text" && msg.value) {
      safePost({
        type: "copy_text",
        value: String(msg.value)
      });
    }
    return false;
  });

  // Connect immediately so Kotlin gets the active WebExtension port right away
  getPort();
})();
