(function () {
    const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
    const randomDelay = (minMs, maxMs) => sleep(Math.floor(Math.random() * (maxMs - minMs + 1)) + minMs);

    function findButton(patterns) {
        const nodes = document.querySelectorAll('button, div[role="button"], span[role="button"]');
        for (const pat of patterns) {
            for (const el of nodes) {
                if (el.offsetParent === null) continue;
                const txt = (el.innerText || el.textContent || '').trim();
                if (pat.test(txt)) return el;
            }
        }
        return null;
    }

    window.executeInstagramFollow = async function () {
        for (let i = 0; i < 14; i++) {
            await sleep(950);

            const already = findButton([/^Following$/i, /^Requested$/i, /^Mengikuti$/i, /^Diminta$/i]);
            if (already) {
                AndroidBridge.onFollowDone(true);
                return;
            }

            const followBtn = findButton([/^Follow$/i, /^Ikuti$/i]);
            if (followBtn) {
                await randomDelay(1200, 2200);
                followBtn.click();
                await randomDelay(2500, 3500);
                AndroidBridge.onFollowDone(true);
                return;
            }
        }
        AndroidBridge.onFollowDone(false);
    };
})();
