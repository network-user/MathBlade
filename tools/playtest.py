"""Drive the Android UI and capture real emulator screenshots with no app-data reset."""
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
            items = {}
            for n in xml.iter("node"):
                if not n.get("bounds"):
                    continue
                for field in ("text", "content-desc"):
                    value = n.get(field)
                    if value and (value not in items or n.get("clickable") == "true"):
                        items[value] = n.get("bounds")
            return items
        sleep(.2)
    raise RuntimeError("UIAutomator could not read the app")


def xy(items, label):
    if label not in items:
        raise AssertionError((label, list(items)))
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", items[label]))
    return (x1+x2)//2, (y1+y2)//2


def taps(items, *labels):
    commands = "; ".join("input tap %d %d" % xy(items, label) for label in labels)
    adb("shell", commands)


def calc(items):
    question = next(label for label in items if label.endswith(" ="))
    a, op, b = question.split()[:3]
    x, y = int(a), int(b)
    value = x+y if op == "+" else x-y if op == "−" else x*y if op == "×" else x//y
    return value


def enter(items, value, exercise_erase=False):
    for_submit = items.copy()
    if exercise_erase:
        taps(items, "9", "Стереть цифру")
    taps(for_submit, *str(value), "Подтвердить ответ")


def restart():
    adb("shell", "am", "force-stop", "com.mathblade")
    adb("shell", "am", "start", "-W", "-n", "com.mathblade/com.mathblade.app.MainActivity")


restart()
s = screen()
assert all(n in s for n in ("Лагерь", "Разминка", "Испытание", "Мастер")), s
taps(s, "Разминка")
s = screen()
assert "Сложение и вычитание. Без таймера." in s, s
snapshot("01-camp")
taps(s, "Испытание")
s = screen()
taps(s, "Рунный страж", "В бой")
s = screen()
assert any(x.startswith("Осталось ") for x in s), s
snapshot("02-first-rune")
n = calc(s)
enter(s, n+1, exercise_erase=True)
s = screen()
assert f"Верный ответ: {n}" in s, s
snapshot("03-counterattack")
taps(s, "Следующая руна")

s = screen()
seen_streak = False
for i in range(9):
    enter(s, calc(s))
    s = screen()
    if any(x.startswith("СЕРИЯ ") for x in s):
        seen_streak = True
    if "Итог битвы" in s:
        snapshot("04-final-hit")
        taps(s, "Итог битвы")
        break
else:
    raise AssertionError("Enemy survived nine correct answers")

s = screen()
assert "Руны покорились" in s and "+24 XP" in s and seen_streak, s
snapshot("05-victory")
taps(s, "В лагерь")
s = screen()
assert any(x.startswith("УРОВЕНЬ ") and x != "УРОВЕНЬ 1" for x in s), s
taps(s, "Снаряжение")
s = screen()
snapshot("06-gear-before")
taps(s, "Стальной клинок")
s = screen()
assert "×1,25 к урону удара" in s, s
if "Кольчуга следопыта" not in s:
    adb("shell", "input", "swipe", "850", "1730", "850", "1120", "350")
    s = screen()
taps(s, "Кольчуга следопыта")
s = screen()
taps(s, "В лагерь")
s = screen()
assert any("Урон ×1,25 · ответный ×0,8" in x for x in s), s
snapshot("07-gear-after")
restart()
s = screen()
assert any("Урон ×1,25 · ответный ×0,8" in x for x in s), s
assert "Багровый дозорный" in s, s
taps(s, "Багровый дозорный", "Мастер", "В бой")
s = screen()
assert "Багровый дозорный" in s and "Мастер ×1,75" in s, s
snapshot("08-master")
sleep(19)
s = screen()
assert any(x.startswith("Время вышло") for x in s), s
snapshot("09-timeout")
print("PASS: custom keypad, erase, untimed/timed modes, wrong answer, victory, XP, gear equip/persistence, new enemy and timeout")