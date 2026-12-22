(function () {
    const app = window.SearchApp;
    if (!app || !app.notifications || !app.voiceSearch || !app.imageSearch) {
        throw new Error("Os módulos da barra de pesquisa não foram carregados.");
    }

    const showNotification = app.notifications.initialize();
    app.voiceSearch.initialize({ showNotification });
    app.imageSearch.initialize({ showNotification });

    const queryInput = document.getElementById("results-query");
    const resultsForm = document.getElementById("results-search-form");
    const modeInput = document.getElementById("results-mode-input");
    const queryLabel = document.getElementById("results-query-label");
    const status = document.getElementById("search-results-status");
    const webResultsHeading = document.getElementById("web-results-heading");
    const standardResultsPanel = document.getElementById("standard-results-panel");
    const aiModePanel = document.getElementById("ai-mode-panel");
    const aiModeQuery = document.getElementById("ai-mode-query");
    const standardModeButton = document.getElementById("standard-mode-button");
    const aiModeButton = document.getElementById("ai-mode-button");
    const resultsList = document.getElementById("search-results-list");
    const instantAnswerCard = document.getElementById("instant-answer-card");
    const instantAnswerTitle = document.getElementById("instant-answer-title");
    const instantAnswerSnippet = document.getElementById("instant-answer-snippet");
    const instantAnswerLink = document.getElementById("instant-answer-link");
    const instantAnswerUrl = document.getElementById("instant-answer-url");
    const wikiArticleContent = document.getElementById("wiki-article-content");
    const wikiInfobox = document.getElementById("wiki-infobox");
    const wikiInfoboxList = document.getElementById("wiki-infobox-list");
    const wikiInfoboxToggle = document.getElementById("wiki-infobox-toggle");
    const params = new URLSearchParams(window.location.search);
    const query = (params.get("q") || "").trim();
    const visibleInfoboxEntries = 6;
    let currentMode = params.get("mode") === "ai" ? "ai" : "standard";
    let resultsLoaded = false;

    function showError(message) {
        status.textContent = message;
        status.dataset.type = "error";
    }

    function renderResults(results) {
        resultsList.replaceChildren();
        results.forEach((result) => {
            let resultUrl;
            try {
                resultUrl = new URL(result.url);
            } catch {
                return;
            }
            if (resultUrl.protocol !== "http:" && resultUrl.protocol !== "https:") {
                return;
            }

            const item = document.createElement("li");
            const title = document.createElement("a");
            const url = document.createElement("span");
            const snippet = document.createElement("p");

            title.className = "search-result-title";
            title.href = resultUrl.href;
            title.target = "_blank";
            title.rel = "noopener noreferrer";
            title.textContent = result.title;
            url.className = "search-result-url";
            url.textContent = resultUrl.hostname;
            snippet.className = "search-result-snippet";
            snippet.textContent = result.snippet;
            item.append(title, url, snippet);
            resultsList.append(item);
        });
    }

    function renderInfobox(entries) {
        wikiInfoboxList.replaceChildren();
        const validEntries = Array.isArray(entries)
            ? entries.filter((entry) => (
                entry
                && typeof entry === "object"
                && typeof entry.label === "string"
                && entry.label.trim()
                && typeof entry.value === "string"
                && entry.value.trim()
            ))
            : [];
        validEntries.forEach((entry, index) => {
            const label = document.createElement("dt");
            const value = document.createElement("dd");
            label.textContent = entry.label;
            value.textContent = entry.value;
            label.hidden = index >= visibleInfoboxEntries;
            value.hidden = index >= visibleInfoboxEntries;
            wikiInfoboxList.append(label, value);
        });
        const hasMoreEntries = validEntries.length > visibleInfoboxEntries;
        wikiInfoboxToggle.hidden = !hasMoreEntries;
        wikiInfoboxToggle.textContent = "Ver mais...";
        wikiInfoboxToggle.setAttribute("aria-expanded", "false");
        wikiInfobox.hidden = validEntries.length === 0;
        wikiArticleContent.classList.toggle("has-infobox", validEntries.length > 0);
    }

    function toggleInfobox() {
        const expanded = wikiInfoboxToggle.getAttribute("aria-expanded") === "true";
        const hiddenEntries = Array.from(wikiInfoboxList.children)
            .slice(visibleInfoboxEntries * 2);
        hiddenEntries.forEach((entry) => {
            entry.hidden = !expanded;
        });
        wikiInfoboxToggle.setAttribute("aria-expanded", String(!expanded));
        wikiInfoboxToggle.textContent = expanded ? "Ver mais..." : "Ver menos";
    }

    function setMode(mode) {
        currentMode = mode;
        const isAiMode = mode === "ai";
        modeInput.value = mode;
        standardModeButton.setAttribute("aria-pressed", String(!isAiMode));
        aiModeButton.setAttribute("aria-pressed", String(isAiMode));
        standardResultsPanel.hidden = isAiMode;
        aiModePanel.hidden = !isAiMode;
        aiModeQuery.textContent = query ? `Consulta: ${query}` : "";
        if (!isAiMode && !resultsLoaded) {
            loadResults();
        }
    }

    function renderInstantAnswer(result) {
        if (!result) {
            instantAnswerCard.hidden = true;
            renderInfobox([]);
            return;
        }

        let resultUrl;
        try {
            resultUrl = new URL(result.url);
        } catch {
            instantAnswerCard.hidden = true;
            renderInfobox([]);
            return;
        }
        if (resultUrl.protocol !== "http:" && resultUrl.protocol !== "https:") {
            instantAnswerCard.hidden = true;
            renderInfobox([]);
            return;
        }

        instantAnswerTitle.textContent = result.title;
        instantAnswerSnippet.textContent = result.snippet;
        instantAnswerLink.href = resultUrl.href;
        instantAnswerUrl.textContent = resultUrl.hostname;
        renderInfobox(result.infobox);
        instantAnswerCard.hidden = false;
    }

    wikiInfoboxToggle.addEventListener("click", toggleInfobox);
    standardModeButton.addEventListener("click", () => setMode("standard"));
    aiModeButton.addEventListener("click", () => setMode("ai"));
    resultsForm.addEventListener("submit", (event) => {
        if (app.imageSearch.getSelectedImage()) {
            event.preventDefault();
            showNotification(
                "A busca reversa por imagem ainda não está integrada. Remova o anexo ou use a pesquisa por texto.",
                "error"
            );
            return;
        }
        modeInput.value = currentMode;
    });

    async function loadResults() {
        if (currentMode !== "standard") {
            return;
        }
        if (!query) {
            showError("Digite uma pesquisa para ver os resultados.");
            queryInput.focus();
            return;
        }

        queryInput.value = query;
        queryLabel.textContent = `Resultados para: ${query}`;
        const endpoint = new URL("/search", window.location.origin);
        endpoint.searchParams.set("q", query);

        try {
            const response = await fetch(endpoint, { headers: { Accept: "application/json" } });
            const data = await response.json();
            if (!response.ok) {
                throw new Error(data.error || "A pesquisa não pôde ser concluída.");
            }

            const results = Array.isArray(data.results) ? data.results : [];
            renderInstantAnswer(data.instantAnswer);
            renderResults(results);
            resultsLoaded = true;
            webResultsHeading.hidden = results.length === 0;
            status.textContent = results.length === 0
                ? data.instantAnswer
                    ? "Nenhum resultado web encontrado. Veja a resposta da Wikipédia."
                    : "Nenhum resultado encontrado."
                : `${results.length} resultado(s) encontrado(s).`;
        } catch (error) {
            showError(error instanceof TypeError
                ? "Não foi possível conectar ao backend. Inicie o servidor Java e tente novamente."
                : error.message);
        }
    }

    setMode(currentMode);
})();
