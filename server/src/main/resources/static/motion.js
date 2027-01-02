"use strict";

window.CampusMotion = (() => {
    const media = window.matchMedia("(prefers-reduced-motion: reduce)");

    function segmented(container, tab, animate = true) {
        const indicator = container?.querySelector(":scope > .segmented-indicator");
        if (!indicator || !tab?.offsetWidth || getComputedStyle(indicator).display === "none") return;
        const padding = parseFloat(getComputedStyle(container).paddingLeft) || 0;
        indicator.style.transition = animate && !media.matches ? "transform 160ms ease-out, width 160ms ease-out" : "none";
        indicator.style.width = tab.offsetWidth + "px";
        indicator.style.transform = "translateX(" + (tab.offsetLeft - padding) + "px)";
    }

    function refreshSegmented() {
        document.querySelectorAll(".auth-switch, .content-tabs, .header-actions").forEach(container => {
            segmented(container, container.querySelector(".active"), false);
        });
    }

    function view(element) {
        if (!element || media.matches) return;
        element.animate([{ opacity: 0.75 }, { opacity: 1 }], { duration: 120, easing: "ease-out" });
    }

    function slide(outgoing, incoming) {
        if (!incoming) return;
        incoming.classList.remove("hidden");
        if (incoming === outgoing) return;
        outgoing?.classList.add("hidden");
        view(incoming);
    }

    // Measure natural height after a tab, validation message or media preview changes.
    // Animate the shell only, keeping the content and text at their actual size.
    function watchDialog(dialog) {
        let height = 0;
        let resizing;
        const observer = new MutationObserver(() => {
            if (!dialog.open) {
                resizing?.cancel();
                height = 0;
                return;
            }
            const current = resizing?.playState === "running" ? dialog.offsetHeight : height;
            resizing?.cancel();
            height = dialog.offsetHeight;
            if (!current || Math.abs(current - height) < 2 || media.matches) return;
            resizing = dialog.animate([
                { height: current + "px", overflow: "hidden" },
                { height: height + "px", overflow: "hidden" }
            ], { duration: 200, easing: "cubic-bezier(.2,.75,.3,1)" });
        });
        observer.observe(dialog, {
            subtree: true, childList: true, characterData: true,
            attributes: true, attributeFilter: ["open", "hidden", "class"]
        });
    }

    document.querySelectorAll("dialog.rules-dialog").forEach(watchDialog);
    window.addEventListener("resize", refreshSegmented);
    document.fonts.ready.then(refreshSegmented);
    return { slide, view, segmented, refreshSegmented };
})();
