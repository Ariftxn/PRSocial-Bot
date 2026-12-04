(function () {
    if (window.__prsocialBotLoaded) return;
    window.__prsocialBotLoaded = true;

    window.__botRunning = false;
    window.__igCompleted = false;
    window.__waitingIg = false;

    const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

    function findClickable(patterns) {
        const nodes = document.querySelectorAll('button, a, div[role="button"], span[role="button"]');
        for (const pat of patterns) {
            const rx = pat instanceof RegExp ? pat : new RegExp(`^${pat}$`, 'i');
            for (const el of nodes) {
                if (el.offsetParent === null) continue;
                const txt = (el.innerText || el.textContent || '').trim().replace(/\s+/g, ' ');
                if (rx.test(txt)) return el;
            }
        }
        return null;
    }

    window.setBotState = function (running) {
        window.__botRunning = running;
        window.__waitingIg = false;
        if (running) {
            AndroidBridge.logStatus("Bot dimulai...");
            runLoop();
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
        while (window.__botRunning) {
            await sleep(1000);
            if (!window.__botRunning) break;
            if (window.__waitingIg) continue;

            const bodyText = document.body.innerText || '';

            // 1. Slot habis -> klik 'Tugas berikutnya'
            if (/semua slot sudah terisi|slot terakhir baru saja/i.test(bodyText)) {
                AndroidBridge.logStatus("Slot penuh -> Tugas berikutnya");
                const nextBtn = findClickable([/Tugas berikutnya/i, /Next task/i]);
                if (nextBtn) nextBtn.click();
                await sleep(1500);
                continue;
            }

            // 2. Server pemeriksaan sibuk -> tunggu 3 detik -> klik 'Periksa lagi'
            if (/sistem pemeriksaan sedang sibuk|coba beberapa saat lagi/i.test(bodyText)) {
                AndroidBridge.logStatus("Server sibuk -> tunggu 3d & Periksa lagi");
                await sleep(3000);
                const retryBtn = findClickable([/Periksa lagi/i, /Check again/i]);
                if (retryBtn) retryBtn.click();
                await sleep(2500);
                continue;
            }

            // 3. Tugas terverifikasi -> klik 'Tugas berikutnya'
            const doneNext = findClickable([/Tugas berikutnya/i, /Next task/i]);
            if (doneNext) {
                AndroidBridge.incrementCompleted();
                AndroidBridge.logStatus("Tugas selesai -> Tugas berikutnya");
                doneNext.click();
                await sleep(1500);
                continue;
            }

            // 4. Klik 'Periksa follow saya' setelah kembali dari Instagram
            const verifyBtn = findClickable([/Periksa follow saya/i, /Periksa follower saya/i]);
            if (verifyBtn && window.__igCompleted) {
                window.__igCompleted = false;
                AndroidBridge.logStatus("Klik 'Periksa follow saya'...");
                verifyBtn.click();
                await sleep(3000);
                continue;
            }

            // 5. Buka profil Instagram via WebView kedua
            const igLink = Array.from(document.querySelectorAll('a[href*="instagram.com/"]'))
                .find((a) => a.offsetParent !== null && !a.href.includes('pr.social'));
            if (igLink && verifyBtn) {
                window.__waitingIg = true;
                window.__igCompleted = false;
                AndroidBridge.logStatus("Membuka profil IG...");
                AndroidBridge.openInstagramUrl(igLink.href);
                continue;
            }

            // 6. Klik tombol 'Mulai'
            const startBtn = findClickable([/^Mulai$/i, /^Start$/i]);
            if (startBtn) {
                AndroidBridge.logStatus("Klik 'Mulai'...");
                startBtn.click();
                await sleep(1500);
                continue;
            }

            // 7. Pilih baris tugas 'Ikuti di Instagram'
            const taskRow = Array.from(document.querySelectorAll('div, button, a'))
                .find((el) => el.offsetParent !== null && /^Ikuti di Instagram$/i.test((el.innerText || '').trim()));
            if (taskRow) {
                AndroidBridge.logStatus("Memilih tugas Instagram...");
                taskRow.click();
                await sleep(1500);
            }
        }
    }
})();
