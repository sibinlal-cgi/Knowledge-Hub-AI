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
    appendMessage("user", message);
    input.value = "";

    fetch("/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
            username: localStorage.getItem("chatUser"),
            message: message
        })
    })
    .then(res => res.text())
    .then(response => simulateTyping(() => appendMessage("bot", response)))
    .catch(error => appendMessage("bot", "Sorry, I encountered an error. Please try again."));
}

// -------------------- Append Message --------------------
function getFormattedTime() {
    return new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: true });
}

function appendMessage(sender, text) {
    const chatbox = document.getElementById("chatbox");
    const messageDiv = document.createElement("div");
    messageDiv.className = `message ${sender}`;

    const avatar = document.createElement("div");
    avatar.className = "avatar";

    const textDiv = document.createElement("div");
    textDiv.className = "text";

    if (sender === "bot") { textDiv.innerHTML = marked.parse(text); }
    else { textDiv.innerHTML = text.replace(/\n/g, "<br>"); }

    const timestamp = document.createElement("div");
    timestamp.className = "timestamp";
    timestamp.textContent = getFormattedTime();

    messageDiv.appendChild(avatar);
    messageDiv.appendChild(textDiv);
    messageDiv.appendChild(timestamp);
    chatbox.appendChild(messageDiv);
    chatbox.scrollTop = chatbox.scrollHeight;
}

// -------------------- Mic Button --------------------
const micBtn = document.getElementById("micBtn");
micBtn.addEventListener("click", () => {
    if (!('webkitSpeechRecognition' in window) && !('SpeechRecognition' in window)) {
        alert("Your browser does not support speech recognition."); return;
    }

    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
    const recognition = new SpeechRecognition();
    recognition.lang = 'en-US';
    recognition.interimResults = false;
    recognition.maxAlternatives = 1;

    micBtn.disabled = true;
    micBtn.textContent = "🎙️ Listening...";
    recognition.start();

    recognition.onresult = (event) => {
        const transcript = event.results[0][0].transcript;
        document.getElementById("userInput").value = transcript;
        sendMessage();
    };

    recognition.onerror = () => { micBtn.disabled = false; micBtn.textContent = "🎤"; };
    recognition.onend = () => { micBtn.disabled = false; micBtn.textContent = "🎤"; };
});

// -------------------- Onload --------------------
window.onload = function () {
    appendMessage("bot", "👋 Hi there! I'm your onboarding assistant. Ask me anything to get started.");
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