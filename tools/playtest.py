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
parser.add_argument("--continue-to-expedition", action="store_true")
parser.add_argument("--campaign", action="store_true", help="Play the story and forge on a fresh isolated emulator")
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


SNAP = str.maketrans("⁰¹²³⁴⁵⁶⁷⁸⁹", "0123456789")


def calc(items):
    q = next(label for label in items if label.endswith(" ="))
    expr = q[:-2]
    bits = expr.split()
    if len(bits) == 1:
        powers = "⁰¹²³⁴⁵⁶⁷⁸⁹"
        i = next(i for i, c in enumerate(expr) if c in powers)
        return int(expr[:i]) ** int(expr[i:].translate(SNAP))
    a, op, b = bits
    x, y = int(a), int(b)
    return x+y if op == "+" else x-y if op == "−" else x*y if op == "×" else x//y


def enter(items, value, exercise_erase=False):
    if exercise_erase:
        taps(items, "9", "Стереть цифру")
    taps(items, *str(value), "Подтвердить ответ")


def restart():
    adb("shell", "am", "force-stop", "com.mathblade")
    adb("shell", "am", "start", "-W", "-n", "com.mathblade/com.mathblade.app.MainActivity")


def continue_journey(items):
    assert "Карта знаний" in items, items
    snapshot("09-new-art-atlas")
    for topic, boss, unlock in (
        ("Деление", "Пепельный титан", "Открыта тема: Степени"),
        ("Степени", "Архонт Степеней", "Открыта бесконечная экспедиция"),
        ("Экспедиция 1", "Страж Архива", "Следующая волна доступна"),
    ):
        assert topic in items, items
        taps(items, "Начать тренировку")
        for i in range(3):
            s = screen()
            enter(s, calc(s))
            s = screen()
            assert "Верно" in s, s
            taps(s, "Результат тренировки" if i == 2 else "Следующая руна")
        s = screen()
        taps(s, "Вызвать босса")
        s = screen()
        taps(s, "Испытание")
        s = screen()
        assert boss in s, s
        snapshot("boss-" + {"Деление":"division", "Степени":"powers", "Экспедиция 1":"archive"}[topic])
        for i in range(12):
            enter(s, calc(s))
            s = screen()
            if "Итог битвы" in s:
                taps(s, "Итог битвы")
                break
        else:
            raise AssertionError("Boss did not finish in twelve successful answers")
        s = screen()
        assert unlock in s, s
        adb("shell", "input keyevent KEYCODE_BACK")
        items = screen()
    assert "Экспедиция 2" in items, items
    snapshot("10-expedition-2")
    print("PASS: new arena, division boss, powers boss, guided practice, endless wave and next expedition")


def reveal(label):
    for _ in range(4):
        items = screen()
        if label in items:
            return items
        size = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size").decode())
        width, height = map(int, size[-1])
        adb("shell", "input", "swipe", str(width // 2), str(height * 4 // 5),
            str(width // 2), str(height // 3), "420")
    raise AssertionError((label, items))


def campaign_journey():
    restart()
    s = screen()
    taps(s, "Начинаю с основ")
    for _ in range(8):
        taps(screen(), "Пропустить пример")
    s = screen()
    taps(s, "К маршруту")
    for idx, (topic, unlock) in enumerate((
        ("Сложение и вычитание", "Открыта тема: Умножение"),
        ("Умножение", "Открыта тема: Деление"),
        ("Деление", "Открыта тема: Степени"),
        ("Степени", "Открыта бесконечная экспедиция"),
        ("Экспедиция 1", "Следующая волна доступна"),
    )):
        s = screen()
        assert topic in s, (topic, s)
        if idx == 0:
            assert any(line.startswith("После Ночи Нуля") for line in s), s
            snapshot("campaign-01-story")
        taps(s, "Начать тренировку")
        for task in range(3):
            s = screen()
            enter(s, calc(s))
            s = screen()
            assert "Верно" in s, s
            taps(s, "Результат тренировки" if task == 2 else "Следующая руна")
        taps(screen(), "Вызвать босса")
        s = screen()
        if idx == 0:
            assert any(line.startswith("После потери трети") for line in s), s
            snapshot("campaign-02-boss-brief")
        taps(s, "Разминка")
        saw_guard = False
        for _ in range(14):
            s = screen()
            if "Итог битвы" in s:
                taps(s, "Итог битвы")
                break
            if idx == 0 and not saw_guard and any("Босс под щитом" in line for line in s):
                saw_guard = True
                snapshot("campaign-03-shield")
            enter(s, calc(s))
        else:
            raise AssertionError("Boss did not finish")
        s = reveal(unlock)
        if idx == 0:
            assert any(line.startswith("Мост снова открыт") for line in s), s
            assert saw_guard
            snapshot("campaign-04-boss-win")
            taps(reveal("Кузница рун"), "Кузница рун")
            s = reveal("КЛИНОК · ранг 0")
            assert "Осколки: 1" in s, s
            snapshot("campaign-05-before-forge")
            taps(s, "КЛИНОК · ранг 0")
            s = reveal("КЛИНОК · ранг 1")
            assert "Осколки: 0" in s, s
            snapshot("campaign-06-forged")
            restart()
            taps(screen(), "Снаряжение")
            s = reveal("КЛИНОК · ранг 1")
            assert "Осколки: 0" in s, s
            adb("shell", "input keyevent KEYCODE_BACK")
        else:
            adb("shell", "input keyevent KEYCODE_BACK")
        print(f"PASS boss {idx + 1}: {topic}", flush=True)
    s = screen()
    assert "Экспедиция 2" in s, s
    snapshot("campaign-07-expedition-2")
    print("PASS campaign: four chapters, first expedition and persistent forge", flush=True)


if args.campaign:
    campaign_journey()
    raise SystemExit(0)


if args.continue_to_expedition:
    restart()
    continue_journey(screen())
    raise SystemExit(0)

restart()
s = screen()
if "С чего начнём?" not in s:
    raise AssertionError("This first-journey test requires an emulator profile that has not taken placement")
snapshot("01-placement")
taps(s, "Начинаю с основ")
for i in range(8):
    s = screen()
    if i < 2:
        enter(s, calc(s), exercise_erase=(i == 0))
    else:
        taps(s, "Пропустить пример")

s = screen()
assert "Начнём: Умножение" in s, s
snapshot("02-placement-result")
taps(s, "К маршруту")
s = screen()
assert "Карта знаний" in s and "Начать тренировку" in s, s
snapshot("03-atlas")
taps(s, "Начать тренировку")
for i in range(3):
    s = screen()
    enter(s, calc(s))
    s = screen()
    assert "Верно" in s, s
    if i == 0:
        snapshot("04-worked-solution")
    taps(s, "Результат тренировки" if i == 2 else "Следующая руна")
s = screen()
assert "3 из 3 верно" in s, s
taps(s, "Вызвать босса")
s = screen()
assert "Выбери сложность этого боя." in next(t for t in s if t.startswith("Выбери сложность")), s
snapshot("05-boss-difficulty")
taps(s, "Испытание")
s = screen()
assert "Багровый дозорный" in s, s
snapshot("06-boss")
for i in range(12):
    enter(s, calc(s))
    s = screen()
    if "Итог битвы" in s:
        taps(s, "Итог битвы")
        break
else:
    raise AssertionError("Boss did not finish in twelve successful answers")
s = screen()
assert "Открыта тема: Деление" in s, s
snapshot("07-topic-unlocked")
taps(s, "К новой тренировке")
s = screen()
assert "Деление" in s and calc(s) > 0, s
snapshot("08-next-training")
restart()
s = screen()
assert "Карта знаний" in s and "3  Деление" in s, s
print("PASS: first-run self-rating/placement, personalized training and worked feedback, boss difficulty, topic unlock and persisted route")