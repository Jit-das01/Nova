"""Voice choice, contacts, messages and calls. Private settings stay in config.json."""

import json
import re
import secrets
import subprocess
import time
import urllib.parse
from pathlib import Path

CONFIG = Path(__file__).with_name("config.json")
pending = None  # (question, action, expiry time)

SEND_IMESSAGE = """on run argv
tell application "Messages"
send (item 2 of argv) to participant (item 1 of argv) of (1st account whose service type = iMessage)
end tell
end run"""


def load():
    try:
        return json.loads(CONFIG.read_text())
    except (OSError, ValueError):
        return {"voice": "Samantha", "contacts": {}}


def save(config):
    CONFIG.write_text(json.dumps(config, indent=2))


def voice():
    return load().get("voice", "Samantha")


NOVELTY = {"Albert", "Bad News", "Bahh", "Bells", "Boing", "Bubbles", "Cellos", "Good News", "Jester",
           "Organ", "Superstar", "Trinoids", "Whisper", "Wobble", "Zarvox"}


def voices():
    """Installed English voices, as name and accent."""
    out = subprocess.run(["say", "-v", "?"], capture_output=True, text=True).stdout
    found = re.findall(r"^(.+?)\s+(en[_-]\w+)\s+#", out, re.M)
    return [{"name": n, "accent": a} for n, a in found if n not in NOVELTY]


def set_voice(name):
    save({**load(), "voice": name})


def remote_key():
    """Secret that phones must send. Created on first run."""
    config = load()
    if "key" not in config:
        config["key"] = secrets.token_urlsafe(24)
        save(config)
    return config["key"]


def ok(args):
    return subprocess.run(args, capture_output=True).returncode == 0


def confirm(question, action):
    global pending
    pending = (question, action, time.time() + 30)
    return f"{question} Say Nova yes, or Nova no."


def find(name):
    return load().get("contacts", {}).get(name.lower().strip())


def unknown(name):
    return f"I don't have a number for {name}. Type: save contact {name} as, then the number with country code."


def handle(command):
    """Return a reply for voice, contact, message and call commands, else None."""
    global pending
    text = command.strip().rstrip(".!?")
    text = re.sub(r"^(please |can you |could you )+", "", text, flags=re.I)
    low = text.lower()

    if pending:
        _, action, expires = pending
        pending = None  # anything except a clear yes cancels
        if time.time() < expires:
            if low in ("yes", "yes please", "confirm"):
                return action()
            if low in ("no", "cancel"):
                return "Cancelled"

    if m := re.fullmatch(r"(?:use|change)(?: the)? voice(?: to)? (\w+)", text, re.I):
        name = m.group(1).capitalize()
        if not ok(["say", "-v", name, "Hello"]):
            return f"The voice {name} is not installed"
        save({**load(), "voice": name})
        return f"I will use the {name} voice"

    if m := re.fullmatch(r"save contact (.+?) (?:as )?(\+[\d ]{8,18})", text, re.I):
        config = load()
        config.setdefault("contacts", {})[m.group(1).lower()] = m.group(2).replace(" ", "")
        save(config)
        return f"Saved {m.group(1)}"

    pattern = r"(send (?:a )?message to|message|text|whatsapp) (.+?),? (?:saying|that)[,:]? (.+)"
    if m := re.fullmatch(pattern, text, re.I):
        kind, name, body = m.group(1).lower(), m.group(2), m.group(3)
        number = find(name)
        if not number:
            return unknown(name)
        if kind == "whatsapp":
            url = f"whatsapp://send?phone={number.lstrip('+')}&text={urllib.parse.quote(body)}"
            return "WhatsApp is ready. Press send." if ok(["open", url]) else "I could not open WhatsApp"
        return confirm(
            f"Send '{body}' to {name}?",
            lambda: "Passed to Messages" if ok(["osascript", "-e", SEND_IMESSAGE, number, body]) else "I could not send it",
        )

    if m := re.fullmatch(r"(call|facetime) (.+)", text, re.I):
        scheme = "tel" if m.group(1).lower() == "call" else "facetime-audio"
        name = m.group(2)
        number = find(name)
        if not number:
            return unknown(name)
        return confirm(
            f"Call {name}?",
            lambda: "Click Call on the screen" if ok(["open", f"{scheme}://{number}"]) else "I could not start the call",
        )
    return None
