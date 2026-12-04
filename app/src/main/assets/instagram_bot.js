(function () {
    const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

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
        for (let i = 0; i < 12; i++) {
            await sleep(850);

            const already = findButton([/^Following$/i, /^Requested$/i, /^Mengikuti$/i, /^Diminta$/i]);
            if (already) {
                AndroidBridge.onFollowDone(true);
                return;
            }

            const followBtn = findButton([/^Follow$/i, /^Ikuti$/i]);
            if (followBtn) {
                followBtn.click();
                await sleep(2300);
                AndroidBridge.onFollowDone(true);
                return;
            }
        }
        AndroidBridge.onFollowDone(false);
    };
})();
