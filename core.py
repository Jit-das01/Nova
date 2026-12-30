"""Nova's command brain: understand text, act on the Mac, or ask a local AI model."""

import datetime
import json
import re
import subprocess
import urllib.parse
import urllib.request

import basics
import phone

OLLAMA_URL = "http://127.0.0.1:11434/api/chat"
MODEL = "llama3.2:3b"
APPS = {"chrome": "Google Chrome", "vs code": "Visual Studio Code", "vscode": "Visual Studio Code"}


def normalise(text):
    return " ".join(re.sub(r"[^\w+#. ]+", " ", text.lower()).split()).rstrip(".")


def after_wake_word(text):
    """Return what follows "Nova", or None if Nova was not addressed."""
    match = re.search(r"\bnova\b[\s,.!?:]*(.*)", text, re.IGNORECASE)
    return match.group(1).strip() if match else None


def parse(command):
    cmd = re.sub(r"^(please |can you |could you )+", "", normalise(command))
    if m := re.match(r"(?:search|google)(?: for)? (.+)", cmd):
        return ("search", m.group(1))
    if m := re.match(r"(?:open|launch) (.+)", cmd):
        return ("open", m.group(1))
    if cmd in ("volume up", "volume down"):
        return ("volume", "+ 15" if cmd.endswith("up") else "- 15")
    if cmd in ("mute", "unmute"):
        return ("mute", "true" if cmd == "mute" else "false")
    if re.fullmatch(r"(?:(?:what|tell me)(?: s|s| is)? )?(?:(?:the|today s|todays|current) )*"
                    r"(?:date and time|time and date|date|time|day)(?: is it| it is)?(?: right now| now| today)*", cmd):
        return ("clock", "")
    if cmd in ("battery", "battery level", "how much battery is left"):
        return ("battery", "")
    return ("chat", command.strip())


def run(args):
    return subprocess.run(args, capture_output=True, text=True)


def ask_ai(prompt):
    body = json.dumps({
        "model": MODEL,
        "stream": False,
        "messages": [
            {"role": "system", "content": "You are Nova, a concise, friendly assistant. Answer in under 60 words. You cannot perform actions on the computer from this chat, so never claim you did."},
            {"role": "user", "content": prompt},
        ],
    }).encode()
    request = urllib.request.Request(OLLAMA_URL, body, {"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            return json.load(response)["message"]["content"].strip()
    except (OSError, KeyError, ValueError):
        return f"My AI brain is offline. Start Ollama and download {MODEL}."


def execute(command):
    """Run one command and return Nova's reply."""
    command = re.sub(r"^(?:(?:hello|hey|hi|ok|okay)[,!. ]+)?nova\b[,!. ]*", "", command.strip(), flags=re.I)
    if not command:
        return "Yes, I am listening"
    if m := re.fullmatch(r"show (?:me )?(?:a |the )?(car|cube|globe|nova)[.!]?", command, re.I):
        return f"Showing the {m.group(1).lower()} hologram"
    if reply := phone.handle(command):
        return reply
    if reply := basics.handle(command):
        return reply
    action, arg = parse(command)
    if action == "open":
        ok = run(["open", "-a", APPS.get(arg, arg)]).returncode == 0
        return f"Opening {arg}" if ok else f"I could not open {arg}"
    if action == "search":
        ok = run(["open", "https://www.google.com/search?q=" + urllib.parse.quote(arg)]).returncode == 0
        return f"Searching for {arg}" if ok else "I could not open the browser"
    if action == "volume":
        script = f"set volume output volume ((output volume of (get volume settings)) {arg})"
        return "Done" if run(["osascript", "-e", script]).returncode == 0 else "I could not change the volume"
    if action == "mute":
        ok = run(["osascript", "-e", f"set volume output muted {arg}"]).returncode == 0
        return "Done" if ok else "I could not change the sound"
    if action == "clock":
        return datetime.datetime.now().strftime("It is %I:%M %p on %A, %d %B %Y")
    if action == "battery":
        level = re.search(r"(\d+)%", run(["pmset", "-g", "batt"]).stdout)
        return f"Battery is at {level.group(1)} percent" if level else "I could not read the battery"
    return ask_ai(arg)
