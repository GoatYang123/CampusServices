"use strict";

// 顶部导航接入夏夏的 AI 灵感「墨滴相连」。原生链接保留为文字标签与无脚本回退。
(() => {
    const menu = document.querySelector("#primary-navigation");
    const kit = window.XiaxiaNav?.ink;
    if (!menu || !kit || document.body.classList.contains("admin-page")) return;

    const controls = Array.from(menu.querySelectorAll("button, a"));
    if (!controls.length) return;
    const count = controls.length;
    const labelText = (control) => control.querySelector(".nav-zh")?.textContent.trim() || control.textContent.trim();
    const items = controls.map(labelText);
    const isGpaPage = document.body.classList.contains("gpa-page");
    const serviceKeys = ["forum", "melody", "volunteer", "gpa"];
    const iconMap = count === 5 ? [0, 1, 2, 3, 4] : [0, 1, 2, 3, 2, 4];

    const shell = document.createElement("div");
    shell.className = "ink-nav-shell";
    const canvas = document.createElement("canvas");
    canvas.className = "ink-nav-canvas";
    canvas.width = 1440;
    canvas.height = 270;
    canvas.setAttribute("aria-keyshortcuts", "ArrowLeft ArrowRight Home End 1 2 3 4 5 6");
    const labels = document.createElement("div");
    labels.className = "ink-nav-labels";
    labels.style.setProperty("--ink-items", String(count));
    shell.append(canvas, labels);
    menu.querySelector(":scope > .segmented-indicator")?.classList.add("ink-native-indicator");
    controls.forEach((control) => labels.appendChild(control));
    menu.appendChild(shell);

    const activeButtonIndex = () => {
        const explicit = controls.findIndex((control) => control.classList.contains("active") || control.getAttribute("aria-current") === "page");
        return explicit >= 0 ? explicit : 0;
    };

    let activeServiceIndex = isGpaPage ? activeButtonIndex() : 0;
    let player = null;

    function updateLabels(index) {
        controls.forEach((control, itemIndex) => {
            const selected = itemIndex === index;
            control.classList.toggle("active", selected);
            if (selected) control.setAttribute("aria-current", "page");
            else control.removeAttribute("aria-current");
        });
    }

    function emitCommit() {
        menu.dispatchEvent(new CustomEvent("campus:ink-nav-commit"));
    }

    function activateItem(index) {
        if (index < 0 || index >= count) return;
        if (isGpaPage) {
            const href = controls[index].getAttribute("href");
            emitCommit();
            if (href) window.location.assign(href);
            return;
        }
        if (index < serviceKeys.length && typeof window.switchService === "function") {
            activeServiceIndex = index;
            window.switchService(serviceKeys[index]);
        } else if (index === serviceKeys.length && typeof window.openUpdateDialog === "function") {
            window.openUpdateDialog();
        }
        emitCommit();
    }

    try {
        player = kit.mount(canvas, {
            initial: activeButtonIndex(),
            items,
            iconMap,
            compact: true,
            transparent: true,
            viewportWidth: count === 5 ? 1284 : 1440,
            viewportHeight: 270,
            centerX: 720,
            centerY: 507,
            ariaLabel: "顶部导航 / Primary navigation",
            onChange(index) {
                updateLabels(index);
                activateItem(index);
            },
            onReselect(index) {
                activateItem(index);
            },
            onState(state) {
                if (!state.active) return;
                controls.forEach((control, itemIndex) => {
                    control.dataset.inkTarget = String(itemIndex === state.value);
                });
            }
        });
    } catch (error) {
        // 保留原按钮，不在动画组件失败时阻断导航。
        controls.forEach((control) => menu.appendChild(control));
        shell.remove();
        console.warn("Ink navigation unavailable; native navigation remains active.", error);
        return;
    }

    controls.forEach((control, index) => {
        control.addEventListener("click", (event) => {
            event.preventDefault();
            event.stopImmediatePropagation();
            player.select(index, "label");
        }, true);
    });

    function resize() {
        const width = shell.getBoundingClientRect().width;
        if (!width) return;
        const height = window.innerWidth <= 640 ? 92 : 104;
        canvas.style.height = `${height}px`;
        canvas.height = 270;
        canvas.width = Math.max(270, Math.round(270 * width / height));
        player.redraw();
    }

    menu.classList.add("ink-enhanced");
    document.body.classList.add("ink-nav-ready");
    updateLabels(player.index);
    activeServiceIndex = Math.min(player.index, serviceKeys.length - 1);
    resize();
    window.addEventListener("resize", resize);
    window.addEventListener("campus:skin-applied", resize);

    const updatesDialog = document.querySelector("#updates-dialog");
    updatesDialog?.addEventListener("close", () => {
        player.sync(activeServiceIndex);
        updateLabels(activeServiceIndex);
    });

    window.CampusInkNav = Object.freeze({
        player,
        count,
        sync(index) {
            if (index < 0 || index >= serviceKeys.length) return;
            activeServiceIndex = index;
            player.sync(index);
            updateLabels(index);
        },
        get index() {
            return player.index;
        }
    });
})();
