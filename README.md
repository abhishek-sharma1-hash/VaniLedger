[README (1).md](https://github.com/user-attachments/files/35632314/README.1.md)
# VaniLedger

**VaniLedger** is a voice-first digital khata, customer ledger, and live inventory Android app built for Indian shopkeepers and Kirana stores. Record *udhaar* (credit) and *jama* (payments) by speaking naturally in **Hinglish**, **Hindi**, or **English**, automatically deduct stock from inventory, and send WhatsApp payment reminders with optional UPI links.

---

## Key Features

### 1. Voice-First Digital Khata & Hands-Free Mode
- **Multilingual Voice Entry:** Supports **Hinglish**, **Hindi (Devanagari)**, and **English (India)** via Android `SpeechRecognizer` and `TextToSpeech`.
- **Keyword-Focused Parsing:** Extracts only **Customer Name**, **Product Name(s)**, **Quantity**, **Amount**, and **Transaction Type** (*Udhaar* / *Jama*) while ignoring conversational filler.
- **Auto-Stop & Hands-Free Save:** Automatically stops entry listening and transitions into Hands-Free Voice Confirmation as soon as all 4 required fields (Name, Item, Quantity, Amount) are captured—just say *"Haan / Save"* to confirm, *"Dobara"* to retry, or *"Cancel"* to discard.
- **Live Khata Summary:** Tracks **Outstanding Balance** (*Total Credit − Total Paid*), Today's Credit, Today's Collections, search/filtering, and instant deletion.

### 2. Customer Directory & Profiles
- **Auto-Aggregated Customer Cards:** Every customer displays live net balance, total credit, total paid, and recent activity.
- **One-Tap Mark Paid (Jama):** Record full or partial payments directly from any customer card.
- **Editable Customer Profiles:** View and edit customer name, phone number, notes, full transaction history, or delete a customer along with their transactions (with confirmation).

### 3. Live Inventory & Expiry Alerts
- **Real-Time Auto-Deduction:** Saving a credit entry with matching items (e.g., *"Ramesh ko 2 kg atta 120 udhaar"*) automatically deducts stock from inventory (supports unit conversion like grams → kg and Hindi/Hinglish synonyms).
- **Quick Stock Controls:** Add, edit, increment/decrement (`+` / `-`), or delete inventory items with unit tracking and expiry dates.
- **In-App & System Notifications:** Alerts the shopkeeper when items are expired, expiring soon, or running low on stock.

### 4. Payment Reminders (WhatsApp + Conditional UPI)
- Share formatted Hindi/English payment reminders directly to WhatsApp or SMS.
- **UPI Deep-Link Guard:** UPI payment links (`upi://pay?...`) are automatically enabled and included **only** when the shopkeeper has configured a valid UPI ID in Settings.

### 5. Local-First Persistence & Cloud Sync
- **Instant Local-First Updates:** Every ledger entry, customer edit, inventory adjustment, and deletion is saved immediately to Jetpack DataStore so the UI updates with zero lag—even offline.
- **Email/Password Auth & Skip Mode:** Sign up or log in with Firebase Authentication (Email & Password) for background cloud sync across devices, or tap **Skip** to use the app locally right away.
- **Account Management:** Update shop name, owner name, UPI ID, profile photo (using the zero-permission Android Photo Picker), or permanently delete account and cloud data from Settings.

### 6. Adaptive Material 3 UI & Themes
- Full **Light**, **Dark**, and **System** theme switching with proper edge-to-edge status/navigation bar contrast and OEM force-dark protection.
- Adaptive layouts supporting phones (`NavigationBar`) and wide screens/tablets (`NavigationRail`).

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin |
| **UI** | Jetpack Compose, Material Design 3, Edge-to-Edge |
| **Architecture** | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| **Local Storage** | Jetpack DataStore Preferences (local-first cache & settings) |
| **Cloud Backend** | Firebase Authentication (Email/Password) & Cloud Firestore |
| **Voice & Speech** | Android `SpeechRecognizer` & `TextToSpeech` |
| **Testing** | JUnit 4, Robolectric, Coroutines Test |
| **SDK** | `minSdk 24` · `targetSdk 36` · `compileSdk 36` |

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts
│   ├── google-services.json                 # Firebase Android configuration
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt          # Entry point, theme host, adaptive navigation
│       │   │   ├── data/
│       │   │   │   ├── Models.kt            # Domain models, formatters & parsed entry state
│       │   │   │   ├── VaniLedgerRepository.kt     # Atomic local DataStore persistence
│       │   │   │   ├── FirestoreSyncRepository.kt  # Firebase Auth + Firestore CRUD & sync
│       │   │   │   ├── FirestoreErrorHandler.kt    # Structured error mapping
│       │   │   │   ├── InventoryMatcher.kt         # Bilingual item matching & unit deduction
│       │   │   │   └── ProfileImageHelper.kt       # Local profile photo storage helper
│       │   │   ├── notifications/
│       │   │   │   └── ExpiryNotificationHelper.kt # Expiry alert channels & notifications
│       │   │   ├── ui/
│       │   │   │   ├── components/
│       │   │   │   │   └── VoiceAndReminderSheets.kt # Voice capture, hands-free & reminder sheets
│       │   │   │   ├── screens/
│       │   │   │   │   ├── AuthScreen.kt             # Login / Sign Up / Skip screen
│       │   │   │   │   ├── OnboardingRegistrationScreen.kt
│       │   │   │   │   ├── SplashScreen.kt
│       │   │   │   │   ├── HomeLedgerScreen.kt       # Khata dashboard & recent entries
│       │   │   │   │   ├── CustomersScreen.kt        # Customer directory, Mark Paid & profile edit
│       │   │   │   │   ├── InventoryScreen.kt        # Stock management & expiry badges
│       │   │   │   │   └── SettingsScreen.kt         # Shop profile, UPI, language, theme, delete account
│       │   │   │   └── theme/                        # Material 3 Color, Typography & Theme
│       │   │   ├── viewmodel/
│       │   │   │   └── VaniLedgerViewModel.kt        # Single source of truth & sync orchestration
│       │   │   └── voice/
│       │   │       ├── VoiceController.kt            # Continuous speech recognition & TTS
│       │   │       ├── VoiceLedgerParser.kt          # Hinglish/Hindi/English keyword parser
│       │   │       └── ReminderIntentHelper.kt       # WhatsApp/SMS & conditional UPI link builder
│       │   └── res/                                  # Adaptive launcher icons, strings, themes, drawables
│       └── test/java/com/example/
│           └── ExampleUnitTest.kt           # Parser, inventory deduction, UPI & hands-free tests
├── firestore.rules                          # Owner-scoped Cloud Firestore security rules
├── firestore.test.js                        # Security rules verification tests
├── firebase-blueprint.json                  # Firestore schema blueprint
├── firebase.json                            # Firebase CLI configuration
└── gradle/libs.versions.toml                # Version catalog
```

---

## Firestore Schema & Security

All cloud data is strictly isolated per authenticated user under `users/{userId}`:

- `users/{userId}` — Shop profile & preferences (`storeName`, `ownerName`, `upiId`, `voiceLanguage`, `themeMode`, `handsFreeVoiceSave`, etc.)
- `users/{userId}/transactions/{transactionId}` — Credit (*udhaar*) and payment (*jama*) ledger entries
- `users/{userId}/inventory/{itemId}` — Shop products, quantities, units, aliases, and expiry timestamps
- `users/{userId}/customers/{customerId}` — Customer profiles, phone numbers, and notes

Security rules in [`firestore.rules`](./firestore.rules) enforce zero-trust owner-only access (`request.auth.uid == userId`), immutable ownership fields, and strict field type/range validation.

---

## Building & Testing

### Prerequisites
- Android Studio (or Gradle + JDK 11+)
- Android SDK 36 installed
- A valid `app/google-services.json` from your Firebase project (with **Email/Password Authentication** and **Cloud Firestore** enabled)

### Build Debug APK
```bash
gradle :app:assembleDebug
```

### Run Unit Tests
```bash
gradle :app:testDebugUnitTest
```

### Deploy Firestore Security Rules
```bash
firebase deploy --only firestore:rules
```

---

## Permissions Used
- `INTERNET` / `ACCESS_NETWORK_STATE` — Cloud sync & authentication
- `RECORD_AUDIO` — Requested at runtime for voice ledger entries and hands-free confirmation
- `POST_NOTIFICATIONS` — Requested at runtime on Android 13+ for inventory expiry alerts
- Profile photos use Android's zero-permission **Photo Picker** (`PickVisualMedia`) — no broad storage permissions are requested.
