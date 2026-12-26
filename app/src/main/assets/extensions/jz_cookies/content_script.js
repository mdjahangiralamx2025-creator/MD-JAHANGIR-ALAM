(function () {
  function extractKeyPreserveSpaces(raw) {
    if (!raw) return "";
    const t = String(raw).trim().replace(/\s+/g, " ");
    if (t.length < 12 || t.length > 64) return "";
    if (/[a-z_]/.test(t)) return "";
    const compact = t.replace(/[\s\-]+/g, "");
    if (/^[A-Z0-9]{12,32}$/.test(compact)) return t;
    return "";
  }

  function findSpacedEquivalent(rawInput) {
    const clean = String(rawInput || "").trim().replace(/\s+/g, " ");
    if (!clean || clean.indexOf(" ") >= 0) return clean;
    const compact = clean.replace(/[\s\-]+/g, "");
    if (!/^[A-Z0-9]{12,32}$/.test(compact)) return clean;
    try {
      const bodyTxt = document.body ? document.body.innerText || "" : "";
      const matches = bodyTxt.match(/\b(?:[A-Z0-9]{2,8}[\s\-]+){2,7}[A-Z0-9]{2,8}\b/g) || [];
      for (let i = 0; i < matches.length; i++) {
        const cand = matches[i].trim().replace(/\s+/g, " ");
        if (cand.replace(/[\s\-]+/g, "") === compact) {
          return cand;
        }
      }
    } catch (e) {}
    return clean;
  }

  function extractTwoFactorFromDom() {
    try {
      let best = "";
      let bestLen = 0;
      const els = document.querySelectorAll("code, span, div, p, strong, b, input, textarea");
      for (let i = 0; i < els.length; i++) {
        const el = els[i];
        if (el.children && el.children.length > 10) continue;
        const txt = el.value !== undefined && el.value !== null ? String(el.value) : (el.innerText || el.textContent || "");
        const formatted = extractKeyPreserveSpaces(txt);
        if (formatted) {
          const len = formatted.replace(/[\s\-]+/g, "").length;
          if (len > bestLen || (len === bestLen && formatted.indexOf(" ") >= 0 && best.indexOf(" ") < 0)) {
            bestLen = len;
            best = formatted;
          }
        }
      }
      if (!best && document.body) {
        const bodyTxt = document.body.innerText || "";
        const grouped = bodyTxt.match(/\b(?:[A-Z2-7]{4}[\s\-]?){3,8}\b/g) || [];
        for (let j = 0; j < grouped.length; j++) {
          const cg = extractKeyPreserveSpaces(grouped[j]);
          if (cg) {
            const len = cg.replace(/[\s\-]+/g, "").length;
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

  function extractFbUidFromDom() {
    try {
      const m = (document.cookie || "").match(/(?:^|;\s*)(?:c_user|i_user)=(\d+)/);
      if (m && m[1]) return m[1];
      const html = document.documentElement ? document.documentElement.innerHTML : "";
      const m2 = html.match(/"(?:USER_ID|actorID)"\s*:\s*"(\d{5,})"/);
      if (m2 && m2[1] && m2[1] !== "0") return m2[1];
    } catch (e) {}
    return "";
  }

  function notifyNativeCopy(text) {
    if (!text) return;
    try {
      browser.runtime.sendMessage({ type: "copy_text", value: String(text) });
    } catch (e) {}
  }

  function applyViewport(content) {
    try {
      if (!content) return;
      window.__jzVpContent = content;
      let meta = document.querySelector('meta[name="viewport"]');
      if (meta) {
        if (meta.getAttribute("content") !== content) {
          meta.setAttribute("content", content);
        }
      } else if (document.head) {
        meta = document.createElement("meta");
        meta.name = "viewport";
        meta.content = content;
        document.head.appendChild(meta);
      }
      if (!window.__jzVpObserver && window.MutationObserver && document.documentElement) {
        const obs = new MutationObserver(() => {
          const m = document.querySelector('meta[name="viewport"]');
          const c = window.__jzVpContent;
          if (m && c && m.getAttribute("content") !== c) {
            m.setAttribute("content", c);
          }
        });
        obs.observe(document.head || document.documentElement, {
          childList: true,
          subtree: true,
          attributes: true,
          attributeFilter: ["content"]
        });
        window.__jzVpObserver = obs;
      }
    } catch (e) {}
  }

  // Intercept Copy Key clicks and navigator.clipboard.writeText on 2FA / security pages
  try {
    document.addEventListener(
      "click",
      (ev) => {
        try {
          let target = ev.target;
          for (let depth = 0; depth < 4 && target; depth++, target = target.parentElement) {
            const label = (target.innerText || target.textContent || "").trim().toLowerCase();
            if (label === "copy key" || label === "copy code") {
              const found = extractTwoFactorFromDom();
              if (found) notifyNativeCopy(found);
              return;
            }
            const raw = target.value !== undefined && target.value !== null
              ? String(target.value)
              : (target.textContent || "");
            const formatted = extractKeyPreserveSpaces(raw);
            if (formatted) {
              notifyNativeCopy(findSpacedEquivalent(formatted));
              return;
            }
          }
        } catch (e) {}
      },
      true
    );
  } catch (e) {}

  try {
    browser.runtime.onMessage.addListener((msg) => {
      if (!msg || !msg.type) return false;
      if (msg.type === "extract_2fa") {
        return Promise.resolve({ value: extractTwoFactorFromDom() });
      }
      if (msg.type === "extract_fb_uid") {
        return Promise.resolve({ value: extractFbUidFromDom() });
      }
      if (msg.type === "apply_viewport") {
        applyViewport(msg.content);
        return Promise.resolve({ ok: true });
      }
      return false;
    });
  } catch (e) {}
})();
