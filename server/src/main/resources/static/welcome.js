"use strict";

// 独立主页：实时公开数据、服务导航与有节制的指针微交互。
window.CampusHome = (() => {
    const $home = (selector) => document.querySelector(selector);
    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
    const finePointer = window.matchMedia("(pointer: fine)");
    const today = () => new Date(Date.now() + 8 * 60 * 60 * 1000).toISOString().slice(0, 10);
    let loaded = false;

    function updateAccess() {
        const signedIn = Boolean(state.user);
        $home("#home-auth-button")?.classList.toggle("hidden", signedIn);
        const note = $home("#home-session-note");
        if (note) {
            note.textContent = signedIn
                ? `Signed in as ${state.user.name} / 欢迎回来，${state.user.name}`
                : "Browsing as guest / 游客浏览，登录后参与互动";
        }
    }

    function renderPublicData(menu) {
        const settings = state.settings || {};
        $home("#home-version").textContent = settings.siteVersion ? `Version ${settings.siteVersion}` : "Campus services";
        $home("#home-pending-count").textContent = Number(settings.pendingCount || 0).toString().padStart(2, "0");
        $home("#home-played-count").textContent = Number(settings.playedCount || 0).toString().padStart(2, "0");
        $home("#home-student-count").textContent = Number(settings.studentCount || 0).toString().padStart(2, "0");
        const dishes = menu?.dishes?.length || 0;
        $home("#home-cafeteria-count").textContent = String(dishes).padStart(2, "0");
        $home("#home-cafeteria-caption").textContent = menu
            ? `${menu.menuDate} · 今日已发布菜单`
            : `${today()} · 菜单尚未发布`;
    }

    async function activate() {
        updateAccess();
        if (!isServiceOpen("cafeteria")) {
            renderPublicData(null);
            $home("#home-cafeteria-caption").textContent = `${today()} · 食堂栏目已下架`;
            loaded = true;
            return;
        }
        try {
            const menu = await api(`/api/cafeteria/menu?date=${encodeURIComponent(today())}`);
            renderPublicData(menu);
            loaded = true;
        } catch {
            renderPublicData(null);
            $home("#home-cafeteria-caption").textContent = "菜单读取失败，可进入食堂重试";
        }
    }

    function resetPointer(element) {
        element.style.transform = "translate3d(0, 0, 0)";
    }

    function bindPointer(element, strength) {
        if (!element) return;
        element.addEventListener("pointermove", (event) => {
            if (reducedMotion.matches || !finePointer.matches) return;
            const rect = element.getBoundingClientRect();
            const x = ((event.clientX - rect.left) / rect.width - 0.5) * strength;
            const y = ((event.clientY - rect.top) / rect.height - 0.5) * strength;
            element.style.transform = `translate3d(${x}px, ${y}px, 0)`;
        }, { passive: true });
        element.addEventListener("pointerleave", () => resetPointer(element));
        element.addEventListener("blur", () => resetPointer(element), true);
    }

    document.querySelectorAll("[data-home-service]").forEach((button) => {
        button.addEventListener("click", () => switchService(button.dataset.homeService));
    });
    bindPointer($home(".home-live"), 8);
    bindPointer($home(".home-primary-action"), 5);
    reducedMotion.addEventListener("change", () => {
        document.querySelectorAll(".home-live, .home-primary-action").forEach(resetPointer);
    });

    return { activate, updateAccess, get loaded() { return loaded; } };
})();
