# /// script
# requires-python = ">=3.12,<3.13"
# dependencies = ["fastapi", "uvicorn", "faster-whisper", "sounddevice", "numpy"]
# ///
"""Nova backend: web API, dashboard and microphone loop. Run: uv run app.py"""

import collections
import itertools
import secrets
import subprocess
import threading
import time
from pathlib import Path

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import JSONResponse
from fastapi.middleware.trustedhost import TrustedHostMiddleware
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

import core
import phone

history = collections.deque(maxlen=30)
ids = itertools.count(1)
status = {"mic": "starting"}
speaking = threading.Lock()

app = FastAPI(title="Nova")
# Allowed: this computer, or your private Tailscale network (also blocks DNS rebinding).


def is_remote(request):
    return "x-forwarded-for" in request.headers or request.url.hostname not in ("127.0.0.1", "localhost")


@app.middleware("http")
async def require_key(request: Request, call_next):
    if request.url.path.startswith("/api/") and is_remote(request):
        given = request.headers.get("x-nova-key", "")
        if not secrets.compare_digest(given.encode(), phone.remote_key().encode()):
            return JSONResponse({"detail": "Key required"}, status_code=401)
    return await call_next(request)


# Added last so it runs first.
app.add_middleware(TrustedHostMiddleware, allowed_hosts=["127.0.0.1", "localhost", "*.ts.net"])


class Command(BaseModel):
    text: str = Field(min_length=1, max_length=500)


def speak(message):
    with speaking:
        subprocess.run(["say", "-v", phone.voice(), message])
        time.sleep(0.4)  # let the echo fade before listening again


def handle(text):
    entry = {"id": next(ids), "you": text, "nova": core.execute(text)}
    history.append(entry)
    return entry


@app.post("/api/command")
def command(body: Command, request: Request):
    entry = handle(body.text)
    if not is_remote(request):  # phones speak the reply themselves
        threading.Thread(target=speak, args=(entry["nova"],), daemon=True).start()
    return entry


class Voice(BaseModel):
    name: str = Field(min_length=1, max_length=80)


@app.get("/api/voices")
def voices():
    return {"current": phone.voice(), "voices": phone.voices()}


@app.post("/api/voice")
def choose_voice(body: Voice):
    if body.name not in [v["name"] for v in phone.voices()]:
        raise HTTPException(400, "Voice not installed")
    phone.set_voice(body.name)
    threading.Thread(target=speak, args=("Hello, I am Nova. Do you like this voice?",), daemon=True).start()
    return {"current": body.name}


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
        model = WhisperModel("small.en", device="cpu", compute_type="int8")
        status["mic"] = "calibrating, stay quiet"
        noise = sd.rec(rate * 2, samplerate=rate, channels=1, dtype="float32")
        sd.wait()
        level = float(np.sqrt(np.mean(noise**2)))
        if level == 0:
            status["mic"] = "no sound. Allow Terminal under Privacy & Security > Microphone, then restart"
            return
        threshold = max(0.006, level * 2)
        awake_until = 0

        # One stream stays open, so the start of a sentence is not lost.
        stream = sd.InputStream(samplerate=rate, channels=1, dtype="float32", blocksize=block)
        stream.start()
        while True:
            status["mic"] = "listening"
            chunks, before, quiet = [], collections.deque(maxlen=5), 0
            while len(chunks) < 120 and quiet < 13:
                data = stream.read(block)[0][:, 0].copy()
                if speaking.locked():  # never listen to Nova's own voice
                    chunks, quiet = [], 0
                    before.clear()
                    continue
                loud = np.sqrt(np.mean(data**2)) > threshold
                if chunks:
                    chunks.append(data)
                    quiet = 0 if loud else quiet + 1
                elif loud:
                    chunks = [*before, data]
                before.append(data)
            status["mic"] = "thinking"
            segments, _ = model.transcribe(np.concatenate(chunks), language="en", initial_prompt="Nova, open Safari.", hotwords="Nova", vad_filter=True)
            text = " ".join(s.text for s in segments).strip()
            if not text:
                continue
            status["heard"] = text
            print("Heard:", text)
            cmd = core.after_wake_word(text)
            if cmd is None and (time.time() < awake_until or phone.pending):
                cmd = text  # follow-up, no wake word needed
            if cmd is None:
                continue
            if not cmd:
                speak("Yes?")
                awake_until = time.time() + 8
                continue
            awake_until = 0
            speak(handle(cmd)["nova"])
    except Exception as error:
        print("Microphone stopped:", error)
        status["mic"] = "microphone unavailable, type instead"


if __name__ == "__main__":
    import uvicorn

    phone.remote_key()
    threading.Thread(target=voice_loop, daemon=True).start()
    print("Nova is running. Dashboard (optional): http://127.0.0.1:8000")
    uvicorn.run(app, host="127.0.0.1", port=8000, log_level="warning")
