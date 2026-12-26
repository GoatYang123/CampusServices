"use strict";

// 手机端折叠导航：桌面端保留原有横向导航，不修改页面跳转或登录逻辑。
(() => {
    const toggle = document.querySelector("#mobile-menu-toggle");
    const menu = document.querySelector("#primary-navigation");
    if (!toggle || !menu) return;
    const mobile = window.matchMedia("(max-width: 640px)");

    function setOpen(open) {
        const expanded = mobile.matches && open;
        menu.classList.toggle("mobile-open", expanded);
        toggle.setAttribute("aria-expanded", String(expanded));
        toggle.setAttribute("aria-label", expanded ? "Close navigation / 关闭导航" : "Open navigation / 打开导航");
    }

    toggle.addEventListener("click", () => setOpen(toggle.getAttribute("aria-expanded") !== "true"));
    menu.addEventListener("campus:ink-nav-commit", () => setOpen(false));
    // 选择任一栏目后立即收起菜单，原栏目自身的切换或链接行为继续执行。
    menu.addEventListener("click", (event) => {
        if (event.target.closest("button, a")) setOpen(false);
    });
    document.addEventListener("click", (event) => {
        if (!menu.contains(event.target) && !toggle.contains(event.target)) setOpen(false);
    });
    document.addEventListener("keydown", (event) => {
        if (event.key === "Escape" && toggle.getAttribute("aria-expanded") === "true") {
            setOpen(false);
            toggle.focus();
        }
    });
    // 旋转到桌面宽度后清除手机菜单状态，避免恢复手机时意外展开。
    mobile.addEventListener("change", () => setOpen(false));
})();
