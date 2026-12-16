# SigmaMath — Vercel Deployment & Google Play Store Guide

यह `backend/` फ़ोल्डर **100% फ्री स्टैटिक वेब पोर्टल** है जिसे आप बिना किसी सर्वर खर्च के **Vercel** पर लाइव कर सकते हैं और Google Play Console में उपयोग कर सकते हैं।

---

## 1. Vercel पर फ्री में ऑनलाइन कैसे करें? (2 मिनट)

### तरीका A — GitHub + Vercel Dashboard (सबसे आसान)
1. इस पूरे प्रोजेक्ट को GitHub पर push करें।
2. [vercel.com](https://vercel.com) पर लॉगिन करें → **Add New Project** चुनें।
3. अपनी GitHub रिपॉज़िटरी सिलेक्ट करें।
4. **Root Directory** में **`backend`** चुनें (यह बहुत ज़रूरी है)।
5. **Framework Preset:** `Other` रहने दें (कोई build command नहीं चाहिए)।
6. **Deploy** पर क्लिक करें — कुछ ही सेकंड में आपको लाइव HTTPS URL मिल जाएगा (आपका लाइव पोर्टल: `https://sigmamath-offline.vercel.app/`)।

### तरीका B — Vercel CLI से सीधे अपलोड
```bash
cd backend
npx vercel --prod
```

---

## 2. Google Play Console में कौन-से URL डालें?

आपके लाइव डोमेन (`https://sigmamath-offline.vercel.app/`) के साथ ये लिंक उपलब्ध हैं:

- **Privacy Policy URL / Home Portal (App Content → Privacy Policy):**  
  `https://sigmamath-offline.vercel.app/` (या समर्पित पेज `https://sigmamath-offline.vercel.app/privacy-policy`)
- **Data Safety / Delete Data URL (यदि पूछा जाए):**  
  `https://sigmamath-offline.vercel.app/data-safety`
- **Accessibility Disclosure Reference (यदि रिव्यू में माँगा जाए):**  
  `https://sigmamath-offline.vercel.app/accessibility-disclosure`
- **Terms & Support Website (Store Listing → Contact Website):**  
  `https://sigmamath-offline.vercel.app/`

---

## 3. Google Play Store Listing (Policy-Compliant Text)

> ध्यान दें: Google Play नीति के अनुसार App Title **30 अक्षरों से कम**, बिना emoji, बिना ALL CAPS और बिना "Free / Best / #1" शब्दों के होना चाहिए।

- **App Name (23 chars):** `SigmaMath - Math Solver`
- **Short Description (75 chars):**  
  `100% offline step-by-step math solver, 2D graphs, camera OCR & smart lens.`
- **Full Description:**
  > SigmaMath is a fast, 100% offline mathematics solver and step-by-step study assistant. Solve algebra, linear and quadratic equations, calculus derivatives and integrals, matrices, logarithms, trigonometry, fractions, and arithmetic directly on your device—with zero internet required.
  >
  > Key Features:
  > • Pure Offline Symbolic Engine: Instant step-by-step solutions in Hindi and English.
  > • Camera & Photo Picker OCR: Scan printed math problems locally on your device.
  > • 2D Interactive Graphing: Plot curves, inspect roots, and explore tangent slopes.
  > • Floating Smart Lens: Solve equations over study PDFs and notes with rough scratchpad, voice input, history sheet, and formula revision.
  > • Local History & PDF Export: Save favorites in on-device storage and export formatted solution sheets locally.
  > • Privacy First: 100% offline computation with zero internet permission, zero ads, zero tracking, and automatic shielding on banking/payment apps.

---

## 4. Google Play App Content Declarations (Copy-Paste)

### A. Data Safety Form
- **Does your app collect or share any of the required user data types?** → **No**
- **Reason:** All on-device OCR, speech normalization, math solving, and local history stay strictly on the user's device; SigmaMath strips transitive SDK network permissions/datatransport components via `tools:node="remove"` so the final merged APK/AAB manifest declares zero `INTERNET` or `ACCESS_NETWORK_STATE` permissions and transmits or shares 0 bytes of user data.

### B. AccessibilityService Declaration (`SmartLensAccessibilityService`)
- **Core Purpose:** Strictly read-only Screen & Audio Math Reader assisting students and users with visual/motor convenience by reading visible mathematical equations under the user-positioned Smart Math Lens, performing on-demand ephemeral OCR cropping in RAM, explaining steps with Audio Tutor, and allowing safe 1-tap Clipboard Copy of results. Never injects text, never auto-fills fields, and never performs automated clicks.
- **Safety Guarantees:** Prominent disclosure shown inside the app prior to enabling; financial, banking, and UPI apps are automatically shielded; visible password fields (`isPassword`) are skipped during Accessibility extraction and block screenshot OCR alongside Android `FLAG_SECURE`; zero internet permission—no data leaves the device.
- *(Play Console में एक छोटा अनलिस्टेड YouTube वीडियो डेमो अपलोड करना ज़रूरी होता है जिसमें दिखे कि यूज़र सेटिंग्स से Accessibility चालू करके स्क्रीन पर समीकरण स्कैन कर रहा है, चरणबद्ध हल/ऑडियो सुन रहा है और 1-टैप Copy कर रहा है।)*

### C. Foreground Service (`specialUse` — `FloatingSmartLensService`)
- **Justification:** Displays a persistent, user-controlled floating math assistant bubble (`SYSTEM_ALERT_WINDOW`) with a visible ongoing notification and one-tap Pause/Stop controls so users can quickly solve math equations while reading PDFs or study materials without switching apps.

### D. Repository Platform Metadata Note (`metadata.json`)
- The root `metadata.json` file is used exclusively by the Google AI Studio Build workspace UI and is **not packaged into the Android APK or AAB**. Its `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` entry is a required AI Studio workspace capability token; the Android application itself includes zero Gemini/cloud AI SDKs and zero network permissions in the merged manifest.
