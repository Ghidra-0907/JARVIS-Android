# JARVIS Android 0.2.0

**Voice-First Bilingual (Vietnamese & English) Personal AI Assistant & Minimalist Holographic Android Interface**

![JARVIS Android 0.2.0 Minimalist Centered Core](docs/hud-preview.svg)

---

## 1. Core Philosophy (`v0.2.0`)

**VOICE FIRST • BILINGUAL INTELLIGENCE • MINIMAL UI • USER CONTROL • PRIVACY FIRST**

JARVIS Android `0.2.0` (`com.jarvis.android`) transforms the experience into a pure, voice-driven bilingual assistant designed for **Xiaomi 15 Global (Snapdragon 8 Elite / HyperOS)** and Android 10+ (`minSdk 29`, `targetSdk 35`):

- **Minimalist Centered Main Screen:** Displays **only the central JARVIS Hologram Core** on a deep black void (`#01040A`) with 6 distinct visual states (`IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `CONFIRMATION`, `ERROR`). Zero permanent dashboards, zero cluttered grids, zero unnecessary buttons. Tap the core and speak naturally.
- **Voice-Controlled 2D / 3D Switching:** Switch live between the power-efficient **2D Hologram Canvas** and the real hardware-accelerated **OpenGL ES 3.0 3D Hologram Core** solely by voice in Vietnamese or English—preserving ongoing tasks, audio, and conversation memory without restarting.
- **Unlocked Bilingual Speech-to-Text (VI + EN + Mixed Code-Switching):** Recognizes Vietnamese, English, and mixed sentences (*"Kiểm tra battery temperature"*, *"Can you check nhiệt độ điện thoại của tôi?"*, *"Open Settings rồi vào phần Wi-Fi"*) with multi-hypothesis ranking and confidence verification.
- **Multi-Voice JARVIS Speech (`MultiVoiceTtsManager`):** Separate **Vietnamese (`vi-VN`)** and **mature male British English (`en-GB`)** voice selection, faster natural conversational pace (`1.15x` default), pronunciation dictionary, and automatic mixed-language phrase segmentation so English technical phrases inside Vietnamese responses are pronounced naturally in English.
- **Voice-Only Approval & Privacy Gates:** Camera access and sensitive device operations always ask for verbal approval (*"Đồng ý"* / *"Yes"* vs *"Từ chối"* / *"No"*) with a strict 15-second timeout (`timeout = denial`, `low confidence = repeat`, `silence ≠ consent`) and transparent handoff when Android requires mandatory OS system permission dialogs.

---

## 2. Voice Commands Guide (Vietnamese, English & Mixed)

### Switch 2D / 3D Holographic Interface by Voice
- **Vietnamese:**
  - *"JARVIS, chuyển sang chế độ 3D."* / *"JARVIS, bật giao diện holographic."*
  - *"JARVIS, chuyển sang chế độ 2D."* / *"JARVIS, bật giao diện 2D."* / *"JARVIS, quay lại giao diện phẳng."*
- **English:**
  - *"JARVIS, switch to 3D mode."* / *"JARVIS, enable holographic interface."*
  - *"JARVIS, switch to 2D mode."* / *"JARVIS, return to 2D interface."*

### Bilingual & Code-Switched Commands
- *"JARVIS, mở YouTube."* / *"JARVIS, open YouTube."* → followed by *"Search for AI technology."*
- *"JARVIS, search the Internet for the latest AI news."* → followed by *"Open the first result."* / *"Mở kết quả đầu tiên."*
- *"Kiểm tra battery temperature."* / *"Can you check nhiệt độ điện thoại của tôi?"* / *"JARVIS, how much battery do I have left?"*
- *"Open Settings rồi vào phần Wi-Fi."* / *"JARVIS, open Wi-Fi settings."*
- *"What is artificial intelligence?"* (responds in English) / *"Giải thích cho tôi về Artificial Intelligence."* (responds in Vietnamese while pronouncing *Artificial Intelligence* in English).
- *"JARVIS, stop everything."* / *"Dừng lại."* / *"Cancel."*

### Voice-Only Approval & Denial
When JARVIS asks *"May I access your camera?"* or *"Tôi cần quyền truy cập camera của bạn. Bạn có đồng ý không?"*:
- **Approve:** *"Yes"*, *"Allow"*, *"Sure"*, *"Approved"* / *"Đồng ý"*, *"Cho phép"*, *"Được"*.
- **Deny:** *"No"*, *"Deny"*, *"Cancel"* / *"Không đồng ý"*, *"Từ chối"*, *"Không"*.

---

## 3. Installation & Xiaomi 15 Global Setup

1. Open **[GitHub Releases](https://github.com/Ghidra-0907/JARVIS-Android/releases)** on your Android phone and download **`JARVIS-debug.apk`** from Release **`v0.2.0`**.
2. Tap the downloaded APK to install.
3. **Recommended Speech & Voice Packs on Xiaomi 15 (HyperOS):**
   - Ensure **Google Speech Services (Speech Recognition & Synthesis from Google)** is installed/enabled.
   - In Android *Settings → Additional settings → Languages & input → Text-to-speech output → Google TTS → Install voice data*, download **Vietnamese (Vietnam)** and **English (United Kingdom)** (`en-GB` male voice) for instant offline British English & Vietnamese JARVIS voice synthesis.
4. **HyperOS Background Battery Policy (Optional):**
   - Idle GPU and microphone resources automatically release when backgrounded. Only if you enable the optional `"Hey JARVIS"` foreground service or scheduled `WorkManager` automations, set *App Info → Battery → No restrictions*.

---

## 4. Secondary Settings & AI Provider Configuration

Say *"JARVIS, open settings"* (*"Mở cài đặt JARVIS"*) or tap the subtle `•••` icon in the top-right corner of the minimalist screen to configure:
- **AI Providers:** On-device Offline Core (default, no key required), Google Gemini API, OpenAI API, OpenAI-Compatible APIs, or Local HTTP LLMs (`Ollama` / `llama.cpp`). All API keys are encrypted inside hardware-backed **Android Keystore AES-256-GCM**.
- **Autonomy Levels:** `SAFE`, `ASSISTED` (default), or `TRUSTED`, plus full audit logs and secondary module consoles.

---

## 5. Building & Testing from Source

```bash
# Run full unit test suite (:core, :feature, :app)
./gradlew testDebugUnitTest

# Build installable Debug APK
./gradlew assembleDebug
```

See [PROJECT_STATUS.md](PROJECT_STATUS.md), [CHANGELOG.md](CHANGELOG.md), and [ROADMAP.md](ROADMAP.md) for detailed test verification records and Android OS security boundaries.
