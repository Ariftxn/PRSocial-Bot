(function () {
  if (window.__maxChannelBotLoaded) return;
  window.__maxChannelBotLoaded = true;

  var activeRunId = '';
  var pollTimer = null;

  function log(msg) {
    try {
      if (window.AndroidBridge && window.AndroidBridge.logStatus) {
        window.AndroidBridge.logStatus(msg);
      }
    } catch (e) {}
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
    if (!el) return false;
    var r = el.getBoundingClientRect();
    if (r.width <= 0 || r.height <= 0) return false;
    var cs = window.getComputedStyle(el);
    return cs.display !== 'none' && cs.visibility !== 'hidden' && parseFloat(cs.opacity || '1') > 0.05;
  }

  function realClick(el) {
    try {
      el.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true, cancelable: true }));
      el.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }));
      el.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true }));
      el.click();
    } catch (e) {
      try { el.click(); } catch (_) {}
    }
  }

  function isInsideRecommended(el) {
    var cur = el;
    for (var depth = 0; depth < 6 && cur; depth++) {
      var t = norm(cur).toLowerCase();
      if (/(recommended channels|рекомендуемые каналы|saluran yang direkomendasikan)/.test(t)) {
        return true;
      }
      cur = cur.parentElement;
    }
    return false;
  }

  function findOpenInWebButton() {
    var btns = document.querySelectorAll('a, button, [role="button"]');
    for (var i = 0; i < btns.length; i++) {
      var el = btns[i];
      if (!isVisible(el)) continue;
      var t = norm(el).toLowerCase();
      if (/(open in web|open web|continue in browser|в веб|веб-верс|buka di web)/.test(t)) {
        return el;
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
      if (!isVisible(el)) continue;
      var t = norm(el).toLowerCase();
      if (t === 'you joined' || t === 'joined' || t === 'вы присоединились' || t === 'вы подписаны' || t === 'anda bergabung') {
        return el;
      }
    }
    return null;
  }

  function findPrimaryJoinButton() {
    var btns = document.querySelectorAll('button, a, [role="button"]');
    var candidates = [];
    for (var i = 0; i < btns.length; i++) {
      var el = btns[i];
      if (!isVisible(el) || el.disabled) continue;
      var t = norm(el).toLowerCase();
      if (!/^(join|join channel|subscribe|gabung|ikuti|присоединиться|подписаться)$/.test(t)) continue;
      // PENTING: Abaikan kartu "Recommended channels" seperti pada gambar #3!
      if (isInsideRecommended(el)) continue;
      var r = el.getBoundingClientRect();
      // Tombol Join utama di gambar #2 lebarnya penuh di bagian bawah layar
      var isWideBottom = r.width >= window.innerWidth * 0.48 && r.bottom >= window.innerHeight * 0.65;
      candidates.push({ el: el, width: r.width, bottom: r.bottom, isWideBottom: isWideBottom });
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

    var clickedJoin = false;
    var openWebClicked = false;
    var initialFollowers = -1;
    var startedAt = Date.now();
    var joinedAt = 0;

    function step() {
      if (activeRunId !== id) return;
      var elapsed = Date.now() - startedAt;

      if (elapsed > 26000) {
        log('Timeout di halaman MAX • melewati tugas.');
        finish(false);
        return;
      }

      if (isLoginScreen()) {
        log('Akun MAX belum login! Buka tab MAX lalu login dulu.');
        finish(false);
        return;
      }

      var openWebBtn = findOpenInWebButton();
      if (openWebBtn && !openWebClicked) {
        openWebClicked = true;
        log('Membuka versi web MAX...');
        realClick(openWebBtn);
        pollTimer = setTimeout(step, 1800);
        return;
      }

      var joinedEl = findJoinedBadgeElement();
      var primaryJoin = findPrimaryJoinButton();
      var currentFollowers = parseFollowerCount();

      // Kondisi sukses: muncul "You joined" (seperti gambar #3), atau setelah klik Join tombol menghilang & follower bertambah
      var confirmedByText = !!joinedEl;
      var confirmedByChange = clickedJoin && !primaryJoin && (initialFollowers > 0 && currentFollowers > initialFollowers || (Date.now() - joinedAt > 2500));

      if (confirmedByText || confirmedByChange) {
        if (joinedEl) {
          try { joinedEl.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
        }
        log('Sudah bergabung! Menunggu frame stabil untuk screenshot...');
        // Jeda 1.4 detik agar animasi & teks "You joined" tampil bersih sebelum screenshot
        pollTimer = setTimeout(function () {
          if (activeRunId !== id) return;
          finish(true);
        }, 1400);
        return;
      }

      if (primaryJoin && !clickedJoin) {
        initialFollowers = currentFollowers;
        clickedJoin = true;
        joinedAt = Date.now();
        log('Menekan tombol Join saluran MAX...');
        realClick(primaryJoin);
        pollTimer = setTimeout(step, 1200);
        return;
      }

      pollTimer = setTimeout(step, 900);
    }

    pollTimer = setTimeout(step, 1100);
  };
})();
