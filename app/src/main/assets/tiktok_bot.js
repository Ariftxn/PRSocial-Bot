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

    window.executeTikTokAction = async function (actionType) {
        for (let i = 0; i < 16; i++) {
            await sleep(900);
            const url = window.location.href;
            const isVideo = /\/video\/|\/photo\/|vm\.tiktok\.com|vt\.tiktok\.com/i.test(url) || actionType === 'like';

            if (isVideo) {
                const likeBtn = document.querySelector('[data-e2e="like-icon"], [data-e2e="browse-like-icon"], button[aria-label*="Like" i], button[aria-label*="Suka" i]');
                if (likeBtn && isVisible(likeBtn)) {
                    const parentBtn = likeBtn.closest('button, [role="button"]') || likeBtn;
                    const pressed = parentBtn.getAttribute('aria-pressed') === 'true';
                    if (!pressed) {
                        smartClick(parentBtn);
                        await sleep(1600);
                    }
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
            } else {
                const buttons = Array.from(document.querySelectorAll('button, [role="button"]'));
                const already = buttons.find((b) => isVisible(b) && /^(Following|Friends|Requested|Mengikuti|Teman|Diminta)$/i.test((b.innerText || '').trim()));
                if (already) {
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
                const followBtn = document.querySelector('[data-e2e="follow-button"]') ||
                    buttons.find((b) => isVisible(b) && /^(Follow|Ikuti)$/i.test((b.innerText || '').trim()));
                if (followBtn && isVisible(followBtn)) {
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
