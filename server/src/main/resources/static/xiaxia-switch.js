"use strict";

// 双态开关：复用墨滴相连的同源曲线、拖尾收束和落点余振，保留原生 checkbox。
(() => {
    const inputs = Array.from(document.querySelectorAll('input[type="checkbox"][role="switch"]'));
    if (!inputs.length) return;
    const reducedMedia = window.matchMedia("(prefers-reduced-motion: reduce)");
    const sat = (value) => Math.min(1, Math.max(0, value));
    const mix = (a, b, t) => a + (b - a) * t;
    const ease = (t) => { const u = sat(t); return u * u * (3 - 2 * u); };
    const wave = (t, w = 13, d = 5.6) => t < 0 ? 0 : Math.sin(w * t) * Math.exp(-d * t);
    const controllers = [];

    function roundedRect(ctx, x, y, width, height, radius, fill, stroke) {
        ctx.beginPath();
        ctx.roundRect(x, y, width, height, radius);
        if (fill) { ctx.fillStyle = fill; ctx.fill(); }
        if (stroke) { ctx.strokeStyle = stroke; ctx.lineWidth = 1; ctx.stroke(); }
    }

    function drawBlob(ctx, x1, x2, y, r1, r2) {
        const width = Math.abs(x2 - x1), left = Math.min(x1, x2), right = Math.max(x1, x2);
        ctx.beginPath();
        if (width < 1) {
            ctx.arc((left + right) / 2, y, (r1 + r2) / 2, 0, Math.PI * 2);
        } else {
            const neck = 1 - ease(Math.min(1, Math.max(0, (width - 2) / 32)));
            const h = Math.min(r1, r2) * (0.2 + 0.8 * neck), w1 = width * 0.23;
            ctx.moveTo(left, y - r1);
            ctx.bezierCurveTo(left + w1, y - r1, left + width * 0.371, y - h, left + width * 0.5, y - h);
            ctx.bezierCurveTo(left + width * 0.629, y - h, right - w1, y - r2, right, y - r2);
            ctx.arc(right, y, r2, -Math.PI / 2, Math.PI / 2);
            ctx.bezierCurveTo(right - w1, y + r2, left + width * 0.629, y + h, left + width * 0.5, y + h);
            ctx.bezierCurveTo(left + width * 0.371, y + h, left + w1, y + r1, left, y + r1);
            ctx.arc(left, y, r1, Math.PI / 2, Math.PI * 1.5);
            ctx.closePath();
        }
        ctx.fillStyle = "#17181c";
        ctx.fill();
    }

    function createController(input) {
        const wrapper = document.createElement("span");
        wrapper.className = "ink-switch-control";
        const canvas = document.createElement("canvas");
        canvas.className = "ink-switch-canvas";
        canvas.width = 112;
        canvas.height = 64;
        canvas.setAttribute("aria-hidden", "true");
        input.parentNode.insertBefore(wrapper, input);
        wrapper.append(input, canvas);
        input.classList.add("ink-switch-input");

        let position = input.checked ? 1 : 0, from = position, target = position;
        let startedAt = 0, duration = 260, frame = 0, motion = null;
        const ctx = canvas.getContext("2d");

        function draw(elapsed = 400, motionState = null) {
            ctx.clearRect(0, 0, canvas.width, canvas.height);
            ctx.save();
            ctx.scale(2, 2);
            roundedRect(ctx, 1, 2, 54, 28, 14, "#e8edf3", "rgba(20,30,45,.12)");
            const direction = Math.sign(target - from) || 1;
            const travel = motionState ? mix(motionState.start, target, motionState.u) : position;
            const trailing = motionState ? mix(motionState.start, target, motionState.trail) : position;
            const ring = motionState ? motionState.ring : 0;
            const x1 = mix(11, 45, trailing), x2 = mix(11, 45, travel);
            const pulse = Math.sin(Math.PI * Math.min(1, elapsed / duration)) * 1.4;
            drawBlob(ctx, x1, x2, 16, 12 + ring * 0.35 + pulse * 0.35, 12 + ring * 0.35 - pulse * 0.2);
            ctx.beginPath();
            ctx.arc(x2, 16, 5.0 - pulse * 0.12, 0, Math.PI * 2);
            ctx.fillStyle = "#ffffff";
            ctx.fill();
            if (motionState && elapsed > duration * 0.6 && elapsed < duration + 180) {
                const fade = 1 - (elapsed - duration * 0.6) / (duration * 0.4 + 180);
                ctx.beginPath();
                ctx.arc(x2, 16, 12 + (1 - Math.max(0, fade)) * 6, 0, Math.PI * 2);
                ctx.strokeStyle = `rgba(80,88,105,${Math.max(0, fade) * 0.22})`;
                ctx.lineWidth = 1.2;
                ctx.stroke();
            }
            ctx.restore();
            wrapper.dataset.position = position.toFixed(3);
        }

        function tick(now) {
            frame = 0;
            if (!motion) return;
            const elapsed = now - motion.started;
            const a = sat(elapsed / duration), u = ease(a), h = (elapsed - duration) / 128 * 60;
            const ring = wave(h, 13, 5.6) * 8;
            position = mix(from, target, u) + (from < target ? 1 : -1) * ring * 0.0012;
            position = Math.max(-0.06, Math.min(1.06, position));
            const motionState = { start: from, u, trail: Math.min(a * 0.76 + 0.24 * a * a, 1), ring };
            draw(elapsed, motionState);
            if (a >= 1 && elapsed > duration + 420) {
                position = target;
                from = target;
                motion = null;
                wrapper.dataset.status = "ready";
                draw();
                return;
            }
            frame = requestAnimationFrame(tick);
        }

        function set(nextValue, immediate = false) {
            const next = nextValue ? 1 : 0;
            target = next;
            if (immediate || reducedMedia.matches || Math.abs(next - position) < 0.001) {
                if (frame) cancelAnimationFrame(frame);
                frame = 0; motion = null; position = next; from = next;
                wrapper.dataset.status = "ready";
                draw();
                return;
            }
            from = position;
            if (!frame) frame = requestAnimationFrame(tick);
            wrapper.dataset.status = "moving";
        }

        input.addEventListener("change", () => set(input.checked));
        const descriptor = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "checked");
        Object.defineProperty(input, "checked", {
            configurable: true,
            get() { return descriptor.get.call(this); },
            set(value) {
                descriptor.set.call(this, value);
                queueMicrotask(() => set(Boolean(value)));
            }
        });
        draw();
        wrapper.dataset.status = "ready";
        return { input, wrapper, set };
    }

    inputs.forEach((input) => controllers.push(createController(input)));
    window.CampusInkSwitches = Object.freeze({
        count: controllers.length,
        sync() { controllers.forEach((controller) => controller.set(controller.input.checked, true)); },
        state(id) {
            const found = controllers.find((controller) => controller.input.id === id);
            return found ? { checked: found.input.checked, position: Number(found.wrapper.dataset.position) } : null;
        }
    });
})();
