(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function trackPointer(button, preservePositionOnLeave) {
        button.addEventListener("pointermove", (event) => {
            const bounds = button.getBoundingClientRect();
            button.style.setProperty("--pointer-x", `${event.clientX - bounds.left}px`);
            button.style.setProperty("--pointer-y", `${event.clientY - bounds.top}px`);
        });

        if (!preservePositionOnLeave) {
            button.addEventListener("pointerleave", () => {
                button.style.removeProperty("--pointer-x");
                button.style.removeProperty("--pointer-y");
            });
        }
    }

    function initializePointerEffects() {
        document.querySelectorAll(".search-box button, .login-button, .customize-button").forEach((button) => {
            trackPointer(button, button.classList.contains("customize-button"));
        });
    }

    app.uiEffects = { initializePointerEffects, trackPointer };
})(window);
