(function (global) {
    const app = global.SearchApp || (global.SearchApp = {});

    function initialize(options) {
        const { showNotification } = options;
        const searchBox = document.getElementById("search-box");
        const searchButton = document.getElementById("image-search-button");
        const searchImageAttachment = document.getElementById("search-image-attachment");
        const searchImageThumbnail = document.getElementById("search-image-thumbnail");
        const removeSearchImageButton = document.getElementById("remove-search-image");
        const dialog = document.getElementById("image-search-dialog");
        const computerButton = document.getElementById("image-from-computer");
        const cameraButton = document.getElementById("image-from-camera");
        const fileInput = document.getElementById("image-file-input");
        const dropzone = document.getElementById("image-dropzone");
        const cameraPanel = document.getElementById("image-camera-panel");
        const cameraPreview = document.getElementById("image-camera-preview");
        const captureButton = document.getElementById("capture-image");
        const previewPanel = document.getElementById("image-preview-panel");
        const imagePreview = document.getElementById("image-preview");
        const fileName = document.getElementById("image-file-name");
        const removeButton = document.getElementById("remove-image");
        const closeButton = document.getElementById("close-image-search");
        const status = document.getElementById("image-search-status");
        let selectedImage = null;
        let previewUrl = null;
        let cameraStream = null;
        let isStartingCamera = false;

        function setStatus(message, type) {
            status.textContent = message;
            if (type) {
                status.dataset.type = type;
            } else {
                delete status.dataset.type;
            }
        }

        function stopCamera() {
            if (cameraStream) {
                cameraStream.getTracks().forEach((track) => track.stop());
                cameraStream = null;
            }
            cameraPreview.pause();
            cameraPreview.srcObject = null;
            cameraPanel.hidden = true;
            captureButton.disabled = true;
        }

        function clearSelection() {
            selectedImage = null;
            previewPanel.hidden = true;
            searchImageAttachment.hidden = true;
            searchImageThumbnail.removeAttribute("src");
            searchBox.classList.remove("has-attached-image");
            imagePreview.removeAttribute("src");
            fileName.textContent = "";
            searchButton.classList.remove("has-attached-image");
            searchButton.setAttribute("aria-pressed", "false");
            searchButton.setAttribute("aria-label", "Pesquisar por imagem");
            searchButton.title = "Pesquisar por imagem";
            if (previewUrl) {
                URL.revokeObjectURL(previewUrl);
                previewUrl = null;
            }
        }

        function setSelection(file) {
            if (!file || !file.type.toLowerCase().startsWith("image/")) {
                const message = "Escolha um arquivo de imagem válido.";
                setStatus(message, "error");
                showNotification(message, "error");
                return;
            }

            stopCamera();
            if (previewUrl) {
                URL.revokeObjectURL(previewUrl);
            }

            selectedImage = file;
            previewUrl = URL.createObjectURL(file);
            imagePreview.src = previewUrl;
            searchImageThumbnail.src = previewUrl;
            searchImageAttachment.hidden = false;
            searchBox.classList.add("has-attached-image");
            fileName.textContent = file.name;
            previewPanel.hidden = false;
            searchButton.classList.add("has-attached-image");
            searchButton.setAttribute("aria-pressed", "true");
            searchButton.setAttribute("aria-label", "Imagem anexada. Alterar imagem");
            searchButton.title = "Imagem anexada. Alterar imagem";
            setStatus("Imagem anexada e pronta para uso.");
        }

        function handleFiles(files) {
            if (!files.length) {
                return;
            }
            if (files.length > 1) {
                const message = "Selecione apenas uma imagem por vez.";
                setStatus(message, "error");
                showNotification(message, "error");
                return;
            }
            setSelection(files[0]);
        }

        async function startCamera() {
            if (isStartingCamera) {
                return;
            }
            if (!global.navigator.mediaDevices
                || typeof global.navigator.mediaDevices.getUserMedia !== "function") {
                const message = global.isSecureContext
                    ? "Este navegador não oferece acesso à câmera."
                    : "A câmera requer uma página segura, como HTTPS ou localhost.";
                setStatus(message, "error");
                showNotification(message, "error");
                return;
            }

            stopCamera();
            setStatus("Aguardando permissão para acessar a câmera...");
            cameraPanel.hidden = false;
            cameraButton.disabled = true;
            isStartingCamera = true;

            try {
                cameraStream = await global.navigator.mediaDevices.getUserMedia({
                    audio: false,
                    video: { facingMode: { ideal: "environment" } },
                });
                if (!dialog.open) {
                    stopCamera();
                    return;
                }

                cameraPreview.srcObject = cameraStream;
                await cameraPreview.play();
                if (!dialog.open) {
                    stopCamera();
                    return;
                }

                captureButton.disabled = false;
                setStatus("Câmera pronta. Tire uma foto ou escolha um arquivo.");
            } catch (error) {
                stopCamera();
                if (!dialog.open) {
                    return;
                }
                const messages = {
                    NotAllowedError: "A permissão para usar a câmera foi negada. Verifique as permissões do navegador.",
                    NotFoundError: "Nenhuma câmera foi encontrada neste dispositivo.",
                    NotReadableError: "Não foi possível iniciar a câmera. Ela pode estar em uso por outro aplicativo.",
                    SecurityError: "O navegador bloqueou o acesso à câmera. Abra a página em HTTPS ou localhost.",
                };
                const message = messages[error.name]
                    || `Não foi possível acessar a câmera: ${error.message}`;
                setStatus(message, "error");
                showNotification(message, "error");
            } finally {
                isStartingCamera = false;
                cameraButton.disabled = false;
            }
        }

        function capturePhoto() {
            if (!cameraStream || !cameraPreview.videoWidth || !cameraPreview.videoHeight) {
                const message = "A câmera ainda não está pronta. Aguarde e tente novamente.";
                setStatus(message, "error");
                showNotification(message, "error");
                return;
            }

            const canvas = document.createElement("canvas");
            canvas.width = cameraPreview.videoWidth;
            canvas.height = cameraPreview.videoHeight;
            const context = canvas.getContext("2d");
            if (!context) {
                const message = "Não foi possível preparar a captura da câmera.";
                setStatus(message, "error");
                showNotification(message, "error");
                return;
            }
            context.drawImage(cameraPreview, 0, 0, canvas.width, canvas.height);
            canvas.toBlob((blob) => {
                if (!dialog.open) {
                    return;
                }
                if (!blob) {
                    const message = "Não foi possível criar a imagem capturada.";
                    setStatus(message, "error");
                    showNotification(message, "error");
                    return;
                }
                const capturedFile = new File(
                    [blob],
                    `imagem-da-camera-${Date.now()}.jpg`,
                    { type: blob.type || "image/jpeg" }
                );
                setSelection(capturedFile);
            }, "image/jpeg", 0.92);
        }

        searchButton.addEventListener("click", () => {
            setStatus(selectedImage ? "Imagem anexada e pronta para uso." : "");
            dialog.showModal();
        });
        computerButton.addEventListener("click", () => {
            stopCamera();
            setStatus("Escolha uma imagem do seu dispositivo.");
            fileInput.click();
        });
        cameraButton.addEventListener("click", startCamera);
        captureButton.addEventListener("click", capturePhoto);
        fileInput.addEventListener("change", () => {
            handleFiles(Array.from(fileInput.files || []));
            fileInput.value = "";
        });
        removeButton.addEventListener("click", () => {
            clearSelection();
            setStatus("Imagem removida.");
        });
        removeSearchImageButton.addEventListener("click", () => {
            clearSelection();
            setStatus("Imagem removida.");
        });
        closeButton.addEventListener("click", () => dialog.close());
        dialog.addEventListener("close", () => {
            stopCamera();
            fileInput.value = "";
        });
        dialog.addEventListener("click", (event) => {
            if (event.target === dialog) {
                dialog.close();
            }
        });
        dropzone.addEventListener("click", stopCamera);
        dropzone.addEventListener("keydown", (event) => {
            if (event.key === "Enter" || event.key === " ") {
                event.preventDefault();
                stopCamera();
                fileInput.click();
            }
        });
        dropzone.addEventListener("dragover", (event) => {
            event.preventDefault();
            dropzone.classList.add("is-dragging");
        });
        dropzone.addEventListener("dragleave", (event) => {
            if (!dropzone.contains(event.relatedTarget)) {
                dropzone.classList.remove("is-dragging");
            }
        });
        dropzone.addEventListener("drop", (event) => {
            event.preventDefault();
            dropzone.classList.remove("is-dragging");
            handleFiles(Array.from(event.dataTransfer.files));
        });
        global.addEventListener("pagehide", stopCamera);

        app.imageSearch.getSelectedImage = () => selectedImage;
    }

    app.imageSearch = { initialize };
})(window);
