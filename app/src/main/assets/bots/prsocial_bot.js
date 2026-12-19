(function () {
  if (window.__NEXIE_PR__) return;

  const FILTER_KEYWORDS = {
    IG: {
      follow: ["follow", "ikuti", "subscribe", "подпис"],
      like: ["like", "suka", "лайк"],
      all: []
    },
    MAX: {
      bergabung: ["bergabung", "gabung", "join", "вступ", "канал", "channel", "grup"],
      reaksi: ["reaksi", "react", "like", "реакц"],
      all: []
    },
    X: {
      follow: ["follow", "ikuti", "subscribe", "подпис"],
      repost: ["repost", "retweet", "репост"],
      like: ["like", "suka", "лайк"],
      all: []
    }
  };

  const PLATFORM_MARKERS = {
    IG: ["instagram", "ig"],
    MAX: ["max.ru", "web.max", "max"],
    X: ["x.com", "twitter", "tweet"]
  };

  const EMPTY_TEXTS = [
    "tidak ada tugas",
    "0 tugas",
    "no tasks",
    "no available tasks",
    "заданий нет",
    "нет доступных заданий",
    "empty"
  ];

  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const norm = (s) => (s || "").toLowerCase().replace(/\s+/g, " ").trim();

  function log(msg) {
    window.AndroidBridge && window.AndroidBridge.log("PR", msg);
  }

  function clickTabForPlatform(platform) {
    const markers = PLATFORM_MARKERS[platform] || [];
    const btns = Array.from(document.querySelectorAll("button, a, [role='tab']"));
    const hit = btns.find((el) => {
      const t = norm(el.innerText || el.getAttribute("aria-label") || el.getAttribute("href"));
      return markers.some((m) => t === m || t.includes(`/${m}`) || t.includes(` ${m}`));
    });
    if (hit) {
      hit.click();
      return true;
    }
    return false;
  }

  function applyFilterUI(platform, filter) {
    const kws = (FILTER_KEYWORDS[platform] && FILTER_KEYWORDS[platform][filter]) || [];
    if (kws.length === 0) return;

    const controls = Array.from(document.querySelectorAll("button, a, label, option, [role='button']"));
    const hit = controls.find((el) => {
      if (el.closest("article, [data-task-id], .task-card, .task-item")) return false;
      const t = norm(el.innerText || el.textContent);
      return t.length > 0 && t.length < 36 && kws.some((k) => t.includes(k));
    });
    if (hit) {
      hit.click();
      log(`Filter UI ${platform} -> ${filter}`);
    }
  }

  function collectTaskCards(platform, filter) {
    const kws = (FILTER_KEYWORDS[platform] && FILTER_KEYWORDS[platform][filter]) || [];
    const pMarkers = PLATFORM_MARKERS[platform] || [];

    const cards = Array.from(
      document.querySelectorAll("article, [data-task-id], .task-card, .task-item, tr, main section > div")
    );

    const matched = [];
    const seen = new Set();

    for (const card of cards) {
      const text = norm(card.innerText);
      if (!text || text.length < 6) continue;

      const linkEl = card.querySelector("a[href^='http']");
      const href = linkEl ? linkEl.href : "";
      const isPlatformMatch =
        pMarkers.some((m) => text.includes(m)) ||
        pMarkers.some((m) => norm(href).includes(m));
      if (!isPlatformMatch) continue;

      const isFilterMatch = kws.length === 0 || kws.some((k) => text.includes(k));
      if (!isFilterMatch) continue;

      const id = card.getAttribute("data-task-id") || href || text.slice(0, 48);
      if (seen.has(id)) continue;
      seen.add(id);

      matched.push({ el: card, id, href, text });
    }
    return matched;
  }

  function hasEmptyNotice() {
    const bodyText = norm(document.body ? document.body.innerText : "");
    return EMPTY_TEXTS.some((phrase) => bodyText.includes(phrase));
  }

  function dataUrlToFile(base64, filename) {
    const bin = atob(base64);
    const arr = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
    return new File([arr], filename, { type: "image/jpeg" });
  }

  window.__NEXIE_PR__ = {
    activeTaskCard: null,

    async scan(platform, filter) {
      try {
        clickTabForPlatform(platform);
        await sleep(900);
        applyFilterUI(platform, filter);
        await sleep(900);

        const tasks = collectTaskCards(platform, filter);
        const count = tasks.length;

        if (count === 0) {
          if (hasEmptyNotice()) log(`${platform} (${filter}): daftar tugas kosong`);
          window.AndroidBridge.onTaskListScanned(platform, 0, filter);
          return;
        }

        window.AndroidBridge.onTaskListScanned(platform, count, filter);

        const chosen = tasks[0];
        this.activeTaskCard = chosen;

        // Klik tombol mulai / kerjakan di kartu tugas bila tersedia
        const startBtn = Array.from(chosen.el.querySelectorAll("button, a")).find((b) => {
          const t = norm(b.innerText);
          return ["kerjakan", "mulai", "start", "open", "buka", "execute", "выполн"].some((w) => t.includes(w));
        });

        let targetUrl = chosen.href;
        if (startBtn && startBtn.tagName === "A" && startBtn.href && !startBtn.href.includes("pr.social")) {
          targetUrl = startBtn.href;
        } else if (startBtn) {
          startBtn.click();
          await sleep(600);
        }

        if (!targetUrl) {
          window.AndroidBridge.onRotateRequest(platform, "url tugas tidak ditemukan");
          return;
        }

        window.AndroidBridge.onOpenTargetTask(platform, chosen.id, targetUrl, filter);
      } catch (err) {
        log(`Error scan: ${err.message}`);
        window.AndroidBridge.onRotateRequest(platform, "error scan");
      }
    },

    async verify(platform, taskId, base64Proof) {
      try {
        const card = this.activeTaskCard ? this.activeTaskCard.el : document;

        // Upload bukti screenshot untuk MAX bila ada input file
        if (base64Proof && base64Proof.length > 100) {
          const fileInput = card.querySelector("input[type='file']") || document.querySelector("input[type='file']");
          if (fileInput) {
            const dt = new DataTransfer();
            dt.items.add(dataUrlToFile(base64Proof, `max_proof_${Date.now()}.jpg`));
            fileInput.files = dt.files;
            fileInput.dispatchEvent(new Event("change", { bubbles: true }));
            await sleep(800);
          }
        }

        const verifyBtn = Array.from(card.querySelectorAll("button, a")).find((b) => {
          const t = norm(b.innerText);
          return ["verifikasi", "cek", "check", "verify", "done", "selesai", "confirm", "провер"].some((w) => t.includes(w));
        });

        if (!verifyBtn) {
          window.AndroidBridge.onTaskVerified(platform, taskId, false, "tombol verifikasi tidak ada");
          return;
        }

        verifyBtn.click();
        await sleep(1600);
        this.activeTaskCard = null;
        window.AndroidBridge.onTaskVerified(platform, taskId, true, "verified");
      } catch (err) {
        window.AndroidBridge.onTaskVerified(platform, taskId, false, err.message);
      }
    }
  };
})();
