# Понемножку

A small Telegram habit bot in Russian: one message each morning with a button per habit, yearly goals, no scolding.

Java 21, Spring Boot, MySQL. It uses long polling, so it needs no domain or open port.

## Run locally

Needs Docker. Copy `.env.example` to `.env`, fill in the token of a **development** bot (Telegram allows one poller
per token) and your Telegram user ID, then:

```bash
docker compose up -d --wait
./mvnw spring-boot:run
```

If you don't know your ID, start the bot without it and write to it: the log shows the IDs it ignored.

## Test

```bash
./mvnw test
```

The tests start their own MySQL with Testcontainers and never contact Telegram.

## Use a local MySQL server instead of Docker

```sql
CREATE DATABASE IF NOT EXISTS `ponemnozhku`;
CREATE USER IF NOT EXISTS 'ponemnozhku'@'%' IDENTIFIED BY 'ponemnozhku';
GRANT ALL PRIVILEGES ON `ponemnozhku`.* TO 'ponemnozhku'@'%';
```

Then set `DB_URL=jdbc:mysql://localhost:3306/ponemnozhku` in `.env`. The Docker database listens on 3307, so the two
can run side by side.

## Where to change what

| What | Where |
| --- | --- |
| Everything the bot says | `bot/Texts` |
| Morning and evening time, time zone | `application.yaml` |
| Colours and shapes of the picture | `painting/WinterScene` |
| Another season | a new `Scene`, chosen in `Scene.on` |
| How paint and pencil behave | `painting/Sheet` |
| Schedules and suggested targets | `domain/Schedule`, `domain/GoalPeriod` |
| Dialogues for adding and changing habits | `bot/HabitDialogue` |
| Daily message and evening nudge | `bot/DayBoard` |

To see a change to the picture without the bot, run `PicturePreview` (in the test sources) from the IDE. It writes
`target/preview.png`.
