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

## Test

    python3 -m unittest

## Safety

The server listens only on this computer. The AI model can only reply with text.
