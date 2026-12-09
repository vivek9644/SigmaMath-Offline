# SigmaMath — Safe Development & QA Protocol

यह दस्तावेज़ SigmaMath को सुरक्षित, स्थिर और Play Store-Ready बनाए रखने के लिए **4-चरणीय प्रोफ़ेशनल विकास व्यवस्था (Safe Development System)** निर्धारित करता है।

---

## 1. चार भूमिकाओं वाली व्यवस्था (4-Layer System)

1. **Developer Agent (Google AI Studio / Gemini):** एक बार में केवल एक स्पष्ट टास्क, न्यूनतम फ़ाइलों में बदलाव, और नए Regression Test लिखना।
2. **Independent Code Auditor (अलग AI सत्र):** Git Diff की जाँच — क्या कोई पुराना फीचर टूटा, क्या मेमोरी/लाइफ़साइकिल लीक या Play Policy विरोधाभास है।
3. **Automated CI (`.github/workflows/ci.yml` और `release.yml`):** हर Pull Request और `feature/*` या `develop` पुश पर एक ही पिन किए गए Gradle Wrapper (`./gradlew` — Gradle `9.3.1`) से Policy Check, सभी Unit/Robolectric टेस्ट और Debug APK बिल्ड अपने-आप चलाता है।
4. **Real-Device Manual QA (आपका Android फ़ोन):** CI से बने Debug APK को वास्तविक मोबाइल (Redmi / Infinix / Samsung आदि) पर इंस्टॉल करके फ़्लोटिंग बबल, OCR, बैटरी और बैक जेस्चर जाँचना।

---

## 2. GitHub ब्रांच नियम (3-Branch Strategy)

| Branch | उद्देश्य | नियम |
|---|---|---|
| `main` | हमेशा सुरक्षित और स्थिर रिलीज़ कोड | सीधा AI एडिट नहीं; केवल `develop` से जाँची हुई PR के बाद Merge |
| `develop` | टेस्ट किए जा चुके बदलावों का एकीकरण | केवल पास हुए CI और Auditor रिव्यू वाली PR Merge करें |
| `feature/<task>` | हर नया सुधार या फीचर | एक टास्क = एक अलग ब्रांच (जैसे `feature/ocr-fraction-fix`) |

> **गोल्डन रूल:** हर सफल बदलाव के बाद एक स्पष्ट Git Commit और Tag बनाएँ ताकि ज़रूरत पड़ने पर 1 सेकंड में पुराने स्थिर वर्ज़न पर लौटा जा सके।

---

## 3. AI Coding Agent के लिए अनिवार्य प्रोटोकॉल (Copy-Paste)

```markdown
# SigmaMath - Safe Development Protocol

You are working on an existing production-oriented Android application called SigmaMath.
Your primary responsibility is to improve the requested feature WITHOUT breaking any existing functionality.

## 1. Mandatory Before-Change Audit
- Read the relevant source files completely.
- Identify all related classes, dependencies, callbacks, services and lifecycle connections.
- Identify existing tests.
- Never assume that a feature is missing just because it is not immediately visible.
- Never rewrite an entire file unnecessarily.

## 2. Strict Change Control
- Work ONLY on the feature explicitly requested.
- Minimize modified files.
- Do not refactor unrelated code.
- Do not change database schemas, migrations, permissions, Gradle versions, application IDs or service declarations without explicit approval.
- Preserve existing public interfaces and behavior.
- Never remove an existing feature to implement a new one.

## 3. Regression Protection
Before modifying code:
- Identify existing behavior that must remain unchanged.
- Add or update appropriate tests.
- Check interactions with Floating Bubble, Smart Lens, Math Solver, OCR, Popup Hub and service lifecycle where relevant.

After modifying code:
- Run all available unit and regression tests (`./gradlew :app:testDebugUnitTest`).
- Verify Debug build (`./gradlew :app:assembleDebug`).
- Review the complete Git diff.
- Report all changed files and why each was changed.

## 4. Final Report
Provide:
1. What was changed & files modified.
2. Tests added, passed, and failed.
3. Build status.
4. Existing features verified.
5. Known limitations & remaining real-device checks.
```

---

## 4. वास्तविक मोबाइल पर रिलीज़ से पहले 10-बिंदु Manual QA चेकलिस्ट

हर `develop -> main` रिलीज़ से पहले अपने फ़ोन पर ये 10 जाँच ज़रूर करें:

- [ ] **1. 100 Drag & Release:** बबल को कई बार ड्रैग व रिलीज़ करें — कोई अतिरिक्त बबल या अटका हुआ HUD न बने।
- [ ] **2. चारों कोने और नॉच/कटआउट:** मैग्नीफ़ायर को ऊपर (स्टेटस बार के पास), नीचे, बाएँ और दाएँ किनारों पर ले जाएँ — ऊपर ले जाने पर मैग्नीफ़ायर उंगली के नीचे फ्लिप होना चाहिए।
- [ ] **3. Android Back Gesture + Edge Dock:** 3 सेकंड बाद किनारे पर डॉक हुए Arrow Handle के ऊपर/नीचे साइड बैक-स्वाइप सामान्य रूप से काम करना चाहिए; Arrow पर 1 टैप से बबल वापस आए और सीधे ड्रैग से मैग्नीफ़ायर खुले।
- [ ] **4. Android 11+ Screen OCR:** PDF, YouTube, Chrome और WhatsApp में गणित के सवाल पर रोककर (0.5s Dwell) और छोड़कर (Drop) OCR जाँचें।
- [ ] **5. WhatsApp चैट क्लस्टरिंग:** दो पास-पास संदेशों में से एक पर मैग्नीफ़ायर रखने पर दूसरा संदेश साथ न जुड़े।
- [ ] **6. संवेदनशील ऐप शील्ड (Banking/UPI):** GPay, PhonePe, Paytm या पासवर्ड स्क्रीन खोलते ही बबल तुरंत छिप जाए और बाहर आने पर वापस दिखे।
- [ ] **7. Permission Revoke & Re-Enable:** सेटिंग्स से Overlay या Accessibility बंद करके दोबारा चालू करने पर कोई क्रैश या अटका हुआ नोटिफिकेशन न रहे।
- [ ] **8. ऐप स्विच व बैकग्राउंड:** OCR या पिल खुले होने के दौरान दूसरी ऐप खोलने पर पुराने पॉपअप साफ़ हट जाएँ।
- [ ] **9. OEM बैटरी सेटिंग्स (Redmi / Infinix / Samsung):** Battery Optimization के साथ 20–30 मिनट सेवा चलाकर स्थिरता जाँचें।
- [ ] **10. कम RAM व रोटेशन (Landscape/Portrait):** स्क्रीन घुमाने पर बबल, हब और मिनी पिल स्क्रीन के भीतर सुरक्षित रहें।
