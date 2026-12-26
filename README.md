# UM FloodWatch — Universiti Malaya Flash-Flood Early Warning & Safe Detour App

**Course:** WIA2007 Mobile Application Development (Universiti Malaya)  
**SDG Alignment:** **SDG 13: Climate Action** (Target **13.1** Resilience & Adaptive Capacity to Climate Hazards; Target **13.3** Early Warning & Institutional Awareness)  
**Tech Stack:** Kotlin • Jetpack Compose (Material 3) • MVVM + Clean Architecture • Navigation Compose • Coroutines & `StateFlow` • Room Database • Retrofit & OkHttp • Coil • Google Gemini 2.5 Flash API (with offline CV & Campus-NLP fallback)

---

## 1. Key Capabilities (5 Modules × 3 Functional Requirements)

### Module 1: User Authentication & Campus Profile (Cryptographic Backend)
- **FR1.1 UM Authentication, Registration & Guest Access:**
  - Real **PBKDF2-HMAC-SHA256** password hashing (65,536 iterations + 128-bit cryptographic salt, constant-time verification — zero plaintext passwords stored) + signed **HS256 JWT Bearer session tokens** persisted via `SessionTokenManager` and injected via OkHttp `AuthTokenInterceptor`.
  - Pre-seeded demo UM accounts for instant grading verification:
    - **Siswa Account:** `aiman.hakim@siswa.um.edu.my` / Password: `UmSiswa2026!` (Motorcycle profile, KK10/FSKTM subscriptions)
    - **Staff Account:** `farah.nadia@um.edu.my` / Password: `UmStaff2026!` (Sedan profile, Engineering/KL Gate subscriptions)
  - Full **Register UM ID** flow (validates `@siswa.um.edu.my` / `@um.edu.my`, Matric/Staff ID, password complexity, duplicate check), **Change Password** hash/token rotation in Profile, offline-first `sync_outbox` mutation queue, optional remote REST backend (`BACKEND_BASE_URL` in `local.properties`), and **One-Tap Guest Visitor Mode**.
- **FR1.2 Dynamic Commute Mode Thresholds:** Choose between `Pedestrian / Walking`, `Driving Car`, `Riding Motorcycle`, and `UM Shuttle Bus` to dynamically adjust water-depth safety thresholds across the Map, AI Advisor, and Detour Recommender.
- **FR1.3 Subscribed Campus Zones Manager:** Subscribe to real-time push alerts for specific UM gates, faculties, hotspots, and residential colleges (`KK1–KK13`).

### Module 2: Interactive UM Flood Map & Gate Status
- **FR2.1 Live Interactive UM Campus Map:** Pinch-to-zoom & pan custom Compose campus map of Universiti Malaya (Pantai Valley, Lingkungan Budi ring road, Tasik Varsiti, and all 4 gates: **KL Gate**, **PJ Gate**, **Damansara Gate**, **Gate 16**) that works offline without Google Maps API key crashes.
- **FR2.2 Layer Filter Chips:** Switch between **All Zones**, **Pedestrian Walkways** (highlighting covered skybridges/colonnades), **Vehicles (Sedan/Motorcycle)**, and **Historical Flood & Low-Lying Parking Hotspots** (e.g., PASUM & Faculty of Science parking).
- **FR2.3 Active Hazard Markers & Tap-to-View Status Cards:** Colorblind-accessible pins (`✓ Safe`, `! Caution / Ankle-Deep`, `✕ Unsafe`, `T Fallen Tree`, `P Low Parking`) with tap-to-view **Sedan / Motorcycle / Pedestrian** passability indicators.

### Module 3: Crowdsourced Incident Reporting
- **FR3.1 Camera & Gallery Incident Form:** Capture live photos via `FileProvider` camera, pick from gallery, or load an instant sample flood photo on emulators; tag UM campus location, hazard type (`Flood`, `Fallen Tree`, `Blocked Drain`, `Slow-Draining`), and estimated depth (`Puddle`, `Ankle-deep`, `Knee-deep`, `Impassable`).
- **FR3.2 Real-Time Community Verification:** Every report supports **"Still Flooded (Upvote)"** and **"Mark Cleared"** actions that update report freshness and recalculate live map severity in Room.
- **FR3.3 Sortable Community Feed:** Sort verified campus reports by **Most Recent** or **Proximity / Subscribed Zone**, plus per-zone filtering.

### Module 4: AI Flood Verification & Smart Advisory
- **FR4.1 AI Photo Verification (Computer Vision):** Calls **Gemini 2.5 Flash Vision** to verify genuine floodwater, estimate severity (`Puddle`, `Ankle-Deep`, `Impassable`), and display an anti-spam confidence badge. Automatically falls back to an on-device pixel-reflectance CV heuristic when offline or when no API key is set.
- **FR4.2 Smart Storm Summary & Q&A Chatbot (NLP):** Summarizes live campus reports and answers natural-language queries (e.g., *"Is KL Gate passable for a sedan right now?"* or *"Safest route from FSKTM to KK10?"*) grounded in live Room database state.
- **FR4.3 30-Min Predictive Flood Risk Banner:** Combines Open-Meteo / simulated Pantai Valley rainfall intensity (`mm/hr`) with historical UM flood hotspots to display an early warning banner before water levels peak.

### Module 5: Safe Navigation & Emergency Alert
- **FR5.1 Local Push Notifications (`NotificationChannel`):** Sends high-priority Android notifications when subscribed UM zones become `Unsafe`. Includes a **"Simulate 5 PM Storm Alert"** button in **Profile** for live presentation demos.
- **FR5.2 Safe Detour Recommender:** Recommends safe alternative UM gates (e.g., **PJ Gate**) and sheltered elevated pedestrian walkways avoiding `Unsafe` zones.
- **FR5.3 One-Tap Emergency Panel:** Direct `ACTION_DIAL` buttons for **UM Security (Pejabat Keselamatan UM: `03-7967 7070`)** and **JPPHB Maintenance (`03-7967 3200`)**, plus **Quick-Share Location Summary**.

---

## 2. Non-Functional Requirements (Built-In Proof)
- **NFR 1 (`< 3000 ms` Performance):** Tap the `<3s` speed badge in the top app bar (or check the **Profile -> Live Presentation & NFR Verification Suite** card) to inspect measured Room bootstrap, map query, and feed load times in milliseconds.
- **NFR 2 (Offline Resilience):** All 18 UM campus zones, verified incident reports, user profile settings, and emergency contacts are persisted in **Room Database** (`um_floodwatch_offline.db`). Toggle **Simulate Offline Mode** in **Profile** (or disable device Wi-Fi/cellular) to verify the automatic **Offline Mode Banner** and full offline functionality.

---

## 3. Package Architecture
```text
app/src/main/java/my/edu/um/floodwatch/
├── ai/                 # FloodAiEngine (Gemini 2.5 Flash Vision + NLP & offline CV/NLP fallbacks)
├── data/
│   ├── local/          # Room Database, Entities, DAOs & UmSeedData (real UM GPS coordinates)
│   ├── remote/         # Retrofit services (Gemini REST, Open-Meteo UM weather) & ConnectivityObserver
│   └── repository/     # FloodWatchRepository (SSOT) & FloodNotificationHelper
├── domain/
│   └── model/          # CampusZone, IncidentReport, PassabilityBreakdown, CommuteMode, etc.
├── ui/
│   ├── components/     # Colorblind-accessible HazardBadge, PassabilityIndicatorRow, Banners
│   ├── screens/        # FloodWatchViewModel, AppShell, Auth, Map, Feed, AI Advisor, Safety, Profile
│   └── theme/          # High-contrast emergency Material 3 colors & typography
├── FloodWatchApplication.kt
└── MainActivity.kt
```

---

## 4. Setup & Running in Android Studio

### Step 1: Open Project
1. Launch **Android Studio**.
2. Click **Open** and select this repository folder (`MAD_KK10`).
3. Allow Gradle sync to complete (`Min SDK 26`, `Target SDK 35`).

### Step 2: (Optional) Configure Google Gemini API Key
The app runs **100% smoothly out-of-the-box without an API key** using its built-in pixel-level Computer Vision heuristic and Campus-Grounded NLP engine. To enable live **Google Gemini 2.5 Flash** multimodal photo verification and generative Q&A:

1. Obtain an API key from [Google AI Studio](https://aistudio.google.com/).
2. Open (or create) `local.properties` in the project root directory (`MAD_KK10/local.properties`).
3. Add your key on a new line:
   ```properties
   sdk.dir=/Users/YOUR_USERNAME/Library/Android/sdk
   GEMINI_API_KEY=AIzaSyYourActualGeminiApiKeyHere
   ```
4. Click **Sync Project with Gradle Files** (or rebuild) so `BuildConfig.GEMINI_API_KEY` is generated.

### Step 3: Build & Run via CLI or Emulator
- **Run in Android Studio:** Select any Android 8.0+ (API 26–35+) emulator or physical device and press **Run (`▶`)**.
- **Build Debug APK & Run Unit Tests from Terminal:**
  ```bash
  ./gradlew assembleDebug testDebugUnitTest
  ```
  The compiled APK is output to `app/build/outputs/apk/debug/app-debug.apk`.
