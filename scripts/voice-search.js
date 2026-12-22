(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function initialize(options) {
        const { showNotification } = options;
        const audioButton = document.getElementById("voice-search-button");
        const searchForm = document.querySelector('form[role="search"]');
        const searchInput = document.getElementById("termo-pesquisa")
            || document.getElementById("results-query");
        const confirmationDialog = document.getElementById("voice-search-dialog");
        const transcriptPreview = document.getElementById("voice-search-transcript");
        const continueButton = document.getElementById("voice-search-more");
        const submitButton = document.getElementById("voice-search-submit");
        const silenceDelay = 2000;
        let activeRecognition = null;
        let silenceTimer = 0;

        function setListeningState(isListening) {
            audioButton.classList.toggle("is-listening", isListening);
            audioButton.setAttribute("aria-pressed", String(isListening));
            audioButton.setAttribute(
                "aria-label",
                isListening ? "Parar pesquisa por áudio" : "Pesquisar por áudio"
            );
            audioButton.title = isListening ? "Parar pesquisa por áudio" : "Pesquisar por áudio";
        }

        function stopRecognition(recognition) {
            window.clearTimeout(silenceTimer);
            try {
                recognition.stop();
            } catch (error) {
                if (!(error instanceof DOMException && error.name === "InvalidStateError")) {
                    throw error;
                }
            }
        }

        function askWhatToDoNext() {
            const query = searchInput.value.trim();
            if (!query) {
                showNotification("Nenhuma fala foi detectada. Tente novamente.", "error");
                return;
            }

            transcriptPreview.textContent = query;
            confirmationDialog.showModal();
        }

        function startListening() {
            const Recognition = global.SpeechRecognition || global.webkitSpeechRecognition;
            if (typeof Recognition !== "function") {
                showNotification("Este navegador não oferece reconhecimento de voz.", "error");
                return;
            }

            if (activeRecognition) {
                stopRecognition(activeRecognition);
                return;
            }

            const initialQuery = searchInput.value.trim();
            const recognition = new Recognition();
            let suppressConfirmation = false;
            activeRecognition = recognition;

            recognition.lang = "pt-BR";
            recognition.continuous = true;
            recognition.interimResults = true;

            recognition.onstart = () => {
                setListeningState(true);
                showNotification("Ouvindo... fale sua pesquisa.", "success");
            };

            recognition.onresult = (event) => {
                const phrases = [];
                for (let index = 0; index < event.results.length; index += 1) {
                    const phrase = event.results[index][0].transcript.trim();
                    if (phrase) {
                        phrases.push(phrase);
                    }
                }

                const spokenQuery = phrases.join(" ").replace(/\s+/g, " ").trim();
                if (!spokenQuery) {
                    return;
                }

                searchInput.value = [initialQuery, spokenQuery].filter(Boolean).join(" ");
                searchInput.dispatchEvent(new Event("input", { bubbles: true }));
                window.clearTimeout(silenceTimer);
                silenceTimer = window.setTimeout(() => {
                    if (activeRecognition === recognition) {
                        stopRecognition(recognition);
                    }
                }, silenceDelay);
            };

            recognition.onerror = (event) => {
                if (event.error === "no-speech") {
                    return;
                }

                suppressConfirmation = true;
                const messages = {
                    "audio-capture": "Não foi possível acessar um microfone. Verifique a conexão do dispositivo.",
                    "language-not-supported": "O reconhecimento de voz não oferece suporte a português do Brasil neste navegador.",
                    "network": "O serviço de reconhecimento de voz está indisponível. Verifique sua conexão.",
                    "not-allowed": "A permissão para usar o microfone foi negada. Verifique as permissões do navegador.",
                    "service-not-allowed": "O navegador bloqueou o serviço de reconhecimento de voz.",
                };
                showNotification(messages[event.error] || `Falha no reconhecimento de voz: ${event.error}.`, "error");
            };

            recognition.onend = () => {
                window.clearTimeout(silenceTimer);
                if (activeRecognition === recognition) {
                    activeRecognition = null;
                }
                setListeningState(false);

                if (!suppressConfirmation) {
                    askWhatToDoNext();
                }
            };

            try {
                recognition.start();
            } catch (error) {
                activeRecognition = null;
                setListeningState(false);
                if (error instanceof DOMException) {
                    showNotification(error.name === "NotAllowedError"
                        ? "A permissão para usar o microfone foi negada. Verifique as permissões do navegador."
                        : `Não foi possível iniciar o reconhecimento de voz: ${error.message}`, "error");
                    return;
                }
                throw error;
            }
        }

        audioButton.addEventListener("click", startListening);
        continueButton.addEventListener("click", () => {
            confirmationDialog.close();
            startListening();
        });
        submitButton.addEventListener("click", () => {
            confirmationDialog.close();
            searchForm.requestSubmit();
        });
    }

    app.voiceSearch = { initialize };
})(window);
