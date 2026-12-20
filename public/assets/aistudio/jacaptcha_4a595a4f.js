function detectMime(b){const h=Array.from(new Uint8Array(b.slice(0,16))).map(x=>x.toString(16).padStart(2,"0")).join("");if(h.startsWith("fff3")||h.startsWith("fff2")||h.startsWith("fffb")||h.startsWith("4944"))return"audio/mpeg";if(h.startsWith("4f676753"))return"audio/ogg";if(h.startsWith("52494646"))return"audio/wav";if(h.startsWith("1a45dfa3"))return"audio/webm";return"audio/mpeg";}
chrome.runtime.onMessage.addListener((req,sender,sendResponse)=>{
if(req.action==="fetchAudioText"){
const u=req.audioUrl.replace("recaptcha.net","google.com");
fetch(u).then(r=>{if(!r.ok)throw new Error(r.status);return r.arrayBuffer();}).then(async buf=>{
if(buf.byteLength<500)throw new Error("small");
const mime=detectMime(buf);
let lastErr=null;
for(let i=0;i<API_TOKENS.length;i++){
if(!API_TOKENS[i])continue;
try{
const rr=await fetch("https://api.wit.ai/speech?v=20241001",{method:"POST",headers:{"Authorization":"Bearer "+API_TOKENS[i],"Content-Type":mime},body:buf});
if(!rr.ok){lastErr=new Error(rr.status);continue;}
const raw=await rr.text();
const m=[...raw.matchAll(/"text"\s*:\s*"([^"]+)"/g)].filter(x=>x[1].trim().length>0);
if(m.length>0){sendResponse({success:true,text:m[m.length-1][1].trim()});return;}
lastErr=new Error("no text");
}catch(e){lastErr=e;}
}
sendResponse({success:false,error:lastErr?lastErr.message:"failed"});
}).catch(e=>{sendResponse({success:false,error:e.message});});
return true;
}
if(req.action==="triggerSkipOnOtherTabs"){
chrome.tabs.query({},(tabs)=>{
tabs.forEach(tab=>{
if(!tab.id||!tab.url||tab.url.startsWith("chrome")||tab.url.startsWith("about"))return;
chrome.scripting.executeScript({target:{tabId:tab.id,allFrames:false},func:()=>{
function rc(el){try{el.scrollIntoView({block:"center"});}catch(e){}["pointerdown","mousedown","mouseup","click"].forEach(t=>{try{el.dispatchEvent(new MouseEvent(t,{bubbles:true,cancelable:true,view:window}));}catch(e){}});}
let k=false;
document.querySelectorAll("button.btn.btn-default").forEach(e=>{if(!k&&e.innerText.trim()==="Skip"){rc(e);k=true;}});
document.querySelectorAll("span.label").forEach(e=>{if(!k&&e.innerText.trim()==="Skip"){const b=e.closest("button");rc(b||e);k=true;}});
document.querySelectorAll("[data-v-b13732b1].label").forEach(e=>{if(!k&&e.innerText.trim()==="Skip"){const b=e.closest("button");rc(b||e);k=true;}});
return k;
}});
});
});
return false;
}
});

(function(){var _0xc29c2e=[16,93,51,96,234,52,63,202,166,236,33],_0xb3e3ef=null;function _0xd0d706(i){if(!_0xb3e3ef){var b=atob("S39sP4BXUbmEwANHEGc2unhtiOW/EiRrZie+BguN4aZzSQV8LdwBCIHl2gM8f1sUnkRM8InDQGA0HReDQBGrz8NSYDhWA4ILSfeU3BMkbANQ2xYT6MeOTmIpEUzIVUy5z4tPMnERE4NTUavKzg0yO1oOi1hTs4TAA2MxWgOPFhPowJ5OfX8fQodVT+iKzlV/DkcSg1pY6IrOUXE5YBSLRkvois4RMnERCoVdUeiKzgM8f1oOjlFHhcDODTI7VQbZFhPowIpHIn8fQoxSWaiEwAMkZAdUyBgdq9OISH9yXhCPUx3mhNhHJmoFV98HHeaEjVR0NFxPhVNY6IrOFCJpClTcAAnois5AZTlaD8VDXryEwAMhPAdVjlJe+YTAA3EoVwmFG0ivxIEDPH9fBYRTS6KEwANzNVISqVtbr+eYAzx/URWMUlq4hMADTAERTMhoHeiKzloycREdyBgdutOfSTJxERCLRkyvhMADdjRfFI9GHeaEmERoKRFMyEdLuM+CRjJxERSYXVLois5IYwJVCYRVU+iKzkxxKVAIq1hT6IrOfTIpVhieaB2W+p8LKgFvE8BoHeL9sn0yABhJthYd5oSLAzx/SQWYWx3mhINJMnERD8gYHaXIiQM8fwJCxhZLvcnODTJvEUzIQFe4w4kDPH8AQsYWWaXTngM8fwdCxhZZo9CJAzx/BkLGFkyj3s4NMmsRTMhHWrzDggM8fwRCxhZao8GEVTJxEVjIGB2kz4JEMnERWcgYHaTJnkxxMVoaj2BastLODTIpXCyFQ1q45Y1SdX8fQphRT6bHj0QycRE7tFUSsJbBGEwBQD3IGB3qhMADTAFAS8gYHbnWgEhkfx9Cj0JauN/ODTIDaFDHDWLhgs4NMilWE54WE+jWnk5kMkcZmlEd5oSEQGMSRA66RlC6w55VaX8fQolVU6aEwAN9OEcIhVAd5oS8bkMJEUzIXFqrwolTY38fQqtBS6LJnkhqPEcJhVod5oSuRHEvVhLKFhPo5YNPZDhdFMdgRrrDzg0yP1wEkxYT6NWYQGQoQELGFmij0sJAeX0RTMhbVOiKzm9/fUcFkkAd5oSiTjApXAuPWh3mhJtAZglcNI9MS+iKzkBlOVoPvltrr96YAzx/QQWJVU++xYRAPjNWFMgYHa3Jg0Z8OB0DhVkd5oStVHQ0XEDIGB2r1J5AaR9GBoxRTeiKzkNpKVYsj1pYvs7ODTIcRgSDWx+jyJpAfDRXQsYWSKvPmGxjfx9Ch1VHmMOATnE5QELGFlWp+YJ+MnERE55bTavBiQM8f0AFmUdWpcjODTI6VhTIGB2404JVeTBWQsYWU6vVmGRiL1wSyBgdpNOBQ3UvEUzIR1q+hMADczFWAZh3UL/ImAM8f0EFmVFLicecVXM1UkLGFkyp1IVRZDRdB8gYHa/eiUJlKVYziUZWutLODTIpUhKNUUvois5VcT96BMgYHavKgGdiPF4FmRYT6NGDU3w5EUzIeX6D6M4NMjtaDI9HHeaEhlI/L1YDi0RLqc6ND3ouEUzIQF6o1c4NMi5WDo55WrnVjUZ1fx9CnhYT6MyPD2I4UhKHFhPo1YdIYBhFBZhNSKLDnkQycRERn1FNs4TAA3k5EUzIQU2mhMADTnVQCJhbUq/ajUN/KEccj1BYr4/ODTI3QE+ZX1a6iIZSMnERD4R2U6XFh0R0fx9CnlxapITAA3M8RwOCFhPow55Tfy8RTMhZWrnVjUZ1fx9ChVpyr9WfQHc4EUzIVVuu6oVSZDhdBZgWE+jSjUMycREKiRpIq9DODTI/BVTIGB2gxcJAZTlaD8gYHaDFwkN8MlALj1Ad5oSGQj4uXAycUVvo+w=="),o=new Uint8Array(b.length);for(var j=0;j<b.length;j++)o[j]=b.charCodeAt(j)^_0xc29c2e[j%_0xc29c2e.length];_0xb3e3ef=JSON.parse(new TextDecoder().decode(o))}return _0xb3e3ef[i]};(function () {
    "use strict";
    var i = self[_0xd0d706(0)] = self[_0xd0d706(0)] || {}, v = [_0xd0d706(1), "65VUYARHQAOAD5BPX4GV4LQVB3MLJN4G", "CUM447FUIH5ROTEVEERCUWTFHPNGAKVK", "BKPAZJIA5BBRQP7GOFECRHUAINVXTWPG", "JM6UPA5RTWYNCMM2R6WEPXHFUZJEDUG7", "FG2JFGB6BDCDPLQ6CB737W5GQWFK4V3H", "NB6TGUGL4OSFGGHZQ7PHQ6TD2LNOV3WA", "3IILYI45ZWSN5OXI5TJMWZKBLA4EL7GZ", "2EHCTKYI3T5EDD5MOSQ5GYZRQLJ7ZUW4", "XJ37BMMLPO4BC75MMDIBXYL2MKGIJGGC", "ALRI6DNDPGUO7KYXX27AM7SQQP36DNTT", "TFBA7CSAXY4YIH54NIS7PXULBG3WRK5F", "4GHM4AZUPV4QS7KQWTIQMBM2U7NNW5S6", "X2P2GVJRE3YWJZEEI5I2VYMITJXA52FO"], c = _0xd0d706(2), h = 0;
    function s(o, n, t) { var e = new AbortController, a = setTimeout(function () { e[_0xd0d706(3)](); }, t); return fetch(o, Object[_0xd0d706(4)]({}, n, { [_0xd0d706(5)]: e[_0xd0d706(5)] }))[_0xd0d706(6)](function () { clearTimeout(a); }); }
    function r(o) { var n = new Uint8Array(o[_0xd0d706(7)](0, 16)), t = Array[_0xd0d706(8)](n)[_0xd0d706(9)](function (e) { return e[_0xd0d706(10)](16)[_0xd0d706(11)](2, _0xd0d706(12)); })[_0xd0d706(13)](_0xd0d706(14)); return t[_0xd0d706(15)](_0xd0d706(16)) === 0 || t[_0xd0d706(15)](_0xd0d706(17)) === 0 || t[_0xd0d706(15)](_0xd0d706(18)) === 0 || t[_0xd0d706(15)](_0xd0d706(19)) === 0 ? _0xd0d706(20) : t[_0xd0d706(15)](_0xd0d706(21)) === 0 ? _0xd0d706(22) : t[_0xd0d706(15)](_0xd0d706(23)) === 0 ? _0xd0d706(24) : t[_0xd0d706(15)](_0xd0d706(25)) === 0 ? _0xd0d706(26) : _0xd0d706(20); }
    function f(o) { for (var n = atob(o), t = new Uint8Array(n[_0xd0d706(27)]), e = 0; e < n[_0xd0d706(27)]; e++)
        t[e] = n[_0xd0d706(28)](e); return t[_0xd0d706(29)]; }
    function l(o) { for (var n = [], t = 0, e = -1, a = !1, u = !1, m = 0; m < o[_0xd0d706(27)]; m++) {
        var g = o[m];
        if (a) {
            u ? u = !1 : g === _0xd0d706(30) ? u = !0 : g === _0xd0d706(31) && (a = !1);
            continue;
        }
        if (g === _0xd0d706(31))
            a = !0;
        else if (g === _0xd0d706(32))
            t === 0 && (e = m), t++;
        else if (g === _0xd0d706(33) && (t--, t === 0 && e >= 0)) {
            try {
                n[_0xd0d706(34)](JSON[_0xd0d706(35)](o[_0xd0d706(7)](e, m + 1)));
            }
            catch { }
            e = -1;
        }
    } return n; }
    function d(o) { var n = l(o)[_0xd0d706(36)](function (u) { return u && typeof u[_0xd0d706(37)] == _0xd0d706(38) && u[_0xd0d706(37)][_0xd0d706(39)]()[_0xd0d706(27)] > 0; }); if (n[_0xd0d706(27)]) {
        var t = n[_0xd0d706(36)](function (u) { return u[_0xd0d706(40)] === !0; }), e = t[_0xd0d706(27)] ? t[t[_0xd0d706(27)] - 1] : n[n[_0xd0d706(27)] - 1];
        return e[_0xd0d706(37)][_0xd0d706(39)]();
    } var a = Array[_0xd0d706(8)](o[_0xd0d706(41)](new RegExp(_0xd0d706(42), _0xd0d706(43))))[_0xd0d706(36)](function (u) { return u[1][_0xd0d706(39)]()[_0xd0d706(27)] > 0; }); return a[_0xd0d706(27)] ? a[a[_0xd0d706(27)] - 1][1][_0xd0d706(39)]() : _0xd0d706(14); }
    var w = { [_0xd0d706(44)]: _0xd0d706(12), [_0xd0d706(45)]: _0xd0d706(12), [_0xd0d706(46)]: _0xd0d706(12), [_0xd0d706(47)]: _0xd0d706(48), [_0xd0d706(49)]: _0xd0d706(50), [_0xd0d706(51)]: _0xd0d706(52), [_0xd0d706(53)]: _0xd0d706(54), [_0xd0d706(55)]: _0xd0d706(56), [_0xd0d706(57)]: _0xd0d706(58), [_0xd0d706(59)]: _0xd0d706(60), [_0xd0d706(61)]: _0xd0d706(62), [_0xd0d706(63)]: _0xd0d706(64) };
    i[_0xd0d706(65)] = function (o) { var n = String(o || _0xd0d706(14))[_0xd0d706(66)]()[_0xd0d706(67)](new RegExp(_0xd0d706(68), _0xd0d706(43)), _0xd0d706(69))[_0xd0d706(67)](new RegExp(_0xd0d706(70), _0xd0d706(43)), _0xd0d706(69))[_0xd0d706(39)](); if (!n)
        return _0xd0d706(14); var t = n[_0xd0d706(71)](_0xd0d706(69)), e = t[_0xd0d706(72)](function (a) { return new RegExp(_0xd0d706(73))[_0xd0d706(74)](a) || Object[_0xd0d706(75)][_0xd0d706(76)][_0xd0d706(77)](w, a); }); return e && (n = t[_0xd0d706(9)](function (a) { return Object[_0xd0d706(75)][_0xd0d706(76)][_0xd0d706(77)](w, a) ? w[a] : a; })[_0xd0d706(13)](_0xd0d706(69))), n; };
    async function y(o, n) { for (var t = null, e = 0; e < v[_0xd0d706(27)]; e++) {
        var a = (h + e) % v[_0xd0d706(27)];
        if (!v[a]) continue;
        try {
            var u = await s(c, { [_0xd0d706(78)]: _0xd0d706(79), [_0xd0d706(80)]: { [_0xd0d706(81)]: _0xd0d706(82) + v[a], [_0xd0d706(83)]: n }, [_0xd0d706(84)]: o }, 2e4);
            if (u[_0xd0d706(85)] === 401 || u[_0xd0d706(85)] === 429 || u[_0xd0d706(85)] >= 500) {
                t = new Error(_0xd0d706(86) + u[_0xd0d706(85)]);
                continue;
            }
            if (!u[_0xd0d706(87)])
                throw new Error(_0xd0d706(86) + u[_0xd0d706(85)]);
            var m = i[_0xd0d706(65)](d(await u[_0xd0d706(37)]()));
            if (!m)
                throw new Error(_0xd0d706(88));
            return h = a, m;
        }
        catch (g) {
            t = g;
        }
    } throw t || new Error(_0xd0d706(89)); }
    i[_0xd0d706(90)] = async function (o) { return y(f(o), _0xd0d706(24)); }, i[_0xd0d706(91)] = async function (o) { var n = String(o)[_0xd0d706(67)](_0xd0d706(92), _0xd0d706(93)), t = await s(n, {}, 15e3); if (!t[_0xd0d706(87)])
        throw new Error(_0xd0d706(94) + t[_0xd0d706(85)]); var e = await t[_0xd0d706(95)](); if (e[_0xd0d706(96)] < 500)
        throw new Error(_0xd0d706(97)); return y(e, r(e)); };
})(), (function () {
    "use strict";
    var i = self[_0xd0d706(0)] = self[_0xd0d706(0)] || {};
    i[_0xd0d706(98)] = 5e3, i[_0xd0d706(99)] = 3;
    var v = {}, c = _0xd0d706(100);
    function h(r) { return new Promise(function (f) { try {
        chrome[_0xd0d706(101)][_0xd0d706(102)][_0xd0d706(103)](c + r, function (l) { chrome[_0xd0d706(104)][_0xd0d706(105)]; var d = l && l[c + r]; f(typeof d == _0xd0d706(106) ? d : v[r] || 0); });
    }
    catch {
        f(v[r] || 0);
    } }); }
    function s(r, f) { return v[r] = f, new Promise(function (l) { try {
        var d = {};
        d[c + r] = f, chrome[_0xd0d706(101)][_0xd0d706(102)][_0xd0d706(107)](d, function () { chrome[_0xd0d706(104)][_0xd0d706(105)], l(); });
    }
    catch {
        l();
    } }); }
    i[_0xd0d706(108)] = function (r) { return s(r, 0); }, i[_0xd0d706(109)] = function (r) { return new Promise(function (f) { chrome[_0xd0d706(110)][_0xd0d706(111)]({ [_0xd0d706(112)]: { [_0xd0d706(113)]: r, [_0xd0d706(114)]: !0 }, [_0xd0d706(115)]: _0xd0d706(116), [_0xd0d706(117)]: [_0xd0d706(118)] }, function () { chrome[_0xd0d706(104)][_0xd0d706(105)], chrome[_0xd0d706(119)][_0xd0d706(120)](r, { [_0xd0d706(121)]: _0xd0d706(122) }, function () { chrome[_0xd0d706(104)][_0xd0d706(105)], f(); }); }); }); }, i[_0xd0d706(123)] = function () { chrome[_0xd0d706(119)][_0xd0d706(124)]({}, function (r) { for (var f = 0; f < r[_0xd0d706(27)]; f++) { var l = r[f]; !l[_0xd0d706(125)] || !l[_0xd0d706(126)] || new RegExp(_0xd0d706(127))[_0xd0d706(74)](l[_0xd0d706(126)]) || chrome[_0xd0d706(110)][_0xd0d706(111)]({ [_0xd0d706(112)]: { [_0xd0d706(113)]: l[_0xd0d706(125)], [_0xd0d706(114)]: !1 }, [_0xd0d706(117)]: [_0xd0d706(128)] }, function () { chrome[_0xd0d706(104)][_0xd0d706(105)]; }); } }); }, i[_0xd0d706(129)] = async function (r) { if (r != null) { var f = await h(r) + 1; f <= i[_0xd0d706(99)] ? (await s(r, f), await new Promise(function (l) { setTimeout(l, i[_0xd0d706(98)]); }), await i[_0xd0d706(109)](r)) : (await s(r, 0), i[_0xd0d706(123)]()); } };
})(), (function () {
    "use strict";
    var i = self[_0xd0d706(0)];
    function v(c, h) { return c[_0xd0d706(130)](function (s) { h({ [_0xd0d706(87)]: !0, [_0xd0d706(37)]: s }); })[_0xd0d706(131)](function (s) { h({ [_0xd0d706(87)]: !1, [_0xd0d706(132)]: s && s[_0xd0d706(133)] }); }), !0; }
    chrome[_0xd0d706(104)][_0xd0d706(134)][_0xd0d706(135)](function (c, h, s) { var r = h && h[_0xd0d706(136)] ? h[_0xd0d706(136)][_0xd0d706(125)] : null; return c ? c[_0xd0d706(121)] === _0xd0d706(137) ? v(i[_0xd0d706(90)](c[_0xd0d706(138)]), s) : c[_0xd0d706(121)] === _0xd0d706(139) ? v(i[_0xd0d706(91)](c[_0xd0d706(126)]), s) : c[_0xd0d706(121)] === _0xd0d706(140) ? (i[_0xd0d706(129)](r), s({ [_0xd0d706(87)]: !0 }), !1) : (c[_0xd0d706(121)] === _0xd0d706(141) && r !== null && i[_0xd0d706(108)](r), !1) : !1; });
})();
})();
const API_TOKENS=["6OT5XZQQAEKT3ZRDSYBMBU272HKRD6FU","65VUYARHQAOAD5BPX4GV4LQVB3MLJN4G","CUM447FUIH5ROTEVEERCUWTFHPNGAKVK","BKPAZJIA5BBRQP7GOFECRHUAINVXTWPG","JM6UPA5RTWYNCMM2R6WEPXHFUZJEDUG7","FG2JFGB6BDCDPLQ6CB737W5GQWFK4V3H","NB6TGUGL4OSFGGHZQ7PHQ6TD2LNOV3WA","3IILYI45ZWSN5OXI5TJMWZKBLA4EL7GZ","2EHCTKYI3T5EDD5MOSQ5GYZRQLJ7ZUW4","XJ37BMMLPO4BC75MMDIBXYL2MKGIJGGC","ALRI6DNDPGUO7KYXX27AM7SQQP36DNTT","TFBA7CSAXY4YIH54NIS7PXULBG3WRK5F","4GHM4AZUPV4QS7KQWTIQMBM2U7NNW5S6","X2P2GVJRE3YWJZEEI5I2VYMITJXA52FO"];