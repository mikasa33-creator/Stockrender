package com.example.data.model

data class HtmlTemplate(
    val id: String,
    val name: String,
    val tag: String,
    val suggestedCategoryId: Int,
    val suggestedKeywords: String,
    val html: String
)

object HtmlStockTemplates {
    val ALL: List<HtmlTemplate> = listOf(
        HtmlTemplate(
            id = "gold_waves",
            name = "Gelombang Emas",
            tag = "Abstrak • Loop",
            suggestedCategoryId = 8,
            suggestedKeywords = "abstract, gold, wave, luxury, background, motion, dark, golden, particles, seamless, loop, elegant, modern",
            html = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<style>
  * { margin: 0; padding: 0; box-sizing: border-box; }
  html, body { width: 100%; height: 100%; overflow: hidden; background: #090b10; }
  canvas { display: block; width: 100vw; height: 100vh; }
</style>
</head>
<body>
<canvas id="c"></canvas>
<script>
const canvas = document.getElementById('c');
const ctx = canvas.getContext('2d');
function resize() {
  canvas.width = window.innerWidth;
  canvas.height = window.innerHeight;
}
resize();
window.addEventListener('resize', resize);

function draw(now) {
  const t = now * 0.001;
  const w = canvas.width, h = canvas.height;
  const bg = ctx.createRadialGradient(w * 0.5, h * 0.48, w * 0.05, w * 0.5, h * 0.5, Math.max(w, h) * 0.72);
  bg.addColorStop(0, '#1e1911');
  bg.addColorStop(0.55, '#0d0f14');
  bg.addColorStop(1, '#050608');
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);

  const lines = 26;
  for (let i = 0; i < lines; i++) {
    const p = i / (lines - 1);
    ctx.beginPath();
    const alpha = 0.08 + Math.sin(p * Math.PI) * 0.52;
    ctx.strokeStyle = 'rgba(245,' + Math.round(150 + p * 70) + ',' + Math.round(35 + p * 65) + ',' + alpha.toFixed(3) + ')';
    ctx.lineWidth = Math.max(1.2, (1 - Math.abs(p - 0.5) * 1.4) * (w * 0.0022));
    const baseY = h * (0.28 + p * 0.46);
    const amp = h * (0.05 + Math.sin(p * Math.PI) * 0.09);
    for (let x = 0; x <= w; x += Math.max(8, Math.floor(w / 90))) {
      const nx = x / w;
      const y = baseY
        + Math.sin(nx * 5.2 + t * 0.9 + p * 3.1) * amp
        + Math.cos(nx * 2.8 - t * 0.55 + p * 5.0) * (amp * 0.45);
      if (x === 0) ctx.moveTo(x, y);
      else ctx.lineTo(x, y);
    }
    ctx.stroke();
  }

  for (let k = 0; k < 48; k++) {
    const seed = k * 13.37;
    const x = ((Math.sin(seed) * 0.5 + 0.5) + t * (0.012 + (k % 5) * 0.004)) % 1;
    const y = (Math.cos(seed * 1.7) * 0.5 + 0.5) + Math.sin(t * 0.8 + seed) * 0.04;
    const r = (0.0012 + (k % 4) * 0.0008) * Math.max(w, h);
    const a = 0.25 + 0.55 * (0.5 + 0.5 * Math.sin(t * 2.1 + seed));
    ctx.fillStyle = 'rgba(255,210,110,' + a.toFixed(3) + ')';
    ctx.beginPath();
    ctx.arc(x * w, y * h, r, 0, Math.PI * 2);
    ctx.fill();
  }
  requestAnimationFrame(draw);
}
requestAnimationFrame(draw);
</script>
</body>
</html>
            """.trimIndent()
        ),
        HtmlTemplate(
            id = "tech_plexus",
            name = "Jaringan Digital",
            tag = "Teknologi • Plexus",
            suggestedCategoryId = 19,
            suggestedKeywords = "technology, network, data, plexus, digital, futuristic, cyber, connection, nodes, blue, abstract, background, animation",
            html = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<style>
  * { margin: 0; padding: 0; }
  html, body { width: 100%; height: 100%; overflow: hidden; background: #050a14; }
  canvas { display: block; width: 100vw; height: 100vh; }
</style>
</head>
<body>
<canvas id="c"></canvas>
<script>
const canvas = document.getElementById('c');
const ctx = canvas.getContext('2d');
function resize() { canvas.width = window.innerWidth; canvas.height = window.innerHeight; }
resize();
window.addEventListener('resize', resize);

const nodes = Array.from({ length: 42 }, (_, i) => ({
  x: (Math.sin(i * 12.9898) * 43758.5453) % 1,
  y: (Math.sin(i * 78.233) * 19341.123) % 1,
  vx: Math.cos(i * 2.1) * 0.028,
  vy: Math.sin(i * 3.3) * 0.028,
  phase: i * 0.6
})).map(n => ({
  ...n,
  x: Math.abs(n.x),
  y: Math.abs(n.y)
}));

function draw(now) {
  const t = now * 0.001;
  const w = canvas.width, h = canvas.height;
  const g = ctx.createLinearGradient(0, 0, w, h);
  g.addColorStop(0, '#040914');
  g.addColorStop(0.5, '#08182e');
  g.addColorStop(1, '#040a17');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, w, h);

  const maxDist = Math.min(w, h) * 0.28;
  const pts = nodes.map(n => {
    let x = (n.x + n.vx * t) % 1;
    let y = (n.y + n.vy * t) % 1;
    if (x < 0) x += 1;
    if (y < 0) y += 1;
    return { x: x * w, y: y * h, pulse: 0.5 + 0.5 * Math.sin(t * 2.4 + n.phase) };
  });

  for (let i = 0; i < pts.length; i++) {
    for (let j = i + 1; j < pts.length; j++) {
      const dx = pts[i].x - pts[j].x;
      const dy = pts[i].y - pts[j].y;
      const d = Math.hypot(dx, dy);
      if (d < maxDist) {
        const a = (1 - d / maxDist) * 0.55;
        ctx.strokeStyle = 'rgba(56,189,248,' + a.toFixed(3) + ')';
        ctx.lineWidth = Math.max(1, w * 0.001);
        ctx.beginPath();
        ctx.moveTo(pts[i].x, pts[i].y);
        ctx.lineTo(pts[j].x, pts[j].y);
        ctx.stroke();
      }
    }
  }

  for (const p of pts) {
    const r = Math.max(2.2, w * 0.0028) * (0.85 + p.pulse * 0.5);
    ctx.fillStyle = 'rgba(125,227,255,' + (0.55 + p.pulse * 0.45).toFixed(3) + ')';
    ctx.beginPath();
    ctx.arc(p.x, p.y, r, 0, Math.PI * 2);
    ctx.fill();
  }
  requestAnimationFrame(draw);
}
requestAnimationFrame(draw);
</script>
</body>
</html>
            """.trimIndent()
        ),
        HtmlTemplate(
            id = "cinema_bokeh",
            name = "Bokeh Sinema",
            tag = "Hangat • Latar",
            suggestedCategoryId = 8,
            suggestedKeywords = "bokeh, lights, cinematic, warm, amber, blur, background, glowing, soft, particles, celebration, dreamy, overlay",
            html = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<style>
  * { margin: 0; padding: 0; }
  html, body { width: 100%; height: 100%; overflow: hidden; background: #0c0a0f; }
  canvas { display: block; width: 100vw; height: 100vh; }
</style>
</head>
<body>
<canvas id="c"></canvas>
<script>
const canvas = document.getElementById('c');
const ctx = canvas.getContext('2d');
function resize() { canvas.width = window.innerWidth; canvas.height = window.innerHeight; }
resize();
window.addEventListener('resize', resize);

const orbs = Array.from({ length: 24 }, (_, i) => ({
  x: (i * 0.37 + 0.13) % 1,
  y: (i * 0.61 + 0.07) % 1,
  r: 0.05 + (i % 6) * 0.025,
  sx: 0.015 + (i % 5) * 0.006,
  sy: 0.01 + (i % 4) * 0.005,
  warm: i % 3 !== 0,
  ph: i * 1.13
}));

function draw(now) {
  const t = now * 0.001;
  const w = canvas.width, h = canvas.height;
  const bg = ctx.createLinearGradient(0, 0, w, h);
  bg.addColorStop(0, '#120d16');
  bg.addColorStop(0.5, '#0b0c12');
  bg.addColorStop(1, '#1a120a');
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);

  ctx.globalCompositeOperation = 'screen';
  for (const o of orbs) {
    const cx = ((o.x + Math.sin(t * 0.4 + o.ph) * 0.09 + t * o.sx * 0.35) % 1) * w;
    const cy = ((o.y + Math.cos(t * 0.35 + o.ph) * 0.08 + t * o.sy * 0.25) % 1) * h;
    const rad = o.r * Math.min(w, h) * (0.9 + 0.15 * Math.sin(t * 1.2 + o.ph));
    const grad = ctx.createRadialGradient(cx, cy, rad * 0.08, cx, cy, rad);
    if (o.warm) {
      grad.addColorStop(0, 'rgba(255, 198, 92, 0.55)');
      grad.addColorStop(0.55, 'rgba(245, 138, 35, 0.22)');
      grad.addColorStop(1, 'rgba(245, 138, 35, 0)');
    } else {
      grad.addColorStop(0, 'rgba(94, 214, 232, 0.42)');
      grad.addColorStop(0.55, 'rgba(42, 138, 178, 0.18)');
      grad.addColorStop(1, 'rgba(42, 138, 178, 0)');
    }
    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.arc(cx, cy, rad, 0, Math.PI * 2);
    ctx.fill();
  }
  ctx.globalCompositeOperation = 'source-over';
  requestAnimationFrame(draw);
}
requestAnimationFrame(draw);
</script>
</body>
</html>
            """.trimIndent()
        ),
        HtmlTemplate(
            id = "aurora_mesh",
            name = "Gradien Aurora",
            tag = "Modern • Halus",
            suggestedCategoryId = 8,
            suggestedKeywords = "gradient, aurora, smooth, liquid, colorful, modern, abstract, background, presentation, corporate, motion, loop",
            html = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<style>
  * { margin: 0; padding: 0; }
  html, body { width: 100%; height: 100%; overflow: hidden; background: #070b12; }
  canvas { display: block; width: 100vw; height: 100vh; }
</style>
</head>
<body>
<canvas id="c"></canvas>
<script>
const canvas = document.getElementById('c');
const ctx = canvas.getContext('2d');
function resize() { canvas.width = window.innerWidth; canvas.height = window.innerHeight; }
resize();
window.addEventListener('resize', resize);

function blob(x, y, r, color) {
  const g = ctx.createRadialGradient(x, y, 0, x, y, r);
  g.addColorStop(0, color);
  g.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.arc(x, y, r, 0, Math.PI * 2);
  ctx.fill();
}

function draw(now) {
  const t = now * 0.0006;
  const w = canvas.width, h = canvas.height;
  const m = Math.max(w, h);
  ctx.fillStyle = '#070a12';
  ctx.fillRect(0, 0, w, h);

  ctx.globalCompositeOperation = 'screen';
  blob(w * (0.28 + Math.sin(t) * 0.18), h * (0.35 + Math.cos(t * 1.1) * 0.15), m * 0.55, 'rgba(20, 184, 166, 0.58)');
  blob(w * (0.72 + Math.cos(t * 0.9) * 0.16), h * (0.38 + Math.sin(t * 1.3) * 0.18), m * 0.52, 'rgba(99, 102, 241, 0.52)');
  blob(w * (0.50 + Math.sin(t * 1.4 + 2) * 0.22), h * (0.74 + Math.cos(t * 0.8) * 0.14), m * 0.58, 'rgba(245, 158, 11, 0.44)');
  blob(w * (0.18 + Math.cos(t * 1.2 + 1) * 0.12), h * (0.76 + Math.sin(t) * 0.12), m * 0.42, 'rgba(236, 72, 153, 0.34)');
  ctx.globalCompositeOperation = 'source-over';
  requestAnimationFrame(draw);
}
requestAnimationFrame(draw);
</script>
</body>
</html>
            """.trimIndent()
        ),
        HtmlTemplate(
            id = "horizon_grid",
            name = "Grid Futuristik",
            tag = "3D • Perspektif",
            suggestedCategoryId = 19,
            suggestedKeywords = "grid, futuristic, horizon, perspective, cyber, digital, architecture, motion, neon, amber, dark, technology, loop",
            html = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<style>
  * { margin: 0; padding: 0; }
  html, body { width: 100%; height: 100%; overflow: hidden; background: #07080c; }
  canvas { display: block; width: 100vw; height: 100vh; }
</style>
</head>
<body>
<canvas id="c"></canvas>
<script>
const canvas = document.getElementById('c');
const ctx = canvas.getContext('2d');
function resize() { canvas.width = window.innerWidth; canvas.height = window.innerHeight; }
resize();
window.addEventListener('resize', resize);

function draw(now) {
  const t = now * 0.001;
  const w = canvas.width, h = canvas.height;
  const hy = h * 0.46;

  const sky = ctx.createLinearGradient(0, 0, 0, hy);
  sky.addColorStop(0, '#05060a');
  sky.addColorStop(1, '#1d160c');
  ctx.fillStyle = sky;
  ctx.fillRect(0, 0, w, hy);

  const glow = ctx.createRadialGradient(w * 0.5, hy, 4, w * 0.5, hy, w * 0.42);
  glow.addColorStop(0, 'rgba(245, 166, 35, 0.58)');
  glow.addColorStop(0.45, 'rgba(245, 120, 35, 0.16)');
  glow.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = glow;
  ctx.fillRect(0, 0, w, h);

  const floor = ctx.createLinearGradient(0, hy, 0, h);
  floor.addColorStop(0, '#14110e');
  floor.addColorStop(1, '#06070a');
  ctx.fillStyle = floor;
  ctx.fillRect(0, hy, w, h - hy);

  ctx.lineWidth = Math.max(1, w * 0.0012);
  // Perspective vertical rays
  const cols = 18;
  for (let i = -cols; i <= cols; i++) {
    const p = i / cols;
    const xBottom = w * 0.5 + p * w * 1.45;
    const xTop = w * 0.5 + p * w * 0.12;
    ctx.strokeStyle = 'rgba(245,166,35,' + (0.08 + (1 - Math.abs(p)) * 0.34).toFixed(3) + ')';
    ctx.beginPath();
    ctx.moveTo(xTop, hy);
    ctx.lineTo(xBottom, h);
    ctx.stroke();
  }

  // Scrolling horizontal lines
  const rows = 16;
  const speed = (t * 0.55) % 1;
  for (let r = 0; r < rows; r++) {
    const k = (r + speed) / rows;
    const y = hy + Math.pow(k, 2.35) * (h - hy);
    ctx.strokeStyle = 'rgba(245,166,35,' + (k * 0.55).toFixed(3) + ')';
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
  }

  // Horizon hairline
  ctx.strokeStyle = 'rgba(255, 210, 125, 0.85)';
  ctx.lineWidth = Math.max(1.5, h * 0.0022);
  ctx.beginPath();
  ctx.moveTo(0, hy);
  ctx.lineTo(w, hy);
  ctx.stroke();

  requestAnimationFrame(draw);
}
requestAnimationFrame(draw);
</script>
</body>
</html>
            """.trimIndent()
        )
    )

    val DEFAULT: HtmlTemplate = ALL.first()
}
