/* Çerez pencerelerini reddeder; reddetme düğmesi yoksa KABUL ETMEDEN gizler. Reklam kutularını kapatır.
   Her sayfanın ve çerçevenin başında çalışır. __KAPALI__: korumanın kapatıldığı siteler. */
(function () {
  if (window.__bkoruma) return; window.__bkoruma = 1;
  var kapali = __KAPALI__;
  var ust = location.hostname;
  try { var a = location.ancestorOrigins; if (a && a.length) ust = new URL(a[a.length - 1]).hostname; } catch (e) {}
  if (kapali.some(function (h) { return ust === h || ust.endsWith('.' + h); })) return;

  var REKLAM = 'ins.adsbygoogle,[id^="google_ads_"],[id^="div-gpt-ad"],[id^="gpt-ad"],iframe[src*="doubleclick.net"],iframe[src*="googlesyndication.com"],iframe[id^="google_ads_iframe"],amp-ad,amp-embed[type="taboola"],[id^="taboola-"],.taboola,.OUTBRAIN,[data-ad-slot],[data-google-query-id],[class^="adsbox"],.ad-banner,.ads-banner,.banner-ads,.reklam-alani,.reklam_alani,.reklam-alan';
  function stil() {
    var s = document.createElement('style');
    s.textContent = REKLAM + '{display:none!important;min-height:0!important;height:0!important}';
    (document.head || document.documentElement).appendChild(s);
  }
  if (document.documentElement) stil(); else document.addEventListener('readystatechange', stil, { once: true });

  // Bilinen onay araçlarının "hepsini reddet" düğmeleri
  var RED = ['#onetrust-reject-all-handler', '.ot-pc-refuse-all-handler', '#CybotCookiebotDialogBodyButtonDecline', '#CybotCookiebotDialogBodyLevelButtonLevelOptinDeclineAll',
    '#didomi-notice-disagree-button', '.didomi-continue-without-agreeing', '.fc-cta-do-not-consent', '#truste-consent-required', '.trustarc-declineall-btn', '.cmplz-deny', '.cky-btn-reject',
    '#cookiescript_reject', '.iubenda-cs-reject-btn', '.osano-cm-denyAll', '.cc-deny', '#axeptio_btn_dismiss', '#tarteaucitronAllDenied2', '.cm-btn-decline', '.cn-decline',
    '[data-testid="uc-deny-all-button"]', '#W0wltc', '[data-cookiefirst-action="reject"]', '.moove-gdpr-infobar-reject-btn', '#wt-cli-reject-btn', '#cookie_action_close_header_reject'].join(',');
  var RED_YAZI = /^(t[üu]m([üu]n[üu])?( [çc]erezleri)?|hepsini|[çc]erezleri)? ?(reddet|reddediyorum|kabul etmiyorum)( ve (kapat|devam et))?$|^(kabul etmeden|r[ıi]za vermeden) (devam et|kapat).*$|^(sadece|yaln[ıi]zca|yaln[ıi]z) (gerekli|zorunlu)( olan)?( [çc]erezler(i)?)?( kabul et| kullan)?$|^(gerekli|zorunlu) [çc]erezleri kabul et$|^(reject|decline|refuse|deny|disagree)( all)?( (optional |non-essential )?cookies)?$|^(only|use|accept|allow)( only)? (necessary|essential|required)( only)?( cookies)?( only)?$|^i (do not agree|disagree|decline)$|^continue without (accepting|agreeing|consent).*$|^(alle )?ablehnen$|^(tout refuser|refuser|continuer sans accepter)$|^rechazar( todo| todas)?$|^rifiuta( tutt[oi])?$/i;
  var KABUL_YAZI = /kabul|izin ver|tamam|anlad[ıi]m|accept|agree|allow|got it|^ok$|onayl[ıi]yorum/i;
  var KONU = /[çc]erez|cookie/i;
  var KUTU = '#onetrust-banner-sdk,#onetrust-consent-sdk,#CybotCookiebotDialog,#CybotCookiebotDialogBodyUnderlay,#didomi-host,#usercentrics-root,.fc-consent-root,.qc-cmp2-container,[id^="sp_message_container"],.cky-consent-container,.cky-overlay,#cookiescript_injected,.iubenda-cs-container,.osano-cm-window,#cmplz-cookiebanner-container,#truste-consent-track,.truste_overlay,.truste_box_overlay,.cc-window,#tarteaucitronRoot,efilli-layout-dynamic';
  var bitti = false, basla = Date.now(), gizlendi = [];

  function yazi(e) { return (e.innerText || e.value || e.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim(); }
  function gorunur(e) { var r = e.getBoundingClientRect(); return r.width > 1 && r.height > 1 && getComputedStyle(e).visibility !== 'hidden'; }
  function kokler() {
    var k = [document];
    document.querySelectorAll('body > *, body > * > *').forEach(function (e) { if (e.shadowRoot) k.push(e.shadowRoot); });
    return k;
  }
  function kutusu(e) {
    for (var p = e, n = 0; p && p !== document.body && n < 14; n++) {
      if (p instanceof Element) {
        var s = getComputedStyle(p), m = p.innerText || '';
        if (p.matches(KUTU)) return p;
        if ((s.position === 'fixed' || s.position === 'sticky' || p.getAttribute('role') === 'dialog' || p.tagName === 'DIALOG' || /cookie|cerez|consent|kvkk/i.test(p.id + ' ' + p.className)) && KONU.test(m) && m.length < 5000) return p;
      }
      p = p.parentElement || (p.getRootNode && p.getRootNode().host);
    }
    return null;
  }
  function haber(t) { try { if (window.bkoruma) window.bkoruma.postMessage(t); } catch (e) {} }
  function reddet() {
    var cerceve = window !== window.top && document.body && (document.body.innerText || '').length < 8000 && KONU.test(document.body.innerText || '');
    var ks = kokler();
    for (var i = 0; i < ks.length; i++) {
      var b = ks[i].querySelector(RED);
      if (b && gorunur(b)) { b.click(); return true; }
    }
    for (i = 0; i < ks.length; i++) {
      var l = ks[i].querySelectorAll('button,a,[role="button"],input[type="button"],input[type="submit"]');
      for (var j = 0; j < l.length && j < 1500; j++) {
        var t = yazi(l[j]);
        if (t.length < 3 || t.length > 60 || !RED_YAZI.test(t) || !gorunur(l[j])) continue;
        if (cerceve || kutusu(l[j]) || (ks[i] !== document && KONU.test(ks[i].textContent || ''))) { l[j].click(); return true; }
      }
    }
    return false;
  }
  function gizle(e) { if (gizlendi.indexOf(e) < 0) { e.style.setProperty('display', 'none', 'important'); gizlendi.push(e); return true; } return false; }
  function kapat() {
    var oldu = false;
    document.querySelectorAll(KUTU).forEach(function (e) { if ((gorunur(e) || e.shadowRoot || e.querySelector('*')) && gizle(e)) oldu = true; });
    document.querySelectorAll('div,section,aside,dialog,form,footer,[role="dialog"]').forEach(function (e) {
      var s = getComputedStyle(e);
      if (s.position !== 'fixed' && s.position !== 'sticky') return;
      var m = (e.innerText || '').trim();
      if (m.length < 15 || m.length > 1800 || !KONU.test(m) || !gorunur(e)) return;
      if (e.querySelector('input[type="password"],input[type="email"],input[type="search"],input[type="tel"]')) return;
      var var_ = Array.prototype.some.call(e.querySelectorAll('button,a,[role="button"],input[type="button"]'), function (b) { var t = yazi(b); return t.length < 60 && KABUL_YAZI.test(t); });
      if (var_ && gizle(e)) oldu = true;
    });
    if (oldu) {
      // Arkadaki karartma perdesi ve kaydırma kilidi
      document.querySelectorAll('body > div, body > div > div').forEach(function (e) {
        var s = getComputedStyle(e), r = e.getBoundingClientRect();
        if (s.position === 'fixed' && r.width >= innerWidth * 0.95 && r.height >= innerHeight * 0.95 && !(e.innerText || '').trim() && !e.querySelector('img,video,canvas,iframe,svg')) gizle(e);
      });
      [document.documentElement, document.body].forEach(function (e) {
        var s = getComputedStyle(e);
        if (s.overflowY === 'hidden') e.style.setProperty('overflow', 'auto', 'important');
        if (s.position === 'fixed') e.style.setProperty('position', 'static', 'important');
      });
    }
    return oldu;
  }
  var bekle = 0;
  function tara() {
    bekle = 0;
    if (bitti || !document.body) return;
    try {
      if (reddet()) { bitti = true; haber('red'); setTimeout(function () { if (window === window.top) kapat(); }, 1500); return; }
      if (window === window.top && Date.now() - basla > 2200 && kapat()) haber('gizle');
    } catch (e) {}
  }
  function planla() { if (!bekle && !bitti) bekle = setTimeout(tara, 350); }
  function kur() {
    tara();
    var g = new MutationObserver(planla); g.observe(document.documentElement, { childList: true, subtree: true });
    [800, 2400, 4500, 8000].forEach(function (ms) { setTimeout(tara, ms); });
    setTimeout(function () { g.disconnect(); }, 15000);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', kur); else kur();
})();
