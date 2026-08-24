// -------------------- Markdown & Link Config --------------------
const renderer = new marked.Renderer();
renderer.link = (href, title, text) => {
  const cleanHref = href.href || href;
  const cleanText = text || href.text || cleanHref;
  return `<a href="${cleanHref}" target="_blank" rel="noopener noreferrer">${cleanText}</a>`;
};
marked.setOptions({ renderer });

// -------------------- Authentication --------------------
if (!localStorage.getItem("chatUser")) {
    window.location.href = "/login.html";
}

let hasInteracted = false;

// -------------------- Panel Animation --------------------
function hideLeftPanel() {
    if (!hasInteracted) {
        hasInteracted = true;
        const leftPanel = document.querySelector('.left');
        const rightPanel = document.querySelector('.right');
        if (leftPanel && rightPanel) {
            leftPanel.classList.add('hidden');
            rightPanel.classList.add('expanded');
        }
    }
}

// -------------------- Typing Simulation --------------------
function simulateTyping(callback) {
    const chatbox = document.getElementById("chatbox");
    const typingDiv = document.createElement("div");
    typingDiv.className = "message bot typing";

    const avatar = document.createElement("div");
    avatar.className = "avatar";

    const textDiv = document.createElement("div");
    textDiv.className = "text typing-text";

    typingDiv.appendChild(avatar);
    typingDiv.appendChild(textDiv);
    chatbox.appendChild(typingDiv);
    chatbox.scrollTop = chatbox.scrollHeight;

    setTimeout(() => {
        typingDiv.remove();
        callback();
    }, 1000);
}

// -------------------- Send Message --------------------
function sendMessage() {
    const input = document.getElementById("userInput");
    let message = input.value.trim();
    message = message.replace(/\n/g, " ").replace(/\s+/g, " ");
    if (!message) return;

    hideLeftPanel();
    appendMessage("user", { answer: message });
    input.value = "";

    fetch("/chat/v2", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
            username: localStorage.getItem("chatUser"),
            message: message
        })
    })
    .then(res => {
        if (!res.ok) {
            throw new Error("HTTP error " + res.status);
        }
        return res.json();
    })
    .then(responseObj => simulateTyping(() => appendMessage("bot", responseObj)))
    .catch(error => {
        console.error("Chat API error: ", error);
        appendMessage("bot", { answer: "Sorry, I encountered an error retrieving the response. Please try again." });
    });
}

// -------------------- Append Message --------------------
function getFormattedTime() {
    return new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: true });
}

/**
 * Appends a message bubble to the chat screen.
 * Supports legacy formats (String) and modernized Visual RAG responses (Structured JSON).
 *
 * @param {string} sender "bot" or "user"
 * @param {object|string} data structured chat response object or legacy plain text string
 */
function appendMessage(sender, data) {
    const chatbox = document.getElementById("chatbox");

    // Outer wrapper
    const messageDiv = document.createElement("div");
    messageDiv.className = `message ${sender}`;

    // Avatar
    const avatar = document.createElement("div");
    avatar.className = "avatar";

    // Bubble wrapper (text + timestamp + attachments stacked vertically)
    const bubbleWrapper = document.createElement("div");
    bubbleWrapper.className = "bubble-wrapper";

    // Normalize data structure for backward compatibility
    let text = "";
    let attachments = [];
    if (typeof data === "string") {
        text = data;
    } else if (data && typeof data === "object") {
        text = data.answer || "";
        attachments = data.attachments || [];
    }

    // Text bubble
    const textDiv = document.createElement("div");
    textDiv.className = "text";
    if (sender === "bot") {
        textDiv.innerHTML = marked.parse(text);
    } else {
        textDiv.innerHTML = text.replace(/\n/g, "<br>");
    }
    bubbleWrapper.appendChild(textDiv);

    // Dynamic Attachment Rendering (Visual RAG)
    if (sender === "bot" && attachments && attachments.length > 0) {
        const attachmentsWrapper = document.createElement("div");
        attachmentsWrapper.className = "attachments-wrapper";

        attachments.forEach(attachment => {
            if (attachment.type === "IMAGE") {
                const attachContainer = document.createElement("div");
                attachContainer.className = "attachment-container";

                // Attachment Image
                const imgElement = document.createElement("img");
                imgElement.src = attachment.url;
                imgElement.alt = attachment.title || "Embedded Document Diagram";
                imgElement.className = "attachment-image";
                imgElement.onload = () => {
                    chatbox.scrollTop = chatbox.scrollHeight; // Auto-scroll once lazy-loaded image renders
                };
                imgElement.onerror = () => {
                    imgElement.style.display = "none"; // Hide silently if file missing or unauthorized
                    const errorMsg = document.createElement("span");
                    errorMsg.style.fontSize = "0.75rem";
                    errorMsg.style.color = "#ef4444";
                    errorMsg.style.padding = "4px";
                    errorMsg.textContent = "⚠️ Failed to load illustration asset";
                    attachContainer.appendChild(errorMsg);
                };

                // Click-to-Expand handler (Lightbox)
                imgElement.addEventListener("click", () => {
                    openLightbox(attachment.url, attachment.title, attachment.sourceDocument, attachment.pageNumber);
                });

                // Metadata Details Wrapper
                const metaDiv = document.createElement("div");
                metaDiv.className = "attachment-meta";

                const titleSpan = document.createElement("span");
                titleSpan.className = "attachment-title";
                titleSpan.textContent = attachment.title || "Illustration";

                const sourceSpan = document.createElement("span");
                sourceSpan.className = "attachment-source";
                const pageLabel = attachment.pageNumber > 0 ? `Page ${attachment.pageNumber}` : "Inline Element";
                sourceSpan.textContent = `Source: ${attachment.sourceDocument || "Document"} (${pageLabel})`;

                metaDiv.appendChild(titleSpan);
                metaDiv.appendChild(sourceSpan);

                attachContainer.appendChild(imgElement);
                attachContainer.appendChild(metaDiv);
                attachmentsWrapper.appendChild(attachContainer);
            }
        });

        bubbleWrapper.appendChild(attachmentsWrapper);
    }

    // Timestamp
    const timestamp = document.createElement("div");
    timestamp.className = "timestamp";
    timestamp.textContent = getFormattedTime();
    bubbleWrapper.appendChild(timestamp);

    if (sender === "bot") {
        messageDiv.appendChild(avatar);
        messageDiv.appendChild(bubbleWrapper);
    } else {
        messageDiv.appendChild(bubbleWrapper);
        messageDiv.appendChild(avatar);
    }

    chatbox.appendChild(messageDiv);
    chatbox.scrollTop = chatbox.scrollHeight;
}

/**
 * Dynamically creates and injects a fully responsive lightbox overlay
 * onto the DOM body to inspect high-resolution images.
 */
function openLightbox(url, title, sourceDocument, pageNumber) {
    const modal = document.createElement("div");
    modal.className = "lightbox-modal";

    const closeBtn = document.createElement("span");
    closeBtn.className = "lightbox-close";
    closeBtn.innerHTML = "&times;";

    const img = document.createElement("img");
    img.src = url;
    img.className = "lightbox-content";

    const caption = document.createElement("div");
    caption.className = "lightbox-caption";
    const pageLabel = pageNumber > 0 ? `Page ${pageNumber}` : "Inline Element";
    caption.textContent = `${title || "Illustration"} | Source: ${sourceDocument || "Onboarding Document"} (${pageLabel})`;

    modal.appendChild(closeBtn);
    modal.appendChild(img);
    modal.appendChild(caption);
    document.body.appendChild(modal);

    // Dismissal handlers
    const closeModal = () => modal.remove();
    modal.addEventListener("click", closeModal);
    closeBtn.addEventListener("click", closeModal);
    document.addEventListener("keydown", function escapeHandler(e) {
        if (e.key === "Escape") {
            closeModal();
            document.removeEventListener("keydown", escapeHandler);
        }
    });
}

// -------------------- Onload --------------------
window.onload = function () {
    appendMessage("bot", "👋 Hi there! I'm MARV1N's onboarding assistant. Ask me anything to get started.");
    document.getElementById("userInput").addEventListener("focus", hideLeftPanel);
};

// -------------------- Enter Key --------------------
const inputElement = document.getElementById("userInput");
inputElement.addEventListener("keydown", function (event) {
    if (event.key === "Enter") { event.preventDefault(); sendMessage(); }
    if ((event.shiftKey || event.ctrlKey) && event.key === "Enter") { event.preventDefault(); }
});
inputElement.addEventListener("beforeinput", e => { if (e.data?.includes("\n")) e.preventDefault(); });
inputElement.addEventListener("input", e => { e.target.value = e.target.value.replace(/\n/g, " "); });

// -------------------- Logout --------------------
function logout() { localStorage.removeItem("chatUser"); window.location.href = "/login.html"; }
