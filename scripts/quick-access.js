(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function initialize(options) {
        const { findFavicon, maximumQuickAccesses, showNotification, storage, trackPointer } = options;
        const addShortcutButton = document.getElementById("open-quick-access-dialog");
        const quickAccessDialog = document.getElementById("quick-access-dialog");
        const quickAccessForm = document.getElementById("quick-access-form");
        const quickAccessUrl = document.getElementById("quick-access-url");
        const dialogSubmitButton = quickAccessForm.querySelector(".dialog-submit");
        const dialogStatus = document.getElementById("quick-access-dialog-status");
        const quickAccessList = document.getElementById("quick-access-list");
        const toggleRemovalModeButton = document.getElementById("toggle-removal-mode");
        const quickAccessActions = document.querySelector(".quick-access-actions");
        const addShortcutItem = addShortcutButton.closest(".add-shortcut-item");
        let faviconLookupId = 0;
        let quickAccesses = [];
        let removalMode = false;

        function getAllowedUrl() {
            const inputValue = quickAccessUrl.value.trim();
            if (!inputValue) {
                quickAccessUrl.setCustomValidity(quickAccessUrl.value
                    ? "Informe um endereço válido, como exemplo.com ou https://exemplo.com."
                    : "");
                return null;
            }

            const normalizedValue = /^[a-z][a-z\d+.-]*:\/\//i.test(inputValue)
                ? inputValue
                : inputValue.startsWith("//")
                    ? `https:${inputValue}`
                    : `https://${inputValue}`;

            try {
                const url = new URL(normalizedValue);
                if (url.protocol === "http:" || url.protocol === "https:") {
                    quickAccessUrl.setCustomValidity("");
                    return url;
                }
            } catch (error) {
                if (!(error instanceof TypeError)) {
                    throw error;
                }
            }

            quickAccessUrl.setCustomValidity("Informe um endereço válido, como exemplo.com ou https://exemplo.com.");
            return null;
        }

        function updateDialogSubmitState() {
            dialogSubmitButton.disabled = !getAllowedUrl();
        }

        function createQuickAccess(access) {
            const pageUrl = new URL(access.url);
            const host = pageUrl.hostname.replace(/^www\./i, "");
            const item = document.createElement("li");
            const card = document.createElement("div");
            const link = document.createElement("a");
            const icon = document.createElement("span");
            const label = document.createElement("span");
            const removeButton = document.createElement("button");

            item.className = "quick-access-item";
            card.className = "quick-access-card";
            link.className = "quick-access-link";
            trackPointer(link, false);
            link.href = pageUrl.href;
            link.target = "_blank";
            link.rel = "noopener noreferrer";
            link.title = `Abrir ${host}`;
            link.setAttribute("aria-label", `Abrir ${host}`);

            icon.className = "quick-access-icon";
            if (access.faviconUrl) {
                const image = document.createElement("img");
                image.src = access.faviconUrl;
                image.alt = "";
                image.addEventListener("error", () => {
                    image.remove();
                    icon.textContent = host.charAt(0).toUpperCase();
                }, { once: true });
                icon.appendChild(image);
            } else {
                icon.textContent = host.charAt(0).toUpperCase();
            }

            label.className = "quick-access-label";
            label.textContent = host;
            link.append(icon, label);
            removeButton.className = "quick-access-remove";
            removeButton.type = "button";
            removeButton.textContent = "×";
            removeButton.setAttribute("aria-label", `Retirar acesso ${host}`);
            removeButton.title = `Retirar acesso ${host}`;
            removeButton.addEventListener("click", () => removeQuickAccess(access));
            card.append(link, removeButton);
            item.appendChild(card);
            quickAccessList.appendChild(item);
        }

        function renderQuickAccesses() {
            quickAccessList.querySelectorAll(".quick-access-item").forEach((item) => item.remove());
            quickAccesses.forEach(createQuickAccess);
        }

        function updateQuickAccessControls() {
            if (quickAccesses.length === 0) {
                removalMode = false;
            }

            addShortcutItem.hidden = !storage.isAvailable() || quickAccesses.length >= maximumQuickAccesses;
            toggleRemovalModeButton.hidden = quickAccesses.length === 0;
            quickAccessActions.hidden = quickAccesses.length === 0;
            toggleRemovalModeButton.disabled = !storage.isAvailable();
            toggleRemovalModeButton.textContent = removalMode ? "Concluir remoção" : "Retirar acessos";
            toggleRemovalModeButton.setAttribute("aria-pressed", String(removalMode));
            quickAccessList.classList.toggle("removal-mode", removalMode);
        }

        function removeQuickAccess(accessToRemove) {
            const updatedAccesses = quickAccesses.filter((access) => access !== accessToRemove);
            const storageError = storage.save(updatedAccesses);

            if (storageError) {
                showNotification(storageError === "QuotaExceededError"
                    ? "Não foi possível atualizar os acessos salvos por falta de espaço."
                    : "O navegador bloqueou o armazenamento local; o acesso não foi removido.", "error");
                return;
            }

            quickAccesses = updatedAccesses;
            renderQuickAccesses();
            updateQuickAccessControls();
            showNotification(accessToRemove
                ? `Acesso de ${new URL(accessToRemove.url).hostname.replace(/^www\./i, "")} removido.`
                : "Acesso removido.");
        }

        quickAccesses = storage.load();
        renderQuickAccesses();
        updateQuickAccessControls();

        addShortcutButton.addEventListener("click", () => {
            quickAccessDialog.showModal();
            quickAccessUrl.focus();
        });

        toggleRemovalModeButton.addEventListener("click", () => {
            removalMode = !removalMode;
            updateQuickAccessControls();
            showNotification(removalMode
                ? "Selecione o × de um acesso para removê-lo."
                : "Modo de remoção encerrado.");
        });

        quickAccessUrl.addEventListener("input", () => {
            dialogStatus.textContent = "";
            updateDialogSubmitState();
        });

        quickAccessUrl.addEventListener("change", () => {
            const pageUrl = getAllowedUrl();
            if (!pageUrl) {
                if (quickAccessUrl.value) {
                    showNotification("Informe um endereço válido, como exemplo.com ou https://exemplo.com.", "error");
                }
                return;
            }

            quickAccessUrl.value = pageUrl.href;
            updateDialogSubmitState();
        });

        quickAccessForm.querySelector(".dialog-cancel").addEventListener("click", () => {
            quickAccessDialog.close();
        });

        quickAccessDialog.addEventListener("click", (event) => {
            const bounds = quickAccessDialog.getBoundingClientRect();
            const clickedOutside = event.clientX < bounds.left
                || event.clientX > bounds.right
                || event.clientY < bounds.top
                || event.clientY > bounds.bottom;

            if (clickedOutside) {
                quickAccessDialog.close();
            }
        });

        quickAccessDialog.addEventListener("close", () => {
            faviconLookupId += 1;
            quickAccessForm.reset();
            quickAccessUrl.setCustomValidity("");
            quickAccessUrl.disabled = false;
            dialogSubmitButton.disabled = true;
            dialogStatus.textContent = "";
        });

        quickAccessForm.addEventListener("submit", async (event) => {
            event.preventDefault();
            const pageUrl = getAllowedUrl();

            if (!pageUrl) {
                quickAccessUrl.reportValidity();
                return;
            }

            if (quickAccesses.length >= maximumQuickAccesses) {
                dialogStatus.textContent = `Você já atingiu o limite de ${maximumQuickAccesses} acessos rápidos.`;
                showNotification(`Você já atingiu o limite de ${maximumQuickAccesses} acessos rápidos.`, "error");
                updateQuickAccessControls();
                return;
            }

            const lookupId = ++faviconLookupId;
            quickAccessUrl.disabled = true;
            dialogSubmitButton.disabled = true;
            dialogStatus.textContent = "Buscando o favicon da página...";

            const favicon = await findFavicon(pageUrl);
            if (!quickAccessDialog.open || lookupId !== faviconLookupId) {
                return;
            }

            const newAccess = {
                url: pageUrl.href,
                faviconUrl: favicon,
            };
            const updatedAccesses = [...quickAccesses, newAccess];
            const storageError = storage.save(updatedAccesses);

            if (storageError) {
                if (storageError === "SecurityError") {
                    updateQuickAccessControls();
                }
                quickAccessUrl.disabled = false;
                updateDialogSubmitState();
                const errorMessage = storageError === "QuotaExceededError"
                    ? "O armazenamento local está cheio; não foi possível salvar este acesso."
                    : "O navegador bloqueou o armazenamento local; não foi possível salvar este acesso.";
                dialogStatus.textContent = errorMessage;
                showNotification(errorMessage, "error");
                return;
            }

            quickAccesses = updatedAccesses;
            renderQuickAccesses();
            updateQuickAccessControls();
            const host = pageUrl.hostname.replace(/^www\./i, "");
            showNotification(!favicon
                ? `Acesso rápido adicionado: ${host}. Favicon não encontrado; foi usada a inicial do site.`
                : `Acesso rápido adicionado: ${host}.`);
            quickAccessDialog.close();
        });
    }

    app.quickAccess = { initialize };
})(window);
