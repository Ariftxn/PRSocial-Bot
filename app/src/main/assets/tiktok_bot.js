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

    function dismissAppModal() {
        // Tutup modal "Watch this video on TikTok" dengan klik "Not now" agar tetap di WebView
        const notNow = Array.from(document.querySelectorAll('button, div, span, a'))
            .find((el) => isVisible(el) && /^(Not now|Nanti saja|Lanjutkan di web|Continue on web)$/i.test((el.innerText || '').trim()));
        if (notNow) {
            smartClick(notNow.closest('button, [role="button"], a') || notNow);
            return true;
        }
        return false;
    }

    window.executeTikTokAction = async function (actionType) {
        for (let i = 0; i < 18; i++) {
            await sleep(850);
            if (dismissAppModal()) {
                await sleep(700);
            }

            const url = window.location.href;
            const isVideoUrl = /\/video\/|\/photo\/|vm\.tiktok\.com|vt\.tiktok\.com/i.test(url);
            const wantLike = isVideoUrl || actionType === 'like';

            if (wantLike) {
                const likeIcon = document.querySelector('[data-e2e="like-icon"], [data-e2e="browse-like-icon"], span[data-e2e="like-icon"]');
                const likeBtn = likeIcon ? (likeIcon.closest('button, [role="button"]') || likeIcon) :
                    Array.from(document.querySelectorAll('button, [role="button"]'))
                        .find((b) => isVisible(b) && /like|suka/i.test(b.getAttribute('aria-label') || ''));

                if (likeBtn && isVisible(likeBtn)) {
                    const pressed = likeBtn.getAttribute('aria-pressed') === 'true';
                    if (!pressed) {
                        smartClick(likeBtn);
                        await sleep(1600);
                    }
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
            } else {
                const candidates = Array.from(document.querySelectorAll('button, [role="button"], a'));
                const already = candidates.find((b) => isVisible(b) && /^(Following|Friends|Requested|Mengikuti|Teman|Diminta)$/i.test((b.innerText || '').trim()));
                if (already) {
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
                const followBtn = document.querySelector('[data-e2e="follow-button"]') ||
                    candidates.find((b) => isVisible(b) && /^(Follow|Ikuti)$/i.test((b.innerText || '').trim()));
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
