(function () {
  if (window.__NEXIE_WORKER__) return;

  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const norm = (s) => (s || "").toLowerCase().trim();

  function log(msg) {
    window.AndroidBridge && window.AndroidBridge.log("X", msg);
  }

  window.__NEXIE_WORKER__ = {
    async execute(taskId, filter) {
      await sleep(1800);
      if (location.href.includes("/i/flow/login") || location.href.includes("/login")) {
        log("Belum login X. Buka tab X dan login dulu.");
        return;
      }

      if (filter === "follow" || filter === "all") {
        const unfollowBtn = document.querySelector("[data-testid$='-unfollow']");
        if (unfollowBtn) {
          window.AndroidBridge.onPlatformActionDone("X", taskId, false, "sudah follow");
          return;
        }

        const followBtn =
          document.querySelector("[data-testid$='-follow']") ||
          Array.from(document.querySelectorAll("button, [role='button']")).find((b) =>
            ["follow", "ikuti"].includes(norm(b.innerText))
          );

        if (followBtn) {
          followBtn.click();
          await sleep(1500);
          window.AndroidBridge.onPlatformActionDone("X", taskId, false, "follow sukses");
          return;
        }
      }

      if (filter === "like") {
        const likeBtn = document.querySelector("[data-testid='like']");
        if (likeBtn) {
          likeBtn.click();
          await sleep(1200);
          window.AndroidBridge.onPlatformActionDone("X", taskId, false, "like sukses");
          return;
        }
      }

      if (filter === "repost") {
        const rpBtn = document.querySelector("[data-testid='retweet']");
        if (rpBtn) {
          rpBtn.click();
          await sleep(700);
          const confirm = document.querySelector("[data-testid='retweetConfirm']");
          confirm && confirm.click();
          await sleep(1000);
          window.AndroidBridge.onPlatformActionDone("X", taskId, false, "repost sukses");
          return;
        }
      }

      window.AndroidBridge.onPlatformActionDone("X", taskId, false, `tombol ${filter} tidak ditemukan`);
    }
  };
})();
