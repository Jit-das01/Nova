# /// script
# requires-python = ">=3.12,<3.13"
# dependencies = ["fastapi", "uvicorn", "faster-whisper", "sounddevice", "numpy"]
# ///
"""Nova backend: web API, dashboard and microphone loop. Run: uv run app.py"""

import collections
import itertools
import subprocess
import threading
import webbrowser
from pathlib import Path

from fastapi import FastAPI
from fastapi.middleware.trustedhost import TrustedHostMiddleware
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

import core

history = collections.deque(maxlen=30)
ids = itertools.count(1)
status = {"mic": "starting"}
speaking = threading.Lock()

app = FastAPI(title="Nova")
# Only this computer may use the API (also blocks DNS rebinding).
app.add_middleware(TrustedHostMiddleware, allowed_hosts=["127.0.0.1", "localhost"])


class Command(BaseModel):
    text: str = Field(min_length=1, max_length=500)


def speak(message):
    with speaking:
        subprocess.run(["say", message])


def handle(text):
    entry = {"id": next(ids), "you": text, "nova": core.execute(text)}
    history.append(entry)
    return entry


@app.post("/api/command")
def command(body: Command):
    entry = handle(body.text)
    threading.Thread(target=speak, args=(entry["nova"],), daemon=True).start()
    return entry


@app.get("/api/state")
def state():
    return {**status, "history": list(history)}


app.mount("/", StaticFiles(directory=Path(__file__).parent / "static", html=True))


def voice_loop():
    try:
        import numpy as np
        import sounddevice as sd
        from faster_whisper import WhisperModel

        rate, block = 16000, 1600
        status["mic"] = "loading speech model"
        model = WhisperModel("base.en", device="cpu", compute_type="int8")
        status["mic"] = "calibrating, stay quiet"
        noise = sd.rec(rate * 2, samplerate=rate, channels=1, dtype="float32")
        sd.wait()
        threshold = max(0.01, float(np.sqrt(np.mean(noise**2))) * 3)

        while True:
            status["mic"] = "listening"
            chunks, previous, quiet = [], None, 0
            with sd.InputStream(samplerate=rate, channels=1, dtype="float32") as stream:
                while len(chunks) < 100 and quiet < 10:
                    data = stream.read(block)[0][:, 0].copy()
                    loud = np.sqrt(np.mean(data**2)) > threshold
                    if chunks:
                        chunks.append(data)
                        quiet = 0 if loud else quiet + 1
                    elif loud:
                        chunks = [c for c in (previous, data) if c is not None]
                    previous = data
            status["mic"] = "thinking"
            segments, _ = model.transcribe(np.concatenate(chunks), language="en", initial_prompt="Nova, open Safari.")
            cmd = core.after_wake_word(" ".join(s.text for s in segments))
            if cmd:
                speak(handle(cmd)["nova"])
    except Exception as error:
        print("Microphone stopped:", error)
        status["mic"] = "microphone unavailable, type instead"


if __name__ == "__main__":
    import uvicorn

    threading.Thread(target=voice_loop, daemon=True).start()
    threading.Timer(1.5, webbrowser.open, ["http://127.0.0.1:8000"]).start()
    uvicorn.run(app, host="127.0.0.1", port=8000, log_level="warning")
