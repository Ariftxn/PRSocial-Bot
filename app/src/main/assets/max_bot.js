(function () {
  if (window.__maxChannelBotLoaded) return;
  window.__maxChannelBotLoaded = true;

  var activeRunId = '';
  var pollTimer = null;
  var lastDiagAt = 0;

  function log(msg) {
    try {
      if (window.AndroidBridge && window.AndroidBridge.logStatus) {
        window.AndroidBridge.logStatus(msg);
      }
    } catch (e) {}
  }

  function diagLog(msg) {
    if (Date.now() - lastDiagAt >= 3200) {
      lastDiagAt = Date.now();
      log(msg);
    }
  }

  function finish(ok) {
    if (pollTimer) {
      clearTimeout(pollTimer);
      pollTimer = null;
    }
    try {
      if (window.AndroidBridge && window.AndroidBridge.captureProofAndFinish) {
        window.AndroidBridge.captureProofAndFinish(!!ok);
      } else if (window.AndroidBridge && window.AndroidBridge.onSocialActionDone) {
        window.AndroidBridge.onSocialActionDone(!!ok);
      }
    } catch (e) {}
  }

  function norm(el) {
    if (!el) return '';
    return String(el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
  }

  function isVisible(el) {
    if (!el || !el.getBoundingClientRect) return false;
    var r = el.getBoundingClientRect();
    if (r.width <= 0 || r.height <= 0) return false;
    var cs = window.getComputedStyle(el);
    return cs.display !== 'none' && cs.visibility !== 'hidden' && parseFloat(cs.opacity || '1') > 0.05;
  }

  function realClick(el) {
    if (!el) return false;
    try { el.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
    try {
      el.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true, cancelable: true }));
      el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }));
      el.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true }));
      el.click();
      return true;
    } catch (e) {
      try { el.click(); return true; } catch (_) { return false; }
    }
  }

  function nativeTap(el) {
    if (!el || !el.getBoundingClientRect) return false;
    try { el.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
    var r = el.getBoundingClientRect();
    if (r.width <= 0 || r.height <= 0) return false;
    var xr = (r.left + r.width / 2) / window.innerWidth;
    var yr = (r.top + r.height / 2) / window.innerHeight;
    if (window.AndroidBridge && window.AndroidBridge.nativeTapMax) {
      window.AndroidBridge.nativeTapMax(xr, yr);
      return true;
    }
    return realClick(el);
  }

  function isInsideRecommended(el) {
    var cur = el;
    for (var depth = 0; depth < 7 && cur; depth++) {
      var t = norm(cur).toLowerCase();
      if (/(recommended channels|рекомендуемые каналы|saluran yang direkomendasikan)/.test(t)) {
        return true;
      }
      cur = cur.parentElement;
    }
    return false;
  }

  function findOpenInWebButton() {
    var ignoreRe = /(скачать|download|установить|install|unduh|app\s*store|google\s*play|rustore)/i;
    var matchRe = /(перейти\s+в\s+канал|перейти\s+в\s+чат|открыть\s+канал|открыть\s+в\s+веб|в\s+веб|веб-верс|open\s+in\s+web|open\s+web|go\s+to\s+channel|open\s+channel|continue\s+in\s+browser|buka\s+di\s+web|buka\s+saluran|buka\s+channel)/i;

    var btns = document.querySelectorAll('a, button, [role="button"]');
    var best = null;
    var bestScore = -1;

    for (var i = 0; i < btns.length; i++) {
      var el = btns[i];
      if (!isVisible(el)) continue;
      var t = norm(el);
      var tl = t.toLowerCase();
      if (!tl || tl.length > 60 || ignoreRe.test(tl)) continue;

      var href = String(el.getAttribute('href') || '').toLowerCase();
      if (ignoreRe.test(href)) continue;

      var score = 0;
      if (matchRe.test(tl)) {
        score = 100;
        if (/перейти\s+в\s+канал|go\s+to\s+channel|open\s+in\s+web/.test(tl)) score += 20;
      } else if (href.indexOf('web.max.ru/') !== -1) {
        score = 70;
      }

      if (score > bestScore) {
        bestScore = score;
        best = el;
      }
    }

    if (best) return best;

    // Fallback bila tombol "Перейти в канал" dirender sebagai div/span
    var fallback = document.querySelectorAll('div, span');
    for (var j = 0; j < fallback.length; j++) {
      var f = fallback[j];
      if (!isVisible(f) || f.children.length > 2) continue;
      var ft = norm(f).toLowerCase();
      if (!ft || ft.length > 40 || ignoreRe.test(ft)) continue;
      if (matchRe.test(ft)) {
        var r = f.getBoundingClientRect();
        if (r.width >= window.innerWidth * 0.35 && r.height >= 34 && r.height <= 96) {
          return f;
        }
      }
    }
    return null;
  }

  function isLoginScreen() {
    var bodyText = String((document.body && document.body.innerText) || '').toLowerCase();
    var hasLoginWord = /(enter your phone|phone number|введите номер телефона|войти по qr|sign in|log in|nomor telepon)/.test(bodyText);
    var hasPhoneInput = !!document.querySelector('input[type="tel"], input[name*="phone" i]');
    return hasPhoneInput && hasLoginWord;
  }

  function findJoinedBadgeElement() {
    var els = document.querySelectorAll('div, span, p');
    for (var i = els.length - 1; i >= 0; i--) {
      var el = els[i];
      if (!isVisible(el) || el.children.length > 2) continue;
      var t = norm(el).toLowerCase();
      if (
        t === 'you joined' ||
        t === 'вы присоединились' ||
        t === 'вы подписаны' ||
        t === 'anda bergabung'
      ) {
        return el;
      }
    }
    return null;
  }

  function findPrimaryJoinButton() {
    var joinRe = /^(join|join channel|subscribe|gabung|ikuti|присоединиться|подписаться)$/i;
    var candidates = [];

    function collect(selector, allowOnlyWideBottom) {
      var els = document.querySelectorAll(selector);
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (!isVisible(el) || el.disabled) continue;
        if (el.getAttribute && el.getAttribute('aria-disabled') === 'true') continue;
        var t = norm(el);
        if (!joinRe.test(t)) continue;
        if (isInsideRecommended(el)) continue;
        var r = el.getBoundingClientRect();
        if (r.width < 60 || r.height < 28 || r.height > 100) continue;
        var isWideBottom = r.width >= window.innerWidth * 0.45 && r.bottom >= window.innerHeight * 0.62;
        if (allowOnlyWideBottom && !isWideBottom) continue;
        candidates.push({ el: el, width: r.width, bottom: r.bottom, isWideBottom: isWideBottom });
      }
    }

    collect('button, a, [role="button"]', false);
    if (candidates.length === 0) {
      collect('div, span', true);
    }

    if (candidates.length === 0) return null;
    candidates.sort(function (a, b) {
      if (a.isWideBottom !== b.isWideBottom) return a.isWideBottom ? -1 : 1;
      if (b.width !== a.width) return b.width - a.width;
      return b.bottom - a.bottom;
    });
    return candidates[0].el;
  }

  function parseFollowerCount() {
    var txt = String((document.body && document.body.innerText) || '');
    var m = txt.match(/([\d\s.,]+)\s*(?:followers|subscribers|подписчик|pengikut)/i);
    if (!m) return -1;
    var num = parseInt(m[1].replace(/[^\d]/g, ''), 10);
    return isNaN(num) ? -1 : num;
  }

  window.executeMaxAction = function (runId) {
    var id = String(runId || Date.now());
    if (activeRunId === id) return;
    activeRunId = id;
    if (pollTimer) clearTimeout(pollTimer);

    var openWebAttempts = 0;
    var lastOpenWebAt = 0;
    var joinAttempts = 0;
    var lastJoinAt = 0;
    var initialFollowers = -1;
    var startedAt = Date.now();

    log('MAX: memeriksa halaman saluran...');

    function step() {
      if (activeRunId !== id) return;
      var elapsed = Date.now() - startedAt;

      if (elapsed > 32000) {
        log('MAX: waktu habis • melewati tugas ini.');
        finish(false);
        return;
      }

      if (isLoginScreen()) {
        log('Akun MAX belum login! Buka tab MAX lalu login dulu.');
        finish(false);
        return;
      }

      // 1) Sudah bergabung? (misal tampil "You joined")
      var joinedEl = findJoinedBadgeElement();
      var primaryJoin = findPrimaryJoinButton();
      var currentFollowers = parseFollowerCount();

      var confirmedByText = !!joinedEl;
      var confirmedByChange =
        joinAttempts > 0 &&
        !primaryJoin &&
        ((initialFollowers > 0 && currentFollowers > initialFollowers) || (Date.now() - lastJoinAt > 3600));

      if (confirmedByText || confirmedByChange) {
        if (joinedEl) {
          try { joinedEl.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
        }
        log('MAX: "You joined" terdeteksi! Menyiapkan screenshot...');
        pollTimer = setTimeout(function () {
          if (activeRunId !== id) return;
          finish(true);
        }, 1400);
        return;
      }

      // 2) Halaman landing max.ru -> klik tombol biru "Перейти в канал" (abaikan "Скачать")
      var openWebBtn = findOpenInWebButton();
      if (openWebBtn && !primaryJoin) {
        if (openWebAttempts === 0) {
          openWebAttempts = 1;
          lastOpenWebAt = Date.now();
          log('MAX: menekan "Перейти в канал"...');
          realClick(openWebBtn);
          pollTimer = setTimeout(step, 2400);
          return;
        }
        if (openWebAttempts === 1 && Date.now() - lastOpenWebAt > 2800) {
          openWebAttempts = 2;
          lastOpenWebAt = Date.now();
          var href = '';
          try { href = String(openWebBtn.href || openWebBtn.getAttribute('href') || '').trim(); } catch (e) {}
          if (/^https?:\/\/(web\.)?max\.ru\//i.test(href) && href !== location.href) {
            log('MAX: membuka web.max.ru secara langsung...');
            window.location.href = href;
          } else {
            log('MAX: tap ulang "Перейти в канал"...');
            nativeTap(openWebBtn);
          }
          pollTimer = setTimeout(step, 2600);
          return;
        }
        diagLog('MAX: menunggu halaman web.max.ru terbuka...');
        pollTimer = setTimeout(step, 1200);
        return;
      }

      // 3) Halaman channel web.max.ru -> klik tombol utama "Join"
      if (primaryJoin) {
        if (joinAttempts === 0) {
          initialFollowers = currentFollowers;
          joinAttempts = 1;
          lastJoinAt = Date.now();
          log('MAX: menekan tombol Join...');
          realClick(primaryJoin);
          pollTimer = setTimeout(step, 1500);
          return;
        }
        if (joinAttempts === 1 && Date.now() - lastJoinAt > 2800) {
          joinAttempts = 2;
          lastJoinAt = Date.now();
          log('MAX: tap ulang tombol Join...');
          nativeTap(primaryJoin);
          pollTimer = setTimeout(step, 1800);
          return;
        }
        diagLog('MAX: menunggu konfirmasi "You joined"...');
        pollTimer = setTimeout(step, 1100);
        return;
      }

      diagLog('MAX: menunggu tombol "Перейти в канал" / "Join"...');
      pollTimer = setTimeout(step, 1000);
    }

    pollTimer = setTimeout(step, 950);
  };
})();
