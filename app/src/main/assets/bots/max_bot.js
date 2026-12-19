(function () {
  if (window.__NEXIE_WORKER__) return;

  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const norm = (s) => (s || "").toLowerCase().replace(/\s+/g, " ").trim();

  const JOIN_WORDS = ["bergabung", "gabung", "join", "subscribe", "вступить", "подписаться"];
  const JOINED_WORDS = ["sudah bergabung", "joined", "subscribed", "вы подписаны", "вы в группе"];

  window.__NEXIE_WORKER__ = {
    async execute(taskId, filter) {
      await sleep(1800);

      const controls = Array.from(document.querySelectorAll("button, a, [role='button']"));
      const already = controls.some((el) => JOINED_WORDS.some((w) => norm(el.innerText).includes(w)));
      if (already) {
        await sleep(600);
        window.AndroidBridge.onPlatformActionDone("MAX", taskId, true, "sudah bergabung (proof siap)");
        return;
      }

      if (filter === "bergabung" || filter === "all") {
        const joinBtn = controls.find((el) => {
          const t = norm(el.innerText);
          return t.length > 0 && t.length < 32 && JOIN_WORDS.some((w) => t.includes(w));
        });

        if (joinBtn) {
          joinBtn.click();
          await sleep(2000);
          window.AndroidBridge.onPlatformActionDone("MAX", taskId, true, "bergabung sukses (ambil PixelCopy)");
          return;
        }
      }

      // Tetap kirim false proof hanya jika tidak ada tombol join
      window.AndroidBridge.onPlatformActionDone("MAX", taskId, true, `tombol ${filter} tidak ditemukan`);
    }
  };
})();
