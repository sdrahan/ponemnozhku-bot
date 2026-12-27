package dev.drahan.ponemnozhku.telegram;

import dev.drahan.ponemnozhku.BotProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/** A thin client for the few Bot API methods we use. The token is part of every URL, so errors are masked. */
@Component
public class TelegramClient implements Telegram {

    private static final Logger log = LoggerFactory.getLogger(TelegramClient.class);
    private static final Duration LONG_POLL = Duration.ofSeconds(50);
    private static final int MAX_ATTEMPTS = 3;

    private final JsonMapper json = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE).build();
    private final String token;
    private final RestClient calls = client(Duration.ofSeconds(15));
    private final RestClient polling = client(LONG_POLL.plusSeconds(15));

    TelegramClient(BotProperties properties) {
        this.token = properties.token() == null ? "" : properties.token().strip();
    }

    private static RestClient client(Duration readTimeout) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory).build();
    }

    public List<Update> getUpdates(long offset) {
        JsonNode result = call(polling, "getUpdates", Map.of("offset", offset, "timeout", LONG_POLL.toSeconds(),
                "allowed_updates", List.of("message", "callback_query")));
        return List.of(json.treeToValue(result, Update[].class));
    }

    public String username() {
        return call(calls, "getMe", Map.of()).path("username").asString();
    }

    public void setCommands(Map<String, String> commands) {
        call(calls, "setMyCommands", Map.of("commands", commands.entrySet().stream()
                .map(e -> Map.of("command", e.getKey(), "description", e.getValue())).toList()));
    }

    @Override
    public long send(long chatId, String text, List<List<Button>> buttons) {
        return call(calls, "sendMessage", Map.of("chat_id", chatId, "text", text, "reply_markup", markup(buttons)))
                .path("message_id").asLong();
    }

    @Override
    public boolean edit(long chatId, long messageId, String text, List<List<Button>> buttons) {
        return change("editMessageText", Map.of("chat_id", chatId, "message_id", messageId, "text", text,
                "reply_markup", markup(buttons)));
    }

    @Override
    public long sendPicture(long chatId, byte[] jpeg, String caption, List<List<Button>> buttons,
            boolean silent) {
        return upload("sendPhoto", Map.of("chat_id", chatId, "caption", caption, "reply_markup", markup(buttons),
                "disable_notification", silent), "photo", jpeg).path("message_id").asLong();
    }

    @Override
    public boolean editCaption(long chatId, long messageId, String caption, List<List<Button>> buttons) {
        return change("editMessageCaption", Map.of("chat_id", chatId, "message_id", messageId, "caption", caption,
                "reply_markup", markup(buttons)));
    }

    @Override
    public boolean editPicture(long chatId, long messageId, byte[] jpeg, String caption,
            List<List<Button>> buttons) {
        return succeeds(() -> upload("editMessageMedia", Map.of("chat_id", chatId, "message_id", messageId,
                "media", Map.of("type", "photo", "media", "attach://picture", "caption", caption),
                "reply_markup", markup(buttons)), "picture", jpeg));
    }

    @Override
    public boolean removeButtons(long chatId, long messageId) {
        return change("editMessageReplyMarkup", Map.of("chat_id", chatId, "message_id", messageId,
                "reply_markup", markup(List.of())));
    }

    @Override
    public boolean delete(long chatId, long messageId) {
        return change("deleteMessage", Map.of("chat_id", chatId, "message_id", messageId));
    }

    @Override
    public void answerCallback(String callbackId) {
        change("answerCallbackQuery", Map.of("callback_query_id", callbackId));
    }

    private static Map<String, Object> markup(List<List<Button>> buttons) {
        return Map.of("inline_keyboard", buttons);
    }

    private boolean change(String method, Map<String, Object> body) {
        return succeeds(() -> call(calls, method, body));
    }

    private static boolean succeeds(Runnable call) {
        try {
            call.run();
            return true;
        } catch (TelegramException e) {
            if (e.code() != 400) {
                throw e;
            }
            if (e.getMessage().contains("message is not modified")) {
                return true;
            }
            log.info("{}", e.getMessage());
            return false;
        }
    }

    private JsonNode call(RestClient client, String method, Map<String, Object> body) {
        return call(client, method, MediaType.APPLICATION_JSON, json.writeValueAsBytes(body));
    }

    private JsonNode upload(String method, Map<String, Object> fields, String fileField, byte[] jpeg) {
        var parts = new LinkedMultiValueMap<String, Object>();
        var text = new HttpHeaders();
        text.setContentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8));
        fields.forEach((name, value) -> parts.add(name, new HttpEntity<>(
                value instanceof Map ? json.writeValueAsString(value) : value.toString(), text)));
        var image = new HttpHeaders();
        image.setContentType(MediaType.IMAGE_JPEG);
        parts.add(fileField, new HttpEntity<>(new ByteArrayResource(jpeg) {
            @Override
            public String getFilename() {
                return "day.jpg";
            }
        }, image));
        return call(calls, method, MediaType.MULTIPART_FORM_DATA, parts);
    }

    private JsonNode call(RestClient client, String method, MediaType type, Object body) {
        for (int attempt = 1; ; attempt++) {
            JsonNode answer = post(client, method, type, body);
            if (answer.path("ok").asBoolean(false)) {
                return answer.path("result");
            }
            int code = answer.path("error_code").asInt(0);
            if (code != 429 || attempt == MAX_ATTEMPTS) {
                throw new TelegramException(code, method + ": " + answer.path("description").asString(""));
            }
            pause(Math.min(30, answer.path("parameters").path("retry_after").asInt(1)));
        }
    }

    private JsonNode post(RestClient client, String method, MediaType type, Object body) {
        try {
            return client.post().uri(URI.create("https://api.telegram.org/bot" + token + "/" + method))
                    .contentType(type).body(body)
                    .exchange((request, response) -> json.readTree(response.getBody().readAllBytes()));
        } catch (RestClientException | JacksonException e) {
            // No cause on purpose: its message contains the URL with the token.
            throw new TelegramException(0, method + ": " + mask(String.valueOf(e.getMessage())));
        }
    }

    private String mask(String message) {
        return token.isEmpty() ? message : message.replace(token, "***");
    }

    private static void pause(int seconds) {
        try {
            Thread.sleep(Duration.ofSeconds(seconds));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TelegramException(0, "Interrupted");
        }
    }
}
