"use strict";

window.CampusTurnstile = (() => {
    let enabled = false;
    let siteKey = "";
    let loadPromise = null;
    const widgets = new Map();
    const widgetStates = new Map();
    const pendingRenders = new Map();
    const SCRIPT_TIMEOUT_MS = 12000;

    function configure(settings) {
        enabled = Boolean(settings?.turnstileEnabled && settings?.turnstileSiteKey);
        siteKey = enabled ? settings.turnstileSiteKey : "";
        document.querySelectorAll(".turnstile-field").forEach((field) => {
            field.classList.toggle("hidden", !enabled);
        });
    }

    function loadScript() {
        if (window.turnstile) return Promise.resolve();
        if (loadPromise) return loadPromise;
        loadPromise = new Promise((resolve, reject) => {
            const script = document.createElement("script");
            let settled = false;
            const fail = (message) => {
                if (settled) return;
                settled = true;
                window.clearTimeout(timeout);
                script.remove();
                // 允许下一次打开登录或注册窗口时重新加载，避免一次失败永久卡住。
                loadPromise = null;
                reject(new Error(message));
            };
            const timeout = window.setTimeout(() => fail("Turnstile loading timed out"), SCRIPT_TIMEOUT_MS);
            script.src = "https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit";
            script.async = true;
            script.defer = true;
            script.onload = () => {
                if (!window.turnstile) {
                    fail("Turnstile did not initialize");
                    return;
                }
                settled = true;
                window.clearTimeout(timeout);
                resolve();
            };
            script.onerror = () => fail("Turnstile could not be loaded");
            document.head.append(script);
        });
        return loadPromise;
    }

    function remove(elementId) {
        const widgetId = widgets.get(elementId);
        if (widgetId != null && window.turnstile?.remove) {
            try { window.turnstile.remove(widgetId); } catch { /* 容器清空后无需再处理旧实例。 */ }
        }
        widgets.delete(elementId);
        widgetStates.delete(elementId);
        document.getElementById(elementId)?.replaceChildren();
    }

    async function render(elementId, action, onSuccess, onError) {
        if (!enabled) return null;
        if (widgets.has(elementId)) {
            const state = widgetStates.get(elementId);
            if (state !== "error" && state !== "expired") return widgets.get(elementId);
            // 过期或失败的实例不能继续取 token，先清理再创建新挑战。
            remove(elementId);
        }
        if (pendingRenders.has(elementId)) return pendingRenders.get(elementId);
        const pending = (async () => {
            await loadScript();
            const element = document.getElementById(elementId);
            if (!element) throw new Error(`Missing Turnstile container: ${elementId}`);
            try {
                const widgetId = window.turnstile.render(element, {
                    sitekey: siteKey,
                    action,
                    theme: "light",
                    size: "flexible",
                    callback: (token) => {
                        widgetStates.set(elementId, "solved");
                        onSuccess?.(token);
                    },
                    "expired-callback": () => {
                        widgetStates.set(elementId, "expired");
                        onError?.("Verification expired. Please verify again. / 验证已过期，请重新验证");
                    },
                    "error-callback": () => {
                        widgetStates.set(elementId, "error");
                        onError?.("Verification could not load. Please reopen the dialog and retry. / 验证加载失败，请重新打开窗口后重试");
                    }
                });
                widgets.set(elementId, widgetId);
                widgetStates.set(elementId, "waiting");
                return widgetId;
            } catch (error) {
                onError?.("Verification could not load. Please refresh and retry. / 验证加载失败，请刷新后重试");
                throw error;
            }
        })().finally(() => pendingRenders.delete(elementId));
        pendingRenders.set(elementId, pending);
        return pending;
    }

    function response(elementId) {
        if (!enabled || !window.turnstile) return "";
        const widgetId = widgets.get(elementId);
        return widgetId == null ? "" : (window.turnstile.getResponse(widgetId) || "");
    }

    function reset(elementId) {
        const widgetId = widgets.get(elementId);
        if (widgetId == null || !window.turnstile) return;
        widgetStates.set(elementId, "waiting");
        window.turnstile.reset(widgetId);
    }

    return { configure, render, response, reset, remove };
})();
