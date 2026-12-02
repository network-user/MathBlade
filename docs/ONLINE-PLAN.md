# План подключения онлайна (MathBlade)

Текущая база (уже в коде):
- ArenaMatch в :core — детерминированный тик `advance(dtMs)`, команды ввода, полностью сериализуемый снапшот (`serializeArenaState` / `deserializeArenaState`).
- Абстракции транспорта: INetworkTransport / TransportListener / IMatchService / MatchHandle (Services.kt, LocalServices.kt).

Вариант A — Google Play Games Services (рекомендуется первым):
1. Подключить play-services-games, авторизация PlayGamesSdk.
2. Realtime multiplayer room (2 игрока) как транспорт: RoomUpdateListener → TransportListener.
3. Тик 33 мс локально; команда ввода Deploy — MatchCommand по сети; оба клиента прогоняют ArenaMatch.advance одинаково и сверяют seed/hand (lockstep). Рассинхрон — сверка serializeArenaState по чекпойнту каждые 5 с.
4. Лидерборды GPGS: дублировать submit из ArenaPrefs в GPGS leaderboard.

Вариант B — собственный backend:
1. WebSocket relay (никакой серверной логики — только пересылка MatchCommand).
2. Тот же lockstep, seed выбирает хост.
3. Рейтинг хранится серверно (та же формула ArenaRating).

Открытые вопросы: реконнект при разрыве, античит (валидация ответов сервером), формат payload команд (продлить MatchCommand(payload) в "deploy;i;lane;q;r;elapsed").
