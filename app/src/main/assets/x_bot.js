(function () {
  if (window.__xFollowBotLoaded) return;
  window.__xFollowBotLoaded = true;

  var activeRunId = '';
  var targetHandle = '';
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

  function stopPoll() {
    if (pollTimer) {
      clearTimeout(pollTimer);
      pollTimer = null;
    }
  }

  function finish(ok) {
    stopPoll();
    try {
      if (window.AndroidBridge && window.AndroidBridge.onXFollowDone) {
        window.AndroidBridge.onXFollowDone(!!ok);
      }
    } catch (e) {}
  }

  function triggerLoginRequired() {
    stopPoll();
    try {
      if (window.AndroidBridge && window.AndroidBridge.onXLoginRequired) {
        window.AndroidBridge.onXLoginRequired();
      } else if (window.AndroidBridge && window.AndroidBridge.stopBotWithError) {
        window.AndroidBridge.stopBotWithError('Akun X belum login! Buka tab X lalu login dulu.');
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
    if (window.AndroidBridge && window.AndroidBridge.nativeTapX) {
      window.AndroidBridge.nativeTapX(xr, yr);
      return true;
    }
    return realClick(el);
  }

  function cleanHandle(h) {
    return String(h || '').replace(/^@+/, '').trim().toLowerCase();
  }

  function isLoginScreen() {
    var path = String(location.pathname || '').toLowerCase();
    if (/^\/(i\/flow\/login|login|signup|i\/flow\/signup)(\/|$|\?)/.test(path)) return true;
    var hasHomeNav = !!document.querySelector('[data-testid="AppTabBar_Home_Link"], [data-testid="SideNav_AccountSwitcher_Button"]');
    if (hasHomeNav) return false;
    var hasAuthForm = !!document.querySelector('input[autocomplete="username"], input[name="text"], input[type="password"]');
    var bodyText = String((document.body && document.body.innerText) || '').toLowerCase();
    var hasLoginWords = /(sign in to x|log in to x|masuk ke x|don't have an account|create account|buat akun|happening now)/.test(bodyText);
    return hasAuthForm && hasLoginWords;
  }

  function checkUnavailableOrLimit() {
    var bodyText = String((document.body && document.body.innerText) || '').toLowerCase();
    if (/this account doesn.?t exist|akun ini tidak ada|account suspended|akun ditangguhkan|halaman ini tidak ada/.test(bodyText)) {
      return 'UNAVAILABLE';
    }
    if (/unable to follow more people|follow limit|you have been rate limited|batas mengikuti/.test(bodyText)) {
      return 'RATE_LIMIT';
    }
    if (/something went wrong|terjadi kesalahan/.test(bodyText) && /try again|coba lagi/.test(bodyText)) {
      return 'RETRY';
    }
    return '';
  }

  function isInsideIgnoredArea(el) {
    var cur = el;
    for (var depth = 0; depth < 9 && cur && cur !== document.body; depth++) {
      var tag = String(cur.tagName || '').toLowerCase();
      var testId = String((cur.getAttribute && cur.getAttribute('data-testid')) || '').toLowerCase();
      if (tag === 'article' || tag === 'aside') return true;
      if (testId === 'sidebarcolumn' || testId === 'usercell' || testId === 'toast') return true;
      var t = norm(cur).toLowerCase();
      if (t.length < 380 && /(verified looks good on you|get verified|who to follow|you might like|siapa yang harus diikuti|mungkin anda suka)/.test(t)) {
        return true;
      }
      cur = cur.parentElement;
    }
    return false;
  }

  function getTablistTop() {
    var tabs = document.querySelectorAll('[role="tablist"]');
    for (var i = 0; i < tabs.length; i++) {
      if (isVisible(tabs[i])) {
        var r = tabs[i].getBoundingClientRect();
        if (r.top > 120) return r.top;
      }
    }
    return window.innerHeight * 0.85;
  }

  function isPendingOrFollowingButton(el) {
    var tid = String(el.getAttribute('data-testid') || '').toLowerCase();
    var aria = String(el.getAttribute('aria-label') || '').toLowerCase();
    var txt = norm(el).toLowerCase();
    if (tid.indexOf('-unfollow') !== -1) return true;
    if (/^(following|mengikuti|pending|requested|tertunda|diminta)\b/.test(txt)) return true;
    if (/^(following|mengikuti|pending|requested|tertunda|diminta)\s*@/.test(aria)) return true;
    return false;
  }

  function findAlreadyFollowingButton() {
    var h = targetHandle;
    var btns = document.querySelectorAll('[data-testid$="-unfollow"], button[aria-label], [role="button"][aria-label], button, [role="button"]');
    var tabTop = getTablistTop();

    for (var i = 0; i < btns.length; i++) {
      var el = btns[i];
      if (!isVisible(el) || isInsideIgnoredArea(el)) continue;
      if (!isPendingOrFollowingButton(el)) continue;
      var aria = String(el.getAttribute('aria-label') || '').toLowerCase();
      if (h && aria.indexOf('@' + h) !== -1) return el;
    }

    for (var j = 0; j < btns.length; j++) {
      var b = btns[j];
      if (!isVisible(b) || isInsideIgnoredArea(b)) continue;
      if (!isPendingOrFollowingButton(b)) continue;
      var r = b.getBoundingClientRect();
      if (r.top >= 0 && r.top <= tabTop + 10) {
        if (b.closest && b.closest('[data-testid="placementTracking"]')) return b;
        var tid = String(b.getAttribute('data-testid') || '').toLowerCase();
        if (tid.indexOf('-unfollow') !== -1) return b;
      }
    }
    return null;
  }

  function findPrimaryFollowButton() {
    var h = targetHandle;
    var tabTop = getTablistTop();
    var candidates = document.querySelectorAll('[data-testid$="-follow"], button, [role="button"]');
    var best = null;
    var bestScore = -1;

    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (!isVisible(el) || el.disabled) continue;
      if (el.getAttribute && el.getAttribute('aria-disabled') === 'true') continue;
      if (isInsideIgnoredArea(el)) continue;
      if (isPendingOrFollowingButton(el)) continue;

      var tid = String(el.getAttribute('data-testid') || '').toLowerCase();
      var aria = String(el.getAttribute('aria-label') || '').toLowerCase();
      var txt = norm(el).toLowerCase();
      if (/verified|maybe later|nanti|message|pesan|subscribe|berlangganan|block|blokir|edit profile|follow back/.test(txt + ' ' + aria)) {
        if (!/^(follow|ikuti)$/i.test(txt)) continue;
      }

      var isFollowTestId = /-follow$/.test(tid);
      var isFollowText = /^(follow|ikuti)$/.test(txt);
      var isFollowAria = /^(follow|ikuti)\s*@/.test(aria);
      if (!isFollowTestId && !isFollowText && !isFollowAria) continue;

      var r = el.getBoundingClientRect();
      if (r.width < 52 || r.height < 26 || r.height > 80) continue;

      var score = 0;
      if (h && aria.indexOf('@' + h) !== -1) score += 120;
      if (isFollowTestId) score += 60;
      if (el.closest && el.closest('[data-testid="placementTracking"]')) score += 45;
      if (r.top >= 0 && r.top <= tabTop + 10) score += 30;
      if (isFollowText) score += 15;

      if (score > bestScore) {
        bestScore = score;
        best = el;
      }
    }
    return best;
  }

  function clickRetryIfPresent() {
    var btns = document.querySelectorAll('button, [role="button"]');
    for (var i = 0; i < btns.length; i++) {
      if (!isVisible(btns[i])) continue;
      var t = norm(btns[i]).toLowerCase();
      if (t === 'retry' || t === 'try again' || t === 'coba lagi') {
        realClick(btns[i]);
        return true;
      }
    }
    return false;
  }

  window.executeXAction = function (runId, handleHint) {
    var id = String(runId || Date.now());
    if (activeRunId === id && pollTimer) return;
    activeRunId = id;
    stopPoll();

    var pathHandle = '';
    try {
      var seg = String(location.pathname || '').split('/').filter(Boolean)[0] || '';
      if (seg && !/^(i|intent|home|login|signup|explore|notifications|messages|settings|search|compose)$/i.test(seg)) {
        pathHandle = seg;
      }
    } catch (e) {}
    targetHandle = cleanHandle(handleHint || pathHandle);

    var startedAt = Date.now();
    var followAttempts = 0;
    var lastFollowAt = 0;
    var retryClicked = false;
    var confirmed = false;

    log('X: memeriksa profil' + (targetHandle ? ' @' + targetHandle : '') + '...');

    function step() {
      if (activeRunId !== id || confirmed) return;
      var elapsed = Date.now() - startedAt;

      if (elapsed > 30000) {
        log('X: waktu habis • melewati profil ini.');
        finish(false);
        return;
      }

      if (elapsed > 2600 && isLoginScreen()) {
        log('Akun X belum login! Buka tab X lalu login dulu.');
        triggerLoginRequired();
        return;
      }

      var issue = checkUnavailableOrLimit();
      if (issue === 'UNAVAILABLE') {
        log('X: akun tidak ada / ditangguhkan • dilewati.');
        finish(false);
        return;
      }
      if (issue === 'RATE_LIMIT') {
        log('X: kena batas follow (rate limit) • dilewati.');
        finish(false);
        return;
      }
      if (issue === 'RETRY' && !retryClicked && elapsed > 4000) {
        retryClicked = true;
        clickRetryIfPresent();
        pollTimer = setTimeout(step, 2200);
        return;
      }

      // 1) Sudah Following?
      var alreadyBtn = findAlreadyFollowingButton();
      if (alreadyBtn) {
        confirmed = true;
        log('X: "Following" terkonfirmasi! Kembali ke PR.SOCIAL...');
        pollTimer = setTimeout(function () {
          if (activeRunId !== id) return;
          finish(true);
        }, followAttempts > 0 ? 1800 : 1000);
        return;
      }

      // 2) Klik tombol utama Follow
      var followBtn = findPrimaryFollowButton();
      if (followBtn) {
        if (followAttempts === 0) {
          followAttempts = 1;
          lastFollowAt = Date.now();
          log('X: menekan tombol Follow...');
          realClick(followBtn);
          pollTimer = setTimeout(step, 1700);
          return;
        }
        if (followAttempts === 1 && Date.now() - lastFollowAt > 2600) {
          followAttempts = 2;
          lastFollowAt = Date.now();
          log('X: tap ulang tombol Follow...');
          nativeTap(followBtn);
          pollTimer = setTimeout(step, 2200);
          return;
        }
        if (followAttempts >= 2 && Date.now() - lastFollowAt > 5200) {
          log('X: tombol Follow tidak berubah ke Following • dilewati.');
          finish(false);
          return;
        }
        diagLog('X: menunggu perubahan ke "Following"...');
        pollTimer = setTimeout(step, 1100);
        return;
      }

      diagLog('X: menunggu halaman profil & tombol Follow...');
      pollTimer = setTimeout(step, 1000);
    }

    pollTimer = setTimeout(step, 1000);
  };
})();
