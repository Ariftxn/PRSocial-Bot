(function () {
    if (window.__prsocialBotLoaded) return;
    window.__prsocialBotLoaded = true;

    window.__botRunning = false;
    window.__socialCompleted = false;
    window.__waitingSocial = false;
    window.__filtersApplied = false;
    window.__botConfig = { platform: 'Instagram', taskType: 'Follow', sortBy: 'Bayaran tertinggi' };

    const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

    function isVisible(el) {
        if (!el) return false;
        const style = window.getComputedStyle(el);
        if (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') return false;
        const rect = el.getBoundingClientRect();
        return rect.width > 0 && rect.height > 0;
    }

    function normalizeText(el) {
        return (el.innerText || el.textContent || '').replace(/[\u00A0\u202F]/g, ' ').replace(/\s+/g, ' ').trim();
    }

    function findClickable(patterns) {
        const nodes = document.querySelectorAll('button, a, div[role="button"], span[role="button"], button span, button div');
        for (const pat of patterns) {
            const rx = pat instanceof RegExp ? pat : new RegExp(`^${pat}$`, 'i');
            for (const el of nodes) {
                if (!isVisible(el)) continue;
                const txt = normalizeText(el);
                if (!txt || txt.length > 65) continue;
                if (rx.test(txt)) return el.closest('button, a, [role="button"]') || el;
            }
        }
        return null;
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

    window.setBotConfig = function (cfg) {
        if (cfg) {
            window.__botConfig = Object.assign(window.__botConfig, cfg);
            window.__filtersApplied = false;
        }
    };

    window.setBotState = function (running) {
        window.__botRunning = running;
        window.__waitingSocial = false;
        if (running) {
            window.__filtersApplied = false;
            AndroidBridge.logStatus("Menerapkan filter & mulai...");
            if (!window.__loopActive) runLoop();
        } else {
            AndroidBridge.logStatus("Bot dihentikan.");
        }
    };

    window.onSocialFinished = function (success) {
        window.__waitingSocial = false;
        window.__socialCompleted = success;
        AndroidBridge.logStatus(success ? "Aksi selesai, memverifikasi..." : "Tugas dilewati.");
    };

    async function applyUserFilters() {
        if (window.__filtersApplied) return;
        const cfg = window.__botConfig;

        const platformChip = Array.from(document.querySelectorAll('button, div, span'))
            .find((el) => isVisible(el) && new RegExp(`^${cfg.platform}(\\s|\\d|$)`, 'i').test(normalizeText(el)));
        if (platformChip) {
            smartClick(platformChip.closest('button, [role="button"], div') || platformChip);
            await sleep(700);
        }

        const jenisTrigger = Array.from(document.querySelectorAll('button, div'))
            .find((el) => isVisible(el) && /^Jenis\b/i.test(normalizeText(el)));
        if (jenisTrigger) {
            smartClick(jenisTrigger);
            await sleep(650);
            const typeRegex = cfg.taskType === 'Like' ? /^(Suka|Like)(\s|\d|$)/i : new RegExp(`^${cfg.taskType}(\\s|\\d|$)`, 'i');
            const targetType = Array.from(document.querySelectorAll('button, div, span'))
                .find((el) => isVisible(el) && typeRegex.test(normalizeText(el)));
            if (targetType) {
                smartClick(targetType.closest('button, [role="button"], div') || targetType);
                await sleep(650);
            }
        }

        const sortTrigger = Array.from(document.querySelectorAll('button, div'))
            .find((el) => isVisible(el) && /^Urutkan\b/i.test(normalizeText(el)));
        if (sortTrigger) {
            smartClick(sortTrigger);
            await sleep(650);
            const targetSort = Array.from(document.querySelectorAll('button, div, span'))
                .find((el) => isVisible(el) && new RegExp(`^${cfg.sortBy}$`, 'i').test(normalizeText(el)));
            if (targetSort) {
                smartClick(targetSort.closest('button, [role="button"], div') || targetSort);
                await sleep(650);
            }
        }

        window.__filtersApplied = true;
    }

    function detectTargetLink() {
        const links = Array.from(document.querySelectorAll('a[href]')).filter((a) => isVisible(a) && !a.href.includes('pr.social'));
        for (const a of links) {
            const href = a.href;
            if (/instagram\.com\//i.test(href)) return { platform: 'instagram', url: href };
            if (/tiktok\.com\//i.test(href)) return { platform: 'tiktok', url: href };
            if (/(x\.com|twitter\.com)\//i.test(href)) return { platform: 'x', url: href };
        }
        return null;
    }

    async function runLoop() {
        window.__loopActive = true;
        try {
            await applyUserFilters();

            while (window.__botRunning) {
                await sleep(750);
                if (!window.__botRunning) break;
                if (window.__waitingSocial) continue;

                const bodyText = document.body.innerText || '';

                if (/semua slot sudah terisi|slot terakhir baru saja/i.test(bodyText)) {
                    AndroidBridge.logStatus("Slot penuh -> Tugas berikutnya");
                    const nextBtn = findClickable([/Tugas berikutnya/i, /Next task/i]);
                    if (nextBtn) smartClick(nextBtn);
                    await sleep(900);
                    continue;
                }

                if (/sistem pemeriksaan sedang sibuk|coba beberapa saat lagi/i.test(bodyText)) {
                    AndroidBridge.logStatus("Server sibuk -> Periksa lagi");
                    await sleep(2200);
                    const retryBtn = findClickable([/Periksa lagi/i, /Check again/i]);
                    if (retryBtn) smartClick(retryBtn);
                    await sleep(1200);
                    continue;
                }

                const doneNext = findClickable([/Tugas berikutnya/i, /Next task/i]);
                if (doneNext) {
                    AndroidBridge.incrementCompleted();
                    if (!window.__botRunning) break;
                    AndroidBridge.logStatus("Selesai -> Lanjut tugas berikutnya");
                    smartClick(doneNext);
                    await sleep(900);
                    continue;
                }

                const verifyBtn = findClickable([
                    /Periksa follow saya/i,
                    /Periksa follower saya/i,
                    /Periksa suka saya/i,
                    /Periksa like saya/i,
                    /^Periksa$/i,
                    /^Verify$/i
                ]);

                if (verifyBtn && window.__socialCompleted) {
                    window.__socialCompleted = false;
                    AndroidBridge.logStatus("Memverifikasi tugas...");
                    smartClick(verifyBtn);
                    await sleep(1500);
                    continue;
                }

                const target = detectTargetLink();
                if (target && verifyBtn) {
                    window.__waitingSocial = true;
                    window.__socialCompleted = false;
                    const isLike = /suka|like|video|postingan|tweet/i.test(bodyText) || window.__botConfig.taskType === 'Like';
                    const actionMode = isLike ? 'like' : 'follow';
                    AndroidBridge.logStatus(`Membuka ${target.platform.toUpperCase()} (${actionMode})...`);
                    AndroidBridge.openSocialUrl(target.platform, target.url, actionMode);
                    continue;
                }

                const startBtn = findClickable([/^Mulai(\b|\s|·|$)/i, /^Start(\b|\s|·|$)/i]);
                if (startBtn) {
                    AndroidBridge.logStatus("Klik 'Mulai'...");
                    smartClick(startBtn);
                    await sleep(950);
                    continue;
                }

                const taskRow = Array.from(document.querySelectorAll('div, button, a, span'))
                    .find((el) => isVisible(el) && /^(Ikuti|Suka|Follow|Like)\s+(di\s+)?(Instagram|TikTok|X|Twitter)$/i.test(normalizeText(el)));
                if (taskRow) {
                    AndroidBridge.logStatus("Memilih tugas...");
                    smartClick(taskRow.closest('div[class*="cursor"], button, a, [role="button"]') || taskRow);
                    await sleep(900);
                }
            }
        } finally {
            window.__loopActive = false;
        }
    }
})();
