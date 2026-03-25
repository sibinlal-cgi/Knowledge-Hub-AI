// Track if the user has interacted
if(!localStorage.getItem("chatUser")){
window.location.href="/login.html";
}

let hasInteracted = false;

function hideLeftPanel() {
  if (!hasInteracted) {
    hasInteracted = true;
    const leftPanel = document.querySelector('.left');
    const rightPanel = document.querySelector('.right');

    if (leftPanel && rightPanel) {
      leftPanel.classList.add('hidden');
      rightPanel.classList.add('expanded');
      console.log('✅ Animation triggered! Left panel hidden.');
    } else {
      console.error('❌ Could not find .left or .right elements');
    }
  }
}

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

function sendMessage() {
  const input = document.getElementById("userInput");
  let message = input.value.trim();

  // Remove any newlines from the message and collapse multiple spaces
  message = message.replace(/\n/g, " ").replace(/\s+/g, " ");

  if (!message) return;

  // Hide left panel on first interaction
  hideLeftPanel();

  appendMessage("user", message);
  input.value = "";

  fetch("/chat", {
    method: "POST",
    headers: {
      "Content-Type": "application/json"
    },
    body: JSON.stringify({
      username: localStorage.getItem("chatUser"),
      message: message
    })
  })
    .then(res => res.text())
    .then(response => {
      simulateTyping(() => appendMessage("bot", response));
    })
    .catch(error => {
      console.error('Error:', error);
      appendMessage("bot", "Sorry, I encountered an error. Please try again.");
    });
}

function getFormattedTime() {
  return new Date().toLocaleTimeString([], {
    hour: "2-digit",
    minute: "2-digit",
    hour12: true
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
  
  // Use marked library to parse markdown formatting
  if (sender === "bot") {
    textDiv.innerHTML = marked.parse(text);
  } else {
    textDiv.innerHTML = text.replace(/\n/g, "<br>");
  }

  const timestamp = document.createElement("div");
  timestamp.className = "timestamp";
  timestamp.textContent = getFormattedTime();

  messageDiv.appendChild(avatar);
  messageDiv.appendChild(textDiv);
  messageDiv.appendChild(timestamp);
  chatbox.appendChild(messageDiv);
  chatbox.scrollTop = chatbox.scrollHeight;
}

window.onload = function () {
  console.log('🚀 Chatbot loaded successfully!');
  appendMessage("bot", "👋 Hi there! I'm your onboarding assistant. Ask me anything to get started.");

  // Add focus event listener to trigger animation when clicking input
  const userInput = document.getElementById("userInput");
  if (userInput) {
    userInput.addEventListener("focus", hideLeftPanel);
    console.log('✅ Focus event listener attached');
  } else {
    console.error('❌ Could not find userInput element');
  }
};

// Add Enter key support
const inputElement = document.getElementById("userInput");
if (inputElement) {
  inputElement.addEventListener("keydown", function (event) {
    if (event.key === "Enter") {
      event.preventDefault();
      sendMessage();
    }
    // Prevent Shift+Enter and Ctrl+Enter
    if ((event.shiftKey || event.ctrlKey) && event.key === "Enter") {
      event.preventDefault();
    }
  });
  
  // Prevent any newlines being pasted or entered
  inputElement.addEventListener("beforeinput", function (event) {
    if (event.data && event.data.includes("\n")) {
      event.preventDefault();
    }
  });
  
  // Clean up any newlines in input value
  inputElement.addEventListener("input", function (event) {
    if (event.target.value.includes("\n")) {
      event.target.value = event.target.value.replace(/\n/g, " ");
    }
  });
}

function logout(){

localStorage.removeItem("chatUser");

window.location.href="/login.html";

}
