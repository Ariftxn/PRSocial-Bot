(function () {
  if (window.__NEXIE_WORKER__) return;

  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const norm = (s) => (s || "").toLowerCase().trim();

  function log(msg) {
    window.AndroidBridge && window.AndroidBridge.log("IG", msg);
  }

  window.__NEXIE_WORKER__ = {
    async execute(taskId, filter) {
      await sleep(1500);
      if (location.href.includes("/accounts/login")) {
        log("Belum login Instagram. Buka tab IG dan login dulu.");
        return;
      }

      if (filter === "follow" || filter === "all") {
        const btns = Array.from(document.querySelectorAll("button"));
        const already = btns.some((b) => ["following", "mengikuti", "requested", "diminta"].includes(norm(b.innerText)));
        if (already) {
          window.AndroidBridge.onPlatformActionDone("IG", taskId, false, "sudah follow");
          return;
        }
        const followBtn = btns.find((b) => ["follow", "ikuti"].includes(norm(b.innerText)));
        if (followBtn) {
          followBtn.click();
          await sleep(1400);
          window.AndroidBridge.onPlatformActionDone("IG", taskId, false, "follow sukses");
          return;
        }
      }

      if (filter === "like") {
        const likeSvg = document.querySelector("svg[aria-label='Like'], svg[aria-label='Suka']");
        if (likeSvg) {
          const btn = likeSvg.closest("button") || likeSvg.parentElement;
          btn && btn.click();
          await sleep(1000);
          window.AndroidBridge.onPlatformActionDone("IG", taskId, false, "like sukses");
          return;
        }
      }

      window.AndroidBridge.onPlatformActionDone("IG", taskId, false, `tombol ${filter} tidak ditemukan`);
    }
  };
})();
