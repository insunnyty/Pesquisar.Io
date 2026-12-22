(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function initialize() {
        const searchInput = document.getElementById("termo-pesquisa");
        const searchBox = document.getElementById("search-box");
        const searchLogo = document.getElementById("search-logo");
        const searchQueryTitle = document.getElementById("search-query-title");

        function updateSearchLayout() {
            const query = searchInput.value;
            const hasQuery = query.length > 0;

            searchBox.classList.toggle("is-compact", hasQuery);
            searchLogo.hidden = hasQuery;
            searchQueryTitle.hidden = !hasQuery;

            if (!hasQuery) {
                searchQueryTitle.replaceChildren();
                return;
            }

            const selectionStart = searchInput.selectionStart;
            const caretPosition = selectionStart === null ? query.length : selectionStart;
            const caret = document.createElement("span");
            caret.className = "search-caret";
            caret.setAttribute("aria-hidden", "true");
            searchQueryTitle.replaceChildren(
                document.createTextNode(query.slice(0, caretPosition)),
                caret,
                document.createTextNode(query.slice(caretPosition))
            );
        }

        searchInput.addEventListener("input", updateSearchLayout);
        searchInput.addEventListener("keyup", updateSearchLayout);
        searchInput.addEventListener("select", updateSearchLayout);
        searchInput.addEventListener("click", updateSearchLayout);
        window.addEventListener("pageshow", (event) => {
            const navigationEntries = window.performance.getEntriesByType("navigation");
            const navigation = navigationEntries.length > 0 ? navigationEntries[0] : null;

            if (event.persisted || (navigation && navigation.type === "back_forward")) {
                searchInput.value = "";
                updateSearchLayout();
            }
        });
    }

    app.search = { initialize };
})(window);
