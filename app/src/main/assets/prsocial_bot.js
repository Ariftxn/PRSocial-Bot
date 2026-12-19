(function () {
  if (window.__prMaxBotLoaded) return;
  window.__prMaxBotLoaded = true;

  var state = {
    running: false,
    sortBy: 'Bayaran tertinggi',
    phase: 'IDLE', // IDLE | FILTER | PICK_TASK | WAITING_MAX | UPLOAD_PROOF | WAIT_REVIEW | NEXT
    filterClickedOnce: false,
    currentTaskKey: '',
    currentTaskUrl: '',
    hasProofReady: false,
    proofUploadTried: 0,
    channelOpenedAt: 0,
    uploadStartedAt: 0,
    loopTimer: null,
    consecutiveErrors: 0,
    skippedKeys: {},
    capturedUrlFromHook: ''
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

  function getActiveModal() {
    var dialogs = document.querySelectorAll('[role="dialog"], [aria-modal="true"], .modal, .sheet');
    for (var i = dialogs.length - 1; i >= 0; i--) {
      if (isVisible(dialogs[i])) return dialogs[i];
    }
    // Fallback: container showing MAX task detail headings
    var all = document.querySelectorAll('div, section');
    for (var j = all.length - 1; j >= 0; j--) {
      var el = all[j];
      if (!isVisible(el)) continue;
      var t = norm(el);
      if (t.length < 40 || t.length > 2600) continue;
      if (/gabung di max|sedang dikerjakan|sedang ditinjau|tangkapan layar terkirim|tambah tangkapan layar/i.test(t)) {
        var r = el.getBoundingClientRect();
        if (r.width >= window.innerWidth * 0.72 && r.height >= window.innerHeight * 0.35) {
          return el;
        }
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
      var t = norm(el);
      if (re.test(t)) return el;
    }
    return null;
  }

  function findMaxFilterTile() {
    var candidates = document.querySelectorAll('button, a, [role="tab"], [role="button"]');
    var semuaEl = null;

    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (!isVisible(el)) continue;
      var r = el.getBoundingClientRect();
      if (r.top > window.innerHeight * 0.45) continue; // Filter strip ada di bagian atas halaman
      var label = (
        norm(el) + ' ' +
        (el.getAttribute('aria-label') || '') + ' ' +
        (el.getAttribute('title') || '') + ' ' +
        (el.getAttribute('data-network') || '')
      ).toLowerCase();

      if (/\bsemua\b|^all$/.test(norm(el).toLowerCase()) && r.width < 160 && r.height < 130) {
        semuaEl = el;
      }

      var img = el.querySelector('img');
      var imgMeta = img ? ((img.getAttribute('alt') || '') + ' ' + (img.getAttribute('src') || '')).toLowerCase() : '';
      if (/\bmax\b/.test(label) || /\bmax\b/.test(imgMeta)) {
        if (r.width >= 36 && r.width <= 160 && r.height >= 36 && r.height <= 140) {
          return el;
        }
      }
    }

    // Fallback berbasis posisi & warna ikon biru di sebelah kanan tombol "Semua" (sesuai screenshot #5)
    if (semuaEl && semuaEl.parentElement) {
      var sibs = Array.prototype.slice.call(semuaEl.parentElement.querySelectorAll('button, a, [role="tab"], [role="button"]'));
      for (var k = 0; k < sibs.length; k++) {
        var s = sibs[k];
        if (s === semuaEl || !isVisible(s)) continue;
        var html = (s.innerHTML || '').toLowerCase();
        var cs = window.getComputedStyle(s);
        var hasBlue = /(0,\s*119,\s*255|33,\s*150,\s*243|13,\s*110,\s*253|0,\s*136,\s*255|0077ff|0088ff|0d6efd|2196f3|168aff|2688eb)/i.test(html + ' ' + cs.backgroundColor + ' ' + cs.color);
        if (hasBlue) return s;
      }
    }
    return null;
  }

  function isFilterTileActive(el) {
    if (!el) return false;
    if (el.getAttribute('aria-pressed') === 'true' || el.getAttribute('aria-selected') === 'true') return true;
    var cls = String(el.className || '').toLowerCase();
    if (/\b(active|selected)\b/.test(cls)) return true;
    var cs = window.getComputedStyle(el);
    var bg = cs.backgroundColor || '';
    var m = bg.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/);
    if (m) {
      var avg = (parseInt(m[1], 10) + parseInt(m[2], 10) + parseInt(m[3], 10)) / 3;
      if (avg > 120) return true; // Tile aktif berwarna terang seperti di gambar #5
    }
    return false;
  }

  function extractMaxUrl(modal) {
    if (!modal) return '';
    // 1. Cek <a href> langsung
    var links = modal.querySelectorAll('a[href]');
    for (var i = 0; i < links.length; i++) {
      var href = String(links[i].getAttribute('href') || links[i].href || '').trim();
      if (/^https?:\/\/(web\.)?max\.ru\//i.test(href)) return href;
    }
    // 2. Cek atribut data-url / data-href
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
    // 3. Regex teks penuh (bila tidak terpotong "...")
    var txt = modal.innerText || modal.textContent || '';
    var m = txt.match(/https?:\/\/(?:web\.)?max\.ru\/[A-Za-z0-9_.\-\/]+/i);
    if (m && m[0] && m[0].indexOf('...') === -1) return m[0];
    return '';
  }

  function clickCopyOrArrowToGetUrl(modal) {
    if (!modal) return false;
    var els = modal.querySelectorAll('a, button, [role="button"]');
    // Prioritaskan tombol/kotak berisi "max.ru" (panah ↗) atau tombol copy di sebelahnya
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

    for (var i = 0; i < items.length; i++) {
      var el = items[i];
      if (!isVisible(el)) continue;
      var r = el.getBoundingClientRect();
      if (r.top < 110 || r.height < 48 || r.height > 260 || r.width < window.innerWidth * 0.65) continue;

      var t = norm(el);
      var tl = t.toLowerCase();
      if (!/gabung di max|join.*max|\bmax\b/i.test(tl)) continue;
      if (/sedang ditinjau|ditolak|dibayar|selesai|tangkapan layar terkirim/.test(tl)) continue;

      var key = tl.slice(0, 80);
      if (state.skippedKeys[key]) continue;

      // Jangan pilih container besar yang membungkus banyak tugas sekaligus
      if (el.querySelectorAll('button, a').length > 6) continue;

      // Ekstrak bayaran ($0.0024) untuk urutan "Bayaran tertinggi"
      var priceMatch = t.match(/\$\s*(\d+(?:[.,]\d+)?)/);
      var price = priceMatch ? parseFloat(priceMatch[1].replace(',', '.')) : 0;
      var score = (state.sortBy === 'Bayaran tertinggi') ? price : (1000 - i);

      if (score > bestScore) {
        bestScore = score;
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
      if (window.AndroidBridge && window.AndroidBridge.getProofBase64) {
        b64 = window.AndroidBridge.getProofBase64() || '';
      }
      if (window.AndroidBridge && window.AndroidBridge.getProofFilename) {
        fname = window.AndroidBridge.getProofFilename() || fname;
      }
    } catch (e) {}

    if (!b64) return 'NO_BASE64';

    var inputs = [];
    if (modal) {
      inputs = Array.prototype.slice.call(modal.querySelectorAll('input[type="file"]'));
    }
    if (inputs.length === 0) {
      inputs = Array.prototype.slice.call(document.querySelectorAll('input[type="file"]'));
    }
    if (inputs.length === 0) return 'NO_INPUT';

    try {
      var target = inputs[inputs.length - 1];
      var file = base64ToFile(b64, fname);
      var dt = new DataTransfer();
      dt.items.add(file);

      var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'files');
      if (setter && setter.set) {
        setter.set.call(target, dt.files);
      } else {
        target.files = dt.files;
      }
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

      // ===== 1. SAAT MODAL TUGAS SUDAH TERBUKA =====
      if (modal) {
        var mt = norm(modal);
        var mtl = mt.toLowerCase();

        // 1A. Screenshot berhasil dikirim / sedang ditinjau (Gambar #5)
        if (/tangkapan layar terkirim|sedang ditinjau|under review|screenshot sent/.test(mtl)) {
          if (state.phase !== 'DONE_MODAL') {
            state.phase = 'DONE_MODAL';
            log('Tangkapan layar MAX terkirim • sedang ditinjau!');
            if (window.AndroidBridge && window.AndroidBridge.incrementCompleted) {
              window.AndroidBridge.incrementCompleted();
            }
            if (window.AndroidBridge && window.AndroidBridge.clearProofFile) {
              window.AndroidBridge.clearProofFile();
            }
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

        // 1B. Modal sudah siap mengunggah bukti (kembali dari MAX dengan screenshot)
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

            // Fallback: tekan tombol "Tambah tangkapan layar" lewat native touch agar onShowFileChooser terpicu
            var addBtn = findButtonByRegex(modal, /tambah tangkapan layar|add screenshot|unggah tangkapan layar/i);
            if (addBtn) {
              var br = addBtn.getBoundingClientRect();
              var xr = (br.left + br.width / 2) / window.innerWidth;
              var yr = (br.top + br.height / 2) / window.innerHeight;
              state.uploadStartedAt = Date.now();
              state.phase = 'WAIT_REVIEW';
              if (window.AndroidBridge && window.AndroidBridge.nativeTapPr) {
                window.AndroidBridge.nativeTapPr(xr, yr);
              } else {
                realClick(addBtn);
              }
              scheduleNext(3000);
              return;
            }
          }

          if (state.uploadStartedAt > 0 && Date.now() - state.uploadStartedAt > 18000) {
            log('Unggah bukti terlalu lama • melewati tugas ini.');
            if (window.AndroidBridge && window.AndroidBridge.clearProofFile) {
              window.AndroidBridge.clearProofFile();
            }
            if (state.currentTaskKey) state.skippedKeys[state.currentTaskKey] = true;
            resetTaskState();
            closeModal(modal);
            scheduleNext(1500);
            return;
          }

          scheduleNext(1500);
          return;
        }

        // 1C. Menunggu hasil dari tab MAX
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

        // 1D. Modal pratinjau tugas (belum "Sedang dikerjakan") -> tekan Mulai
        var startBtn = findButtonByRegex(modal, /^(mulai|mulai tugas|kerjakan|ambil tugas|start|start task)$/i);
        if (startBtn && !/sedang dikerjakan|in progress/.test(mtl)) {
          log('Memulai tugas MAX...');
          realClick(startBtn);
          scheduleNext(1800);
          return;
        }

        // 1E. Modal "Sedang dikerjakan" -> ambil link max.ru lalu buka di webMax
        if (/sedang dikerjakan|buka saluran dan bergabung|in progress/.test(mtl)) {
          var maxUrl = state.capturedUrlFromHook || extractMaxUrl(modal);
          if (maxUrl) {
            state.currentTaskUrl = maxUrl;
            state.capturedUrlFromHook = '';
            state.phase = 'WAITING_MAX';
            state.channelOpenedAt = Date.now();
            log('Membuka link MAX: ' + maxUrl);
            if (window.AndroidBridge && window.AndroidBridge.openSocialUrl) {
              window.AndroidBridge.openSocialUrl('max', maxUrl, 'join');
            }
            scheduleNext(2000);
            return;
          }

          // Coba klik tombol panah ↗ / salin untuk memicu window.open atau clipboard hook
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

        scheduleNext(1200);
        return;
      }

      // ===== 2. DAFTAR TUGAS (TIDAK ADA MODAL TERBUKA) =====
      // Pilih filter MAX terlebih dahulu
      var maxTile = findMaxFilterTile();
      if (maxTile && (!isFilterTileActive(maxTile) || !state.filterClickedOnce)) {
        state.filterClickedOnce = true;
        log('Memilih filter tugas MAX...');
        realClick(maxTile);
        scheduleNext(1600);
        return;
      }

      var card = findTaskCardToOpen();
      if (!card) {
        state.consecutiveErrors++;
        if (state.consecutiveErrors >= 5) {
          log('Tidak ada tugas MAX tersisa saat ini. Berhenti otomatis.');
          if (window.AndroidBridge && window.AndroidBridge.stopBotWithError) {
            window.AndroidBridge.stopBotWithError('Tidak ada tugas MAX tersedia.');
          }
          return;
        }
        log('Mencari tugas MAX... (' + state.consecutiveErrors + '/5)');
        window.scrollBy(0, 320);
        scheduleNext(2200);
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
      state.filterClickedOnce = false;
      state.consecutiveErrors = 0;
      if (state.phase === 'IDLE') state.phase = 'FILTER';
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
