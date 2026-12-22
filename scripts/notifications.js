(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function initialize() {
        const siteNotification = document.getElementById("site-notification");
        let notificationTimer = 0;
        let notificationHideTimer = 0;

        function showNotification(message, type) {
            window.clearTimeout(notificationTimer);
            window.clearTimeout(notificationHideTimer);
            siteNotification.textContent = message;
            siteNotification.dataset.type = type || "success";
            siteNotification.hidden = false;
            window.requestAnimationFrame(() => siteNotification.classList.add("is-visible"));
            notificationTimer = window.setTimeout(() => {
                siteNotification.classList.remove("is-visible");
                notificationHideTimer = window.setTimeout(() => {
                    siteNotification.hidden = true;
                }, 180);
            }, 4820);
        }

        return showNotification;
    }

    app.notifications = { initialize };
})(window);
