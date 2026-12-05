# AGENTS.md

> Инструкции для AI coding agents. Человеческий обзор - в [README.md](README.md).
> Источник правды для фактов - код, `gradle/libs.versions.toml` и `AGENT-AUDIT-PROMPT.md`.

## Профиль проекта

- **Тип:** Android-игра (Kotlin 2.0.21, Jetpack Compose, Gradle 8.10.2 / AGP 8.5.2).
- **Аудитория:** разработчики и агенты, ведущие `:core` и `:app`.
- **Runtime:** JVM 17 (Kotlin jvmTarget 17), Android minSdk 26 / targetSdk 34 / compileSdk 34.
- **Монорепо:** да, модули `:core` (чистая JVM-логика) и `:app` (Compose-оболочка).

## Быстрый старт

```bat
gradlew.bat :core:test
gradlew.bat :app:compileDebugKotlin
gradlew.bat :app:assembleDebug
gradlew.bat :app:installDebug
```

Альтернатива установки: `adb install -r app\build\outputs\apk\debug\app-debug.apk`.

## Сборка и проверки

| Действие | Команда |
|----------|---------|
| Тесты `:core` | `gradlew.bat :core:test` |
| Компиляция `:app` | `gradlew.bat :app:compileDebugKotlin` |
| Debug APK | `gradlew.bat :app:assembleDebug` |
| Установка | `gradlew.bat :app:installDebug` |

Команды - только из `gradlew.bat`, `build.gradle.kts` и `AGENT-AUDIT-PROMPT.md`.

## Структура репозитория

```
MathBlade/
  core/src/main/kotlin/com/mathblade/core/   # чистая логика, без Android и строк для игрока
  core/src/test/kotlin/com/mathblade/core/   # JUnit4-тесты правил
  app/src/main/kotlin/com/mathblade/app/     # MainActivity, GameViewModel, экраны, Effects, Sfx
  app/src/main/assets/config/*.json          # monsters, rewards, balance, quest_types
  app/src/main/res/values/strings.xml        # русские строки
  app/src/main/res/values-en/strings.xml     # английские строки
  docs/                                      # ARCHITECTURE, HANDOFF, ONLINE-PLAN, RELEASE
  gradle/libs.versions.toml                  # версии плагинов и библиотек
  AGENT-AUDIT-PROMPT.md                      # зафиксированные правила и форма отчёта ревизора
  WINDOWS-BUILD.md                           # особенности сборки на Windows
```

## Соглашения

- **Язык документации:** русский; код и идентификаторы - английские.
- **Язык текста для игрока:** только `strings.xml` (обе локали). В `:core` - только id и числа.
- **Стиль кода:** следуй существующим файлам; без переименований и рефакторинга «по вкусу».
- **Правки:** только точечные, обоснованные багом или расхождением с правилами `:core`.
- **Баланс:** менять нельзя без явного запроса пользователя.
- **Изменение правил `:core`:** только с тестом в `core/src/test`.

## Зафиксированные правила игры

Источник - раздел 2 в `AGENT-AUDIT-PROMPT.md`. Не менять, сверить с ними код:

- Урон: `speed = normSeconds*1000/elapsedMs`, clamp `[0.6, speedCap]`; `damage = round(base*speed*sword*typeBonus)`, минимум 1; точный удар (+preciseBonus) после округления только при `speed > 1.3`.
- Жизни: неверный ответ −1 жизнь, hp монстра не меняется; 0 жизней - конец забега.
- Боссы: фазы при hp ≤ 60% и ≤ 30%, каждая один раз, возвращает максимум 1 жизнь, урон не откатывается.
- Дейлик: seed - первые 8 hex SHA-256(`mathblade-daily-YYYY-MM-DD`), граница Europe/Moscow, попытка тратится при старте, счёт нейтрален (swordMultiplier=1, typeBonus=1, без точного удара и стрик-бонуса).
- Сохранение: ручной JSON `version=2`; битая версия или JSON - сброс к дефолтам без исключений; v1 мигрирует автоматически.
- Ковка: цена `50*(level+1)*regionObtained`, 5 верных / провал при 3 неверных, максимум 5-й уровень, золото списывается только при успехе.
- Тренировка: EASY при xp ≥ 0, MEDIUM ≥ 500, HARD ≥ 1500 (пороги дублируются из balance.json).
- Арена: 2 линии, princess×2 + king, мана 0-10, колода 8 / рука 4; быстрый верный ответ ×1.5 hp / ×1.3 dps; комбо ≥ 2 даёт +25% dps; бот играет честно.
- Стрик PvE: с серии 2 верных +5% к удару, кап +50% на серии 10, ошибка сбрасывает.

## Переменные окружения

| Переменная | Назначение |
|------------|------------|
| `ANDROID_HOME` / `sdk.dir` | Путь к Android SDK (сейчас в `local.properties`) |

Не читай `.env`, не коммить секреты и `local.properties` с реальными путями.

## Мобильная разработка через MCP

В OpenCode подключён MCP-сервер `mobile-mcp` (`@mobilenext/mobile-mcp@latest`), конфиг - `~/.config/opencode/opencode.jsonc`. Он работает через `execute` как `tools["mobile-mcp"]`.

- Идентификатор устройства: `banovano_api36`, аргумент везде - `device` (не `deviceId`).
- Эмулятор поднимается командой `emulator.exe -avd banovano_api36 -no-snapshot -gpu swiftshader`; ждать `adb wait-for-device`.
- adb: `C:\Users\User\AppData\Local\Android\Sdk\platform-tools\adb.exe`.
- Чтение экрана: сначала `mobile_list_elements_on_screen` (refs, координаты, метки), скриншот - только для внешнего вида и элементов вне иерархии.
- Один вызов - один round-trip к устройству. Известные последовательности (тап, ввод, тап) grouping в `mobile_batch_commands`.
-Taпы по `ref` переживают различия раскладок; по координатам - только когда ref недоступен (игровой холст Unity/Godot).
- Отладка: `mobile_get_device_logs` (logcat), `mobile_start_screen_recording` / `mobile_stop_screen_recording`.
- Запуск приложения: `mobile_launch_app` с package `com.mathblade`, не навигация по UI.
- Модель агента должна принимать изображения (`hy4-flash`声明 `input: ["text","image"]`), иначе скриншоты бесполезны.

### Обязательное закрытие эмулятора

После завершения функции/сессии, в которой эмулятор использовался, его нужно закрыть:

```bat
adb -s emulator-5554 emu kill
```

Если `adb` не в PATH, использовать полный путь к `adb.exe`. Проверить, что процесс ушёл: `Get-Process emulator -ErrorAction SilentlyContinue`. Не оставлять эмулятор запущенным «на всякий случай» - это тратит память и CPU.

## Скиллы OpenCode

Скиллы загружаются инструментом `skill`, доступны в `~/.config/opencode/skills/`:

| Скилл | Когда применять |
|-------|-----------------|
| `sync-project-rules` | обновить `AGENTS.md` / правила агентов после изменений команд, зависимостей, структуры |
| `generate-readme` | создать/обновить README в стандарте DotCore (обложка, бейджи, LoC) |
| `pre-deploy-audit` | аудит безопасности перед релизом или публикацией |
| `text-naturalizer`, `sepia` | правка текста, устранение ИИ-слога |
| `author-voice` | писать в сохранённом авторском голосе |
| `dotcore-design`, `generate-dotcore-image`, `generate-styled-image` | UI и иллюстрации в стиле DotCore / по канону |
| `html-motion`, `launch-video` | HTML-анимации и launch/demo-видео |
| `opencode` | вопросы про сам OpenCode, MCP, конфиг, CLI |

Правило приоритета: явный запрос пользователя > `AGENTS.md` > `README.md` > код в затронутых файлах.

## Субагенты

Инструмент `subagent` доступен, типы: `explore` (read-only обход репозитория) и `general` (многошаговая работа с правкамиファイルов). Субагентыrunning в фоне, имеют свежий контекст, к ним можно вернуться через `sessionID`.

- Делегировать, когда задача делится на 2+ независимые части или исследование займёт 3+ шага.
- Не делегировать простые линейные задачи (один файл, один поиск, одна правка).
- После делегирования не повторять работу субагента.

## Что делать агенту

- Перед правками прочитай затронутые файлы и соседний код, сверься с `AGENT-AUDIT-PROMPT.md`.
- После изменений запусти релевантные команды из таблицы выше и сохрани вывод.
- **README-sync:** при глобальных изменениях (команды, модули, зависимости, архитектура, runtime, новые фичи) обнови README через `generate-readme` и `AGENTS.md` через `sync-project-rules`. Мелкие правки README не трогают.
- Не латай README вручную - перегенерируй скиллом.
- Минимальный diff, числа и пути - только из репозитория.
- Рабочий язык ответов - русский.
- Коммиты по Conventional Commits, без трейлеров об ИИ.

## Чего не делать

- Не переписывать архитектуру «по вкусу», не менять баланс без запроса.
- Не удалять и не переименовывать файлы без явного подтверждения.
- Не коммитить секреты, токены, `.env`, чужие absolute paths.
- Не оставлять запущенный эмулятор после сессии.
- Не генерировать изображения/видео без явного запроса; провайдер генерации сейчас без рабочего ключа.
- Не читать файлы с секретами (`*.pem`, `*.key`, `credentials.json` и т.п.).

## Документация

- [README.md](README.md) - обзор, стек, правила игры.
- [AGENT-AUDIT-PROMPT.md](AGENT-AUDIT-PROMPT.md) - зафиксированные правила и форма отчёта ревизора.
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/HANDOFF.md](docs/HANDOFF.md), [docs/ONLINE-PLAN.md](docs/ONLINE-PLAN.md), [docs/RELEASE.md](docs/RELEASE.md).
- [WINDOWS-BUILD.md](WINDOWS-BUILD.md) - сборка на Windows.
