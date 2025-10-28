function sendMessage() {
    const input = document.getElementById("userInput");
    const message = input.value.trim();
    if (!message) return;

    appendMessage("user", message);
    input.value = "";

    fetch("/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ message })
    })
        .then(res => res.text())
        .then(response => {
            simulateTyping(() => appendMessage("bot", response));
        });
}

function appendMessage(sender, text) {
    const chatbox = document.getElementById("chatbox");
    const messageDiv = document.createElement("div");
    messageDiv.className = `message ${sender}`;

    const avatar = document.createElement("div");
    avatar.className = "avatar";

    const textDiv = document.createElement("div");
    textDiv.className = "text";
    textDiv.textContent = text;

    const timestamp = document.createElement("div");
    timestamp.className = "timestamp";
    timestamp.textContent = new Date().toLocaleTimeString();

    messageDiv.appendChild(avatar);
    messageDiv.appendChild(textDiv);
    messageDiv.appendChild(timestamp);
    chatbox.appendChild(messageDiv);
    chatbox.scrollTop = chatbox.scrollHeight;
}

function simulateTyping(callback) {
    const chatbox = document.getElementById("chatbox");
    const typingDiv = document.createElement("div");
    typingDiv.className = "message bot";
    typingDiv.innerHTML = `<div class="avatar"></div><div class="text">Typing...</div>`;
    chatbox.appendChild(typingDiv);
    chatbox.scrollTop = chatbox.scrollHeight;

    setTimeout(() => {
        chatbox.removeChild(typingDiv);
        callback();
    }, 1000);
}
window.onload = function () {
    appendMessage("bot", "👋 Hi there! I'm your onboarding assistant. Ask me anything to get started.");
};
document.getElementById("userInput").addEventListener("keydown", function (event) {
    if (event.key === "Enter") {
        event.preventDefault();
        sendMessage();
    }
});
