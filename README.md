VaniLedger 🎙️📖

Hands-free, voice-first digital ledger for India's micro-merchants and Kirana stores.

VaniLedger eliminates the friction of manual paper ledgers (bahi-khata) and cumbersome smartphone typing for India's 60M+ local store owners. Designed specifically for shopkeepers dealing with rush hours, busy hands, or low digital literacy, VaniLedger allows complete credit (udhaar) and cash logging using natural speech in Hindi and Hinglish.

📌 Problem & Context

The Problem: During peak store hours, Kirana owners handle items, measure goods, and deal with physical cash. Recording credit or payment entries requires washing hands, unlocking a smartphone, and typing numbers into accounting apps—causing transaction delays and forgotten entries.

The Solution: An ambient, speech-first interface where the merchant simply speaks out the transaction as it happens. The system parses debtor details, item list, and amounts in real time, commits the entry to the ledger, and gives spoken confirmation.

✨ Key Features

Zero Secret Keys / Zero Setup: Uses native browser Web Speech API (SpeechRecognition & SpeechSynthesis). It works completely out of the box without external API keys or paid backend services.

Dialect & Hinglish Support: Accepts natural, mixed phrasing such as:

"Ramesh ko 2 packet doodh aur cheeni ka 180 rupaye udhaar likho"

"Suresh ne 500 rupaye jama kiye"

Instant Spoken Confirmation: Audibly confirms transactions back to the shopkeeper (e.g., "Ramesh ke khate mein ₹180 jod diye gaye hain") to guarantee zero recording errors without screen lookups.

Local Persistence: Retains transaction history across page reloads using browser localStorage.

Summary Dashboard: Provides instant visibility into today's total credit given, total received, and net outstanding balance.

🔁 End-to-End Core Flow

[Tap Mic / Spacebar] 
        ↓
Speak Transaction (e.g., "Ramesh ko 240 rupaye udhaar likho")
        ↓
Speech-to-Text Parsing (Extracts: Name, Amount, Type, Items)
        ↓
Ledger Entry Created & Stored (localStorage)
        ↓
Spoken Audio Confirmation ("Ramesh ke khate mein ₹240 jod diye gaye hain")


🚀 Getting Started

This project is built as a zero-dependency, client-side web application. It requires no environment variables or API credentials.

Prerequisites

A modern Chromium-based browser (Google Chrome, Microsoft Edge, Brave) with microphone permissions enabled.

Run Locally

Clone the repository:

git clone https://github.com/<your-username>/vaniledger.git
cd vaniledger


Launch the application:

Option A (Direct): Double-click index.html to open it in your browser.

Option B (Local Server):

# Using Python
python3 -m http.server 8000
# Or using Node
npx serve .


Open http://localhost:8000 in Google Chrome.

🛠️ Tech Stack

Frontend: HTML5, CSS3 / Tailwind CSS, JavaScript (ES6+)

Speech Recognition: Web Speech API (webkitSpeechRecognition)

Text-to-Speech: Web Speech Synthesis (window.speechSynthesis)

Storage: Browser localStorage (offline-first architecture)

📋 Evaluation Deliverables

GitHub Repository: Public, zero-config launch.

Theme: Livelihoods and small business.

Live Demo / Platform Link: AI Studio Prototype

License: MIT
