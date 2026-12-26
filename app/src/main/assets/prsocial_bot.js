(function() {
  if (window.__prsocialIgBotLoaded) return;
  window.__prsocialIgBotLoaded = true;

  let enabled = false;
  let config = { platform: "Instagram", taskType: "Follow", sortBy: "Bayaran tertinggi" };
  let busy = false;
  let lastTaskKey = "";
  let sameTaskAttempts = 0;

  function log(msg) {
    try { if (window.AndroidBridge && AndroidBridge.logStatus) AndroidBridge.logStatus(msg); } catch (_) {}
  }

  function textOf(el) {
    return (el && (el.innerText || el.textContent) || "").replace(/\s+/g, " ").trim();
  }

  function findIgUrlInModalOrPage() {
    const anchors = Array.from(document.querySelectorAll("a[href]"));
    for (const a of anchors) {
      const href = (a.getAttribute("href") || "").trim();
      if (/instagram\.com\/[^/?#]+/i.test(href) && !/pr\.social/i.test(href)) {
        return href;
      }
    }
    return "";
  }

  function clickButtonByText(patterns) {
    const nodes = Array.from(document.querySelectorAll("button, a, [role='button']"));
    for (const el of nodes) {
      const r = el.getBoundingClientRect();
      if (r.width <= 0 || r.height <= 0) continue;
      const t = textOf(el).toLowerCase();
      if (patterns.some(p => p.test(t))) {
        el.click();
        return true;
      }
    }
    return false;
  }

  function handleActiveTaskModal() {
    const body = (document.body && document.body.innerText || "").toLowerCase();
    if (/masih memiliki tugas lain|sedang dikerjakan/.test(body)) {
      log("Tugas aktif terdeteksi, membuka tugas tersebut...");
      clickButtonByText([/buka tugas tersebut/, /lanjutkan/, /periksa/]);
      return true;
    }
    return false;
  }

  function handleSlotFull() {
    const body = (document.body && document.body.innerText || "").toLowerCase();
    if (/semua slot sudah terisi|sisa slot:\s*0|slot penuh/.test(body)) {
      log("Slot penuh -> Tugas berikutnya");
      clickButtonByText([/tugas berikutnya/, /cari tugas serupa/, /berikutnya/]);
      return true;
    }
    return false;
  }

  function step() {
    if (!enabled || busy) return;
    if (!/\/tasks/i.test(location.pathname)) return;

    if (handleActiveTaskModal()) return;
    if (handleSlotFull()) return;

    const igUrl = findIgUrlInModalOrPage();
    if (igUrl) {
      const key = igUrl.split("?")[0];
      if (key === lastTaskKey) {
        sameTaskAttempts++;
      } else {
        lastTaskKey = key;
        sameTaskAttempts = 1;
      }
      if (sameTaskAttempts > 3) {
        log("Tugas IG berulang, mencari tugas berikutnya...");
        clickButtonByText([/tugas berikutnya/, /cari tugas serupa/, /lewati/]);
        sameTaskAttempts = 0;
        return;
      }
      busy = true;
      log("Membuka link IG: " + key);
      try {
        if (window.AndroidBridge && AndroidBridge.openSocialUrl) {
          AndroidBridge.openSocialUrl("instagram", igUrl, (config.taskType || "follow").toLowerCase());
        }
      } catch (_) {
        busy = false;
      }
      return;
    }

    // Jika belum ada link terbuka, coba klik Mulai / Ambil tugas
    clickButtonByText([/^mulai$/, /ambil tugas/, /mulai tugas/]);
  }

  window.setBotConfig = function(cfg) {
    if (cfg && typeof cfg === "object") config = Object.assign(config, cfg);
  };

  window.setBotState = function(state) {
    enabled = !!state;
    if (enabled) {
      log("Bot IG aktif, mencari tugas...");
      step();
    }
  };

  window.onSocialFinished = function(success) {
    busy = false;
    setTimeout(() => {
      if (!enabled) return;
      if (success) {
        const clicked = clickButtonByText([/periksa follow saya/, /periksa tugas/, /periksa/, /verifikasi/]);
        if (clicked) {
          log("Klik 'Periksa'...");
          setTimeout(() => {
            clickButtonByText([/cari tugas serupa/, /tugas berikutnya/]);
            step();
          }, 2200);
          return;
        }
      }
      clickButtonByText([/cari tugas serupa/, /tugas berikutnya/, /lewati/]);
      setTimeout(step, 1200);
    }, 900);
  };

  window.forceSkipOrCancelActiveTask = function() {
    busy = false;
    if (!clickButtonByText([/batalkan/, /batal/, /lewati/, /tugas berikutnya/])) {
      location.reload();
    }
  };

  setInterval(step, 2600);
})();
