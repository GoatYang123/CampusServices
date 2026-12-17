"use strict";

(() => {
    const canvas = document.querySelector(".ambient-background");
    if (!canvas) return;

    canvas.style.background = "radial-gradient(circle at 72% 22%, #cfb8f7 0, transparent 42%), radial-gradient(circle at 18% 74%, #b3e6f5 0, transparent 48%), linear-gradient(135deg, #f4f5f9 0%, #b0c9fa 52%, #f4f5f9 100%)";
    const showFallback = () => canvas.classList.add("is-ready");
    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
    const gl = canvas.getContext("webgl", {
        alpha: false,
        antialias: false,
        depth: false,
        stencil: false,
        powerPreference: "low-power",
        preserveDrawingBuffer: false
    });
    if (!gl) {
        showFallback();
        return;
    }

    const vertexSource = `
        attribute vec2 a_position;
        void main() {
            gl_Position = vec4(a_position, 0.0, 1.0);
        }
    `;

    const fragmentSource = `
        precision highp float;
        uniform vec2 u_resolution;
        uniform vec2 u_pointer;
        uniform float u_time;

        float hash(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
        }

        float glow(vec2 p, vec2 center, float radius) {
            vec2 d = p - center;
            float falloff = 1.0 / (1.0 + dot(d, d) / radius);
            return falloff * falloff;
        }

        vec2 rotate2d(vec2 p, float angle) {
            float c = cos(angle);
            float s = sin(angle);
            return mat2(c, -s, s, c) * p;
        }

        float softLine(float distance, float sharpness) {
            float x = distance * sharpness;
            return 1.0 / (1.0 + x * x);
        }

        // Rational falloffs keep the silk luminous without costly per-pixel exp().
        vec3 ribbon(vec2 p, float phase, float frequency, float amplitude, float width, float speed) {
            float t = u_time * speed;
            float curve = amplitude * sin(p.x * frequency + phase + t);
            curve += amplitude * 0.30 * sin(p.x * frequency * 2.35 - t * 0.72 + phase * 1.7);
            float d = p.y - curve;
            float w = width;
            float bodyDistance = d / w;
            float body = softLine(bodyDistance, 1.35);
            body *= body;
            float rim = softLine(d - w * 0.48, 58.0);
            float core = softLine(d + w * 0.14, 105.0);
            return vec3(body, rim, core);
        }

        void main() {
            vec2 uv = gl_FragCoord.xy / u_resolution.xy;
            float aspect = u_resolution.x / u_resolution.y;
            vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
            vec2 pointer = (u_pointer - 0.5) * vec2(aspect, 1.0);
            p -= pointer * 0.10;

            float centerLight = glow(p, vec2(0.0), 0.95);
            vec3 color = mix(vec3(2.0, 2.35, 3.2), vec3(1.5, 1.95, 3.0), centerLight * 0.35);

            // Previous palette: pale blue, lavender violet and cyan.
            vec3 brand = vec3(0.53, 0.38, 0.82);
            vec3 violet = vec3(0.32, 0.46, 0.86);
            vec3 orchid = vec3(0.70, 0.90, 0.96);
            vec3 pearl = vec3(0.81, 0.90, 1.0);

            float aura1 = glow(p, vec2(0.34 * aspect, 0.20), 0.32);
            float aura2 = glow(p, vec2(-0.32 * aspect, -0.26), 0.38);
            color += brand * aura1 * 1.25 + violet * aura2 * 0.52;

            vec2 q1 = rotate2d(p + vec2(0.02, 0.02), -0.48);
            vec3 r1 = ribbon(q1, 0.35, 2.55, 0.24, 0.115, 0.44);
            color += violet * r1.x * 0.72;
            color += orchid * r1.y * 1.18;
            color += pearl * r1.z * 1.75;

            vec2 q2 = rotate2d(p + vec2(-0.16, 0.20), 0.64);
            vec3 r2 = ribbon(q2, 2.1, 3.1, 0.17, 0.065, -0.34);
            color += brand * r2.x * 1.35;
            color += vec3(0.69, 0.79, 0.98) * r2.y * 1.12;
            color += pearl * r2.z * 1.25;

            vec2 q3 = rotate2d(p + vec2(0.38, -0.30), -0.92);
            vec3 r3 = ribbon(q3, 4.4, 3.8, 0.13, 0.038, 0.28);
            color += violet * r3.x * 0.48;
            color += orchid * r3.y * 0.80;
            color += pearl * r3.z * 0.95;

            float vignette = smoothstep(1.20, 0.18, length((uv - 0.5) * vec2(0.86, 1.0)));
            color *= 0.68 + 0.32 * vignette;
            color = color / (vec3(1.0) + color);
            float dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
            color += (dither - 0.5) / 255.0;
            gl_FragColor = vec4(color, 1.0);
        }
    `;

    function compile(type, source) {
        const shader = gl.createShader(type);
        gl.shaderSource(shader, source);
        gl.compileShader(shader);
        if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
            console.warn("Ambient background shader:", gl.getShaderInfoLog(shader));
            gl.deleteShader(shader);
            return null;
        }
        return shader;
    }

    const vertex = compile(gl.VERTEX_SHADER, vertexSource);
    const fragment = compile(gl.FRAGMENT_SHADER, fragmentSource);
    if (!vertex || !fragment) {
        showFallback();
        return;
    }

    const program = gl.createProgram();
    gl.attachShader(program, vertex);
    gl.attachShader(program, fragment);
    gl.linkProgram(program);
    gl.deleteShader(vertex);
    gl.deleteShader(fragment);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
        console.warn("Ambient background program:", gl.getProgramInfoLog(program));
        showFallback();
        return;
    }

    const buffer = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    gl.useProgram(program);
    const position = gl.getAttribLocation(program, "a_position");
    gl.enableVertexAttribArray(position);
    gl.vertexAttribPointer(position, 2, gl.FLOAT, false, 0, 0);

    const resolutionUniform = gl.getUniformLocation(program, "u_resolution");
    const pointerUniform = gl.getUniformLocation(program, "u_pointer");
    const timeUniform = gl.getUniformLocation(program, "u_time");
    const pointer = { x: 0.5, y: 0.5, targetX: 0.5, targetY: 0.5 };
    const startedAt = performance.now();
    let animationFrame = 0;
    let previousFrame = 0;
    let width = 0;
    let height = 0;

    function resize() {
        const cssWidth = Math.max(1, window.innerWidth);
        const cssHeight = Math.max(1, window.innerHeight);
        const pixelBudgetScale = Math.sqrt(1600000 / (cssWidth * cssHeight));
        const scale = Math.max(0.5, Math.min(window.devicePixelRatio || 1, 1.5, pixelBudgetScale));
        width = Math.round(cssWidth * scale);
        height = Math.round(cssHeight * scale);
        if (canvas.width !== width || canvas.height !== height) {
            canvas.width = width;
            canvas.height = height;
            gl.viewport(0, 0, width, height);
        }
    }

    function draw(now) {
        pointer.x += (pointer.targetX - pointer.x) * 0.035;
        pointer.y += (pointer.targetY - pointer.y) * 0.035;
        gl.uniform2f(resolutionUniform, width, height);
        gl.uniform2f(pointerUniform, pointer.x, pointer.y);
        gl.uniform1f(timeUniform, reducedMotion.matches ? 0 : (now - startedAt) / 1000);
        gl.drawArrays(gl.TRIANGLES, 0, 3);
        canvas.classList.add("is-ready");
    }

    function animate(now) {
        if (document.hidden || reducedMotion.matches) {
            animationFrame = 0;
            return;
        }
        if (now - previousFrame >= 1000 / 30) {
            resize();
            draw(now);
            previousFrame = now;
        }
        animationFrame = requestAnimationFrame(animate);
    }

    function start() {
        if (!animationFrame && !document.hidden && !reducedMotion.matches && !gl.isContextLost()) {
            animationFrame = requestAnimationFrame(animate);
        }
    }

    function stop() {
        cancelAnimationFrame(animationFrame);
        animationFrame = 0;
    }

    function renderStatic() {
        stop();
        if (!gl.isContextLost()) {
            resize();
            draw(startedAt);
        }
    }

    window.addEventListener("resize", () => {
        resize();
        if (reducedMotion.matches) draw(startedAt);
    }, { passive: true });
    window.addEventListener("pointermove", (event) => {
        pointer.targetX = event.clientX / Math.max(1, window.innerWidth);
        pointer.targetY = 1 - event.clientY / Math.max(1, window.innerHeight);
    }, { passive: true });
    document.addEventListener("visibilitychange", () => {
        if (document.hidden) stop();
        else if (reducedMotion.matches) renderStatic();
        else start();
    });
    reducedMotion.addEventListener("change", () => {
        if (reducedMotion.matches) renderStatic();
        else start();
    });
    canvas.addEventListener("webglcontextlost", (event) => {
        event.preventDefault();
        stop();
        showFallback();
    });

    resize();
    if (reducedMotion.matches) renderStatic();
    else start();
})();
