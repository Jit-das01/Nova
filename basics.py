"""Everyday skills: calculator, timer, reminders, today's calendar."""

import ast
import operator
import re
import subprocess
import threading

OPS = {ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul, ast.Div: operator.truediv}
WORDS = [("multiplied by", "*"), ("divided by", "/"), ("plus", "+"), ("minus", "-"), ("times", "*"), ("into", "*"), ("x", "*")]

REMIND = """on run argv
tell application "Reminders" to make new reminder with properties {name:item 1 of argv}
end run"""

TODAY = """set dayStart to current date
set time of dayStart to 0
set dayEnd to dayStart + 1 * days
set found to {}
tell application "Calendar"
repeat with c in calendars
repeat with e in (every event of c whose start date >= dayStart and start date < dayEnd)
set end of found to summary of e
end repeat
end repeat
end tell
set AppleScript's text item delimiters to ", "
return found as text"""


def evaluate(node):
    if isinstance(node, ast.Constant) and type(node.value) in (int, float):
        return node.value
    if isinstance(node, ast.BinOp) and type(node.op) in OPS:
        return OPS[type(node.op)](evaluate(node.left), evaluate(node.right))
    if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.USub):
        return -evaluate(node.operand)
    raise ValueError


def calculate(text):
    expr = re.sub(r"^(what is|what's|whats|calculate)\s+", "", text.lower()).replace(",", "")
    expr = re.sub(r"(\d+(?:\.\d+)?)\s*(?:percent|%) of", r"\1/100*", expr)
    for word, symbol in WORDS:
        expr = re.sub(rf"(?<![a-z]){word}(?![a-z])", symbol, expr)
    if len(expr) > 80 or not re.fullmatch(r"[\d\s.+\-*/()]+", expr) or not re.search(r"\d\s*[+\-*/]", expr):
        return None
    try:
        value = round(evaluate(ast.parse(expr.strip(), mode="eval").body), 4)
    except ZeroDivisionError:
        return "I cannot divide by zero"
    except (ValueError, SyntaxError):
        return None
    return f"The answer is {int(value) if value == int(value) else value}"


def osascript(script, *args):
    return subprocess.run(["osascript", "-e", script, *args], capture_output=True, text=True, timeout=60)


def ring():
    subprocess.run(["say", "Your timer is done"])


def handle(command):
    """Return a reply for an everyday skill, else None."""
    text = command.strip().rstrip(".!?")
    if m := re.fullmatch(r"(?:set |start )?(?:a )?timer (?:for )?(\d+) (second|minute|hour)s?", text, re.I):
        amount, unit = int(m.group(1)), m.group(2).lower()
        seconds = amount * {"second": 1, "minute": 60, "hour": 3600}[unit]
        if not 0 < seconds <= 86400:
            return "Choose a timer up to 24 hours"
        timer = threading.Timer(seconds, ring)
        timer.daemon = True
        timer.start()
        return f"Timer set for {amount} {unit}{'s' if amount != 1 else ''}"
    try:
        if m := re.fullmatch(r"remind me to (.+)", text, re.I):
            done = osascript(REMIND, m.group(1)).returncode == 0
            return f"Added a reminder to {m.group(1)}" if done else "I could not add the reminder"
        if re.search(r"\b(my calendar|my schedule|events today)\b", text, re.I):
            result = osascript(TODAY)
            if result.returncode != 0:
                return "I could not read your calendar"
            events = result.stdout.strip()
            return f"Today you have: {events}" if events else "I found no events starting today"
    except subprocess.TimeoutExpired:
        return "That took too long. Check for a permission prompt."
    return calculate(text)
