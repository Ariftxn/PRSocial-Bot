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

    window.executeXAction = async function (actionType) {
        for (let i = 0; i < 16; i++) {
            await sleep(900);
            const url = window.location.href;
            const isPost = /\/status\/\d+/i.test(url) || actionType === 'like';

            if (isPost) {
                const unlikeBtn = document.querySelector('[data-testid="unlike"]');
                if (unlikeBtn && isVisible(unlikeBtn)) {
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
                const likeBtn = document.querySelector('[data-testid="like"]');
                if (likeBtn && isVisible(likeBtn)) {
                    smartClick(likeBtn);
                    await sleep(1600);
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
            } else {
                const unfollowBtn = document.querySelector('[data-testid$="-unfollow"]');
                if (unfollowBtn && isVisible(unfollowBtn)) {
                    AndroidBridge.onSocialActionDone(true);
                    return;
                }
                const followBtn = document.querySelector('[data-testid$="-follow"]') ||
                    Array.from(document.querySelectorAll('[role="button"], button'))
                        .find((b) => isVisible(b) && /^(Follow|Ikuti)$/i.test((b.innerText || '').trim()));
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
