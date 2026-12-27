package dev.drahan.ponemnozhku;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class PonemnozhkuBotApplication {

    public static void main(String[] args) {
        SpringApplication.run(PonemnozhkuBotApplication.class, args);
    }

    @Bean
    Clock clock(BotProperties properties) {
        return Clock.system(properties.zone());
    }
}
