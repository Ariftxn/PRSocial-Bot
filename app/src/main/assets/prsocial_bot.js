(function () {
    if (window.__prsocialBotLoaded) return;
    window.__prsocialBotLoaded = true;

    window.__botRunning = false;
    window.__socialCompleted = false;
    window.__waitingSocial = false;
    window.__filtersApplied = false;
            window.__filterRetries = 0;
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
            window.__botConfig = Object.assign(window.__botConfig, cfg, { platform: 'Instagram', taskType: 'Follow' });
            window.__filtersApplied = false;
            window.__filterRetries = 0;
        }
    };

    window.setBotState = function (running) {
        window.__botRunning = running;
        window.__waitingSocial = false;
        if (running) {
            window.__filtersApplied = false;
            window.__filterRetries = 0;
            AndroidBridge.logStatus("Menerapkan filter platform & jenis...");
            if (!window.__loopActive) runLoop();
        } else {
            AndroidBridge.logStatus("Bot dihentikan.");
        }
    };

    window.onSocialFinished = function (success) {
        window.__waitingSocial = false;
        window.__socialCompleted = success;
        AndroidBridge.logStatus(success ? "Aksi selesai, klik Periksa..." : "Tugas dilewati.");
    };

    function isWarningBox(el) {
        const t = normalizeText(el);
        return /dijeda|membatasi akun|jaringan lain berjalan|buka profil mana pun/i.test(t);
    }

    function hasAllPlatformsBanner() {
        return Array.from(document.querySelectorAll('h1, h2, h3, div, span, p')).some((el) => {
            if (!isVisible(el) || el.children.length > 0) return false;
            return /^Semua platform$/i.test(normalizeText(el));
        });
    }

    function isIgSummaryActive() {
        if (hasAllPlatformsBanner()) return false;
        return Array.from(document.querySelectorAll('h1, h2, h3, div, span, p')).some((el) => {
            if (!isVisible(el) || el.children.length > 0) return false;
            const r = el.getBoundingClientRect();
            return r.top > 90 && r.top < 500 && /^Instagram$/i.test(normalizeText(el));
        });
    }

    async function waitFor(fn, maxMs = 1300, stepMs = 100) {
        const end = Date.now() + maxMs;
        while (Date.now() < end) {
            const res = fn();
            if (res) return res;
            await sleep(stepMs);
        }
        return null;
    }

    function hasIgIconSignature(el) {
        const attr = [
            el.getAttribute('aria-label') || '',
            el.getAttribute('title') || '',
            el.getAttribute('data-platform') || '',
            el.getAttribute('data-network') || '',
            el.getAttribute('data-testid') || '',
            ...Array.from(el.querySelectorAll('img')).map((i) => `${i.alt || ''} ${i.src || ''}`)
        ].join(' ').toLowerCase();
        if (attr.includes('instagram')) return true;

        const html = (el.innerHTML || '').toLowerCase();
        if (/tiktok|19\.59\s*6\.69|12\.525|9\s*12a4|#00f2ea|#25f4ee|#fe2c55/.test(html + attr)) return false;

        const igPath = /12\s*2\.163|16\s*11\.37|7\.8\s*2h8\.4|12\s*2\.2c3\.2|17\.5|3\.19/.test(html);
        const igColor = /#e1306c|#f09433|#dd2a7b|#833ab4|#bc1888|#fd5949|#c13584|#f58529|#d62976|#4f5bd5|lineargradient|linear-gradient/.test(html);
        const svg = el.querySelector('svg');
        const igShape = Boolean(svg && svg.querySelector('rect') && svg.querySelector('circle'));
        return igPath || igColor || igShape;
    }

    function findIgChipInBar() {
        const semuaLeaf = Array.from(document.querySelectorAll('button, [role="button"], div, span')).find((el) => {
            if (!isVisible(el) || el.children.length > 0) return false;
            const r = el.getBoundingClientRect();
            return r.top > 40 && r.top < 420 && /^Semua$/i.test(normalizeText(el));
        });
        if (semuaLeaf) {
            let row = semuaLeaf.parentElement;
            for (let i = 0; i < 4 && row; i++) {
                const kids = Array.from(row.children).filter((c) => isVisible(c));
                if (kids.length >= 3 && kids.some((k) => /\+\d+/.test(normalizeText(k)))) {
                    for (const k of kids) {
                        const kt = normalizeText(k);
                        if (/^Semua$/i.test(kt) || /^\+\d+$/.test(kt) || isWarningBox(k)) continue;
                        if (hasIgIconSignature(k)) return k;
                    }
                    if (kids.length >= 2 && /^Semua/i.test(normalizeText(kids[0]))) {
                        const second = kids[1];
                        const st = (normalizeText(second) + ' ' + (second.innerHTML || '')).toLowerCase();
                        if (!/^\+\d+$/.test(normalizeText(second)) && !/tiktok|19\.59|12\.525/.test(st)) {
                            return second;
                        }
                    }
                    break;
                }
                row = row.parentElement;
            }
        }
        return Array.from(document.querySelectorAll('button, [role="button"], a, div')).find((el) => {
            if (!isVisible(el) || isWarningBox(el)) return false;
            const r = el.getBoundingClientRect();
            if (r.top < 40 || r.top > 420 || r.width < 36 || r.width > 160 || r.height < 36 || r.height > 160) return false;
            const txt = normalizeText(el);
            if (/^Semua$/i.test(txt) || /^\+\d+$/.test(txt)) return false;
            return hasIgIconSignature(el);
        }) || null;
    }

    function findDropdownTrigger(labelRx, otherLabelRx) {
        const leaves = Array.from(document.querySelectorAll('label, span, div, p, button')).filter((el) => {
            if (!isVisible(el) || el.children.length > 0) return false;
            const r = el.getBoundingClientRect();
            return r.top > 100 && r.top < 720 && labelRx.test(normalizeText(el));
        });
        for (const leaf of leaves) {
            if (isWarningBox(leaf)) continue;
            let cur = leaf;
            let best = null;
            for (let i = 0; i < 4 && cur && cur.parentElement; i++) {
                const p = cur.parentElement;
                if (!isVisible(p)) break;
                const r = p.getBoundingClientRect();
                const pt = normalizeText(p);
                if (r.width > window.innerWidth * 0.62 || r.height > 120 || otherLabelRx.test(pt)) break;
                if (p.matches('button, [role="button"], [role="combobox"], [aria-haspopup]') || r.height >= 36) {
                    best = p;
                    if (p.matches('button, [role="button"], [role="combobox"], [aria-haspopup]')) break;
                }
                cur = p;
            }
            if (best) return best;
        }
        return Array.from(document.querySelectorAll('button, [role="button"], [role="combobox"]')).find((el) => {
            if (!isVisible(el) || isWarningBox(el)) return false;
            const r = el.getBoundingClientRect();
            const t = normalizeText(el);
            return r.top > 100 && r.top < 720 && r.width < window.innerWidth * 0.62 && labelRx.test(t.split(' ')[0]) && !otherLabelRx.test(t);
        }) || null;
    }

    function findMenuOption(trigger, exactRx, looseRx) {
        const scoped = Array.from(document.querySelectorAll('[role="option"], [role="menuitem"], [role="listbox"] button, [role="listbox"] li, [role="dialog"] button, [role="dialog"] li'));
        const all = scoped.concat(Array.from(document.querySelectorAll('button, li, a, [role="button"], div, span')));
        for (const rx of [exactRx, looseRx]) {
            const hits = all.filter((el) => {
                if (!isVisible(el) || isWarningBox(el)) return false;
                if (trigger && (trigger === el || trigger.contains(el))) return false;
                const r = el.getBoundingClientRect();
                if (r.height < 14 || r.height > 90) return false;
                const t = normalizeText(el);
                return t.length > 0 && t.length <= 42 && rx.test(t);
            });
            if (hits.length) {
                hits.sort((a, b) => a.children.length - b.children.length || normalizeText(a).length - normalizeText(b).length);
                return hits[0];
            }
        }
        return null;
    }

    function setNativeSelect(labelRx, optRx) {
        for (const sel of Array.from(document.querySelectorAll('select'))) {
            if (!isVisible(sel)) continue;
            const ctx = `${sel.getAttribute('aria-label') || ''} ${sel.parentElement ? normalizeText(sel.parentElement) : ''}`;
            if (!labelRx.test(ctx)) continue;
            const opt = Array.from(sel.options || []).find((o) => optRx.test(o.textContent || o.value || ''));
            if (opt) {
                sel.value = opt.value;
                sel.dispatchEvent(new Event('input', { bubbles: true }));
                sel.dispatchEvent(new Event('change', { bubbles: true }));
                return true;
            }
        }
        return false;
    }

    async function applyUserFilters() {
        if (window.__filtersApplied) return;
        const cfg = window.__botConfig || {};
        const sortBy = cfg.sortBy || 'Bayaran tertinggi';
        const wantNewest = /terbaru|newest|baru/i.test(sortBy);

        if (!isIgSummaryActive()) {
            const igEl = findIgChipInBar();
            if (igEl) {
                smartClick(igEl.closest('button, [role="button"], a') || igEl);
                try { AndroidBridge.logStatus("Filter: klik ikon Instagram..."); } catch (_) {}
                await waitFor(isIgSummaryActive, 1000, 100);
            }
            if (!isIgSummaryActive()) {
                const moreBtn = Array.from(document.querySelectorAll('button, [role="button"], div, span')).find((el) => {
                    if (!isVisible(el) || el.children.length > 1) return false;
                    const r = el.getBoundingClientRect();
                    return r.top > 40 && r.top < 420 && /^\+\d+$/.test(normalizeText(el));
                });
                if (moreBtn) {
                    smartClick(moreBtn.closest('button, [role="button"], div') || moreBtn);
                    const igOpt = await waitFor(() => findMenuOption(moreBtn, /^Instagram$/i, /^Instagram(\s|\d|$)/i), 1000, 100);
                    if (igOpt) {
                        smartClick(igOpt.closest('button, [role="option"], [role="button"], li, div') || igOpt);
                        await waitFor(isIgSummaryActive, 1000, 100);
                    }
                }
            }
        }

        if (!setNativeSelect(/jenis/i, /^(Follow|Ikuti)$/i)) {
            const jenisTrigger = findDropdownTrigger(/^Jenis$/i, /\burutkan\b/i);
            if (jenisTrigger) {
                const curJ = normalizeText(jenisTrigger);
                if (!/\b(follow|ikuti)\b/i.test(curJ) || /semua/i.test(curJ)) {
                    smartClick(jenisTrigger);
                    const optF = await waitFor(() => findMenuOption(jenisTrigger, /^(Follow|Ikuti)$/i, /^(Follow|Ikuti)\b/i), 1000, 100);
                    if (optF) {
                        smartClick(optF.closest('button, [role="option"], [role="menuitem"], [role="button"], li, a') || optF);
                        await sleep(320);
                    }
                }
            }
        }

        const sExact = wantNewest ? /^(Terbaru|Newest|Paling baru)$/i : /^(Bayaran tertinggi|Highest|Tertinggi)$/i;
        const sLoose = wantNewest ? /(Terbaru|Newest|Paling baru)/i : /(Bayaran tertinggi|Bayaran ter|Highest|Tertinggi)/i;
        const sAlready = wantNewest ? /terbaru|newest/i : /tertinggi|bayaran ter|highest/i;
        if (!setNativeSelect(/urutkan/i, sLoose)) {
            const sortTrigger = findDropdownTrigger(/^Urutkan$/i, /\bjenis\b/i);
            if (sortTrigger) {
                if (!sAlready.test(normalizeText(sortTrigger))) {
                    smartClick(sortTrigger);
                    const optS = await waitFor(() => findMenuOption(sortTrigger, sExact, sLoose), 1000, 100);
                    if (optS) {
                        smartClick(optS.closest('button, [role="option"], [role="menuitem"], [role="button"], li, a') || optS);
                        await sleep(320);
                    }
                }
            }
        }

        if (!hasAllPlatformsBanner()) {
            window.__filtersApplied = true;
            window.__filterRetries = 0;
            try { AndroidBridge.logStatus(`Filter aktif: IG • Follow • ${sortBy}`); } catch (_) {}
        } else {
            window.__filterRetries = (window.__filterRetries || 0) + 1;
            if (window.__filterRetries >= 3) {
                window.__filtersApplied = true;
                try { AndroidBridge.logStatus(`Filter dicoba 3x (cek ikon IG) • ${sortBy}`); } catch (_) {}
            }
        }
    }

    function detectTargetLink() {
        const links = Array.from(document.querySelectorAll('a[href]')).filter((a) => isVisible(a) && !a.href.includes('pr.social'));
        for (const a of links) {
            const href = a.href;
            if (/instagram\.com\//i.test(href)) return { platform: 'instagram', url: href };
        }
        return null;
    }

    function findFirstTaskCard() {
        // Cari baris tugas yang memiliki nominal bayaran ($0.00...) dan abaikan banner peringatan
        const nodes = Array.from(document.querySelectorAll('div, button, a'));
        for (const el of nodes) {
            if (!isVisible(el)) continue;
            const txt = normalizeText(el);
            if (txt.length > 15 && txt.length < 130 && /\$\d+\.\d+/.test(txt) && /(Ikuti|Follow)/i.test(txt) && !/dijeda|membatasi akun|jaringan lain/i.test(txt)) {
                return el;
            }
        }
        return null;
    }

    async function runLoop() {
        window.__loopActive = true;
        try {
            if (hasAllPlatformsBanner()) window.__filtersApplied = false;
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
                    /Periksa tugas saya/i,
                    /^Periksa$/i,
                    /^Verify$/i
                ]);

                if (verifyBtn && window.__socialCompleted) {
                    window.__socialCompleted = false;
                    AndroidBridge.logStatus("Klik 'Periksa'...");
                    smartClick(verifyBtn);
                    await sleep(1500);
                    continue;
                }

                const target = detectTargetLink();
                if (target && verifyBtn) {
                    window.__waitingSocial = true;
                    window.__socialCompleted = false;
                    const headerEl = document.querySelector('h1, h2, h3, [role="dialog"]');
                    const modalTitle = headerEl ? normalizeText(headerEl) : '';
                    const isLike = /\b(Suka|Like)\b/i.test(modalTitle) || window.__botConfig.taskType === 'Like';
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

                const taskCard = findFirstTaskCard();
                if (taskCard) {
                    AndroidBridge.logStatus("Memilih tugas...");
                    smartClick(taskCard);
                    await sleep(900);
                }
            }
        } finally {
            window.__loopActive = false;
        }
    }
})();
