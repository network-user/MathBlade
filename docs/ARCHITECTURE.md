# Архитектура MathBlade

Модули:
- :core (чистый JVM, пакет com.mathblade.core) — вся логика: генератор примеров, формула урона, PvE-мир, кузница, дейлик, квесты, сейв v1→v2, адаптивная сложность, событийная шина (GameEventBus), конфиг-слой (GameConfig), сервис-интерфейсы + локальные реализации, PvP-арена (Arena.kt, сериализуемое состояние).
- :app (Android, Compose) — оболочка: MainActivity + навигация, GameViewModel (сейв DataStore "mathblade", шина, настройки через SettingsRepository "mathblade_settings"), PvP-хранилище ArenaPrefs ("arena_prefs"), контроллер тика арены (ArenaMatchController), экраны: PvE-бой, лагерь, кузница, дейлик, сундук, палата, настройки, арена (лобби/матч/колода), эффекты (Effects.kt: тряска, вспышки, пул частиц, цифры урона).

Данные: контент-конфиги — assets/config/*.json, валидируются GameConfig; баланс пока дублирует код (:core таблицы), тесты охраняют соответствие.

Онлайн-заготовки: сериализация матча, MatchCommand, INetworkTransport; детали — docs/ONLINE-PLAN.md.
