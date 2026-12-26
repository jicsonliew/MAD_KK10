# UM FloodWatch — Universiti Malaya Flash-Flood Early Warning & Safe Detour App

**Course:** WIA2007 Mobile Application Development (Universiti Malaya)  
**SDG Alignment:** **SDG 13: Climate Action** (Target **13.1** Resilience & Adaptive Capacity to Climate Hazards; Target **13.3** Early Warning & Institutional Awareness)  
**Tech Stack:** Kotlin • Jetpack Compose (Material 3) • MVVM + Clean Architecture • Navigation Compose • Coroutines & `StateFlow` • Room Database • Retrofit & OkHttp • Coil • Google Gemini 2.5 Flash API (with offline CV & Campus-NLP fallback)

---

## 1. Key Capabilities (5 Modules × 3 Functional Requirements)

### Module 1: User Authentication & Campus Profile
- **FR1.1 UM Authentication, Registration & Guest Access:**
  - Firebase Email/Password registration and sign-in, UM student/staff email-domain checks, verification-email gating, resend cooldown, password reset, reauthenticated password changes, and sign-out.
  - Guest and seeded demo sessions remain local and read-only. They are not Firebase accounts. Matric/staff IDs are profile fields and are not independently verified.
  - Firebase Auth owns production credentials. Firestore stores the user's profile and preferences, never passwords or password hashes.
- **FR1.2 Dynamic Commute Mode Thresholds:** Choose between `Pedestrian / Walking`, `Driving Car`, `Riding Motorcycle`, and `UM Shuttle Bus` to dynamically adjust water-depth safety thresholds across the Map, AI Advisor, and Detour Recommender.
- **FR1.3 Subscribed Campus Zones Manager:** Subscribe to local in-app alert updates for selected UM gates, faculties, hotspots, and residential colleges (`KK1–KK13`).

### Module 2: Interactive UM Flood Map & Gate Status
- **FR2.1 Live Interactive UM Campus Map:** Pinch-to-zoom & pan custom Compose campus map of Universiti Malaya (Pantai Valley, Lingkungan Budi ring road, Tasik Varsiti, and all 4 gates: **KL Gate**, **PJ Gate**, **Damansara Gate**, **Gate 16**) that works offline without Google Maps API key crashes.
- **FR2.2 Layer Filter Chips:** Switch between **All Zones**, **Pedestrian Walkways** (highlighting covered skybridges/colonnades), **Vehicles (Sedan/Motorcycle)**, and **Historical Flood & Low-Lying Parking Hotspots** (e.g., PASUM & Faculty of Science parking).
- **FR2.3 Active Hazard Markers & Tap-to-View Status Cards:** Colorblind-accessible pins (`✓ Safe`, `! Caution / Ankle-Deep`, `✕ Unsafe`, `T Fallen Tree`, `P Low Parking`) with tap-to-view **Sedan / Motorcycle / Pedestrian** passability indicators.

### Module 3: Crowdsourced Incident Reporting
- **FR3.1 Camera & Gallery Incident Form:** Capture live photos via `FileProvider` camera, pick from gallery, or load an instant sample flood photo on emulators; tag UM campus location, hazard type (`Flood`, `Fallen Tree`, `Blocked Drain`, `Slow-Draining`), and estimated depth (`Puddle`, `Ankle-deep`, `Knee-deep`, `Impassable`).
- **FR3.2 Real-Time Community Verification:** Each signed-in verified UM user has one changeable vote per report. Firestore vote counts recalculate whether a report is cleared and update shared map severity.
- Reports and one-vote-per-UID documents synchronize through Cloud Firestore listeners. Reports contain no private email, matric/staff ID, or remote photo URL.
- **FR3.3 Sortable Community Feed:** Sort verified campus reports by **Most Recent** or **Proximity / Subscribed Zone**, plus per-zone filtering.

### Module 4: AI Flood Verification & Smart Advisory
- **FR4.1 AI Photo Verification (Computer Vision):** A configured Gemini response is labelled `GEMINI_API`; on-device image heuristics are labelled `LOCAL_HEURISTIC`. Reports without a readable photo are unverified at 0% confidence. Community-submitted reports do not claim trusted server-side AI verification.
- **FR4.2 Smart Storm Summary & Q&A Chatbot (NLP):** Summarizes live campus reports and answers natural-language queries (e.g., *"Is KL Gate passable for a sedan right now?"* or *"Safest route from FSKTM to KK10?"*) grounded in live Room database state.
- **FR4.3 30-Min Predictive Flood Risk Banner:** Combines Open-Meteo / simulated Pantai Valley rainfall intensity (`mm/hr`) with historical UM flood hotspots to display an early warning banner before water levels peak.

### Module 5: Safe Navigation & Emergency Alert
- **FR5.1 Device-Local Notifications (`NotificationChannel`):** Sends Android notifications when subscribed UM zones become `Unsafe` while the app observes updates. Includes a **"Simulate 5 PM Storm Alert"** button in **Profile** for local presentation demos.
- **FR5.2 Safe Detour Recommender:** Recommends safe alternative UM gates (e.g., **PJ Gate**) and sheltered elevated pedestrian walkways avoiding `Unsafe` zones.
- **FR5.3 One-Tap Emergency Panel:** Direct `ACTION_DIAL` buttons for **UM Security (Pejabat Keselamatan UM: `03-7967 7070`)** and **JPPHB Maintenance (`03-7967 3200`)**, plus **Quick-Share Location Summary**.

---

## 2. Non-Functional Requirements (Built-In Proof)
- **NFR 1 (`< 3000 ms` Performance):** The benchmark reports Room initialization and local map/feed query durations, with a pass/fail indication for query time under three seconds. It does not measure Compose rendering.
- **NFR 2 (Offline Resilience):** Campus zones, cached reports, profile preferences, and emergency contacts are persisted in **Room Database** (`um_floodwatch_offline.db`). Toggle **Simulate Offline Mode** in **Profile** (or disable device Wi-Fi/cellular) to verify the **Offline Mode Banner**, cached map/feed data, and queued report writes for a previously verified Firebase session.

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
The app falls back to its labelled local image heuristic and campus-grounded NLP when no Gemini key is configured. Reports with no readable photo remain unverified at 0% confidence. To enable live **Google Gemini 2.5 Flash** multimodal photo analysis and generative Q&A:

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

### Step 4: Firebase setup
This branch is configured for the new `umfloodwatch-kk10-261226-5f` Firebase project and the Android application ID `my.edu.um.floodwatch`. Firebase Auth Email/Password and a Singapore Firestore database are enabled for that project. The local `app/google-services.json` is intentionally ignored by Git. A teammate with access to the Firebase project should download its Android configuration file and place it at `app/google-services.json` before building.

The shared data uses `users/{uid}` for private profiles, `campus_zones/{zoneId}` for public read-only reference data, `reports/{reportId}` for public report metadata, and `reports/{reportId}/votes/{uid}` for each user's changeable vote. Firestore listeners feed the repository and Room cache. Queued writes are marked synchronized only after Firestore confirms them.

Run the Firestore rules tests after installing Node.js dependencies and Firebase CLI:

```bash
npm install
npm run test:firestore-rules
```

The tests use only the local Firestore Emulator and a `demo-` project ID. They do not write to the production Firebase project. Photos remain on the submitting device because cloud photo storage is not configured. Local notifications are device-local and are not guaranteed remote background push notifications.
