"use strict";

window.CampusSkin = (() => {
    const skins = ["LIGHT", "DARK", "CHRISTMAS", "SPRING_FESTIVAL", "SPRING_EQUINOX"];

    function apply(value) {
        const requested = String(value || "LIGHT").toUpperCase();
        document.body.dataset.skin = skins.includes(requested) ? requested : "LIGHT";
        const theme = document.querySelector('meta[name="theme-color"]');
        if (theme) theme.content = getComputedStyle(document.body).backgroundColor;
    }

    return { skins, apply, current: () => document.body.dataset.skin || "LIGHT" };
})();
