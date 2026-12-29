<div align="center">

# Nova

**Your own voice assistant for Android and macOS**

[![Build Android app](https://github.com/Jit-das01/Nova/actions/workflows/android.yml/badge.svg)](https://github.com/Jit-das01/Nova/actions/workflows/android.yml)
![Python](https://img.shields.io/badge/Python-3.12-blue)
![Java](https://img.shields.io/badge/Android-Java-green)
![License](https://img.shields.io/badge/License-MIT-orange)

[Download for Android](https://github.com/Jit-das01/Nova/releases) · [Web demo](https://nova-static-umber.vercel.app)

<img src="docs/dashboard.png" alt="Nova dashboard with a golden particle orb" width="700">

</div>

## What it does

Say **"Nova"**, wait for "Yes?", then speak.

| Area | Android | macOS |
|---|---|---|
| Time, date, battery | Yes | Yes |
| Calls | After you say yes | You click Call |
| Messages | SMS and WhatsApp drafts | iMessage and WhatsApp |
| Open apps | Yes | Yes |
| Alarms and timers | Both | Timers |
| Calendar | Today's events | Today's events |
| Screen control | Optional | No |
| AI chat | No | Local model through Ollama |

Android understands time and date questions in English, Hindi and Bengali. Other commands are English.

## Architecture

- **Android:** Java, Vosk offline wake word, Android speech recognition and text to speech
- **Mac backend:** Python, FastAPI, faster-whisper, Ollama
- **Web:** HTML, CSS and canvas
- **CI:** GitHub Actions builds and publishes the APK

## Install on Android

1. Download `nova.apk` from [Releases](https://github.com/Jit-das01/Nova/releases).
2. Install it and allow the permissions.
3. Tap **Allow opening apps**, then **Start Nova**.

## Run on macOS

    uv run app.py

For AI chat: `ollama pull llama3.2:3b`. For phone access: `zsh connect-phone.sh` (needs Tailscale).

## Privacy and safety

- The wake word is detected on the device. Android's speech service may process the command that follows.
- Screen control is off until you enable it. It can tap and type in other apps, and anyone near your phone who says "Nova" could use it. Turn it off when you don't need it.
- Voice is not a security check. These are early test builds, so use them at your own risk.

## Roadmap

- [ ] Recognise the owner's voice
- [ ] More Hindi and Bengali commands
- [ ] Natural neural voice

## Author

**Jit Das** · [Portfolio](https://jitdas.vercel.app) · [GitHub](https://github.com/Jit-das01)

## License

[MIT](LICENSE)
