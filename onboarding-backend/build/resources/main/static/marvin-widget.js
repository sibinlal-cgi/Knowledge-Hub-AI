function sendMessage() {
    const input = document.getElementById("userInput");
    const message = input.value.trim();
    if (!message) return;

    document.getElementById("chatbox").innerHTML += `<p><b>You:</b> ${message}</p>`;
    input.value = "";

    fetch("/chat", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ message })
    })
        .then(res => res.text())
        .then(response => {
            document.getElementById("chatbox").innerHTML += `<p><b>Bot:</b> ${response}</p>`;
        });
}
