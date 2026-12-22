(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function create(options) {
        const { maximumQuickAccesses, showNotification, storageKey } = options;
        let storageAvailable = true;

        function normalizeStoredQuickAccess(value) {
            if (!value || typeof value !== "object" || Array.isArray(value) || typeof value.url !== "string") {
                return null;
            }

            let pageUrl;
            try {
                pageUrl = new URL(value.url);
            } catch (error) {
                if (error instanceof TypeError) {
                    return null;
                }
                throw error;
            }

            if ((pageUrl.protocol !== "http:" && pageUrl.protocol !== "https:") || pageUrl.username || pageUrl.password) {
                return null;
            }

            let faviconUrl = null;
            if (typeof value.faviconUrl === "string") {
                try {
                    const parsedFaviconUrl = new URL(value.faviconUrl);
                    if ((parsedFaviconUrl.protocol === "http:" || parsedFaviconUrl.protocol === "https:")
                        && !parsedFaviconUrl.username && !parsedFaviconUrl.password) {
                        faviconUrl = parsedFaviconUrl.href;
                    }
                } catch (error) {
                    if (!(error instanceof TypeError)) {
                        throw error;
                    }
                }
            }

            return { url: pageUrl.href, faviconUrl };
        }

        function load() {
            let serialized;
            try {
                serialized = window.localStorage.getItem(storageKey);
            } catch (error) {
                if (error instanceof DOMException && error.name === "SecurityError") {
                    storageAvailable = false;
                    showNotification("O navegador bloqueou o armazenamento local; não é possível salvar acessos.", "error");
                    return [];
                }
                throw error;
            }

            if (!serialized) {
                return [];
            }

            let parsed;
            try {
                parsed = JSON.parse(serialized);
            } catch (error) {
                if (error instanceof SyntaxError) {
                    showNotification("Os acessos salvos estão inválidos e não puderam ser carregados.", "error");
                    return [];
                }
                throw error;
            }

            if (!Array.isArray(parsed)) {
                showNotification("Os acessos salvos estão inválidos e não puderam ser carregados.", "error");
                return [];
            }

            const normalized = parsed.map(normalizeStoredQuickAccess).filter(Boolean);
            if (normalized.length !== parsed.length || parsed.length > maximumQuickAccesses) {
                showNotification(`Alguns acessos salvos foram ignorados; o limite é de ${maximumQuickAccesses}.`, "error");
            }
            return normalized.slice(0, maximumQuickAccesses);
        }

        function save(accesses) {
            try {
                window.localStorage.setItem(storageKey, JSON.stringify(accesses));
                return null;
            } catch (error) {
                if (error instanceof DOMException
                    && (error.name === "QuotaExceededError" || error.name === "SecurityError")) {
                    if (error.name === "SecurityError") {
                        storageAvailable = false;
                    }
                    return error.name;
                }
                throw error;
            }
        }

        function isAvailable() {
            return storageAvailable;
        }

        return { isAvailable, load, save };
    }

    app.quickAccessStorage = { create };
})(window);
