// ===========================
// 🌟 GLOBAL STATES
// ===========================
let githubHelpMode = false;

// ===========================
// 🧠 MESSAGE HELPERS
// ===========================
function isGreeting(text) {
    return /^(hi|hello|hey)$/i.test(text.trim());
}

function isThanks(text) {
    return /(thanks|thank you)/i.test(text);
}

function isQuestion(text) {
    return text.includes("?") || /^(what|how|why|when|where|can|do|does|is|are)/i.test(text.trim());
}

function getRandomFollowUp() {
    const followUps = [
        "💡 Would you like more details on this?",
        "😊 Need help with anything else?",
        "👉 Want me to explain this further?"
    ];
    return followUps[Math.floor(Math.random() * followUps.length)];
}

// ===========================
// ⌨️ Typing Simulation
// ===========================
function simulateTyping(callback) {
    const chatbox = document.getElementById("chatbox");

    const typingDiv = document.createElement("div");
    typingDiv.className = "message bot typing";

    const avatar = document.createElement("div");
    avatar.className = "avatar";

    const textDiv = document.createElement("div");
    textDiv.className = "text typing-text";
    textDiv.textContent = "Typing...";

    typingDiv.appendChild(avatar);
    typingDiv.appendChild(textDiv);
    chatbox.appendChild(typingDiv);
    chatbox.scrollTop = chatbox.scrollHeight;

    setTimeout(() => {
        typingDiv.remove();
        callback();
    }, 800);
}

// ===========================
// 🔍 GitHub Question Detector
// ===========================
function isGithubQuestion(text) {
    const keywords = [
        "github", "git", "branch", "commit",
        "push", "pull", "pull request",
        "repo", "repository"
    ];
    return keywords.some(k => text.toLowerCase().includes(k));
}

// ===========================
// 💬 MAIN SEND MESSAGE
// ===========================
function sendMessage() {
    const input = document.getElementById("userInput");
    const message = input.value.trim();
    if (!message) return;

    appendMessage("user", message);
    input.value = "";

    const lowerMsg = message.toLowerCase();

    // ===========================
    // 🙏 Thanks Handling
    // ===========================
    if (isThanks(lowerMsg)) {
        simulateTyping(() => {
            appendMessage(
                "bot",
                "👋 I’m here whenever you need help with policies, tools, or onboarding info. Have a great day!"
            );
        });
        return;
    }

    // ===========================
    // 🔁 GitHub Button Mode
    // ===========================
    if (githubHelpMode) {
        if (lowerMsg.includes("call")) {
            showCallHelp();
            return;
        }
        if (lowerMsg.includes("ticket")) {
            showTicketHelp();
            return;
        }
        githubHelpMode = false;
    }

    // ===========================
    // Backend Call
    // ===========================
    simulateTyping(() => {
        fetch("/chat", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ message })
        })
        .then(res => res.text())
        .then(response => {
            simulateTyping(() => {

                // Friendly intro only for questions
                if (isQuestion(message) && !isGreeting(message)) {
                    appendMessage(
                        "bot",
                        "Okay that’s a great question, let me help you with this 👇"
                    );
                }

                appendMessage("bot", response);

                // Dress code special follow-up
                if (lowerMsg.includes("dress code")) {
                    appendMessage(
                        "bot",
                        "💡 Would you like more details on dress code for your location?"
                    );
                }
                // Generic follow-up for other questions
                else if (isQuestion(message)) {
                    appendMessage("bot", getRandomFollowUp());
                }

                if (isGithubQuestion(message)) {
                    showGithubActions();
                    githubHelpMode = true;
                } else {
                    githubHelpMode = false;
                }
            });
        })
        .catch(() => {
            appendMessage("bot", "⚠️ Something went wrong. Please try again.");
        });
    });
}

// ===========================
// 🎯 GitHub Action Buttons
// ===========================
function showGithubActions() {
    simulateTyping(() => {
        appendMessage("bot", "💡 Need more help with GitHub?");

        const chatbox = document.getElementById("chatbox");

        const wrapper = document.createElement("div");
        wrapper.className = "message bot";

        const avatar = document.createElement("div");
        avatar.className = "avatar";

        const buttons = document.createElement("div");
        buttons.className = "text action-buttons";

        const callBtn = document.createElement("button");
        callBtn.className = "action-btn";
        callBtn.innerHTML = "📞 Call Helpdesk";
        callBtn.onclick = showCallHelp;

        const ticketBtn = document.createElement("button");
        ticketBtn.className = "action-btn secondary";
        ticketBtn.innerHTML = "🎟 Raise Ticket";
        ticketBtn.onclick = showTicketHelp;

        buttons.appendChild(callBtn);
        buttons.appendChild(ticketBtn);

        wrapper.appendChild(avatar);
        wrapper.appendChild(buttons);

        chatbox.appendChild(wrapper);
        chatbox.scrollTop = chatbox.scrollHeight;
    });
}

function showCallHelp() {
    simulateTyping(() => appendMessage("bot",
`📞 GitHub Helpdesk Call Support

👉 0008000501415`
    ));
}

function showTicketHelp() {
    simulateTyping(() => appendMessage("bot",
`🔗 GitHub Support Ticket

👉 https://itsm-prod-sso.cgi.com/rsso/start`
    ));
}

// ===========================
// 🕒 Timestamp Helper
// ===========================
function getFormattedTime() {
    return new Date().toLocaleTimeString([], {
        hour: "2-digit",
        minute: "2-digit",
        hour12: true
    });
}

// ===========================
// 🧱 Append Message
// ===========================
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
    timestamp.textContent = getFormattedTime();

    messageDiv.appendChild(avatar);
    messageDiv.appendChild(textDiv);
    messageDiv.appendChild(timestamp);

    chatbox.appendChild(messageDiv);
    chatbox.scrollTop = chatbox.scrollHeight;
}

// ===========================
// 👋 Initial Greeting
// ===========================
window.onload = function () {
    appendMessage(
        "bot",
        "👋 Hi there! I'm your onboarding assistant. Ask me anything to get started."
    );
};

// ===========================
// ⏎ Enter Key Support
// ===========================
document.getElementById("userInput").addEventListener("keydown", function (event) {
    if (event.key === "Enter") {
        event.preventDefault();
        sendMessage();
    }
});

// ===========================
// 🎤 Voice to Text
// ===========================
const micBtn = document.getElementById("micBtn");
let recognition;
let isListening = false;

if ("webkitSpeechRecognition" in window) {
    recognition = new webkitSpeechRecognition();
    recognition.lang = "en-US";

    recognition.onstart = () => {
        isListening = true;
        micBtn.textContent = "🎙️";
    };

    recognition.onend = () => {
        isListening = false;
        micBtn.textContent = "🎤";
    };

    recognition.onresult = (event) => {
        document.getElementById("userInput").value =
            event.results[0][0].transcript;
    };
}

micBtn.addEventListener("click", () => {
    if (!recognition) return;
    isListening ? recognition.stop() : recognition.start();
});
