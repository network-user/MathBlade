"""Exercise the actual Android app; all screenshots stay in the requested output folder."""
import argparse
import os
from pathlib import Path
import re
import subprocess
from time import sleep
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
parser.add_argument("--adb", default="adb")
parser.add_argument("--device", default="emulator-5554")
parser.add_argument("--output", type=Path, required=True)
args = parser.parse_args()
if not args.device.startswith("emulator-"):
    parser.error("Use an emulator, not a physical phone")
args.output.mkdir(parents=True, exist_ok=True)
prefix = [args.adb, "-s", args.device]
xml_path = f"/data/local/tmp/mathblade-{os.getpid()}.xml"


def adb(*command):
    result = subprocess.run(prefix + list(command), capture_output=True, check=True, timeout=25)
    return result.stdout


def snapshot(name):
    (args.output / (name + ".png")).write_bytes(adb("exec-out", "screencap", "-p"))


def screen():
    for _ in range(3):
        path = adb("shell", "uiautomator", "dump", xml_path)
        if b"dumped to:" in path:
            xml = ET.fromstring(adb("exec-out", "cat", xml_path))
            return {n.get("text"): n.get("bounds") for n in xml.iter("node") if n.get("text")}
        sleep(.2)
    raise RuntimeError("UIAutomator could not read the app")


def tap(items, label):
    if label not in items:
        raise AssertionError((label, list(items)))
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", items[label]))
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))


def answer(items, right):
    question = next(label for label in items if label.endswith(" = ?"))
    a, op, b = question.split()[:3]
    x, y = int(a), int(b)
    value = x+y if op == "+" else x-y if op == "−" else x*y
    if right:
        tap(items, str(value))
    else:
        distractor = next(s for s in items if s.isdecimal() and int(s) != value)
        tap(items, distractor)
    return value


adb("shell", "am", "force-stop", "com.mathblade")
adb("shell", "am", "start", "-W", "-n", "com.mathblade/com.mathblade.app.MainActivity")
s = screen()
snapshot("01-title")
tap(s, "Бросить вызов")
s = screen()
snapshot("02-first-rune")
n = answer(s, False)
s = screen()
assert any("Верный ответ: " + str(n) in k for k in s), s
snapshot("03-counterattack")
tap(s, "Следующая руна")

s = screen()
critical = False
for i in range(8):
    answer(s, True)
    s = screen()
    if any("Рунный удар" in k for k in s):
        critical = True
        snapshot("04-critical-hit")
    if "Итог битвы" in s:
        tap(s, "Итог битвы")
        break
    tap(s, "Следующая руна")
    s = screen()
else:
    raise AssertionError("The boss survived eight correct answers")

s = screen()
assert "Страж повержен" in s and critical, s
snapshot("05-victory")
tap(s, "Новый поединок")
s = screen()
for _ in range(4):
    n = answer(s, False)
    s = screen()
    assert any("Верный ответ: " + str(n) in k for k in s), s
    if "Итог битвы" in s:
        tap(s, "Итог битвы")
        break
    tap(s, "Следующая руна")
    s = screen()

s = screen()
assert "Печать устояла" in s, s
snapshot("06-defeat")
tap(s, "Новый поединок")
assert "7 + 5 = ?" in screen(), "Replay did not reset the duel"
print("PASS: title, wrong answer, critical, victory, defeat and replay")