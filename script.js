(function initializeSearchPage(global) {
    const app = global.SearchApp;
    const maximumQuickAccesses = 6;

    if (!app) {
        throw new Error("Os módulos da página de pesquisa não foram carregados.");
    }

    const showNotification = app.notifications.initialize();
    const storage = app.quickAccessStorage.create({
        maximumQuickAccesses,
        showNotification,
        storageKey: "search.quick-access.v1",
    });

    app.uiEffects.initializePointerEffects();
    app.search.initialize();
    app.voiceSearch.initialize({ showNotification });
    app.imageSearch.initialize({ showNotification });
    app.quickAccess.initialize({
        findFavicon: app.quickAccessFavicon.findFavicon,
        maximumQuickAccesses,
        showNotification,
        storage,
        trackPointer: app.uiEffects.trackPointer,
    });
})(window);
