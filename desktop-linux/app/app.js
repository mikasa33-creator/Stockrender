/* StockRender Desktop (Linux) — Offline Engine */
(function () {
  "use strict";

  const M = window.StockRenderMarket;
  const MAX_OUTPUT_PIXELS = 64_000_000;
  const MAX_QC_FILES = 120;
  const SIMILAR_DHASH_THRESHOLD = 10;

  let toastTimer = null;
  function toast(msg) {
    const el = document.getElementById("toast");
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove("show"), 2600);
  }

  function el(tag, attrs = {}, ...children) {
    const node = document.createElement(tag);
    for (const [k, v] of Object.entries(attrs)) {
      if (k === "class") node.className = v;
      else if (k === "text") node.textContent = v;
      else if (k === "style") node.setAttribute("style", v);
      else if (k.startsWith("on") && typeof v === "function") node.addEventListener(k.slice(2), v);
      else if (v !== undefined && v !== null) node.setAttribute(k, String(v));
    }
    for (const child of children) {
      if (child === null || child === undefined) continue;
      node.append(typeof child === "string" ? document.createTextNode(child) : child);
    }
    return node;
  }

  async function copyText(text, label) {
    try {
      await navigator.clipboard.writeText(text);
      toast(`${label || "Teks"} disalin.`);
    } catch {
      const ta = el("textarea", { style: "position:fixed;left:-9999px" });
      ta.value = text;
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      ta.remove();
      toast(`${label || "Teks"} disalin.`);
    }
  }

  function downloadBlob(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1500);
  }

  function loadImageFromFile(file) {
    return new Promise((resolve, reject) => {
      const url = URL.createObjectURL(file);
      const img = new Image();
      img.onload = () => resolve({ img, url });
      img.onerror = () => {
        URL.revokeObjectURL(url);
        reject(new Error(`Gagal membaca gambar: ${file.name}`));
      };
      img.src = url;
    });
  }

  // ---------- NAVIGATION ----------
  function switchTab(tabId) {
    document.querySelectorAll(".nav-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tabId));
    document.querySelectorAll(".panel").forEach((p) => p.classList.toggle("active", p.id === `tab-${tabId}`));
  }
  document.querySelectorAll(".nav-btn").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  // ---------- STATE ----------
  let appliedMetadataPack = null;
  let activeFilter = "ALL";
  let currentModalNiche = null;
  const currentMonth = new Date().getMonth() + 1;
  const evaluatedNiches = M.evaluateAndSortNiches(currentMonth);

  // ---------- MARKET RESEARCH H-60 ----------
  function switchMarketSub(sub) {
    document.querySelectorAll("[data-market-sub]").forEach((b) => b.classList.toggle("active", b.dataset.marketSub === sub));
    document.getElementById("market-radar-view").style.display = sub === "radar" ? "block" : "none";
    document.getElementById("market-brief-view").style.display = sub === "brief" ? "block" : "none";
  }
  document.querySelectorAll("[data-market-sub]").forEach((btn) => {
    btn.addEventListener("click", () => switchMarketSub(btn.dataset.marketSub));
  });

  function renderH60Banner() {
    const winLabel = M.targetUploadWindowLabel(currentMonth);
    const uploadNowCount = evaluatedNiches.filter((n) => n.windowStatus === "UPLOAD_NOW").length;
    document.getElementById("h60-badge").textContent = `Bulan ${M.monthName(currentMonth)} • Target Upload H-60`;
    document.getElementById("h60-title").textContent = `Siapkan Aset Musim ${winLabel} Mulai Sekarang`;
    document.getElementById("h60-count").textContent = `${uploadNowCount} Siap Upload • ${evaluatedNiches.length} Total`;
  }

  function competitionBadge(comp) {
    if (comp === "LOW") return el("span", { class: "badge badge-green", text: "Saingan Rendah" });
    if (comp === "MEDIUM") return el("span", { class: "badge badge-amber", text: "Saingan Sedang" });
    return el("span", { class: "badge badge-red", text: "Saingan Tinggi" });
  }

  function statusBadge(status, label) {
    if (status === "UPLOAD_NOW") return el("span", { class: "badge badge-amber", text: label });
    if (status === "EVERGREEN") return el("span", { class: "badge badge-blue", text: "Evergreen" });
    if (status === "NEXT_MONTH") return el("span", { class: "badge badge-green", text: label });
    return el("span", { class: "badge badge-muted", text: label });
  }

  function formatLabel(fmt) {
    return (M.FORMATS.find((f) => f.id === fmt) || M.FORMATS[0]).label;
  }

  function openNicheModal(item) {
    currentModalNiche = item.niche;
    document.getElementById("modal-window").textContent = item.windowLabel;
    document.getElementById("modal-title").textContent = item.niche.title;
    document.getElementById("modal-sub").textContent = item.niche.subtitle;
    document.getElementById("modal-usecase").textContent = item.niche.buyerUseCase;

    const badges = document.getElementById("modal-badges");
    badges.replaceChildren(
      el("span", { class: "badge badge-muted", text: `Permintaan ${item.niche.demandScore}/100` }),
      competitionBadge(item.niche.competition),
      el("span", { class: "badge badge-blue", text: formatLabel(item.niche.format) }),
      el("span", { class: "badge badge-muted", text: `Kategori #${item.niche.categoryId} (${M.ADOBE_CATEGORIES[item.niche.categoryId] || "Stock"})` })
    );

    const angles = document.getElementById("modal-angles");
    angles.replaceChildren(...item.niche.antiSimilarAngles.map((a) => el("li", { text: a })));

    const risks = document.getElementById("modal-risks");
    risks.replaceChildren(...item.niche.rejectRisks.map((r) => el("li", { text: r })));

    const kwBox = document.getElementById("modal-keywords");
    kwBox.replaceChildren(...item.niche.keywords.map((kw) => el("span", { class: "kw-pill", text: kw })));

    document.getElementById("niche-modal").classList.add("open");
  }

  function closeNicheModal() {
    document.getElementById("niche-modal").classList.remove("open");
  }
  document.getElementById("modal-close").addEventListener("click", closeNicheModal);
  document.getElementById("niche-modal").addEventListener("click", (e) => {
    if (e.target.id === "niche-modal") closeNicheModal();
  });
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && document.getElementById("niche-modal").classList.contains("open")) {
      closeNicheModal();
    }
  });
  document.getElementById("modal-copy-kw").addEventListener("click", () => {
    if (currentModalNiche) copyText(currentModalNiche.keywords.join(", "), "Keyword");
  });
  document.getElementById("modal-to-brief").addEventListener("click", () => {
    if (!currentModalNiche) return;
    document.getElementById("brief-topic").value = currentModalNiche.basePromptSubject;
    document.getElementById("brief-format").value = currentModalNiche.format;
    closeNicheModal();
    switchMarketSub("brief");
    runGenerateBrief();
  });

  function renderNiches() {
    const query = (document.getElementById("market-search").value || "").trim().toLowerCase();
    const filtered = evaluatedNiches.filter((item) => {
      const okFilter =
        activeFilter === "ALL" ||
        (activeFilter === "UPLOAD_NOW" && item.windowStatus === "UPLOAD_NOW") ||
        (activeFilter === "LOW_COMP" && item.niche.competition === "LOW") ||
        (activeFilter === "EVERGREEN" && item.windowStatus === "EVERGREEN") ||
        (activeFilter === "VIDEO_LOOP" && item.niche.format === "VIDEO_LOOP");
      if (!okFilter) return false;
      if (!query) return true;
      return (
        item.niche.title.toLowerCase().includes(query) ||
        item.niche.subtitle.toLowerCase().includes(query) ||
        item.niche.peakEventLabel.toLowerCase().includes(query) ||
        item.niche.keywords.some((k) => k.toLowerCase().includes(query))
      );
    });

    const grid = document.getElementById("niche-grid");
    if (!filtered.length) {
      grid.replaceChildren(el("div", { class: "card muted", text: "Tidak ada niche yang cocok dengan pencarian Anda." }));
      return;
    }

    grid.replaceChildren(
      ...filtered.map((item) =>
        el(
          "article",
          {
            class: "niche-card",
            role: "button",
            tabindex: "0",
            onclick: () => openNicheModal(item),
            onkeydown: (e) => {
              if (e.key === "Enter" || e.key === " ") {
                e.preventDefault();
                openNicheModal(item);
              }
            }
          },
          el("div", { class: "row between" }, statusBadge(item.windowStatus, item.windowLabel), el("span", { class: "small muted", text: `${item.niche.demandScore}/100` })),
          el("h3", { text: item.niche.title }),
          el("p", { text: item.niche.subtitle }),
          el("div", { class: "row", style: "margin-top:auto;" }, competitionBadge(item.niche.competition), el("span", { class: "badge badge-muted", text: formatLabel(item.niche.format) }))
        )
      )
    );
  }

  document.getElementById("market-search").addEventListener("input", renderNiches);
  document.querySelectorAll("#market-filters .chip").forEach((chip) => {
    chip.addEventListener("click", () => {
      activeFilter = chip.dataset.filter;
      document.querySelectorAll("#market-filters .chip").forEach((c) => c.classList.toggle("active", c === chip));
      renderNiches();
    });
  });

  // Populate brief selectors
  function initBriefSelectors() {
    const fmtSel = document.getElementById("brief-format");
    fmtSel.replaceChildren(...M.FORMATS.map((f) => el("option", { value: f.id, text: f.label })));
    const buyerSel = document.getElementById("brief-buyer");
    buyerSel.replaceChildren(...M.BUYER_PERSONAS.map((b) => el("option", { value: b.id, text: b.label })));
    const moodSel = document.getElementById("brief-mood");
    moodSel.replaceChildren(...M.MOOD_STYLES.map((m) => el("option", { value: m.id, text: m.label })));
  }

  function applyMetadataPack(pack) {
    appliedMetadataPack = pack;
    const banner = document.getElementById("qc-meta-banner");
    banner.style.display = "flex";
    document.getElementById("qc-meta-label").textContent = ` ${pack.label} • Kategori #${pack.categoryId}`;
    toast("Metadata SEO diterapkan untuk Ekspor CSV di tab QC.");
  }

  document.getElementById("qc-meta-clear").addEventListener("click", () => {
    appliedMetadataPack = null;
    document.getElementById("qc-meta-banner").style.display = "none";
  });

  function runGenerateBrief() {
    const topic = document.getElementById("brief-topic").value;
    const formatId = document.getElementById("brief-format").value;
    const buyerId = document.getElementById("brief-buyer").value;
    const moodId = document.getElementById("brief-mood").value;
    const brief = M.generateBrief(topic, formatId, buyerId, moodId);

    const out = document.getElementById("brief-output");
    out.style.display = "block";

    const headerCard = el(
      "div",
      { class: "card stack" },
      el(
        "div",
        { class: "row between" },
        el(
          "div",
          {},
          el("span", { class: "badge badge-green", text: `Skor Kesiapan SEO: ${brief.readinessScore}/100` }),
          el("span", { class: "badge badge-blue", style: "margin-left:8px;", text: `Kategori Adobe #${brief.categoryId}` })
        ),
        el("button", {
          class: "btn btn-primary btn-sm",
          type: "button",
          text: "Pakai untuk Ekspor CSV QC",
          onclick: () => applyMetadataPack({
            label: brief.titles[0],
            title: brief.titles[0],
            keywords: brief.keywords.join(", "),
            categoryId: brief.categoryId
          })
        })
      ),
      brief.bannedWordsRemoved.length
        ? el("div", { class: "small", style: "color:#fca5a5;", text: `Kata rawan ditolak dihapus otomatis: ${brief.bannedWordsRemoved.join(", ")}` })
        : el("div", { class: "small", style: "color:var(--green);", text: "Aman: Tidak ada kata merek/spam yang terdeteksi." }),
      el("strong", { text: "3 Opsi Judul SEO" }),
      ...brief.titles.map((t) =>
        el(
          "div",
          { class: "row between", style: "background:var(--surface-2); padding:10px 12px; border-radius:8px; border:1px solid var(--border);" },
          el("span", { class: "small", style: "flex:1;", text: t }),
          el("button", { class: "btn btn-sm", type: "button", text: "Salin", onclick: () => copyText(t, "Judul SEO") })
        )
      ),
      el(
        "div",
        { class: "row between" },
        el("strong", { text: `${brief.keywords.length} Keyword Unik (Siap Paste)` }),
        el("button", { class: "btn btn-sm", type: "button", text: "Salin Semua Keyword", onclick: () => copyText(brief.keywords.join(", "), "Keyword") })
      ),
      el("div", { class: "kw-cloud" }, ...brief.keywords.map((kw) => el("span", { class: "kw-pill", text: kw })))
    );

    const promptCard = el(
      "div",
      { class: "card stack" },
      el("strong", { text: "3 Konsep Prompt Beda Sudut (Anti-Similar Content)" }),
      el(
        "div",
        { class: "grid-3" },
        ...brief.promptVariants.map((p) =>
          el(
            "div",
            { class: "stack", style: "background:var(--surface-2); padding:12px; border-radius:10px; border:1px solid var(--border);" },
            el("div", { style: "font-weight:700; font-size:13px; color:var(--amber);", text: p.label }),
            el("div", { class: "small muted", text: p.angleSummary }),
            el("div", { class: "small", style: "flex:1;", text: p.promptText }),
            el("button", { class: "btn btn-sm", type: "button", text: "Salin Prompt", onclick: () => copyText(p.promptText, p.label) })
          )
        )
      )
    );

    out.replaceChildren(headerCard, promptCard);
  }
  document.getElementById("brief-generate-btn").addEventListener("click", runGenerateBrief);

  // ---------- TILED 2D UPSCALER ----------
  let upscaleSrcFile = null;
  let upscaleSrcImg = null;
  let upscaleSrcUrl = null;
  let upscaleResultCanvas = null;
  let upscaleCancelFlag = false;

  const upDrop = document.getElementById("upscale-dropzone");
  const upInput = document.getElementById("upscale-file");
  const upPreview = document.getElementById("upscale-preview-canvas");
  const upRunBtn = document.getElementById("upscale-run-btn");
  const upCancelBtn = document.getElementById("upscale-cancel-btn");
  const upDlPng = document.getElementById("upscale-dl-png");
  const upDlJpg = document.getElementById("upscale-dl-jpg");

  function computeSafeDims(srcW, srcH, scale) {
    let targetW = Math.max(1, Math.round(srcW * scale));
    let targetH = Math.max(1, Math.round(srcH * scale));
    let capped = false;
    if (targetW * targetH > MAX_OUTPUT_PIXELS) {
      const ratio = Math.sqrt(MAX_OUTPUT_PIXELS / (targetW * targetH));
      targetW = Math.max(1, Math.floor(targetW * ratio));
      targetH = Math.max(1, Math.floor(targetH * ratio));
      capped = true;
    }
    return { targetW, targetH, capped };
  }

  function updateUpscaleEstimate() {
    if (!upscaleSrcImg) return;
    const scale = parseInt(document.getElementById("upscale-scale").value, 10);
    const tile = parseInt(document.getElementById("upscale-tile").value, 10);
    const sw = upscaleSrcImg.naturalWidth;
    const sh = upscaleSrcImg.naturalHeight;
    const { targetW, targetH, capped } = computeSafeDims(sw, sh, scale);
    const cols = Math.ceil(targetW / tile);
    const rows = Math.ceil(targetH / tile);
    const mp = ((targetW * targetH) / 1_000_000).toFixed(1);
    document.getElementById("upscale-estimate").textContent =
      `Sumber ${sw}×${sh} → ${targetW}×${targetH} (${mp} MP) • ${cols}×${rows} ubin (${cols * rows} total)${capped ? " • Dibatasi aman 64 MP" : ""}`;
  }

  function drawPreviewFitted(canvasSource) {
    const ctx = upPreview.getContext("2d");
    const cw = upPreview.width;
    const ch = upPreview.height;
    ctx.fillStyle = "#08090b";
    ctx.fillRect(0, 0, cw, ch);
    const sw = canvasSource.naturalWidth || canvasSource.width;
    const sh = canvasSource.naturalHeight || canvasSource.height;
    const scale = Math.min(cw / sw, ch / sh);
    const dw = sw * scale;
    const dh = sh * scale;
    ctx.imageSmoothingEnabled = true;
    ctx.imageSmoothingQuality = "high";
    ctx.drawImage(canvasSource, (cw - dw) / 2, (ch - dh) / 2, dw, dh);
  }

  async function setUpscaleFile(file) {
    if (!file || !file.type.startsWith("image/")) {
      toast("Pilih file gambar yang valid.");
      return;
    }
    try {
      const loaded = await loadImageFromFile(file);
      if (upscaleSrcUrl) URL.revokeObjectURL(upscaleSrcUrl);
      upscaleCancelFlag = true;
      upscaleSrcFile = file;
      upscaleSrcImg = loaded.img;
      upscaleSrcUrl = loaded.url;
      if (upscaleResultCanvas) {
        upscaleResultCanvas.width = 0;
        upscaleResultCanvas.height = 0;
      }
      upscaleResultCanvas = null;
      upRunBtn.disabled = false;
      upDlPng.disabled = true;
      upDlJpg.disabled = true;
      document.getElementById("upscale-meta-badge").textContent = `${loaded.img.naturalWidth}×${loaded.img.naturalHeight}`;
      document.getElementById("upscale-result-info").textContent = `File: ${file.name} • Siap diproses secara ubin-ubin 2D.`;
      drawPreviewFitted(loaded.img);
      updateUpscaleEstimate();
    } catch (err) {
      toast(err.message);
    }
  }

  upDrop.addEventListener("click", () => upInput.click());
  upInput.addEventListener("change", (e) => {
    const file = e.target.files[0];
    e.target.value = "";
    if (file) setUpscaleFile(file);
  });
  ["dragover", "dragenter"].forEach((ev) => upDrop.addEventListener(ev, (e) => { e.preventDefault(); upDrop.classList.add("dragover"); }));
  ["dragleave", "drop"].forEach((ev) => upDrop.addEventListener(ev, () => upDrop.classList.remove("dragover")));
  upDrop.addEventListener("drop", (e) => {
    e.preventDefault();
    if (e.dataTransfer.files[0]) setUpscaleFile(e.dataTransfer.files[0]);
  });
  document.getElementById("upscale-scale").addEventListener("change", updateUpscaleEstimate);
  document.getElementById("upscale-tile").addEventListener("change", updateUpscaleEstimate);

  let sharpenScratch = new Uint8ClampedArray(0);
  function applySharpenTile(ctx, width, height, strength) {
    if (strength <= 0) return;
    const imgData = ctx.getImageData(0, 0, width, height);
    const src = imgData.data;
    const len = src.length;
    if (sharpenScratch.length < len) sharpenScratch = new Uint8ClampedArray(len);
    const out = sharpenScratch.subarray(0, len);
    out.set(src);
    const stride = width * 4;
    const maxY = height - 1;
    const maxX = width - 1;
    for (let y = 1; y < maxY; y++) {
      let i = y * stride + 4;
      for (let x = 1; x < maxX; x++, i += 4) {
        const up = i - stride;
        const dn = i + stride;
        const lf = i - 4;
        const rt = i + 4;

        const r = src[i];
        const rAvg = (src[up] + src[dn] + src[lf] + src[rt]) * 0.25;
        out[i] = r + (r - rAvg) * strength;

        const g = src[i + 1];
        const gAvg = (src[up + 1] + src[dn + 1] + src[lf + 1] + src[rt + 1]) * 0.25;
        out[i + 1] = g + (g - gAvg) * strength;

        const b = src[i + 2];
        const bAvg = (src[up + 2] + src[dn + 2] + src[lf + 2] + src[rt + 2]) * 0.25;
        out[i + 2] = b + (b - bAvg) * strength;
      }
    }
    src.set(out);
    ctx.putImageData(imgData, 0, 0);
  }

  async function runTiledUpscale() {
    if (!upscaleSrcImg) return;
    const srcImg = upscaleSrcImg;
    const scale = parseInt(document.getElementById("upscale-scale").value, 10);
    const tileSize = parseInt(document.getElementById("upscale-tile").value, 10);
    const mode = document.getElementById("upscale-mode").value;
    const strength = mode === "sharp" ? 0.85 : mode === "clean" ? 0.3 : 0.55;
    const halo = 4;

    const srcW = srcImg.naturalWidth;
    const srcH = srcImg.naturalHeight;
    const { targetW, targetH, capped } = computeSafeDims(srcW, srcH, scale);
    const scaleX = targetW / srcW;
    const scaleY = targetH / srcH;

    const cols = Math.ceil(targetW / tileSize);
    const rows = Math.ceil(targetH / tileSize);
    const totalTiles = cols * rows;

    upscaleCancelFlag = false;
    upRunBtn.disabled = true;
    upCancelBtn.style.display = "inline-flex";
    upDlPng.disabled = true;
    upDlJpg.disabled = true;
    const pBox = document.getElementById("upscale-progress-box");
    const pBar = document.getElementById("upscale-progress-bar");
    const pTxt = document.getElementById("upscale-progress-text");
    const pPct = document.getElementById("upscale-progress-pct");
    pBox.style.display = "flex";
    pBar.style.width = "0%";
    pPct.textContent = "0%";

    const outCanvas = document.createElement("canvas");
    const tileCanvas = document.createElement("canvas");
    let finished = false;
    try {
      outCanvas.width = targetW;
      outCanvas.height = targetH;
      const outCtx = outCanvas.getContext("2d");
      const tileCtx = tileCanvas.getContext("2d", { willReadFrequently: true });
      if (!outCtx || !tileCtx) throw new Error("Gagal membuat kanvas render di browser.");

      let done = 0;
      const t0 = performance.now();

      for (let r = 0; r < rows; r++) {
        for (let c = 0; c < cols; c++) {
          if (upscaleCancelFlag || upscaleSrcImg !== srcImg) {
            pTxt.textContent = "Dibatalkan.";
            outCanvas.width = 0;
            outCanvas.height = 0;
            return;
          }
          const dx = c * tileSize;
          const dy = r * tileSize;
          const dw = Math.min(tileSize, targetW - dx);
          const dh = Math.min(tileSize, targetH - dy);

          const padDx = Math.max(0, dx - halo);
          const padDy = Math.max(0, dy - halo);
          const padRight = Math.min(targetW, dx + dw + halo);
          const padBottom = Math.min(targetH, dy + dh + halo);
          const padW = padRight - padDx;
          const padH = padBottom - padDy;

          const sx = Math.max(0, Math.min(srcW - 1, padDx / scaleX));
          const sy = Math.max(0, Math.min(srcH - 1, padDy / scaleY));
          const sw = Math.max(1, Math.min(srcW - sx, padW / scaleX));
          const sh = Math.max(1, Math.min(srcH - sy, padH / scaleY));

          if (tileCanvas.width !== padW) tileCanvas.width = padW;
          if (tileCanvas.height !== padH) tileCanvas.height = padH;
          tileCtx.imageSmoothingEnabled = true;
          tileCtx.imageSmoothingQuality = "high";
          tileCtx.drawImage(srcImg, sx, sy, sw, sh, 0, 0, padW, padH);
          applySharpenTile(tileCtx, padW, padH, strength);

          outCtx.drawImage(tileCanvas, dx - padDx, dy - padDy, dw, dh, dx, dy, dw, dh);

          done++;
          const pct = Math.round((done / totalTiles) * 100);
          pBar.style.width = `${pct}%`;
          pPct.textContent = `${pct}%`;
          pTxt.textContent = `Merender ubin ${done}/${totalTiles} (baris ${r + 1}/${rows}, kolom ${c + 1}/${cols})...`;
          await new Promise((res) => setTimeout(res, 0));
        }
      }

      const elapsed = ((performance.now() - t0) / 1000).toFixed(2);
      if (upscaleResultCanvas) {
        upscaleResultCanvas.width = 0;
        upscaleResultCanvas.height = 0;
      }
      upscaleResultCanvas = outCanvas;
      drawPreviewFitted(outCanvas);
      const mp = ((targetW * targetH) / 1_000_000).toFixed(1);
      document.getElementById("upscale-meta-badge").textContent = `${targetW}×${targetH} (${mp} MP)`;
      document.getElementById("upscale-result-info").textContent =
        `Selesai dalam ${elapsed} dtk • ${cols}×${rows} ubin (${totalTiles} total)${capped ? " • Dibatasi aman 64 MP" : ""}.`;
      pTxt.textContent = `Selesai! ${totalTiles} ubin berhasil digabung tanpa sambungan.`;
      finished = true;
      toast(`Upscale ${scale}× selesai (${targetW}×${targetH}).`);
    } catch (err) {
      outCanvas.width = 0;
      outCanvas.height = 0;
      pTxt.textContent = `Gagal merender: ${err.message || "memori penuh"}`;
      toast("Upscale gagal. Coba ukuran ubin lebih kecil atau skala 2×.");
    } finally {
      tileCanvas.width = 0;
      tileCanvas.height = 0;
      sharpenScratch = new Uint8ClampedArray(0);
      upRunBtn.disabled = !upscaleSrcImg;
      upCancelBtn.style.display = "none";
      if (finished) {
        upDlPng.disabled = false;
        upDlJpg.disabled = false;
      }
    }
  }

  upRunBtn.addEventListener("click", runTiledUpscale);
  upCancelBtn.addEventListener("click", () => { upscaleCancelFlag = true; });

  function exportUpscaled(mime, ext, quality) {
    if (!upscaleResultCanvas) return;
    const base = (upscaleSrcFile?.name || "stockrender").replace(/\.[^.]+$/, "");
    upscaleResultCanvas.toBlob((blob) => {
      if (blob) downloadBlob(blob, `${base}-upscaled.${ext}`);
      else toast("Gagal mengekspor gambar. Coba format JPG atau skala lebih kecil.");
    }, mime, quality);
  }
  upDlPng.addEventListener("click", () => exportUpscaled("image/png", "png"));
  upDlJpg.addEventListener("click", () => exportUpscaled("image/jpeg", "jpg", 0.95));

  // ---------- QC & ANTI-SIMILAR INSPECTOR ----------
  let qcItems = [];
  const qcDrop = document.getElementById("qc-dropzone");
  const qcInput = document.getElementById("qc-files");
  const qcExportBtn = document.getElementById("qc-export-csv");
  const qcClearBtn = document.getElementById("qc-clear-btn");

  function computeDHash(img) {
    const c = document.createElement("canvas");
    c.width = 9;
    c.height = 8;
    const ctx = c.getContext("2d", { willReadFrequently: true });
    ctx.drawImage(img, 0, 0, 9, 8);
    const data = ctx.getImageData(0, 0, 9, 8).data;
    const gray = [];
    for (let i = 0; i < data.length; i += 4) {
      gray.push(0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2]);
    }
    const bits = [];
    for (let y = 0; y < 8; y++) {
      for (let x = 0; x < 8; x++) {
        bits.push(gray[y * 9 + x] < gray[y * 9 + x + 1] ? 1 : 0);
      }
    }
    return bits;
  }

  function hamming(a, b) {
    let d = 0;
    for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) d++;
    return d;
  }

  function analyzeImageMetrics(img) {
    const w = img.naturalWidth;
    const h = img.naturalHeight;
    const mp = (w * h) / 1_000_000;

    // Sample down to max 320px for fast deterministic QC metrics
    const maxS = 320;
    const scale = Math.min(1, maxS / Math.max(w, h));
    const sw = Math.max(16, Math.round(w * scale));
    const sh = Math.max(16, Math.round(h * scale));
    const c = document.createElement("canvas");
    c.width = sw;
    c.height = sh;
    const ctx = c.getContext("2d", { willReadFrequently: true });
    ctx.drawImage(img, 0, 0, sw, sh);
    const data = ctx.getImageData(0, 0, sw, sh).data;
    const luma = new Float32Array(sw * sh);
    let clippedHi = 0;
    let clippedLo = 0;
    for (let i = 0; i < sw * sh; i++) {
      const p = i * 4;
      const y = 0.299 * data[p] + 0.587 * data[p + 1] + 0.114 * data[p + 2];
      luma[i] = y;
      if (y >= 252) clippedHi++;
      if (y <= 3) clippedLo++;
    }
    let lapSum = 0;
    let lapSq = 0;
    let count = 0;
    for (let y = 1; y < sh - 1; y++) {
      for (let x = 1; x < sw - 1; x++) {
        const i = y * sw + x;
        const lap = -4 * luma[i] + luma[i - 1] + luma[i + 1] + luma[i - sw] + luma[i + sw];
        lapSum += lap;
        lapSq += lap * lap;
        count++;
      }
    }
    const mean = lapSum / Math.max(1, count);
    const sharpnessVar = lapSq / Math.max(1, count) - mean * mean;
    const clipRatio = (clippedHi + clippedLo) / (sw * sh);

    const issues = [];
    let score = 100;
    if (mp < 4.0) {
      issues.push(`Resolusi ${mp.toFixed(1)} MP (< 4 MP minimum Adobe Stock)`);
      score -= 40;
    }
    if (sharpnessVar < 80) {
      issues.push("Terindikasi agak blur / kurang tajam");
      score -= 22;
    }
    if (clipRatio > 0.12) {
      issues.push(`Eksposur clipping ${(clipRatio * 100).toFixed(0)}%`);
      score -= 15;
    }
    score = Math.max(15, Math.min(100, Math.round(score)));
    const verdict = mp < 4.0 || score < 55 ? "REJECT_RISK" : score < 80 ? "CHECK" : "READY";

    return {
      width: w,
      height: h,
      mp,
      sharpnessVar: Math.round(sharpnessVar),
      clipPct: Math.round(clipRatio * 100),
      dHash: computeDHash(img),
      issues,
      score,
      verdict,
      clusterId: null,
      isClusterWinner: false
    };
  }

  function clusterQcItems() {
    qcItems.forEach((it) => { it.clusterId = null; it.isClusterWinner = false; });
    let nextCluster = 1;
    for (let i = 0; i < qcItems.length; i++) {
      if (qcItems[i].clusterId !== null) continue;
      const members = [qcItems[i]];
      for (let j = i + 1; j < qcItems.length; j++) {
        if (qcItems[j].clusterId !== null) continue;
        if (hamming(qcItems[i].dHash, qcItems[j].dHash) <= SIMILAR_DHASH_THRESHOLD) {
          members.push(qcItems[j]);
        }
      }
      if (members.length > 1) {
        const cid = nextCluster++;
        members.sort((a, b) => b.score - a.score || b.mp - a.mp);
        members.forEach((m, idx) => {
          m.clusterId = cid;
          m.isClusterWinner = idx === 0;
        });
      }
    }
  }

  function renderQc() {
    const summary = document.getElementById("qc-summary");
    const list = document.getElementById("qc-list");
    if (!qcItems.length) {
      summary.style.display = "none";
      qcExportBtn.disabled = true;
      qcClearBtn.disabled = true;
      list.replaceChildren();
      return;
    }
    summary.style.display = "grid";
    qcExportBtn.disabled = false;
    qcClearBtn.disabled = false;

    const ready = qcItems.filter((it) => it.verdict === "READY" && (!it.clusterId || it.isClusterWinner)).length;
    const check = qcItems.filter((it) => it.verdict === "CHECK" && (!it.clusterId || it.isClusterWinner)).length;
    const risk = qcItems.length - ready - check;

    document.getElementById("qc-stat-total").textContent = String(qcItems.length);
    document.getElementById("qc-stat-ready").textContent = String(ready);
    document.getElementById("qc-stat-check").textContent = String(check);
    document.getElementById("qc-stat-risk").textContent = String(risk);

    list.replaceChildren(
      ...qcItems.map((it) => {
        const isDuplicateLoser = it.clusterId !== null && !it.isClusterWinner;
        const badge = isDuplicateLoser
          ? el("span", { class: "badge badge-red", text: `MIRIP #${it.clusterId} (Lewati)` })
          : it.clusterId !== null
            ? el("span", { class: "badge badge-green", text: `TERBAIK #${it.clusterId}` })
            : it.verdict === "READY"
              ? el("span", { class: "badge badge-green", text: "SIAP UPLOAD" })
              : it.verdict === "CHECK"
                ? el("span", { class: "badge badge-amber", text: "PERLU CEK" })
                : el("span", { class: "badge badge-red", text: "RISIKO DITOLAK" });

        return el(
          "div",
          { class: "qc-card" },
          el("img", { class: "qc-thumb", src: it.thumbUrl, alt: it.name }),
          el(
            "div",
            { class: "stack", style: "gap:6px;" },
            el("div", { class: "row between" }, el("strong", { text: it.name }), badge),
            el(
              "div",
              { class: "small muted" },
              `${it.width}×${it.height} (${it.mp.toFixed(1)} MP) • Skor ${it.score}/100 • Tajam ${it.sharpnessVar} • Clipping ${it.clipPct}%`
            ),
            it.issues.length
              ? el("div", { class: "small", style: "color:#fca5a5;", text: it.issues.join(" • ") })
              : el("div", { class: "small", style: "color:var(--green);", text: "Lolos cek dasar resolusi, ketajaman & eksposur." }),
            it.mp < 4.0
              ? el("div", {}, el("button", {
                  class: "btn btn-sm btn-primary",
                  type: "button",
                  text: "Kirim ke Upscale (Lolos 4 MP+)",
                  onclick: () => {
                    switchTab("upscale");
                    setUpscaleFile(it.file);
                  }
                }))
              : null
          )
        );
      })
    );
  }

  async function addQcFiles(fileList) {
    const remaining = MAX_QC_FILES - qcItems.length;
    if (remaining <= 0) {
      toast(`Batas ${MAX_QC_FILES} gambar per sesi tercapai. Bersihkan daftar terlebih dahulu.`);
      return;
    }
    const imageFiles = Array.from(fileList || []).filter((f) => f.type.startsWith("image/"));
    const files = imageFiles.slice(0, remaining);
    if (!files.length) return;
    let okCount = 0;
    for (const file of files) {
      try {
        const loaded = await loadImageFromFile(file);
        const metrics = analyzeImageMetrics(loaded.img);
        qcItems.push({ file, name: file.name, thumbUrl: loaded.url, ...metrics });
        okCount++;
      } catch (err) {
        toast(err.message);
      }
    }
    clusterQcItems();
    renderQc();
    if (okCount > 0) {
      const skipped = imageFiles.length - files.length;
      toast(
        skipped > 0
          ? `${okCount} gambar diperiksa (${skipped} dilewati, batas ${MAX_QC_FILES}).`
          : `${okCount} gambar selesai diperiksa.`
      );
    }
  }

  qcDrop.addEventListener("click", () => qcInput.click());
  qcInput.addEventListener("change", (e) => {
    const files = e.target.files ? Array.from(e.target.files) : [];
    e.target.value = "";
    if (files.length) addQcFiles(files);
  });
  ["dragover", "dragenter"].forEach((ev) => qcDrop.addEventListener(ev, (e) => { e.preventDefault(); qcDrop.classList.add("dragover"); }));
  ["dragleave", "drop"].forEach((ev) => qcDrop.addEventListener(ev, () => qcDrop.classList.remove("dragover")));
  qcDrop.addEventListener("drop", (e) => {
    e.preventDefault();
    addQcFiles(e.dataTransfer.files);
  });

  qcClearBtn.addEventListener("click", () => {
    qcItems.forEach((it) => URL.revokeObjectURL(it.thumbUrl));
    qcItems = [];
    renderQc();
  });

  qcExportBtn.addEventListener("click", () => {
    const winners = qcItems.filter(
      (it) => it.verdict === "READY" || (it.verdict === "CHECK" && it.clusterId === null) || (it.clusterId !== null && it.isClusterWinner && it.verdict !== "REJECT_RISK")
    );
    if (!winners.length) {
      toast("Tidak ada file pemenang lolos QC untuk diekspor.");
      return;
    }
    const rows = ["Filename,Title,Keywords,Category,Releases"];
    winners.forEach((it, idx) => {
      const safeName = it.name.replace(/[^a-zA-Z0-9._\-\s]/g, "").replace(/\s+/g, "_") || `asset_${idx + 1}.jpg`;
      const defaultTitle = safeName.replace(/\.[^.]+$/, "").replace(/[_-]+/g, " ");
      const title = appliedMetadataPack
        ? (winners.length > 1 && idx > 0 ? `${appliedMetadataPack.title} (${idx + 1})` : appliedMetadataPack.title)
        : defaultTitle;
      const kw = appliedMetadataPack ? appliedMetadataPack.keywords : "";
      const cat = appliedMetadataPack ? appliedMetadataPack.categoryId : 8;
      rows.push(`${M.csvEscape(safeName)},${M.csvEscape(title)},${M.csvEscape(kw)},${cat},`);
    });
    downloadBlob(new Blob([rows.join("\r\n") + "\r\n"], { type: "text/csv;charset=utf-8" }), "stockrender-adobe-stock.csv");
    toast(`CSV diekspor (${winners.length} file lolos QC).`);
  });

  // ---------- HTML STUDIO ----------
  const TEMPLATES = {
    waves: `<!doctype html><html><head><style>
html,body{margin:0;height:100%;background:#0a0b0e;overflow:hidden}canvas{display:block;width:100%;height:100%}
</style></head><body><canvas id="c"></canvas><script>
const c=document.getElementById('c'),x=c.getContext('2d');
function resize(){c.width=innerWidth;c.height=innerHeight}addEventListener('resize',resize);resize();
let t=0;function draw(){t+=0.015;x.fillStyle='#0a0b0e';x.fillRect(0,0,c.width,c.height);
for(let i=0;i<7;i++){x.beginPath();for(let px=0;px<=c.width;px+=12){const py=c.height*0.5+Math.sin(px*0.004+t+i*0.55)*(60+i*14)+Math.cos(px*0.002-t*0.6)*32;
px===0?x.moveTo(px,py):x.lineTo(px,py)}x.strokeStyle='rgba(245,166,35,'+(0.16+i*0.08)+')';x.lineWidth=3+i*0.6;x.stroke()}
requestAnimationFrame(draw)}draw();
</script></body></html>`,
    grid: `<!doctype html><html><head><style>
html,body{margin:0;height:100%;background:#060c18;overflow:hidden}canvas{display:block;width:100%;height:100%}
</style></head><body><canvas id="c"></canvas><script>
const c=document.getElementById('c'),x=c.getContext('2d');
function resize(){c.width=innerWidth;c.height=innerHeight}addEventListener('resize',resize);resize();
let t=0;function draw(){t+=0.025;x.fillStyle='#060c18';x.fillRect(0,0,c.width,c.height);
const step=46;for(let gx=step/2;gx<c.width;gx+=step){for(let gy=step/2;gy<c.height;gy+=step){
const pulse=0.5+0.5*Math.sin(t+gx*0.012+gy*0.01);x.fillStyle='rgba(56,189,248,'+(0.15+pulse*0.7)+')';
x.beginPath();x.arc(gx,gy,1.8+pulse*3.2,0,Math.PI*2);x.fill()}}requestAnimationFrame(draw)}draw();
</script></body></html>`,
    liquid: `<!doctype html><html><head><style>
html,body{margin:0;height:100%;background:#11131a;overflow:hidden}canvas{display:block;width:100%;height:100%}
</style></head><body><canvas id="c"></canvas><script>
const c=document.getElementById('c'),x=c.getContext('2d');
function resize(){c.width=innerWidth;c.height=innerHeight}addEventListener('resize',resize);resize();
let t=0;function draw(){t+=0.01;const w=c.width,h=c.height;x.fillStyle='#0e1018';x.fillRect(0,0,w,h);
const blobs=[[0.3+0.15*Math.sin(t),0.4+0.1*Math.cos(t*1.2),'rgba(245,166,35,0.45)'],[0.7+0.15*Math.cos(t*0.8),0.55+0.12*Math.sin(t),'rgba(56,189,248,0.38)'],[0.5+0.1*Math.sin(t*1.3),0.3+0.15*Math.cos(t*0.9),'rgba(167,139,250,0.35)']];
blobs.forEach(([bx,by,col])=>{const g=x.createRadialGradient(bx*w,by*h,10,bx*w,by*h,Math.max(w,h)*0.45);g.addColorStop(0,col);g.addColorStop(1,'rgba(0,0,0,0)');x.fillStyle=g;x.fillRect(0,0,w,h)});
requestAnimationFrame(draw)}draw();
</script></body></html>`
  };

  const studioCode = document.getElementById("studio-code");
  const studioPreview = document.getElementById("studio-preview");
  async function runStudioPreview() {
    const html = studioCode.value;
    try {
      const resp = await fetch("/api/sandbox-preview", {
        method: "POST",
        headers: {
          "Content-Type": "text/html; charset=utf-8",
          "X-StockRender-Local": "1"
        },
        body: html
      });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      studioPreview.removeAttribute("srcdoc");
      studioPreview.src = `/sandbox/preview?t=${Date.now()}`;
    } catch {
      studioPreview.srcdoc = html;
    }
  }
  document.getElementById("studio-template").addEventListener("change", (e) => {
    studioCode.value = TEMPLATES[e.target.value] || TEMPLATES.waves;
    runStudioPreview();
  });
  document.getElementById("studio-run-btn").addEventListener("click", runStudioPreview);
  document.getElementById("studio-copy-html").addEventListener("click", () => copyText(studioCode.value, "Kode HTML"));
  document.getElementById("studio-dl-html").addEventListener("click", () => {
    downloadBlob(new Blob([studioCode.value], { type: "text/html;charset=utf-8" }), "stockrender-animation.html");
  });
  document.getElementById("studio-export-frame").addEventListener("click", () => {
    if (studioPreview.requestFullscreen) studioPreview.requestFullscreen();
  });

  // ---------- SYSTEM GPU INFO ----------
  async function loadSystemGpuInfo() {
    const badge = document.getElementById("gpu-mode-badge");
    const nameEl = document.getElementById("gpu-name-text");
    if (!badge || !nameEl) return;
    try {
      const resp = await fetch("/api/system-info", { cache: "no-store" });
      if (!resp.ok) throw new Error("unavailable");
      const info = await resp.json();
      badge.textContent = info.renderModeLabel || "Mode Aman";
      badge.className = info.incompleteVulkan || info.renderMode === "gl" || info.renderMode === "software"
        ? "badge badge-green"
        : "badge badge-amber";
      nameEl.textContent = info.gpuSummary
        ? `${info.gpuSummary}${info.incompleteVulkan ? " • Fallback aktif" : ""}`
        : "GPU lokal aktif";
    } catch {
      badge.textContent = "Mode Browser Standar";
      nameEl.textContent = "Gunakan stockrender --compat jika Vulkan bermasalah.";
    }
  }

  // ---------- INIT ----------
  renderH60Banner();
  renderNiches();
  initBriefSelectors();
  studioCode.value = TEMPLATES.waves;
  runStudioPreview();
  loadSystemGpuInfo();
})();
