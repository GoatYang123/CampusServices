"use strict";

window.CampusHome = (() => {
    const el = selector => document.querySelector(selector);
    const zone = { timeZone: "Asia/Shanghai" };
    const dateKey = new Intl.DateTimeFormat("sv-SE", zone);
    const dateLabel = new Intl.DateTimeFormat("en-US", {
        ...zone, weekday: "long", month: "long", day: "numeric", year: "numeric"
    });
    const hour = new Intl.DateTimeFormat("en-GB", { ...zone, hour: "2-digit", hourCycle: "h23" });
    let lastDate;
    let requestId = 0;

    function updateAccess(now = new Date()) {
        const h = Number(hour.format(now));
        const [en, zh] = h < 12 ? ["Good morning", "早上好"]
            : h < 18 ? ["Good afternoon", "下午好"] : ["Good evening", "晚上好"];
        const name = state.user?.name?.trim();
        const secondary = document.createElement("span");
        secondary.textContent = zh;
        el("#home-title").replaceChildren(name ? en + ", " + name : en, secondary);
        el("#home-date").dateTime = dateKey.format(now);
        el("#home-date span").textContent = dateLabel.format(now) + " · " +
            now.toLocaleDateString("zh-CN", { ...zone, weekday: "long" });
    }

    function count(service, value) {
        const output = el("#home-" + service + "-count");
        const valid = Number.isInteger(value) && value >= 0;
        output.textContent = valid ? value.toLocaleString("en-US") : "";
        output.parentElement.hidden = !valid;
        el(".home-live").hidden = !el(".home-counts > div:not([hidden])");
    }

    function renderOverview() {
        const settings = state.settings;
        const melody = isServiceOpen("melody");
        count("pending", melody ? settings?.pendingCount : null);
        count("played", melody ? settings?.playedCount : null);
        count("student", settings?.studentCount);
        if (!isServiceOpen("cafeteria")) count("cafeteria", null);
        const release = state.latestUpdate;
        const item = release?.items?.[0];
        el(".home-update").hidden = !item;
        if (!item) return;
        el("#home-version").textContent = release.version;
        el("#home-update-date").dateTime = release.releaseDate;
        el("#home-update-date").textContent = release.releaseDate;
        el("#home-update-topic").textContent = [item.titleEn, item.titleZh].filter(Boolean).join(" · ");
    }

    async function activate() {
        const now = new Date();
        const today = dateKey.format(now);
        const id = ++requestId;
        updateAccess(now);
        renderOverview();
        if (today !== lastDate) count("cafeteria", null);
        lastDate = today;
        if (!isServiceOpen("cafeteria")) return;
        try {
            const menu = await api(`/api/cafeteria/menu?date=${encodeURIComponent(today)}`);
            if (id !== requestId || !isServiceOpen("cafeteria")) return;
            count("cafeteria", menu?.menuDate === today ? menu.dishes?.length : null);
        } catch {
            if (id === requestId) count("cafeteria", null);
        }
    }

    document.querySelectorAll("[data-home-service]").forEach(button => {
        button.addEventListener("click", () => switchService(button.dataset.homeService));
    });
    el(".home-update").addEventListener("click", () => openUpdateDialog());
    document.addEventListener("visibilitychange", () => {
        if (document.hidden || state.activeService !== "home") return;
        if (dateKey.format(new Date()) !== lastDate) activate();
        else updateAccess();
    });
    return { activate, updateAccess, renderOverview };
})();
