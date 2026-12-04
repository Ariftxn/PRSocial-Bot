(function () {
    if (window.__prsocialBotLoaded) return;
    window.__prsocialBotLoaded = true;

    window.__botRunning = false;
    window.__igCompleted = false;
    window.__waitingIg = false;

    const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
    const randomDelay = (minMs, maxMs) => sleep(Math.floor(Math.random() * (maxMs - minMs + 1)) + minMs);

    function isVisible(el) {
        if (!el) return false;
        const style = window.getComputedStyle(el);
        if (style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') return false;
        const rect = el.getBoundingClientRect();
        return rect.width > 0 && rect.height > 0;
    }

    function normalizeText(el) {
        return (el.innerText || el.textContent || '')
            .replace(/[\u00A0\u202F]/g, ' ')
            .replace(/\s+/g, ' ')
            .trim();
    }

    function findClickable(patterns) {
        const nodes = document.querySelectorAll('button, a, div[role="button"], span[role="button"], button span, button div');
        for (const pat of patterns) {
            const rx = pat instanceof RegExp ? pat : new RegExp(`^${pat}$`, 'i');
            for (const el of nodes) {
                if (!isVisible(el)) continue;
                const txt = normalizeText(el);
                if (!txt || txt.length > 60) continue;
                if (rx.test(txt)) {
                    return el.closest('button, a, [role="button"]') || el;
                }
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

    window.setBotState = function (running) {
        window.__botRunning = running;
        window.__waitingIg = false;
        if (running) {
            AndroidBridge.logStatus("Bot dimulai...");
            if (!window.__loopActive) {
                runLoop();
            }
        } else {
            AndroidBridge.logStatus("Bot dihentikan.");
        }
    };

    window.onInstagramFinished = function (success) {
        window.__waitingIg = false;
        window.__igCompleted = success;
        AndroidBridge.logStatus(success ? "Follow IG selesai, memverifikasi..." : "Akun IG dilewati.");
    };

    async function runLoop() {
        window.__loopActive = true;
        try {
            while (window.__botRunning) {
                await sleep(1100);
                if (!window.__botRunning) break;
                if (window.__waitingIg) continue;

                const bodyText = document.body.innerText || '';

                // 1. Slot habis -> klik 'Tugas berikutnya'
                if (/semua slot sudah terisi|slot terakhir baru saja/i.test(bodyText)) {
                    AndroidBridge.logStatus("Slot penuh -> Tugas berikutnya");
                    const nextBtn = findClickable([/Tugas berikutnya/i, /Next task/i]);
                    if (nextBtn) smartClick(nextBtn);
                    await randomDelay(1800, 2600);
                    continue;
                }

                // 2. Server pemeriksaan sibuk -> tunggu -> klik 'Periksa lagi'
                if (/sistem pemeriksaan sedang sibuk|coba beberapa saat lagi/i.test(bodyText)) {
                    AndroidBridge.logStatus("Server sibuk -> tunggu & Periksa lagi");
                    await randomDelay(3200, 4200);
                    const retryBtn = findClickable([/Periksa lagi/i, /Check again/i]);
                    if (retryBtn) smartClick(retryBtn);
                    await randomDelay(2500, 3500);
                    continue;
                }

                // 3. Tugas terverifikasi -> jeda aman 5-8.5 detik sebelum 'Tugas berikutnya'
                const doneNext = findClickable([/Tugas berikutnya/i, /Next task/i]);
                if (doneNext) {
                    AndroidBridge.incrementCompleted();
                    AndroidBridge.logStatus("Selesai! Jeda aman sebelum tugas berikutnya...");
                    await randomDelay(5000, 8500);
                    if (!window.__botRunning) break;
                    smartClick(doneNext);
                    await randomDelay(1800, 2600);
                    continue;
                }

                // 4. Klik 'Periksa follow saya' setelah kembali dari Instagram
                const verifyBtn = findClickable([/Periksa follow saya/i, /Periksa follower saya/i]);
                if (verifyBtn && window.__igCompleted) {
                    window.__igCompleted = false;
                    AndroidBridge.logStatus("Klik 'Periksa follow saya'...");
                    await randomDelay(1200, 2000);
                    smartClick(verifyBtn);
                    await randomDelay(3000, 4000);
                    continue;
                }

                // 5. Buka profil Instagram via WebView kedua
                const igLink = Array.from(document.querySelectorAll('a[href*="instagram.com/"]'))
                    .find((a) => isVisible(a) && !a.href.includes('pr.social'));
                if (igLink && verifyBtn) {
                    window.__waitingIg = true;
                    window.__igCompleted = false;
                    AndroidBridge.logStatus("Membuka profil IG...");
                    AndroidBridge.openInstagramUrl(igLink.href);
                    continue;
                }

                // 6. Klik tombol 'Mulai' maupun 'Mulai · $0.0019'
                const startBtn = findClickable([/^Mulai(\b|\s|·|$)/i, /^Start(\b|\s|·|$)/i]);
                if (startBtn) {
                    AndroidBridge.logStatus("Klik 'Mulai'...");
                    smartClick(startBtn);
                    await randomDelay(1600, 2400);
                    continue;
                }

                // 7. Pilih baris tugas 'Ikuti di Instagram' jika modal belum terbuka
                const taskRow = Array.from(document.querySelectorAll('div, button, a, span'))
                    .find((el) => isVisible(el) && /^Ikuti di Instagram$/i.test(normalizeText(el)));
                if (taskRow) {
                    AndroidBridge.logStatus("Memilih tugas Instagram...");
                    smartClick(taskRow.closest('div[class*="cursor"], button, a, [role="button"]') || taskRow);
                    await randomDelay(1600, 2400);
                }
            }
        } finally {
            window.__loopActive = false;
        }
    }
})();
