/* HBIC Campus Services dynamic seasonal skins.
 *
 * LIGHT keeps the original ambient WebGL background. The other four skins
 * paint a procedural canvas scene behind the page. Everything is generated
 * in this file: no images or remote resources are fetched. Animations stop
 * for prefers-reduced-motion users (they receive a designed still frame).
 */
(() => {
  'use strict';

  const SKINS = ['LIGHT', 'DARK', 'CHRISTMAS', 'SPRING_FESTIVAL', 'SPRING_EQUINOX'];
  const TAU = Math.PI * 2;
  let active = null;

  function rng(seed) {
    let a = seed >>> 0;
    return function () {
      a = (a + 0x6D2B79F5) >>> 0;
      let t = a;
      t = Math.imul(t ^ (t >>> 15), t | 1);
      t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  function disk(ctx, x, y, r) {
    ctx.beginPath();
    ctx.arc(x, y, Math.max(0.1, r), 0, TAU);
  }

  function mix(a, b, p) {
    return a + (b - a) * p;
  }

  function glow(ctx, x, y, r, rgb, alpha) {
    if (r <= 0 || alpha <= 0) return;
    const g = ctx.createRadialGradient(x, y, 0, x, y, r);
    g.addColorStop(0, 'rgba(' + rgb + ',' + alpha + ')');
    g.addColorStop(0.45, 'rgba(' + rgb + ',' + (alpha * 0.4) + ')');
    g.addColorStop(1, 'rgba(' + rgb + ',0)');
    ctx.fillStyle = g;
    ctx.fillRect(x - r, y - r, r * 2, r * 2);
  }

  /* ------------------------------------------------------------------ DARK */
  function makeDark(ctx) {
    let w = 0, h = 0;
    let stars = [];
    let band = [];
    let shoot = null;
    let nextShoot = 3;
    let lastT = 0;

    function resize(nw, nh) {
      w = nw;
      h = nh;
      const r = rng(0x51a7);
      const count = Math.max(60, Math.min(230, Math.round(w * h / 6500)));
      stars = [];
      for (let i = 0; i < count; i++) {
        stars.push({
          x: r() * w,
          y: r() * h * 0.92,
          r: 0.35 + Math.pow(r(), 3) * 1.7,
          a: 0.3 + r() * 0.6,
          ph: r() * TAU,
          sp: 0.5 + r() * 1.7,
          warm: r() < 0.16,
          big: r() < 0.07
        });
      }
      band = [];
      const bc = Math.round(Math.max(35, Math.min(120, w * h / 13000)));
      for (let i = 0; i < bc; i++) {
        const u = r();
        const o = (r() + r() + r() - 1.5) * h * 0.2;
        band.push({
          x: w * 0.02 + w * 0.96 * u + o * 0.42,
          y: h * 0.92 - h * 0.86 * u + o * 0.8,
          r: 0.6 + r() * 1.2,
          a: 0.05 + r() * 0.18,
          ph: r() * TAU,
          sp: 0.25 + r() * 0.8
        });
      }
    }

    function draw(t) {
      lastT = t;
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#040711');
      sky.addColorStop(0.48, '#081225');
      sky.addColorStop(1, '#0d1830');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);

      glow(ctx, w * 0.68 + Math.sin(t * 0.035) * w * 0.02, h * 0.24, Math.max(w, h) * 0.46, '62,64,170', 0.18);
      glow(ctx, w * 0.12, h * 0.6, Math.max(w, h) * 0.34, '22,126,141', 0.07);

      for (const s of band) {
        ctx.fillStyle = 'rgba(190,208,255,' + (s.a * (0.7 + 0.3 * Math.sin(t * s.sp + s.ph))) + ')';
        ctx.fillRect(s.x, s.y, s.r, s.r);
      }
      for (const s of stars) {
        const a = s.a * (0.55 + 0.45 * Math.sin(t * s.sp + s.ph));
        ctx.fillStyle = (s.warm ? 'rgba(255,232,188,' : 'rgba(214,229,255,') + a + ')';
        disk(ctx, s.x, s.y, s.r);
        ctx.fill();
        if (s.big) glow(ctx, s.x, s.y, s.r * 5.5, s.warm ? '255,225,170' : '190,215,255', a * 0.32);
      }

      const mr = Math.max(36, Math.min(78, Math.min(w, h) * 0.075));
      const mx = w - Math.max(84, w * 0.1);
      const my = Math.max(104, h * 0.125);
      glow(ctx, mx, my, mr * 5.2, '183,206,255', 0.19);
      const mg = ctx.createRadialGradient(mx - mr * 0.3, my - mr * 0.35, mr * 0.05, mx, my, mr);
      mg.addColorStop(0, '#fffbee');
      mg.addColorStop(0.64, '#e9e8d8');
      mg.addColorStop(1, '#bccce2');
      ctx.fillStyle = mg;
      disk(ctx, mx, my, mr);
      ctx.fill();
      const craters = [[-0.32, -0.22, 0.16], [0.16, 0.02, 0.22], [-0.08, 0.34, 0.12], [0.34, -0.37, 0.1], [-0.46, 0.22, 0.08]];
      for (const c of craters) {
        ctx.fillStyle = 'rgba(122,142,170,0.12)';
        disk(ctx, mx + c[0] * mr, my + c[1] * mr, c[2] * mr);
        ctx.fill();
      }

      ctx.beginPath();
      ctx.moveTo(0, h);
      for (let x = 0; x <= w; x += Math.max(12, w / 80)) {
        const u = x / w;
        const y = h - h * 0.085 + Math.sin(u * 9 + 0.8) * h * 0.03 + Math.sin(u * 21 + 2.1) * h * 0.012;
        ctx.lineTo(x, y);
      }
      ctx.lineTo(w, h);
      ctx.closePath();
      ctx.fillStyle = 'rgba(14,27,50,0.58)';
      ctx.fill();

      ctx.beginPath();
      ctx.moveTo(0, h);
      for (let x = 0; x <= w; x += Math.max(16, w / 60)) {
        const u = x / w;
        const y = h - h * 0.035 + Math.sin(u * 7 + 3.1) * h * 0.022 + Math.sin(u * 17 + 0.4) * h * 0.01;
        ctx.lineTo(x, y);
      }
      ctx.lineTo(w, h);
      ctx.closePath();
      ctx.fillStyle = 'rgba(5,10,21,0.8)';
      ctx.fill();

      if (t > nextShoot && t > lastT - 1) {
        const sr = rng((Math.floor(t * 1000) ^ 0x9e37) >>> 0);
        shoot = {
          x: w * (0.4 + sr() * 0.42),
          y: h * (0.04 + sr() * 0.16),
          t0: t,
          dur: 0.8 + sr() * 0.5,
          len: 120 + sr() * 130,
          angle: 0.55 + sr() * 0.12
        };
        nextShoot = t + 4.5 + sr() * 5.5;
      }
      if (shoot) {
        const p = (t - shoot.t0) / shoot.dur;
        if (p >= 0 && p <= 1) {
          const dirx = -Math.cos(shoot.angle);
          const diry = Math.sin(shoot.angle);
          const travel = Math.min(w, h) * 0.42;
          const hx = shoot.x + dirx * travel * p;
          const hy = shoot.y + diry * travel * p;
          const tx = hx - dirx * shoot.len;
          const ty = hy - diry * shoot.len;
          const fade = Math.sin(p * Math.PI);
          const sg = ctx.createLinearGradient(hx, hy, tx, ty);
          sg.addColorStop(0, 'rgba(255,255,255,' + (0.9 * fade) + ')');
          sg.addColorStop(0.25, 'rgba(175,210,255,' + (0.5 * fade) + ')');
          sg.addColorStop(1, 'rgba(175,210,255,0)');
          ctx.strokeStyle = sg;
          ctx.lineWidth = 1.8;
          ctx.lineCap = 'round';
          ctx.beginPath();
          ctx.moveTo(hx, hy);
          ctx.lineTo(tx, ty);
          ctx.stroke();
          glow(ctx, hx, hy, 12, '220,234,255', 0.5 * fade);
        }
        if (p > 1) shoot = null;
      }
    }

    return { resize, draw };
  }

  /* ------------------------------------------------------------- CHRISTMAS */
  function makeChristmas(ctx) {
    let w = 0, h = 0;
    let flakes = [];
    let crystals = [];
    let bokeh = [];
    let trees = [];

    function resize(nw, nh) {
      w = nw;
      h = nh;
      const r = rng(0xc425);
      flakes = [];
      const total = Math.max(70, Math.min(190, Math.round(w * h / 7600)));
      for (let i = 0; i < total; i++) {
        const layer = i % 3;
        flakes.push({
          x: r() * w,
          y: r() * (h + 40),
          r: layer === 0 ? 0.5 + r() * 0.8 : layer === 1 ? 1 + r() * 1.2 : 1.8 + r() * 1.8,
          a: layer === 0 ? 0.3 + r() * 0.2 : layer === 1 ? 0.45 + r() * 0.25 : 0.65 + r() * 0.25,
          vy: 12 + layer * 20 + r() * 16,
          amp: 8 + r() * 18,
          sp: 0.3 + r() * 0.5,
          ph: r() * TAU
        });
      }
      crystals = [];
      const cc = Math.max(5, Math.min(16, Math.round(w / 100)));
      for (let i = 0; i < cc; i++) {
        crystals.push({
          x: r() * w, y: r() * h, len: 4 + r() * 7, a: 0.24 + r() * 0.3,
          vy: 18 + r() * 20, amp: 10 + r() * 20, sp: 0.25 + r() * 0.35,
          ph: r() * TAU, rot: r() * TAU
        });
      }
      bokeh = [];
      const bn = 12 + (w > 900 ? 6 : 0);
      const hues = ['255,196,101', '255,124,110', '121,232,182', '255,235,188'];
      for (let i = 0; i < bn; i++) {
        bokeh.push({
          x: r() * w, y: r() * h * 0.74, r: 22 + r() * 68,
          rgb: hues[Math.floor(r() * hues.length)],
          a: 0.035 + r() * 0.055, ph: r() * TAU, sp: 0.4 + r() * 0.5
        });
      }
      const specs = w < 640
        ? [[0.02, 0.19], [0.985, 0.16]]
        : [[0.022, 0.24], [0.082, 0.15], [0.965, 0.23], [0.9, 0.12], [0.52, 0.085], [0.72, 0.06]];
      trees = specs.map((s) => ({ x: s[0] * w, hh: s[1] * Math.min(h, 1100) }));
    }

    function drawPine(x, baseY, hh) {
      const trunk = Math.max(4, hh * 0.035);
      ctx.fillStyle = 'rgba(4,18,15,0.9)';
      ctx.fillRect(x - trunk / 2, baseY - hh * 0.12, trunk, hh * 0.12);
      for (let i = 0; i < 5; i++) {
        const top = baseY - hh + i * hh * 0.145;
        const bottom = top + hh * 0.32;
        const half = hh * 0.085 + i * hh * 0.075;
        ctx.fillStyle = i % 2 ? 'rgba(11,50,42,0.98)' : 'rgba(9,44,37,0.98)';
        ctx.beginPath();
        ctx.moveTo(x, top);
        ctx.quadraticCurveTo(x + half * 0.56, top + hh * 0.12, x + half, bottom);
        ctx.quadraticCurveTo(x + half * 0.4, bottom - hh * 0.012, x, bottom - hh * 0.004);
        ctx.quadraticCurveTo(x - half * 0.4, bottom - hh * 0.012, x - half, bottom);
        ctx.quadraticCurveTo(x - half * 0.56, top + hh * 0.12, x, top);
        ctx.closePath();
        ctx.fill();
        ctx.beginPath();
        ctx.moveTo(x, top);
        ctx.quadraticCurveTo(x + half * 0.25, top + hh * 0.08, x + half * 0.46, top + hh * 0.15);
        ctx.quadraticCurveTo(x + half * 0.22, top + hh * 0.11, x, top + hh * 0.055);
        ctx.quadraticCurveTo(x - half * 0.22, top + hh * 0.11, x - half * 0.46, top + hh * 0.15);
        ctx.quadraticCurveTo(x - half * 0.25, top + hh * 0.08, x, top);
        ctx.fillStyle = 'rgba(214,244,236,0.18)';
        ctx.fill();
      }
    }

    function drawAurora(t) {
      ctx.save();
      ctx.globalCompositeOperation = 'lighter';
      for (let layer = 0; layer < 2; layer++) {
        const y0 = h * (0.1 + layer * 0.07);
        const grad = ctx.createLinearGradient(0, h * 0.02, 0, h * (0.48 + layer * 0.06));
        if (layer === 0) {
          grad.addColorStop(0, 'rgba(88,240,185,0)');
          grad.addColorStop(0.28, 'rgba(88,240,185,0.10)');
          grad.addColorStop(0.72, 'rgba(88,240,185,0.045)');
          grad.addColorStop(1, 'rgba(88,240,185,0)');
        } else {
          grad.addColorStop(0, 'rgba(90,170,255,0)');
          grad.addColorStop(0.3, 'rgba(90,170,255,0.07)');
          grad.addColorStop(0.7, 'rgba(90,170,255,0.025)');
          grad.addColorStop(1, 'rgba(90,170,255,0)');
        }
        ctx.fillStyle = grad;
        ctx.beginPath();
        var start = -40;
        var end = w + 40;
        ctx.moveTo(start, y0 + h * 0.18);
        for (let x = start; x <= end; x += Math.max(28, w / 45)) {
          const u = x / Math.max(1, w);
          ctx.lineTo(x, y0 + Math.sin(u * 6 + t * 0.11 + layer * 1.7) * h * 0.032 + Math.sin(u * 15 - t * 0.08) * h * 0.012);
        }
        ctx.lineTo(end, y0 + h * 0.24);
        for (let x = end; x >= start; x -= Math.max(28, w / 45)) {
          const u = x / Math.max(1, w);
          ctx.lineTo(x, y0 + h * 0.09 + Math.sin(u * 4 + t * 0.09 + layer) * h * 0.04);
        }
        ctx.closePath();
        ctx.fill();
      }
      ctx.restore();
    }

    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#051513');
      sky.addColorStop(0.55, '#08201e');
      sky.addColorStop(1, '#0b2b27');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);

      drawAurora(t);

      for (const b of bokeh) {
        glow(ctx, b.x, b.y, b.r, b.rgb, b.a * (0.72 + 0.28 * Math.sin(t * b.sp + b.ph)));
      }

      for (const tr of trees) drawPine(tr.x, h + 6, tr.hh);

      for (const f of flakes) {
        const y = ((f.y + t * f.vy) % (h + 50)) - 25;
        const x = f.x + Math.sin(t * f.sp + f.ph) * f.amp;
        ctx.fillStyle = 'rgba(245,252,255,' + f.a + ')';
        disk(ctx, x, y, f.r);
        ctx.fill();
        if (f.r > 2.7) glow(ctx, x, y, f.r * 5, '235,250,255', 0.22 * f.a);
      }

      for (const c of crystals) {
        const y = ((c.y + t * c.vy) % (h + 40)) - 20;
        const x = c.x + Math.sin(t * c.sp + c.ph) * c.amp;
        ctx.save();
        ctx.translate(x, y);
        ctx.rotate(c.rot + t * 0.06);
        ctx.strokeStyle = 'rgba(235,250,255,' + c.a + ')';
        ctx.lineWidth = 1;
        for (let k = 0; k < 6; k++) {
          const a = k * Math.PI / 3;
          ctx.beginPath();
          ctx.moveTo(0, 0);
          ctx.lineTo(Math.cos(a) * c.len, Math.sin(a) * c.len);
          ctx.stroke();
        }
        ctx.restore();
      }
    }

    return { resize, draw };
  }

  /* ------------------------------------------------------- SPRING FESTIVAL */
  function makeFestival(ctx) {
    let w = 0, h = 0;
    let lastT = 0;
    let spawnIn = 0.9;
    let rockets = [];
    let sparks = [];
    let flashes = [];
    let golds = [];
    let lanterns = [];
    let skyLanterns = [];
    const COLORS = [[255, 207, 118], [255, 154, 108], [255, 109, 135], [255, 232, 168], [129, 229, 193]];
    const R = rng(0xfe57);

    function resize(nw, nh) {
      w = nw;
      h = nh;
      lastT = 0;
      spawnIn = 0.9;
      rockets = [];
      sparks = [];
      flashes = [];
      const r = rng(0xf357);
      const gn = Math.max(35, Math.min(70, Math.round(w * h / 18000)));
      golds = [];
      for (let i = 0; i < gn; i++) {
        golds.push({
          x: r() * w, y: r() * (h + 30), sp: 4 + r() * 13, size: 1 + r() * 1.8,
          amp: 8 + r() * 24, ph: r() * TAU, a: 0.18 + r() * 0.45, tw: 0.6 + r() * 1.4
        });
      }
      const lr = w < 720 ? Math.max(15, w * 0.045) : Math.min(41, w * 0.028);
      lanterns = [
        { x: w * (w < 720 ? 0.085 : 0.05), y: h * (w < 720 ? 0.12 : 0.18), r: lr, ph: 0.2 },
        { x: w * (w < 720 ? 0.915 : 0.95), y: h * (w < 720 ? 0.1 : 0.13), r: lr * 0.88, ph: 1.3 }
      ];
      skyLanterns = [];
      for (let i = 0; i < 6; i++) {
        skyLanterns.push({ x: r() * w, ph: r() * (h * 1.2), sp: 6 + r() * 9, sz: 4 + r() * 5 });
      }
    }

    function addBurst(x, y, ci) {
      const base = COLORS[ci % COLORS.length];
      const n = 80 + Math.floor(R() * 30);
      for (let i = 0; i < n; i++) {
        const ang = R() * TAU;
        const ring = i % 4 === 0;
        const speed = ring ? 118 + R() * 32 : 58 + Math.pow(R(), 0.7) * 190;
        const life = 1.25 + R() * 1.3;
        sparks.push({
          x, y, px: x, py: y,
          vx: Math.cos(ang) * speed, vy: Math.sin(ang) * speed,
          age: 0, life, size: 1.2 + R() * 1.6,
          c: R() < 0.18 ? COLORS[(ci + 1) % COLORS.length] : base,
          white: R() < 0.16
        });
      }
    }

    function launch() {
      const left = R() < 0.5;
      const x = left ? w * (0.035 + R() * 0.055) : w * (0.91 + R() * 0.055);
      const tx = left ? w * (0.05 + R() * 0.07) : w * (0.79 + R() * 0.15);
      const ty = h * (0.12 + R() * 0.3);
      rockets.push({
        x0: x, y0: h * 0.96, tx, ty, age: 0,
        dur: 0.65 + R() * 0.35, ci: Math.floor(R() * COLORS.length)
      });
    }

    function drawLantern(lan, t) {
      ctx.save();
      ctx.translate(lan.x, 0);
      ctx.rotate(Math.sin(t * 0.55 + lan.ph) * 0.055);
      const y = lan.y;
      const r = lan.r;
      glow(ctx, 0, y, r * 2.6, '255,163,80', 0.11 + 0.02 * Math.sin(t * 0.8 + lan.ph));
      ctx.strokeStyle = 'rgba(255,206,120,0.35)';
      ctx.lineWidth = 1.1;
      ctx.beginPath();
      ctx.moveTo(0, 0);
      ctx.lineTo(0, y - r * 1.25);
      ctx.stroke();
      ctx.translate(0, y);
      const g = ctx.createRadialGradient(-r * 0.28, -r * 0.32, r * 0.08, 0, 0, r * 1.32);
      g.addColorStop(0, '#ffd36f');
      g.addColorStop(0.3, '#ff754d');
      g.addColorStop(0.72, '#c72836');
      g.addColorStop(1, '#7e1220');
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.ellipse(0, 0, r, r * 1.15, 0, 0, TAU);
      ctx.fill();
      ctx.strokeStyle = 'rgba(255,214,128,0.32)';
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.ellipse(0, 0, r * 0.5, r * 1.15, 0, 0, TAU);
      ctx.stroke();
      ctx.fillStyle = '#d5a54d';
      ctx.fillRect(-r * 0.44, -r * 1.22, r * 0.88, r * 0.14);
      ctx.fillRect(-r * 0.36, r * 1.1, r * 0.72, r * 0.12);
      ctx.strokeStyle = 'rgba(243,196,104,0.85)';
      ctx.lineWidth = Math.max(1.2, r * 0.045);
      for (let k = -1; k <= 1; k++) {
        ctx.beginPath();
        ctx.moveTo(k * r * 0.15, r * 1.22);
        ctx.lineTo(k * r * 0.18 + Math.sin(t * 1.2 + k) * r * 0.05, r * 1.22 + r * 0.7);
        ctx.stroke();
      }
      ctx.fillStyle = 'rgba(255,236,177,0.92)';
      ctx.font = '700 ' + Math.round(r * 0.82) + 'px "STKaiti", "KaiTi", "Kaiti SC", "Songti SC", serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText('福', 0, r * 0.02);
      ctx.restore();
    }

    function draw(t) {
      const dt = lastT ? Math.min(0.05, Math.max(0, t - lastT)) : 0;
      lastT = t;

      const bg = ctx.createLinearGradient(0, 0, 0, h);
      bg.addColorStop(0, '#17050a');
      bg.addColorStop(0.45, '#2a080f');
      bg.addColorStop(1, '#3d0e16');
      ctx.fillStyle = bg;
      ctx.fillRect(0, 0, w, h);
      glow(ctx, w * 0.5, h * 0.08, w * 0.5, '190,62,50', 0.12);
      glow(ctx, w * 0.1, h * 0.8, w * 0.38, '120,23,30', 0.25);

      ctx.strokeStyle = 'rgba(235,178,95,0.09)';
      ctx.lineWidth = 2;
      for (let k = 0; k < 3; k++) {
        ctx.beginPath();
        for (let x = 0; x <= w; x += 28) {
          const y = h - 28 - k * 18 + Math.sin(x * 0.01 + t * 0.1 + k) * 8;
          if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
        }
        ctx.stroke();
      }

      for (const g of golds) {
        const y = ((g.y - (t * g.sp) % (h + 30)) + h + 30) % (h + 30) - 15;
        const x = g.x + Math.sin(t * 0.22 + g.ph) * g.amp;
        const a = g.a * (0.55 + 0.45 * Math.sin(t * g.tw + g.ph));
        ctx.fillStyle = 'rgba(255,206,121,' + a + ')';
        ctx.fillRect(x, y, g.size, g.size);
      }

      ctx.save();
      ctx.globalCompositeOperation = 'lighter';
      for (const sl of skyLanterns) {
        const y = ((sl.ph - t * sl.sp) % (h * 1.2) + h * 1.2) % (h * 1.2) - h * 0.1;
        glow(ctx, sl.x + Math.sin(t * 0.2 + sl.ph) * 20, y, sl.sz * 4.5, '255,174,82', 0.16);
        ctx.fillStyle = 'rgba(255,183,96,0.47)';
        ctx.beginPath();
        ctx.ellipse(sl.x + Math.sin(t * 0.2 + sl.ph) * 20, y, sl.sz * 0.62, sl.sz, 0, 0, TAU);
        ctx.fill();
      }
      ctx.restore();

      spawnIn -= dt;
      if (spawnIn <= 0 && rockets.length < 2) {
        launch();
        spawnIn = 1.5 + R() * 1.6;
      }
      for (let i = rockets.length - 1; i >= 0; i--) {
        const rk = rockets[i];
        rk.age += dt;
        if (rk.age >= rk.dur) {
          addBurst(rk.tx, rk.ty, rk.ci);
          flashes.push({ x: rk.tx, y: rk.ty, age: 0, life: 0.5, r: Math.min(w, h) * 0.2, c: COLORS[rk.ci], a: 0.25 });
          rockets.splice(i, 1);
          continue;
        }
        const p = rk.age / rk.dur;
        const e = 1 - (1 - p) * (1 - p);
        const rx = mix(rk.x0, rk.tx, e);
        const ry = mix(rk.y0, rk.ty, e);
        ctx.strokeStyle = 'rgba(255,220,150,' + (0.35 + 0.45 * p) + ')';
        ctx.lineWidth = 1.8;
        ctx.beginPath();
        ctx.moveTo(rx, ry);
        ctx.lineTo(rx, ry + 16);
        ctx.stroke();
        glow(ctx, rx, ry, 16, '255,214,135', 0.5);
      }

      for (let i = flashes.length - 1; i >= 0; i--) {
        const f = flashes[i];
        f.age += dt;
        if (f.age >= f.life) { flashes.splice(i, 1); continue; }
        glow(ctx, f.x, f.y, f.r * (0.5 + f.age / f.life * 0.7), f.c[0] + ',' + f.c[1] + ',' + f.c[2], f.a * (1 - f.age / f.life));
      }

      for (let i = sparks.length - 1; i >= 0; i--) {
        const s = sparks[i];
        s.age += dt;
        if (s.age >= s.life) { sparks.splice(i, 1); continue; }
        s.px = s.x;
        s.py = s.y;
        const damping = Math.pow(0.972, dt * 60);
        s.vx *= damping;
        s.vy = s.vy * damping + 16 * dt;
        s.x += s.vx * dt;
        s.y += s.vy * dt;
      }

      ctx.save();
      ctx.globalCompositeOperation = 'lighter';
      for (const s of sparks) {
        const p = s.age / s.life;
        const a = Math.pow(Math.max(0, 1 - p), 1.05);
        ctx.strokeStyle = 'rgba(' + s.c[0] + ',' + s.c[1] + ',' + s.c[2] + ',' + (a * 0.92) + ')';
        ctx.lineWidth = s.size * (0.7 + 0.55 * (1 - p));
        ctx.beginPath();
        ctx.moveTo(s.px, s.py);
        ctx.lineTo(s.x, s.y);
        ctx.stroke();
        if (s.white) {
          ctx.fillStyle = 'rgba(255,255,255,' + (a * 0.85) + ')';
          ctx.fillRect(s.x - 0.8, s.y - 0.8, 1.6, 1.6);
        }
      }
      ctx.restore();

      for (const lan of lanterns) drawLantern(lan, t);
    }

    return { resize, draw };
  }

  /* --------------------------------------------------------- SPRING EQUINOX */
  function makeEquinox(ctx) {
    let w = 0, h = 0;
    let willows = [];
    let petals = [];
    let birds = [];

    function resize(nw, nh) {
      w = nw;
      h = nh;
      const r = rng(0xe0a1);
      willows = [];
      const leftCount = w < 700 ? 4 : 8;
      const rightCount = w < 700 ? 2 : 4;
      function add(x0, len, lean, sway, leafCount) {
        const leaves = [];
        for (let i = 0; i < leafCount; i++) {
          leaves.push({
            u: 0.18 + 0.82 * (i + 0.4 + r() * 0.4) / leafCount,
            side: i % 2 ? 1 : -1,
            size: 6 + r() * 5,
            ph: r() * TAU,
            tint: Math.floor(r() * 3)
          });
        }
        willows.push({ x: x0, y: -18, len, lean, sway, ph: r() * TAU, thick: 1.2 + r() * 0.6, leaves });
      }
      for (let i = 0; i < leftCount; i++) {
        add(-40 + r() * w * 0.19, h * (0.24 + r() * 0.33), (r() - 0.4) * 60, 14 + r() * 26, 13 + Math.floor(r() * 8));
      }
      for (let i = 0; i < rightCount; i++) {
        add(w * 0.82 + r() * w * 0.22, h * (0.2 + r() * 0.26), -(r() - 0.4) * 50, 12 + r() * 22, 10 + Math.floor(r() * 6));
      }
      petals = [];
      const pn = Math.max(18, Math.min(44, Math.round(w / 40)));
      for (let i = 0; i < pn; i++) {
        petals.push({
          x: r() * w, y: r() * h, vy: 7 + r() * 12, drift: -6 + r() * 12,
          amp: 12 + r() * 30, sw: 0.2 + r() * 0.4, ph: r() * TAU,
          rot: r() * TAU, vr: (r() - 0.5) * 0.5, size: 3 + r() * 4, tint: r()
        });
      }
      birds = [];
      for (let i = 0; i < 3; i++) {
        birds.push({ off: i * w * 0.35, y: h * (0.1 + i * 0.07), sp: 16 + i * 3, ph: r() * TAU, sz: 8 + i });
      }
    }

    function point(s, u, t) {
      const sway = Math.sin(t * 0.55 + s.ph + u * 2.1) * s.sway * Math.pow(u, 1.5);
      return [s.x + s.lean * u + sway, s.y + s.len * u];
    }

    function drawWillows(t) {
      ctx.lineCap = 'round';
      const leafColors = ['rgba(93,146,107,0.52)', 'rgba(121,166,112,0.5)', 'rgba(67,123,94,0.44)'];
      for (const s of willows) {
        const pts = [];
        for (let i = 0; i <= 22; i++) pts.push(point(s, i / 22, t));
        ctx.beginPath();
        ctx.moveTo(pts[0][0], pts[0][1]);
        for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i][0], pts[i][1]);
        ctx.strokeStyle = 'rgba(74,112,86,0.44)';
        ctx.lineWidth = s.thick;
        ctx.stroke();

        for (const lf of s.leaves) {
          const p = point(s, lf.u, t);
          const p2 = point(s, Math.min(1, lf.u + 0.015), t);
          const angle = Math.atan2(p2[1] - p[1], p2[0] - p[0]) + lf.side * 0.8 + Math.sin(t * 0.8 + lf.ph) * 0.08;
          ctx.save();
          ctx.translate(p[0], p[1]);
          ctx.rotate(angle);
          ctx.fillStyle = leafColors[lf.tint];
          ctx.beginPath();
          ctx.ellipse(lf.size * 0.5, 0, lf.size * 0.56, lf.size * 0.16, 0, 0, TAU);
          ctx.fill();
          ctx.restore();
        }
      }
    }

    function drawBridge(t) {
      const water = h - Math.max(58, h * 0.085);
      const span = Math.min(w * 0.56, 620);
      const left = (w - span) / 2;
      const right = left + span;
      const mid = (left + right) / 2;
      const outerApex = water - Math.min(120, span * 0.18);
      const innerApex = outerApex + Math.min(44, span * 0.08);
      ctx.save();
      ctx.fillStyle = 'rgba(55,99,86,0.17)';
      ctx.beginPath();
      ctx.moveTo(left, water);
      ctx.quadraticCurveTo(mid, 2 * outerApex - water, right, water);
      ctx.lineTo(right, water + 1);
      ctx.quadraticCurveTo(mid, 2 * innerApex - water, left, water + 1);
      ctx.closePath();
      ctx.fill('evenodd');
      ctx.strokeStyle = 'rgba(46,89,77,0.26)';
      ctx.lineWidth = 1.5;
      const rail = Math.min(16, span * 0.05);
      ctx.beginPath();
      ctx.moveTo(left, water - 5);
      ctx.quadraticCurveTo(mid, 2 * (outerApex - rail) - water, right, water - 5);
      ctx.stroke();
      for (let i = 1; i < 10; i++) {
        const u = i / 10;
        const by = (1 - u) * (1 - u) * water + 2 * u * (1 - u) * (2 * outerApex - water) + u * u * water;
        const ty = (1 - u) * (1 - u) * (water - 5) + 2 * u * (1 - u) * (2 * (outerApex - rail) - water) + u * u * (water - 5);
        ctx.beginPath();
        ctx.moveTo(left + span * u, ty);
        ctx.lineTo(left + span * u, by);
        ctx.stroke();
      }
      ctx.restore();
    }

    function drawWater(t) {
      const waterTop = h - Math.max(115, h * 0.19);
      const wg = ctx.createLinearGradient(0, waterTop, 0, h);
      wg.addColorStop(0, 'rgba(186,226,216,0)');
      wg.addColorStop(0.22, 'rgba(179,222,211,0.55)');
      wg.addColorStop(1, 'rgba(141,198,190,0.8)');
      ctx.fillStyle = wg;
      ctx.fillRect(0, waterTop, w, h - waterTop);
      for (let i = 0; i < 22; i++) {
        const y = waterTop + 10 + (i / 22) * (h - waterTop - 20);
        const amp = 1.6 + i * 0.1;
        ctx.beginPath();
        for (let x = 0; x <= w; x += w / 60) {
          const yy = y + Math.sin(x * 0.015 + t * 0.5 + i * 1.7) * amp;
          if (x === 0) ctx.moveTo(x, yy); else ctx.lineTo(x, yy);
        }
        ctx.strokeStyle = 'rgba(255,255,255,' + (0.1 + 0.06 * Math.sin(t * 0.7 + i)) + ')';
        ctx.lineWidth = 1;
        ctx.stroke();
      }
      for (let i = 0; i < 14; i++) {
        const gx = w * (0.05 + (i % 7) * 0.13) + Math.sin(t * 0.3 + i) * 18;
        const gy = waterTop + (i * 31) % (h - waterTop - 20);
        const ga = 0.14 + 0.14 * Math.sin(t * 1.3 + i * 2.4);
        ctx.fillStyle = 'rgba(255,255,255,' + Math.max(0, ga) + ')';
        ctx.fillRect(gx, gy, 18 + Math.sin(t + i) * 10, 1.3);
      }
    }

    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#f1f8f0');
      sky.addColorStop(0.55, '#e4f2e8');
      sky.addColorStop(1, '#d8ebe2');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      glow(ctx, w * 0.8, h * 0.02, Math.max(w, h) * 0.45, '255,248,207', 0.55);

      ctx.beginPath();
      ctx.moveTo(0, h);
      for (let i = 0; i <= 90; i++) {
        const u = i / 90;
        ctx.lineTo(u * w, h * 0.72 + Math.sin(u * 8 + 1.2) * h * 0.045 + Math.sin(u * 21 + 0.3) * h * 0.015);
      }
      ctx.lineTo(w, h);
      ctx.closePath();
      const mg = ctx.createLinearGradient(0, h * 0.64, 0, h * 0.82);
      mg.addColorStop(0, 'rgba(103,154,134,0.16)');
      mg.addColorStop(1, 'rgba(103,154,134,0)');
      ctx.fillStyle = mg;
      ctx.fill();

      drawWater(t);
      drawBridge(t);
      drawWillows(t);

      for (const p of petals) {
        const y = ((p.y + t * p.vy) % (h + 20)) - 10;
        const x = ((p.x + t * p.drift) % (w + 40) + w + 40) % (w + 40) - 20 + Math.sin(t * p.sw + p.ph) * p.amp;
        ctx.save();
        ctx.translate(x, y);
        ctx.rotate(p.rot + t * p.vr);
        ctx.fillStyle = p.tint > 0.65 ? 'rgba(255,255,255,0.68)' : 'rgba(255,213,228,0.78)';
        ctx.beginPath();
        ctx.ellipse(0, 0, p.size, p.size * 0.46, 0, 0, TAU);
        ctx.fill();
        ctx.restore();
      }

      for (const b of birds) {
        const x = ((t * b.sp + b.off) % (w + 240)) - 120;
        const y = b.y + Math.sin(t * 0.5 + b.ph) * 20;
        const flap = Math.sin(t * 5 + b.ph) * 6;
        ctx.strokeStyle = 'rgba(45,79,68,0.45)';
        ctx.lineWidth = 1.6;
        ctx.lineCap = 'round';
        ctx.beginPath();
        ctx.moveTo(x - 12, y);
        ctx.quadraticCurveTo(x - 4, y - 6 + flap, x, y);
        ctx.quadraticCurveTo(x + 4, y - 6 + flap, x + 12, y);
        ctx.stroke();
      }
    }

    return { resize, draw };
  }

  const WORLDS = {
    DARK: makeDark,
    CHRISTMAS: makeChristmas,
    SPRING_FESTIVAL: makeFestival,
    SPRING_EQUINOX: makeEquinox
  };

  function startWorld(skin, layer) {
    const canvas = document.createElement('canvas');
    canvas.className = 'skin-canvas';
    layer.appendChild(canvas);
    const ctx = canvas.getContext('2d', { alpha: true });
    if (!ctx) return function () {};
    const world = WORLDS[skin](ctx);

    let w = 0, h = 0, dpr = 1;
    let raf = 0;
    let stopped = false;
    let lastFrame = -1000;
    const started = performance.now();
    const mq = window.matchMedia('(prefers-reduced-motion: reduce)');
    let reduced = mq.matches;

    function sizeUp() {
      w = document.documentElement.clientWidth || window.innerWidth;
      h = window.innerHeight;
      dpr = Math.min(window.devicePixelRatio || 1, 1.5);
      canvas.width = Math.max(1, Math.round(w * dpr));
      canvas.height = Math.max(1, Math.round(h * dpr));
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      world.resize(w, h);
    }

    function render(ms) {
      ctx.clearRect(0, 0, w, h);
      world.draw((ms - started) / 1000);
    }

    function drawStill() {
      sizeUp();
      // ~2.3s: catches the opening festival firework burst as a composed still.
      for (let i = 0; i < 70; i++) {
        ctx.clearRect(0, 0, w, h);
        world.draw(i / 30);
      }
    }

    function frame(ms) {
      if (stopped) return;
      raf = requestAnimationFrame(frame);
      if (ms - lastFrame < 30) return;
      lastFrame = ms;
      render(ms);
    }

    function onResize() {
      sizeUp();
      if (reduced) drawStill();
    }

    function onMotionChange() {
      if (stopped) return;
      reduced = mq.matches;
      if (reduced) {
        cancelAnimationFrame(raf);
        raf = 0;
        drawStill();
      } else if (!raf) {
        lastFrame = -1000;
        raf = requestAnimationFrame(frame);
      }
    }

    sizeUp();
    window.addEventListener('resize', onResize);
    if (mq.addEventListener) mq.addEventListener('change', onMotionChange);
    else if (mq.addListener) mq.addListener(onMotionChange);

    if (reduced) {
      drawStill();
    } else {
      raf = requestAnimationFrame(frame);
    }

    return function cleanup() {
      stopped = true;
      cancelAnimationFrame(raf);
      window.removeEventListener('resize', onResize);
      if (mq.removeEventListener) mq.removeEventListener('change', onMotionChange);
      else if (mq.removeListener) mq.removeListener(onMotionChange);
    };
  }

  function teardown() {
    if (!active) return;
    const previous = active;
    active = null;
    try { previous.cleanup(); } catch (err) { /* ignore cleanup errors */ }
    if (previous.layer && previous.layer.parentNode) previous.layer.parentNode.removeChild(previous.layer);
  }

  function apply(value) {
    const requested = String(value || 'LIGHT').toUpperCase();
    const skin = SKINS.indexOf(requested) >= 0 ? requested : 'LIGHT';
    if (document.body) document.body.dataset.skin = skin;
    teardown();
    if (skin === 'LIGHT' || !document.body) return;
    const layer = document.createElement('div');
    layer.className = 'skin-layer skin-layer-' + skin.toLowerCase();
    layer.setAttribute('aria-hidden', 'true');
    document.body.insertBefore(layer, document.body.firstChild);
    active = { layer, cleanup: startWorld(skin, layer) };
  }

  window.CampusSkin = {
    skins: SKINS.slice(),
    apply,
    current: function () { return document.body ? document.body.dataset.skin : 'LIGHT'; }
  };
})();
