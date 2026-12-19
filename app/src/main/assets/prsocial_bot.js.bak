(function () {
  if (window.__prMaxBotLoaded) return;
  window.__prMaxBotLoaded = true;

  var state = {
    running: false,
    sortBy: 'Bayaran tertinggi',
    phase: 'IDLE',
    filterAttempts: 0,
    maxFilterConfirmed: false,
    currentTaskKey: '',
    currentTaskUrl: '',
    hasProofReady: false,
    proofUploadTried: 0,
    channelOpenedAt: 0,
    uploadStartedAt: 0,
    loopTimer: null,
    consecutiveErrors: 0,
    skippedKeys: {},
    capturedUrlFromHook: '',
    lastDiagLog: 0
  };

  // Intercept window.open & clipboard writes to capture truncated MAX URLs if needed
  try {
    var origOpen = window.open;
    window.open = function (url) {
      var u = String(url || '').trim();
      if (state.running && /^https?:\/\/(web\.)?max\.ru\//i.test(u)) {
        state.capturedUrlFromHook = u;
        if (window.AndroidBridge && window.AndroidBridge.openSocialUrl) {
          window.AndroidBridge.openSocialUrl('max', u, 'join');
        }
        return null;
      }
      return origOpen ? origOpen.apply(this, arguments) : null;
    };
  } catch (e) {}

  try {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      var origWriteText = navigator.clipboard.writeText.bind(navigator.clipboard);
      navigator.clipboard.writeText = function (text) {
        var t = String(text || '').trim();
        if (/^https?:\/\/(web\.)?max\.ru\//i.test(t)) {
          state.capturedUrlFromHook = t;
        }
        return origWriteText(text);
      };
    }
  } catch (e) {}

  function log(msg) {
    try {
      if (window.AndroidBridge && window.AndroidBridge.logStatus) {
        window.AndroidBridge.logStatus(msg);
      }
    } catch (e) {}
  }

  function diagLog(msg) {
    if (Date.now() - state.lastDiagLog >= 3500) {
      state.lastDiagLog = Date.now();
      log(msg);
    }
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

  function isSemuaPlatformVisible() {
    var txt = String((document.body && document.body.innerText) || '').toLowerCase();
    return txt.indexOf('semua platform') !== -1;
  }

  function isBlueColor(str) {
    if (!str) return false;
    var s = String(str);
    var m;
    var rgbRe = /rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)/gi;
    while ((m = rgbRe.exec(s)) !== null) {
      var r = parseInt(m[1], 10);
      var g = parseInt(m[2], 10);
      var b = parseInt(m[3], 10);
      if (b >= 150 && (b - r) >= 65 && g >= 55 && g <= 215) return true;
    }
    var hexRe = /#([0-9a-f]{6})\b/gi;
    while ((m = hexRe.exec(s)) !== null) {
      var h = m[1];
      var hr = parseInt(h.slice(0, 2), 16);
      var hg = parseInt(h.slice(2, 4), 16);
      var hb = parseInt(h.slice(4, 6), 16);
      if (hb >= 150 && (hb - hr) >= 65 && hg >= 55 && hg <= 215) return true;
    }
    return false;
  }

  function hasBlueIcon(el) {
    var nodes = [el].concat(Array.prototype.slice.call(el.querySelectorAll('*'), 0, 32));
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      if (!n || n.nodeType !== 1) continue;
      var cs = window.getComputedStyle(n);
      var nr = n.getBoundingClientRect();
      var inlineStyle = n.getAttribute('style') || '';
      if (isBlueColor(cs.backgroundImage) || isBlueColor(inlineStyle)) return true;
      if (nr.width >= 14 && nr.height >= 14 && (isBlueColor(cs.backgroundColor) || isBlueColor(cs.borderColor))) return true;
      var tag = String(n.tagName || '').toLowerCase();
      if (tag === 'svg' || tag === 'path' || tag === 'circle' || tag === 'rect' || tag === 'stop' || tag === 'ellipse') {
        var f = (n.getAttribute('fill') || '') + ' ' +
                (n.getAttribute('stroke') || '') + ' ' +
                (n.getAttribute('stop-color') || '') + ' ' +
                (cs.fill || '') + ' ' + (cs.stroke || '') + ' ' + (cs.stopColor || '');
        if (isBlueColor(f)) return true;
      }
    }
    return false;
  }

  function findSemuaTileRect() {
    var els = document.querySelectorAll('button, a, [role="tab"], [role="button"], div');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (!isVisible(el)) continue;
      var r = el.getBoundingClientRect();
      if (r.top < 0 || r.top > window.innerHeight * 0.42) continue;
      if (r.width < 40 || r.width > 160 || r.height < 40 || r.height > 140) continue;
      var tl = norm(el).toLowerCase();
      if (tl === 'semua' || tl === 'all') return r;
    }
    return null;
  }

  function isInsideSummaryHeader(el) {
    var cur = el;
    for (var d = 0; d < 4 && cur; d++) {
      var t = norm(cur).toLowerCase();
      if (t.length < 140 && (t.indexOf('semua platform') !== -1 || t.indexOf('tugas di ') !== -1)) {
        return true;
      }
      cur = cur.parentElement;
    }
    return false;
  }

  function getActiveModal() {
    var dialogs = document.querySelectorAll('[role="dialog"], [aria-modal="true"], .modal, .sheet');
    for (var i = dialogs.length - 1; i >= 0; i--) {
      var d = dialogs[i];
      if (!isVisible(d)) continue;
      var dt = norm(d).toLowerCase();
      if (dt.length >= 20 && dt.indexOf('semua platform') === -1) return d;
    }
    // Fallback ketat: hanya overlay fixed/tinggi-zIndex dengan frasa khusus detail tugas
    var all = document.querySelectorAll('div, section, aside');
    for (var j = all.length - 1; j >= 0; j--) {
      var el = all[j];
      if (!isVisible(el)) continue;
      var cs = window.getComputedStyle(el);
      var z = parseInt(cs.zIndex || '0', 10);
      if (cs.position !== 'fixed' && !(z >= 20 && cs.position === 'absolute')) continue;
      var r = el.getBoundingClientRect();
      if (r.width < window.innerWidth * 0.72 || r.height < window.innerHeight * 0.25) continue;
      var t = norm(el).toLowerCase();
      if (t.length < 30 || t.length > 2600) continue;
      if (t.indexOf('semua platform') !== -1) continue;
      if (/buka saluran dan bergabung|tangkapan layar terkirim|tambah tangkapan layar|batalkan tugas|tautan tidak berfungsi|sedang dikerjakan/.test(t)) {
        return el;
      }
    }
    return null;
  }

  function findButtonByRegex(root, re) {
    var scope = root || document;
    var els = scope.querySelectorAll('button, a, [role="button"]');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (!isVisible(el) || el.disabled) continue;
      if (re.test(norm(el))) return el;
    }
    return null;
  }

  function findMaxFilterTile() {
    var semuaRect = findSemuaTileRect();
    var candidates = document.querySelectorAll('button, a, [role="tab"], [role="button"], div');
    var best = null;
    var bestScore = -1;
    var bestArea = Infinity;

    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (!isVisible(el)) continue;
      var r = el.getBoundingClientRect();
      if (r.top < 0 || r.top > window.innerHeight * 0.45) continue;
      if (r.width < 40 || r.width > 155 || r.height < 40 || r.height > 140) continue;
      if (semuaRect && Math.abs(r.top - semuaRect.top) > 36) continue;
      if (isInsideSummaryHeader(el)) continue;

      var t = norm(el);
      var tl = t.toLowerCase();
      if (/^(semua|all)$/.test(tl) || tl.indexOf('+') === 0) continue;
      if (/bayaran|jenis|urutkan|platform|tugas|\$|instagram|beranda|dompet|lainnya/.test(tl)) continue;

      var meta = (
        tl + ' ' +
        (el.getAttribute('aria-label') || '') + ' ' +
        (el.getAttribute('title') || '') + ' ' +
        (el.getAttribute('data-network') || '') + ' ' +
        (el.getAttribute('data-platform') || '')
      ).toLowerCase();

      var img = el.querySelector('img');
      var imgMeta = img ? (
        (img.getAttribute('alt') || '') + ' ' +
        (img.getAttribute('src') || '') + ' ' +
        (img.getAttribute('data-src') || '')
      ).toLowerCase() : '';

      var score = 0;
      if (/\bmax\b|oneme/.test(meta) || /\bmax\b|oneme/.test(imgMeta)) {
        score = 100;
      } else if (hasBlueIcon(el)) {
        if (/^\d+$/.test(tl)) {
          score = 80;
        } else if (semuaRect && tl.length <= 8) {
          score = 60;
        }
      }

      if (score === 0) continue;
      var tag = String(el.tagName || '').toLowerCase();
      if (tag === 'button' || tag === 'a' || el.getAttribute('role') === 'button' || el.getAttribute('role') === 'tab') {
        score += 20;
      }
      var area = r.width * r.height;
      if (score > bestScore || (score === bestScore && area < bestArea)) {
        bestScore = score;
        bestArea = area;
        best = el;
      }
    }
    return best;
  }

  function isFilterTileActive(el) {
    if (!el) return false;
    if (isSemuaPlatformVisible()) return false;
    if (el.getAttribute('aria-pressed') === 'true' || el.getAttribute('aria-selected') === 'true') return true;
    var cls = String(el.className || '').toLowerCase();
    if (/\b(active|selected)\b/.test(cls)) return true;
    var cs = window.getComputedStyle(el);
    var m = (cs.backgroundColor || '').match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/);
    if (m) {
      var avg = (parseInt(m[1], 10) + parseInt(m[2], 10) + parseInt(m[3], 10)) / 3;
      if (avg > 120) return true;
    }
    return false;
  }

  function scrollTaskList() {
    try { window.scrollBy(0, 380); } catch (e) {}
    var best = null;
    var bestDiff = 50;
    var all = document.querySelectorAll('main, section, div');
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (!isVisible(el)) continue;
      var cs = window.getComputedStyle(el);
      if (cs.overflowY !== 'auto' && cs.overflowY !== 'scroll') continue;
      var diff = el.scrollHeight - el.clientHeight;
      if (diff > bestDiff && el.clientHeight >= window.innerHeight * 0.35) {
        bestDiff = diff;
        best = el;
      }
    }
    if (best) {
      try { best.scrollTop += 380; } catch (e) {}
    }
  }

  function extractMaxUrl(modal) {
    if (!modal) return '';
    var links = modal.querySelectorAll('a[href]');
    for (var i = 0; i < links.length; i++) {
      var href = String(links[i].getAttribute('href') || links[i].href || '').trim();
      if (/^https?:\/\/(web\.)?max\.ru\//i.test(href)) return href;
    }
    var nodes = modal.querySelectorAll('[data-url], [data-href], [data-link], [title]');
    for (var j = 0; j < nodes.length; j++) {
      var vals = [
        nodes[j].getAttribute('data-url'),
        nodes[j].getAttribute('data-href'),
        nodes[j].getAttribute('data-link'),
        nodes[j].getAttribute('title')
      ];
      for (var v = 0; v < vals.length; v++) {
        var s = String(vals[v] || '').trim();
        if (/^https?:\/\/(web\.)?max\.ru\//i.test(s)) return s;
      }
    }
    var txt = modal.innerText || modal.textContent || '';
    var m = txt.match(/https?:\/\/(?:web\.)?max\.ru\/[A-Za-z0-9_.\-\/]+/i);
    if (m && m[0] && m[0].indexOf('...') === -1) return m[0];
    return '';
  }

  function clickCopyOrArrowToGetUrl(modal) {
    if (!modal) return false;
    var els = modal.querySelectorAll('a, button, [role="button"]');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (!isVisible(el)) continue;
      var t = norm(el).toLowerCase();
      var aria = String(el.getAttribute('aria-label') || el.getAttribute('title') || '').toLowerCase();
      if (t.indexOf('max.ru') !== -1 || aria.indexOf('salin') !== -1 || aria.indexOf('copy') !== -1 || aria.indexOf('buka') !== -1 || aria.indexOf('open') !== -1) {
        if (/batalkan|tautan tidak berfungsi|tangkapan layar|tutup/.test(t)) continue;
        realClick(el);
        return true;
      }
    }
    return false;
  }

  function findTaskCardToOpen() {
    var items = document.querySelectorAll('button, a, [role="button"], article, div');
    var best = null;
    var bestScore = -1;
    var bestHeight = Infinity;

    for (var i = 0; i < items.length; i++) {
      var el = items[i];
      if (!isVisible(el)) continue;
      var r = el.getBoundingClientRect();
      if (r.top < 45 || r.height < 48 || r.height > 260 || r.width < window.innerWidth * 0.65) continue;

      var t = norm(el);
      var tl = t.toLowerCase();
      if (/semua platform|tugas instagram dijeda|sedang ditinjau|ditolak|dibayar|selesai|tangkapan layar terkirim|tugas saya|bayaran ter|urutkan/.test(tl)) continue;
      if (el.querySelectorAll('button, a').length > 6) continue;

      var priceMatch = t.match(/\$\s*(\d+(?:[.,]\d+)?)/);
      var price = priceMatch ? parseFloat(priceMatch[1].replace(',', '.')) : 0;

      var matchesExplicitMax = /gabung di max|join.*max|\bmax\b/.test(tl);
      var matchesFilteredMax = state.maxFilterConfirmed && price > 0 && /gabung|join|ikuti|saluran|channel|subscribe/.test(tl);
      if (!matchesExplicitMax && !matchesFilteredMax) continue;

      var key = tl.slice(0, 80);
      if (state.skippedKeys[key]) continue;

      var score = (state.sortBy === 'Bayaran tertinggi') ? price : (1000 - i);
      if (score > bestScore || (score === bestScore && r.height < bestHeight)) {
        bestScore = score;
        bestHeight = r.height;
        best = { el: el, key: key, price: price };
      }
    }
    return best;
  }

  function base64ToFile(b64, filename) {
    var bin = atob(b64);
    var len = bin.length;
    var arr = new Uint8Array(len);
    for (var i = 0; i < len; i++) arr[i] = bin.charCodeAt(i);
    var blob = new Blob([arr], { type: 'image/jpeg' });
    return new File([blob], filename || 'max_proof.jpg', { type: 'image/jpeg', lastModified: Date.now() });
  }

  function injectProofIntoFileInput(modal) {
    var b64 = '';
    var fname = 'max_proof.jpg';
    try {
      if (window.AndroidBridge && window.AndroidBridge.getProofBase64) b64 = window.AndroidBridge.getProofBase64() || '';
      if (window.AndroidBridge && window.AndroidBridge.getProofFilename) fname = window.AndroidBridge.getProofFilename() || fname;
    } catch (e) {}
    if (!b64) return 'NO_BASE64';

    var inputs = modal ? Array.prototype.slice.call(modal.querySelectorAll('input[type="file"]')) : [];
    if (inputs.length === 0) inputs = Array.prototype.slice.call(document.querySelectorAll('input[type="file"]'));
    if (inputs.length === 0) return 'NO_INPUT';

    try {
      var target = inputs[inputs.length - 1];
      var file = base64ToFile(b64, fname);
      var dt = new DataTransfer();
      dt.items.add(file);
      var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'files');
      if (setter && setter.set) setter.set.call(target, dt.files);
      else target.files = dt.files;
      target.dispatchEvent(new Event('input', { bubbles: true }));
      target.dispatchEvent(new Event('change', { bubbles: true }));
      return 'INJECTED';
    } catch (e) {
      return 'ERR:' + String(e && e.message ? e.message : e);
    }
  }

  function closeModal(modal) {
    if (!modal) return;
    var btns = modal.querySelectorAll('button, [role="button"]');
    for (var i = 0; i < btns.length; i++) {
      var b = btns[i];
      if (!isVisible(b)) continue;
      var t = norm(b);
      var aria = String(b.getAttribute('aria-label') || b.getAttribute('title') || '').toLowerCase();
      if (t === '×' || t === 'x' || t === '✕' || /tutup|close/.test(aria)) {
        realClick(b);
        return;
      }
    }
  }

  function resetTaskState() {
    state.currentTaskKey = '';
    state.currentTaskUrl = '';
    state.hasProofReady = false;
    state.proofUploadTried = 0;
    state.channelOpenedAt = 0;
    state.uploadStartedAt = 0;
    state.capturedUrlFromHook = '';
  }

  function tick() {
    if (!state.running) return;
    try {
      var modal = getActiveModal();

      if (modal) {
        var mtl = norm(modal).toLowerCase();

        if (/tangkapan layar terkirim|sedang ditinjau|under review|screenshot sent/.test(mtl)) {
          if (state.phase !== 'DONE_MODAL') {
            state.phase = 'DONE_MODAL';
            log('Tangkapan layar MAX terkirim • sedang ditinjau!');
            if (window.AndroidBridge && window.AndroidBridge.incrementCompleted) window.AndroidBridge.incrementCompleted();
            if (window.AndroidBridge && window.AndroidBridge.clearProofFile) window.AndroidBridge.clearProofFile();
            state.consecutiveErrors = 0;
            resetTaskState();
            scheduleNext(1800);
            return;
          }
          var nextBtn = findButtonByRegex(modal, /tugas berikutnya|next task/i);
          if (nextBtn) {
            log('Lanjut ke tugas MAX berikutnya...');
            state.phase = 'PICK_TASK';
            realClick(nextBtn);
            scheduleNext(2000);
            return;
          }
          closeModal(modal);
          state.phase = 'PICK_TASK';
          scheduleNext(1600);
          return;
        }

        if (state.hasProofReady) {
          var confirmSendBtn = findButtonByRegex(modal, /^(kirim|kirim tangkapan layar|kirim bukti|unggah|submit|send|konfirmasi)$/i);
          if (confirmSendBtn && state.proofUploadTried > 0) {
            log('Menekan tombol Kirim bukti...');
            realClick(confirmSendBtn);
            state.phase = 'WAIT_REVIEW';
            scheduleNext(2500);
            return;
          }
          if (state.proofUploadTried < 2) {
            state.proofUploadTried++;
            log('Memasukkan tangkapan layar bukti ke PR.SOCIAL...');
            var inj = injectProofIntoFileInput(modal);
            if (inj === 'INJECTED') {
              state.uploadStartedAt = Date.now();
              state.phase = 'WAIT_REVIEW';
              log('Bukti berhasil disematkan • menunggu unggahan...');
              scheduleNext(2600);
              return;
            }
            var addBtn = findButtonByRegex(modal, /tambah tangkapan layar|add screenshot|unggah tangkapan layar/i);
            if (addBtn) {
              var br = addBtn.getBoundingClientRect();
              var xr = (br.left + br.width / 2) / window.innerWidth;
              var yr = (br.top + br.height / 2) / window.innerHeight;
              state.uploadStartedAt = Date.now();
              state.phase = 'WAIT_REVIEW';
              if (window.AndroidBridge && window.AndroidBridge.nativeTapPr) window.AndroidBridge.nativeTapPr(xr, yr);
              else realClick(addBtn);
              scheduleNext(3000);
              return;
            }
          }
          if (state.uploadStartedAt > 0 && Date.now() - state.uploadStartedAt > 18000) {
            log('Unggah bukti terlalu lama • melewati tugas ini.');
            if (window.AndroidBridge && window.AndroidBridge.clearProofFile) window.AndroidBridge.clearProofFile();
            if (state.currentTaskKey) state.skippedKeys[state.currentTaskKey] = true;
            resetTaskState();
            closeModal(modal);
            scheduleNext(1500);
            return;
          }
          diagLog('Menunggu tombol kirim/input file di modal...');
          scheduleNext(1500);
          return;
        }

        if (state.phase === 'WAITING_MAX') {
          if (Date.now() - state.channelOpenedAt > 42000) {
            log('Waktu tunggu saluran MAX habis • lanjut tugas lain.');
            state.phase = 'PICK_TASK';
            if (state.currentTaskKey) state.skippedKeys[state.currentTaskKey] = true;
            resetTaskState();
            closeModal(modal);
            scheduleNext(1500);
            return;
          }
          scheduleNext(1500);
          return;
        }

        var startBtn = findButtonByRegex(modal, /^(mulai|mulai tugas|kerjakan|ambil tugas|start|start task)$/i);
        if (startBtn && !/sedang dikerjakan|in progress/.test(mtl)) {
          log('Memulai tugas MAX...');
          realClick(startBtn);
          scheduleNext(1800);
          return;
        }

        if (/sedang dikerjakan|buka saluran dan bergabung|in progress/.test(mtl)) {
          var maxUrl = state.capturedUrlFromHook || extractMaxUrl(modal);
          if (maxUrl) {
            state.currentTaskUrl = maxUrl;
            state.capturedUrlFromHook = '';
            state.phase = 'WAITING_MAX';
            state.channelOpenedAt = Date.now();
            log('Membuka link MAX: ' + maxUrl);
            if (window.AndroidBridge && window.AndroidBridge.openSocialUrl) window.AndroidBridge.openSocialUrl('max', maxUrl, 'join');
            scheduleNext(2000);
            return;
          }
          if (state.channelOpenedAt === 0) {
            state.channelOpenedAt = Date.now();
            log('Mencari URL saluran MAX...');
            clickCopyOrArrowToGetUrl(modal);
            scheduleNext(1200);
            return;
          }
          if (Date.now() - state.channelOpenedAt > 5000) {
            log('URL max.ru tidak ditemukan • melewati tugas.');
            if (state.currentTaskKey) state.skippedKeys[state.currentTaskKey] = true;
            resetTaskState();
            closeModal(modal);
            scheduleNext(1500);
            return;
          }
          scheduleNext(900);
          return;
        }

        diagLog('Modal terbuka • menunggu tombol Mulai/detail...');
        scheduleNext(1200);
        return;
      }

      // ===== 2. DAFTAR TUGAS =====
      var maxTile = findMaxFilterTile();
      var semuaVisible = isSemuaPlatformVisible();

      if (maxTile && semuaVisible && state.filterAttempts < 3) {
        state.filterAttempts++;
        state.maxFilterConfirmed = true;
        log('Klik filter logo MAX (' + state.filterAttempts + '/3)...');
        realClick(maxTile);
        scheduleNext(1800);
        return;
      }

      if (maxTile && !semuaVisible && state.filterAttempts === 0) {
        if (!isFilterTileActive(maxTile)) {
          state.filterAttempts++;
          state.maxFilterConfirmed = true;
          log('Klik filter logo MAX (1/3)...');
          realClick(maxTile);
          scheduleNext(1800);
          return;
        }
        state.maxFilterConfirmed = true;
      }

      if (!semuaVisible && state.filterAttempts > 0) {
        state.maxFilterConfirmed = true;
      }

      if (!maxTile && semuaVisible) {
        diagLog('Filter logo MAX tidak ketemu • cek kartu tugas langsung...');
      }

      var card = findTaskCardToOpen();
      if (!card) {
        state.consecutiveErrors++;
        if (state.consecutiveErrors >= 8) {
          log('Tidak ada tugas MAX tersisa saat ini. Berhenti otomatis.');
          if (window.AndroidBridge && window.AndroidBridge.stopBotWithError) {
            window.AndroidBridge.stopBotWithError('Tidak ada tugas MAX tersedia.');
          }
          return;
        }
        log('Mencari tugas MAX... (' + state.consecutiveErrors + '/8)');
        scrollTaskList();
        scheduleNext(2000);
        return;
      }

      state.consecutiveErrors = 0;
      state.currentTaskKey = card.key;
      state.phase = 'PICK_TASK';
      log('Membuka tugas MAX' + (card.price > 0 ? ' ($' + card.price + ')' : '') + '...');
      realClick(card.el);
      scheduleNext(1800);
    } catch (e) {
      log('PR JS error: ' + String(e && e.message ? e.message : e));
      scheduleNext(2000);
    }
  }

  function scheduleNext(ms) {
    if (state.loopTimer) clearTimeout(state.loopTimer);
    if (!state.running) return;
    state.loopTimer = setTimeout(tick, ms);
  }

  window.setBotConfig = function (cfg) {
    if (cfg && cfg.sortBy) state.sortBy = cfg.sortBy;
  };

  window.setBotState = function (active) {
    state.running = !!active;
    if (state.loopTimer) {
      clearTimeout(state.loopTimer);
      state.loopTimer = null;
    }
    if (state.running) {
      state.filterAttempts = 0;
      state.maxFilterConfirmed = false;
      state.consecutiveErrors = 0;
      state.lastDiagLog = 0;
      if (state.phase === 'IDLE') state.phase = 'FILTER';
      log('Engine PR MAX v1.2.1 aktif • memeriksa halaman...');
      scheduleNext(600);
    } else {
      state.phase = 'IDLE';
    }
  };

  window.onSocialFinished = function (success, hasProof) {
    if (!state.running) return;
    if (success && hasProof) {
      state.hasProofReady = true;
      state.proofUploadTried = 0;
      state.uploadStartedAt = 0;
      state.phase = 'UPLOAD_PROOF';
      log('Kembali ke PR.SOCIAL • siap unggah tangkapan layar...');
      scheduleNext(900);
    } else {
      log('Saluran MAX gagal/dilewati • lanjut tugas berikutnya.');
      if (state.currentTaskKey) state.skippedKeys[state.currentTaskKey] = true;
      resetTaskState();
      state.phase = 'PICK_TASK';
      scheduleNext(1500);
    }
  };
})();
