# MathBlade

Фэнтези-поединок, в котором математический ответ превращается в удар. Текущий срез: «Клинок сумрака», первый бой против Рунного стража.

- Верный ответ наносит урон, каждый третий подряд усиливает удар.
- Ошибка стоит одного здоровья и сразу показывает правильный ответ. Таймера нет.
- Через три фазы бой усложняется: от сложения к вычитанию и умножению.

## Запуск

Нужны JDK 21, Android SDK 34 и эмулятор. На Windows:

```powershell
.\gradlew.bat :core:test :app:assembleDebug
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 shell am start -n com.mathblade/com.mathblade.app.MainActivity
```

`:core` — чистые JVM-правила и тесты. `:app` — Jetpack Compose, иллюстрация на Canvas и локализуемые ресурсы. Сеть и аккаунт не нужны.

[Направление и критерии](docs/GAME-DIRECTION.md). Предыдущая игра находится в истории Git, коммит `f7851ae`.

Автопрогон боя и скриншоты: `python tools/playtest.py --device emulator-5554 --output <папка-для-скриншотов>`. Если ADB не в PATH, передай путь параметром --adb.