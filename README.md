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
