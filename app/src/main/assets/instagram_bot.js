(function () {
    const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

    function isVisible(el) {
        if (!el) return false;
        const s = window.getComputedStyle(el);
        if (s.display === 'none' || s.visibility === 'hidden' || s.opacity === '0') return false;
        const r = el.getBoundingClientRect();
        return r.width > 0 && r.height > 0;
    }

    function smartClick(el) {
        if (!el) return;
        el.scrollIntoView({ block: 'center', behavior: 'instant' });
        const opts = { bubbles: true, cancelable: true, view: window };
        el.dispatchEvent(new PointerEvent('pointerdown', opts));
        el.dispatchEvent(new MouseEvent('mousedown', opts));
        el.dispatchEvent(new PointerEvent('pointerup', opts));
        el.dispatchEvent(new MouseEvent('mouseup', opts));
        el.click();
    }

    window.executeInstagramAction = async function (actionType) {
        for (let i = 0; i < 16; i++) {
            await sleep(900);
            const url = window.location.href;
            const isPost = /\/(p|reel|tv)\//i.test(url) || actionType === 'like';

            if (isPost) {
                const unlikeSvg = document.querySelector('svg[aria-label="Unlike"], svg[aria-label="Batal Suka"]');
                if (unlikeSvg && isVisible(unlikeSvg)) {
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
                const likeSvg = document.querySelector('svg[aria-label="Like"], svg[aria-label="Suka"]');
                if (likeSvg && isVisible(likeSvg)) {
                    smartClick(likeSvg.closest('button, [role="button"]') || likeSvg);
                    await sleep(1600);
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
            } else {
                const nodes = Array.from(document.querySelectorAll('button, div[role="button"], span[role="button"]'));
                const already = nodes.find((el) => isVisible(el) && /^(Following|Requested|Mengikuti|Diminta)$/i.test((el.innerText || '').trim()));
                if (already) {
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
                const followBtn = nodes.find((el) => isVisible(el) && /^(Follow|Ikuti)$/i.test((el.innerText || '').trim()));
                if (followBtn) {
                    smartClick(followBtn);
                    await sleep(1800);
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
            }
        }
        AndroidBridge.onSocialActionDone(false);
    };
})();
