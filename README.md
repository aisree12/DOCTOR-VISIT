# DOCTOR APPOINTMENTS — Clinic Queue & Appointment Platform (Android / Jetpack Compose / Cloudflare)

**Developed by SVANAM SOFTS** — [https://www.svanamsofts.com](https://www.svanamsofts.com)  
Location: Vijayapura, Karnataka, India

---

## 1. Product Overview

**DOCTOR APPOINTMENTS** is an appointment booking, daily patient registration, consultation timer, automatic Kannada voice alert, and live queue management platform designed for Indian hospitals, clinics, and independent doctors—especially patients from towns and villages who may have limited digital experience.

Stage 1 delivers the complete frontend, multilingual UI/UX (Kannada, English, Hindi), hybrid queue calculation engine, A4 landscape PDF register generation, and interactive role-based workflows using demonstration pilot data (`Sri Siddheshwara Clinic, Vijayapura — Dr. Raghavendra Kulkarni`).

---

> **Important deployment safety:** demonstration clinic records are local demo data and backend test fixtures only. Production D1 migrations create the schema and static staff roles without inserting fake clinics, doctors, phone numbers or UPI IDs. Provision a real clinic using verified details before first-admin bootstrap. Android displays a DEMO MODE warning until its backend URL is configured.

## 2. Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge activity entry point
├── domain/
│   ├── model/Models.kt              # Role, Hospital, Doctor, Appointment, Payment & Register models
│   └── logic/
│       ├── QueueCalculator.kt       # Hybrid queue numbering, live ETA recalculation, daily summary, validation
│       └── QrCodeGenerator.kt       # ISO-18004 QR generation via ZXing core (Booking, Hospital, Direct UPI)
├── i18n/
│   ├── AppStrings.kt                # Complete translation schema
│   ├── StringsEn.kt                 # English strings
│   ├── StringsKn.kt                 # Kannada (ಕನ್ನಡ) strings
│   └── StringsHi.kt                 # Hindi (हिन्दी) strings
├── data/
│   ├── LanguagePreferences.kt       # DataStore persistence for language selection
│   ├── ClinicRepository.kt          # Clean repository abstraction (ready for Stage 2 cloud backend)
│   └── DemoClinicRepository.kt      # Stage 1 Vijayapura pilot clinic + directory demo dataset
├── pdf/
│   └── DailyRegisterPdfGenerator.kt # A4 Landscape (842x595) multi-page PDF register + Receipt PDF + Print/Share
└── ui/
    ├── MainViewModel.kt             # Lifecycle-aware state management (StateFlow)
    ├── DoctorVisitApp.kt            # Adaptive shell (NavigationBar on phones, NavigationRail on tablets)
    ├── theme/                       # Color tokens (#183B43, #F6F4EE, #4C887B, #D0A56C, #C46D62) & bundled fonts
    ├── components/                  # Wordmark, StatusBadges, QrCodeCard, LanguageDialog, DeveloperCreditFooter
    ├── patient/                     # PatientHome, 5-step BookingWizard, Confirmation, Directory, LiveQueue, QrScanner
    ├── doctor/                      # DoctorDashboard (Location vs Chamber status, emergency, break, extend, future dates)
    ├── reception/                   # ReceptionDashboard (Unified walk-in queue, UPI/Cash verification, Close Register workflow)
    └── admin/                       # AdminScreen (Hospital/Doctor config, Staff permissions, UPI, QR, Drive, Saved PDFs)
```

---

## 3. Running and Testing

- **Build Debug APK**:
  ```bash
  gradle :app:assembleDebug
  ```
- **Run Unit & Robolectric Critical User Journey Tests**:
  ```bash
  gradle :app:testDebugUnitTest
  ```
- **Shared Stage 2 Readiness**:
  All UI and ViewModels consume `ClinicRepository` (`StateFlow`-based abstraction). In Stage 2, replace `DemoClinicRepository` with a cloud-synced implementation (e.g., REST/Firestore + PWA shared backend) without modifying UI screens.
