package dev.drahan.ponemnozhku;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("bot")
public record BotProperties(
        @DefaultValue("true") boolean enabled,
        String token,
        @DefaultValue Set<Long> allowedUserIds,
        ZoneId zone,
        LocalTime morningTime,
        LocalTime eveningTime) {

    /** Keeps the token out of logs. */
    @Override
    public String toString() {
        return "BotProperties[enabled=%s, zone=%s, morning=%s, evening=%s]"
                .formatted(enabled, zone, morningTime, eveningTime);
    }
}
