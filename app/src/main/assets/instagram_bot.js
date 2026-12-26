(function() {
  if (window.__prsocialIgActionLoaded) return;
  window.__prsocialIgActionLoaded = true;

  function textOf(el) {
    return (el && (el.innerText || el.textContent) || "").replace(/\s+/g, " ").trim().toLowerCase();
  }

  function finish(ok) {
    try {
      if (window.AndroidBridge && AndroidBridge.onSocialActionDone) {
        AndroidBridge.onSocialActionDone(!!ok);
      }
    } catch (_) {}
  }

  window.executeInstagramAction = function(actionType) {
    const mode = String(actionType || "follow").toLowerCase();
    let attempts = 0;

    const timer = setInterval(() => {
      attempts++;
      const buttons = Array.from(document.querySelectorAll("button, div[role='button']"));
      const target = buttons.find(el => {
        const t = textOf(el);
        if (mode === "like") return t === "like" || t === "suka";
        return t === "follow" || t === "ikuti" || t === "follow back" || t === "ikuti balik";
      });

      if (target) {
        target.click();
        clearInterval(timer);
        setTimeout(() => {
          try {
            if (window.AndroidBridge && AndroidBridge.incrementCompleted) {
              AndroidBridge.incrementCompleted();
            }
          } catch (_) {}
          finish(true);
        }, 2400);
        return;
      }

      const already = buttons.some(el => {
        const t = textOf(el);
        return t === "following" || t === "mengikuti" || t === "requested" || t === "diminta";
      });
      if (already) {
        clearInterval(timer);
        finish(true);
        return;
      }

      if (attempts >= 8) {
        clearInterval(timer);
        finish(false);
      }
    }, 1100);
  };
})();
