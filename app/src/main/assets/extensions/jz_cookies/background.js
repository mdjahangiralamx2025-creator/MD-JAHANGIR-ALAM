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
  }, 500);
}

function safePost(msg) {
  try {
    if (!port) connectPort();
    if (port) port.postMessage(msg);
  } catch (e) {}
}

async function handleGetCookies(msg) {
  const urls = Array.isArray(msg.urls) ? msg.urls : [];
  const merged = new Map();
  for (const rawUrl of urls) {
    if (!rawUrl || typeof rawUrl !== "string") continue;
    try {
      const list = await browser.cookies.getAll({ url: rawUrl });
      if (Array.isArray(list)) {
        for (const c of list) {
          if (c && c.name) {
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
    } catch (e) {}
  }
  // Fallback domain query for instagram / facebook if requested
  const domains = Array.isArray(msg.domains) ? msg.domains : [];
  for (const d of domains) {
    if (!d || typeof d !== "string") continue;
    try {
      const list = await browser.cookies.getAll({ domain: d });
      if (Array.isArray(list)) {
        for (const c of list) {
          if (c && c.name && !merged.has(c.name)) {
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
      // Retry without explicit domain (host-only cookie fallback)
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

async function handleMessage(msg) {
  if (!msg || typeof msg !== "object") return;
  try {
    if (msg.action === "getCookies") {
      const res = await handleGetCookies(msg);
      safePost(res);
    } else if (msg.action === "setCookies") {
      const res = await handleSetCookies(msg);
      safePost(res);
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

connectPort();
