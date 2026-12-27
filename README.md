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
| Which real painting belongs to which day | `resources/paintings/index.txt` |
| How a real painting is revealed | `painting/RealPainting`, `painting/Regions` |
| Schedules and suggested targets | `domain/Schedule`, `domain/GoalPeriod` |
| Dialogues for adding and changing habits | `bot/HabitDialogue` |
| Daily message and evening nudge | `bot/DayBoard` |

To see a change to the picture without the bot, run `PicturePreview` (in the test sources) from the IDE. It writes
`target/preview.png`.

### Real paintings

Each day of the year can have a real public domain painting; other days get a painted scene. The index is in git, the
images are not. Put the museum's file into a folder under the name given in the index and run `PreparePaintings` (test
sources) with that folder: it crops and shrinks the images into `src/main/resources/paintings`, from where they go into
the jar, and writes one contact sheet per painting to `target/paintings`. A build without the images still works.

## Deploy

Copy `deploy.local.env.example` to `deploy.local.env` and fill it in. Then:

```bash
./deploy.sh setup   # once, and again after changing the token or the user IDs
./deploy.sh         # test, build, deploy, wait until the bot is connected
```

On the server:

| What | Where |
| --- | --- |
| Service and log | `systemctl status ponemnozhku-bot`, `journalctl -u ponemnozhku-bot` |
| Settings and secrets | `/etc/ponemnozhku-bot.env` |
| Nightly dumps, two weeks | `/var/lib/ponemnozhku-bot` |

To restore a dump, stop the service, run `zcat <dump> | sudo mysql ponemnozhku` and start the service again.
