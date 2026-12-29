# Nova

A voice assistant for macOS with a hologram-style web dashboard.

- **Backend:** Python, FastAPI, faster-whisper (speech to text), Ollama (local AI chat)
- **Frontend:** HTML, CSS, JavaScript canvas
- **Hologram mode:** four-way view for a clear plastic pyramid (Pepper's ghost illusion)

## Run

    uv run app.py

For AI chat, install Ollama and run `ollama pull llama3.2:3b`.

## Say

"Nova, open Safari", "Nova, search for Python tutorials", "Nova, volume up",
"Nova, what time is it?", or ask any question.

## Messages, calls and voice

- "Nova, message Ma saying I will be late" (asks before sending)
- "Nova, WhatsApp Ma saying hello" (you press send)
- "Nova, call Ma" (asks first)
- "Nova, use voice Karen"

Add contacts by typing `save contact Ma as +91...`. They stay in `config.json`, which Git ignores.

## Everyday skills

"Nova, what is 25 times 4?", "Nova, set a timer for 5 minutes",
"Nova, remind me to call Ma", "Nova, what is on my calendar?"

## Use from phones

Install Tailscale on the Mac and phones with the same account, start Nova, then run `./connect-phone.sh`.
Never use Tailscale Funnel: it would make Nova public.

## Start at login

Add `start.command` to macOS Login Items.

## Test

    python3 -m unittest

## Safety

The server listens only on this computer. The AI model can only reply with text.
