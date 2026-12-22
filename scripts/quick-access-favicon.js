(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function loadImage(source) {
        return new Promise((resolve) => {
            const image = new Image();
            const timeout = window.setTimeout(() => finish(null), 3000);

            function finish(result) {
                window.clearTimeout(timeout);
                image.onload = null;
                image.onerror = null;
                resolve(result);
            }

            image.onload = () => finish(image);
            image.onerror = () => finish(null);
            image.src = source;
        });
    }

    async function findFavicon(pageUrl) {
        const paths = ["/favicon.ico", "/favicon.png", "/apple-touch-icon.png"];
        const sources = paths.map((path) => new URL(path, pageUrl).href);
        const images = await Promise.all(sources.map(loadImage));
        const faviconIndex = images.findIndex((image) => image !== null);
        return faviconIndex === -1 ? null : sources[faviconIndex];
    }

    app.quickAccessFavicon = { findFavicon };
})(window);
