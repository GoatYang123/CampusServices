"use strict";

window.CampusMotion = (() => {
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");
    const interactiveSelector = [
        ".primary-button", ".secondary-button", ".text-button", ".icon-button", ".tab", ".auth-tab",
        ".forum-action", ".table-button", ".vote-button", ".song-play-button", ".music-player-toggle",
        ".music-player-close", ".music-netease-account", ".music-lyric-line", ".netease-result",
        ".header-login-button", ".header-profile", ".welcome-guide-button"
    ].join(",");

    function reduced() {
        return media.matches;
    }

    function view(element, direction = 1) {
        if (!element || reduced()) return;
        const className = direction >= 0 ? "motion-view-enter" : "motion-view-enter-back";
        element.classList.remove("motion-view-enter", "motion-view-enter-back");
        void element.offsetWidth;
        element.classList.add(className);
        const cleanup = () => element.classList.remove(className);
        element.addEventListener("animationend", cleanup, { once: true });
        window.setTimeout(cleanup, 360);
    }

    function list(elements) {
        if (reduced()) return;
        [...elements].forEach((element, index) => {
            element.classList.add("motion-list-item");
            element.style.animationDelay = `${Math.min(index * 34, 170)}ms`;
            element.addEventListener("animationend", () => {
                element.classList.remove("motion-list-item");
                element.style.animationDelay = "";
            }, { once: true });
        });
    }

    function page() {
        if (reduced()) return;
        document.querySelectorAll(".page-shell, .admin-shell").forEach((element) => {
            element.classList.add("motion-page-enter");
        });
    }

    document.addEventListener("pointerdown", (event) => {
        if (reduced() || event.button !== 0) return;
        const target = event.target.closest(interactiveSelector);
        if (!target || target.disabled || target.getAttribute("aria-disabled") === "true") return;
        const rect = target.getBoundingClientRect();
        const ripple = document.createElement("span");
        const size = Math.max(rect.width, rect.height, 24) * 1.4;
        ripple.className = "motion-ripple";
        ripple.style.width = `${size}px`;
        ripple.style.height = `${size}px`;
        ripple.style.left = `${event.clientX - rect.left - size / 2}px`;
        ripple.style.top = `${event.clientY - rect.top - size / 2}px`;
        target.append(ripple);
        ripple.addEventListener("animationend", () => ripple.remove(), { once: true });
        window.setTimeout(() => ripple.remove(), 420);
    }, { passive: true });

    return { reduced, view, list, page };
})();

window.CampusMotion.page();
