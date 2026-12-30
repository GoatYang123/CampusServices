/* Campus Services procedural backgrounds. Five original Canvas 2D scenes, no remote assets. */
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
  function disk(ctx, x, y, r) { ctx.beginPath(); ctx.arc(x, y, Math.max(.1, r), 0, TAU); }
  function glow(ctx, x, y, r, rgb, alpha) {
    if (r <= 0 || alpha <= 0) return;
    const g = ctx.createRadialGradient(x, y, 0, x, y, r);
    g.addColorStop(0, `rgba(${rgb},${alpha})`);
    g.addColorStop(1, `rgba(${rgb},0)`);
    ctx.fillStyle = g;
    ctx.fillRect(x - r, y - r, r * 2, r * 2);
  }
  function wave(ctx, w, y, amp, phase, color, width) {
    ctx.strokeStyle = color;
    ctx.lineWidth = width;
    ctx.beginPath();
    ctx.moveTo(-80, y);
    ctx.bezierCurveTo(w * .22, y + Math.sin(phase) * amp, w * .64, y - Math.sin(phase * .8) * amp, w + 80, y + Math.cos(phase) * amp * .45);
    ctx.stroke();
  }
  function bird(ctx, x, y, size, color) {
    ctx.strokeStyle = color;
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.moveTo(x - size, y);
    ctx.quadraticCurveTo(x - size * .45, y - size * .55, x, y);
    ctx.quadraticCurveTo(x + size * .45, y - size * .55, x + size, y);
    ctx.stroke();
  }

  function makeLight(ctx) {
    let w = 0, h = 0;
    const random = rng(0x1a37);
    const threads = Array.from({ length: 10 }, (_, i) => ({
      y: .08 + i * .105,
      phase: random() * TAU,
      speed: .08 + random() * .12,
      amp: 24 + random() * 54,
      width: 1 + random() * 2.4,
      blue: i % 3
    }));
    const dust = Array.from({ length: 32 }, () => ({ x: random(), y: random(), r: 1 + random() * 3.4, p: random() * TAU }));
    const blues = ['65,132,211', '91,162,224', '124,188,237'];
    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, w, h);
      sky.addColorStop(0, '#f6f8fc');
      sky.addColorStop(.46, '#dceafb');
      sky.addColorStop(1, '#aecdf0');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      glow(ctx, w * .2, h * .22, Math.max(w, h) * .52, '255,255,255', .44);
      glow(ctx, w * .82, h * .76, Math.max(w, h) * .4, '85,142,221', .12);
      threads.forEach((thread, i) => {
        const phase = thread.phase + t * thread.speed;
        const y = thread.y * h + Math.sin(phase * .7) * 18;
        wave(ctx, w, y, thread.amp, phase, `rgba(${blues[thread.blue]},${.13 + i % 3 * .035})`, thread.width);
        wave(ctx, w, y + 10 + i % 2 * 6, thread.amp * .56, phase + 1.1, `rgba(${blues[(thread.blue + 1) % 3]},.07)`, Math.max(1, thread.width * .5));
      });
      dust.forEach((d) => {
        const x = (d.x * w + Math.sin(t * .09 + d.p) * 28 + w) % w;
        const y = (d.y * h + Math.cos(t * .07 + d.p) * 18 + h) % h;
        ctx.fillStyle = `rgba(255,255,255,${.12 + .12 * Math.sin(t * .5 + d.p)})`;
        disk(ctx, x, y, d.r);
        ctx.fill();
      });
      ctx.fillStyle = 'rgba(255,255,255,.12)';
      ctx.fillRect(0, 0, w, h);
    }
    return { resize(nw, nh) { w = nw; h = nh; }, draw };
  }

  function makeDark(ctx) {
    let w = 0, h = 0, constellations = [], dust = [], shoot = null, nextShoot = 2.5;
    function resize(nw, nh) {
      w = nw; h = nh;
      const random = rng(0x51a7);
      constellations = Array.from({ length: 5 }, (_, group) => {
        const cx = .1 + group * .21;
        const cy = .15 + (group % 2) * .23;
        const points = Array.from({ length: 5 }, (_, i) => ({
          x: cx + (random() - .5) * .12,
          y: cy + (random() - .5) * .16,
          r: .8 + random() * 1.6,
          phase: random() * TAU,
          index: i
        }));
        return { points, speed: .015 + random() * .02, cx, cy };
      });
      dust = Array.from({ length: 90 }, () => ({ x: random(), y: random(), r: .3 + random() * 1.1, p: random() * TAU }));
    }
    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#030a18');
      sky.addColorStop(.58, '#0b1830');
      sky.addColorStop(1, '#102a43');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      glow(ctx, w * .77, h * .2, Math.min(w, h) * .34, '140,190,255', .18);
      dust.forEach(d => {
        ctx.fillStyle = `rgba(213,231,255,${.18 + .22 * Math.sin(t * .6 + d.p)})`;
        disk(ctx, d.x * w, d.y * h * .82, d.r);
        ctx.fill();
      });
      const mx = w * .78, my = h * .19, mr = Math.max(34, Math.min(w, h) * .064);
      glow(ctx, mx, my, mr * 4.2, '165,204,255', .16);
      ctx.fillStyle = '#f4f2d9';
      disk(ctx, mx, my, mr);
      ctx.fill();
      ctx.fillStyle = '#071327';
      disk(ctx, mx + mr * .42, my - mr * .15, mr * .92);
      ctx.fill();
      constellations.forEach(group => {
        const angle = t * group.speed;
        const points = group.points.map(p => ({
          x: (p.x - group.cx) * Math.cos(angle) * w - (p.y - group.cy) * Math.sin(angle) * h + group.cx * w,
          y: (p.x - group.cx) * Math.sin(angle) * w + (p.y - group.cy) * Math.cos(angle) * h + group.cy * h,
          r: p.r, phase: p.phase
        }));
        ctx.strokeStyle = 'rgba(132,174,225,.18)';
        ctx.lineWidth = .7;
        ctx.beginPath();
        points.forEach((p, i) => i ? ctx.lineTo(p.x, p.y) : ctx.moveTo(p.x, p.y));
        ctx.stroke();
        points.forEach(p => {
          ctx.fillStyle = `rgba(220,236,255,${.55 + .35 * Math.sin(t + p.phase)})`;
          disk(ctx, p.x, p.y, p.r);
          ctx.fill();
        });
      });
      if (t > nextShoot) {
        const random = rng(Math.floor(t * 1000));
        shoot = { x: w * (.25 + random() * .55), y: h * (.04 + random() * .22), start: t };
        nextShoot = t + 5 + random() * 5;
      }
      if (shoot) {
        const p = (t - shoot.start) / .9;
        if (p < 1) {
          const x = shoot.x - p * w * .25, y = shoot.y + p * h * .16;
          ctx.strokeStyle = `rgba(198,224,255,${Math.sin(p * Math.PI) * .8})`;
          ctx.lineWidth = 1.5;
          ctx.beginPath();
          ctx.moveTo(x, y);
          ctx.lineTo(x + 90, y - 54);
          ctx.stroke();
        }
      }
      ctx.fillStyle = 'rgba(5,15,30,.72)';
      ctx.beginPath();
      ctx.moveTo(0, h);
      for (let x = 0; x <= w; x += 18) ctx.lineTo(x, h * .94 + Math.sin(x * .012 + t * .08) * h * .015);
      ctx.lineTo(w, h);
      ctx.fill();
    }
    return { resize, draw };
  }

  function makeChristmas(ctx) {
    let w = 0, h = 0, snow = [], trees = [];
    function resize(nw, nh) {
      w = nw; h = nh;
      const random = rng(0xc125);
      snow = Array.from({ length: Math.min(180, Math.round(w * h / 8500)) }, () => ({
        x: random(), y: random(), r: .6 + random() * 2.2, speed: .025 + random() * .055, drift: random() * TAU
      }));
      trees = Array.from({ length: 9 }, (_, i) => ({
        x: i / 8 + (random() - .5) * .06,
        scale: .55 + random() * .75,
        phase: random() * TAU
      }));
    }
    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, w, h);
      sky.addColorStop(0, '#041a1b');
      sky.addColorStop(.55, '#0a332e');
      sky.addColorStop(1, '#164a3c');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      for (let i = 0; i < 5; i++) {
        wave(ctx, w, h * (.05 + i * .065), 40 + i * 9, t * .12 + i, `rgba(88,210,176,${.045 + i * .012})`, 12 + i * 4);
        wave(ctx, w, h * (.08 + i * .05), 30 + i * 7, t * .08 + i * 1.4, `rgba(112,153,222,.05)`, 8 + i * 2);
      }
      glow(ctx, w * .75, h * .45, Math.max(w, h) * .32, '242,190,95', .08);
      snow.forEach(f => {
        const y = ((f.y + t * f.speed) % 1.08) * h - h * .04;
        const x = f.x * w + Math.sin(t * .6 + f.drift) * 22;
        ctx.fillStyle = 'rgba(231,249,241,.58)';
        disk(ctx, x, y, f.r);
        ctx.fill();
      });
      trees.forEach(tree => {
        const x = tree.x * w, base = h * .98, height = h * .3 * tree.scale;
        ctx.fillStyle = 'rgba(5,39,32,.92)';
        for (let level = 0; level < 4; level++) {
          const yy = base - height * .15 - level * height * .17;
          const half = height * (.15 - level * .022);
          ctx.beginPath();
          ctx.moveTo(x, yy - height * .26);
          ctx.lineTo(x - half, yy + height * .2);
          ctx.lineTo(x + half, yy + height * .2);
          ctx.closePath();
          ctx.fill();
        }
        ctx.fillStyle = '#49382a';
        ctx.fillRect(x - 3, base - height * .06, 6, height * .08);
        for (let j = 0; j < 7; j++) {
          const a = j * 1.7 + tree.phase;
          const yy = base - height * (.2 + j * .085);
          const xx = x + Math.sin(a) * height * .09;
          const glowAlpha = .28 + .42 * Math.sin(t * 1.2 + a);
          ctx.fillStyle = `rgba(255,211,118,${glowAlpha})`;
          disk(ctx, xx, yy, 1.5 + tree.scale);
          ctx.fill();
        }
      });
    }
    return { resize, draw };
  }

  function makeFestival(ctx) {
    let w = 0, h = 0, lanterns = [], sparks = [], nextBurst = 1.4, burst = null;
    function resize(nw, nh) {
      w = nw; h = nh;
      const random = rng(0xf17e);
      lanterns = Array.from({ length: 7 }, (_, i) => ({
        x: .06 + i * .15 + (random() - .5) * .035,
        y: .12 + random() * .16,
        size: .65 + random() * .65,
        phase: random() * TAU
      }));
      sparks = Array.from({ length: 42 }, () => ({ x: random(), y: random(), phase: random() * TAU }));
    }
    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#210811');
      sky.addColorStop(.52, '#5a1420');
      sky.addColorStop(1, '#8e2d24');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      sparks.forEach(s => {
        ctx.fillStyle = `rgba(255,201,102,${.08 + .14 * Math.sin(t * .4 + s.phase)})`;
        disk(ctx, s.x * w, s.y * h, 1.1);
        ctx.fill();
      });
      lanterns.forEach(lantern => {
        const sway = Math.sin(t * .55 + lantern.phase) * .08;
        const x = lantern.x * w + Math.sin(t * .4 + lantern.phase) * 16;
        const y = lantern.y * h;
        const size = Math.min(w, h) * .055 * lantern.size;
        ctx.save();
        ctx.translate(x, y);
        ctx.rotate(sway);
        ctx.strokeStyle = 'rgba(242,188,91,.48)';
        ctx.lineWidth = 1;
        ctx.beginPath();
        ctx.moveTo(0, -y);
        ctx.lineTo(0, -size * .7);
        ctx.stroke();
        glow(ctx, 0, size * .2, size * 2.8, '255,151,63', .17);
        ctx.fillStyle = '#d95632';
        disk(ctx, 0, 0, size);
        ctx.fill();
        ctx.fillStyle = '#f4b65b';
        ctx.fillRect(-size * .6, -size * .82, size * 1.2, size * .12);
        ctx.fillRect(-size * .6, size * .68, size * 1.2, size * .12);
        ctx.strokeStyle = 'rgba(255,201,102,.52)';
        for (let i = -2; i <= 2; i++) {
          ctx.beginPath();
          ctx.moveTo(i * size * .23, -size * .68);
          ctx.quadraticCurveTo(i * size * .32, 0, i * size * .23, size * .68);
          ctx.stroke();
        }
        ctx.strokeStyle = '#f4b65b';
        ctx.beginPath();
        ctx.moveTo(0, size * .8);
        ctx.lineTo(0, size * 1.45);
        ctx.moveTo(-size * .12, size * .8);
        ctx.lineTo(-size * .18, size * 1.35);
        ctx.moveTo(size * .12, size * .8);
        ctx.lineTo(size * .18, size * 1.35);
        ctx.stroke();
        ctx.restore();
      });
      for (let i = 0; i < 5; i++) wave(ctx, w, h * (.72 + i * .06), 24 + i * 8, t * .18 + i, `rgba(246,190,82,${.12 + i * .03})`, 2 + i);
      if (t > nextBurst) {
        const random = rng(Math.floor(t * 100));
        burst = { x: w * (.2 + random() * .6), y: h * (.18 + random() * .24), start: t, seed: random() };
        nextBurst = t + 4.5 + random() * 3;
      }
      if (burst) {
        const p = (t - burst.start) / 1.6;
        if (p < 1) {
          for (let i = 0; i < 18; i++) {
            const a = i / 18 * TAU + burst.seed;
            const r = p * Math.min(w, h) * .09;
            ctx.fillStyle = `rgba(255,205,108,${1 - p})`;
            disk(ctx, burst.x + Math.cos(a) * r, burst.y + Math.sin(a) * r, 1.5);
            ctx.fill();
          }
        }
      }
    }
    return { resize, draw };
  }

  function makeEquinox(ctx) {
    let w = 0, h = 0, rain = [], petals = [];
    function resize(nw, nh) {
      w = nw; h = nh;
      const random = rng(0xe411);
      rain = Array.from({ length: 70 }, () => ({ x: random(), y: random(), speed: .09 + random() * .1, len: 5 + random() * 12 }));
      petals = Array.from({ length: 24 }, () => ({ x: random(), y: random(), size: 2 + random() * 3.5, phase: random() * TAU, speed: .015 + random() * .025 }));
    }
    function draw(t) {
      const sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, '#edf7f0');
      sky.addColorStop(.55, '#d5eadf');
      sky.addColorStop(1, '#a9cfcd');
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);
      glow(ctx, w * .2, h * .18, Math.max(w, h) * .45, '255,255,239', .4);
      rain.forEach(drop => {
        const x = (drop.x * w + t * 12) % (w + 30) - 15;
        const y = ((drop.y + t * drop.speed) % 1.1) * h - h * .04;
        ctx.strokeStyle = 'rgba(86,136,145,.18)';
        ctx.lineWidth = .8;
        ctx.beginPath();
        ctx.moveTo(x, y);
        ctx.lineTo(x - 3, y + drop.len);
        ctx.stroke();
      });
      for (let i = 0; i < 6; i++) wave(ctx, w, h * (.66 + i * .06), 16 + i * 4, t * .15 + i * .6, `rgba(63,130,138,${.1 + i * .025})`, 1.5 + i * .35);
      ctx.strokeStyle = 'rgba(69,111,70,.35)';
      for (let branch = 0; branch < 7; branch++) {
        const x = branch * w / 6;
        ctx.lineWidth = 1.4;
        ctx.beginPath();
        ctx.moveTo(x, 0);
        ctx.bezierCurveTo(x + 30, h * .13, x - 28 + Math.sin(t * .3 + branch) * 12, h * .2, x + 12, h * .34);
        ctx.stroke();
        for (let leaf = 0; leaf < 5; leaf++) {
          const yy = h * (.1 + leaf * .045);
          ctx.fillStyle = 'rgba(82,133,77,.3)';
          disk(ctx, x + Math.sin(t * .4 + leaf + branch) * 10 + (leaf % 2 ? -8 : 10), yy, 2.2);
          ctx.fill();
        }
      }
      petals.forEach(p => {
        const x = (p.x * w + Math.sin(t * .35 + p.phase) * 36 + t * 8) % (w + 30) - 15;
        const y = ((p.y + t * p.speed) % 1.1) * h - h * .04;
        ctx.fillStyle = 'rgba(238,163,176,.5)';
        ctx.save();
        ctx.translate(x, y);
        ctx.rotate(t * .4 + p.phase);
        ctx.fillRect(-p.size / 2, -p.size / 3, p.size, p.size * .66);
        ctx.restore();
      });
      for (let i = 0; i < 3; i++) {
        const x = ((t * (9 + i * 2) + i * w * .32) % (w + 160)) - 80;
        bird(ctx, x, h * (.18 + i * .07) + Math.sin(t * .5 + i) * 12, 9 + i * 2, 'rgba(45,79,68,.48)');
      }
    }
    return { resize, draw };
  }

  const WORLDS = { LIGHT: makeLight, DARK: makeDark, CHRISTMAS: makeChristmas, SPRING_FESTIVAL: makeFestival, SPRING_EQUINOX: makeEquinox };

  function startWorld(skin, layer) {
    const canvas = document.createElement('canvas');
    canvas.className = 'skin-canvas';
    layer.appendChild(canvas);
    const ctx = canvas.getContext('2d', { alpha: true });
    if (!ctx) return function () {};
    const world = WORLDS[skin](ctx);
    let w = 0, h = 0, dpr = 1, raf = 0, stopped = false, lastFrame = -1000;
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
    function render(ms) { ctx.clearRect(0, 0, w, h); world.draw((ms - started) / 1000); }
    function drawStill() {
      sizeUp();
      for (let i = 0; i < 70; i++) { ctx.clearRect(0, 0, w, h); world.draw(i / 30); }
    }
    function frame(ms) {
      if (stopped) return;
      raf = requestAnimationFrame(frame);
      if (ms - lastFrame < 30) return;
      lastFrame = ms;
      render(ms);
    }
    function onResize() { sizeUp(); if (reduced) drawStill(); }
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
    if (reduced) drawStill();
    else raf = requestAnimationFrame(frame);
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
    try { previous.cleanup(); } catch (error) { /* cleanup is best effort */ }
    if (previous.layer?.parentNode) previous.layer.parentNode.removeChild(previous.layer);
  }

  function apply(value) {
    const requested = String(value || 'LIGHT').toUpperCase();
    const skin = SKINS.includes(requested) ? requested : 'LIGHT';
    if (active && document.body?.dataset.skin === skin) return;
    if (document.body) document.body.dataset.skin = skin;
    teardown();
    if (!document.body) return;
    const layer = document.createElement('div');
    layer.className = `skin-layer skin-layer-${skin.toLowerCase()}`;
    layer.setAttribute('aria-hidden', 'true');
    document.body.insertBefore(layer, document.body.firstChild);
    active = { layer, cleanup: startWorld(skin, layer) };
  }

  window.CampusSkin = {
    skins: SKINS.slice(), apply,
    current: () => document.body ? document.body.dataset.skin : 'LIGHT'
  };
})();
