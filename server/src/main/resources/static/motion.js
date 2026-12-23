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

    let activeSlideCleanup = null;

    function slide(outgoing, incoming, direction = 1) {
        // 快速连续切换时先完成上一次清理，避免多个页面同时保持可见。
        activeSlideCleanup?.();
        activeSlideCleanup = null;
        if (!incoming || outgoing === incoming || reduced() || !outgoing?.animate || !incoming.animate) {
            outgoing?.classList.add("hidden");
            incoming?.classList.remove("hidden");
            return;
        }
        const parent = incoming.parentElement;
        const outgoingCss = outgoing.style.cssText;
        const incomingCss = incoming.style.cssText;
        const parentCss = parent.style.cssText;
        const parentRect = parent.getBoundingClientRect();
        const outgoingRect = outgoing.getBoundingClientRect();
        outgoing.classList.remove("hidden");
        incoming.classList.remove("hidden");
        const incomingHeight = incoming.getBoundingClientRect().height;
        const offset = direction >= 0 ? 48 : -48;
        Object.assign(outgoing.style, {
            position: "absolute",
            top: `${outgoingRect.top - parentRect.top}px`,
            left: `${outgoingRect.left - parentRect.left}px`,
            width: `${outgoingRect.width}px`,
            zIndex: "2",
            pointerEvents: "none"
        });
        parent.style.position = "relative";
        parent.style.minHeight = `${parentRect.height + Math.max(0, incomingHeight - outgoingRect.height)}px`;
        parent.style.overflowX = "clip";
        const outgoingAnimation = outgoing.animate([
            { opacity: 1, transform: "translateX(0)" },
            { opacity: 0, transform: `translateX(${-offset}px)` }
        ], { duration: 240, easing: "ease-out", fill: "forwards" });
        const incomingAnimation = incoming.animate([
            { opacity: 0, transform: `translateX(${offset}px)` },
            { opacity: 1, transform: "translateX(0)" }
        ], { duration: 260, easing: "ease-out", fill: "forwards" });
        let cleaned = false;
        const cleanup = () => {
            if (cleaned) return;
            cleaned = true;
            outgoing.classList.add("hidden");
            incoming.classList.remove("hidden");
            outgoing.style.cssText = outgoingCss;
            incoming.style.cssText = incomingCss;
            parent.style.cssText = parentCss;
            // fill:forwards 会在内联样式恢复后继续保留位移，结束时必须取消动画对象。
            outgoingAnimation.cancel();
            incomingAnimation.cancel();
            if (activeSlideCleanup === cleanup) activeSlideCleanup = null;
        };
        activeSlideCleanup = cleanup;
        // 仅结束动画后恢复文档流，旧页面滑出、新页面从另一侧滑入。
        Promise.allSettled([outgoingAnimation.finished, incomingAnimation.finished]).then(cleanup);
        window.setTimeout(cleanup, 340);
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

    return { reduced, slide, view, list, page };
})();

window.CampusMotion.page();
