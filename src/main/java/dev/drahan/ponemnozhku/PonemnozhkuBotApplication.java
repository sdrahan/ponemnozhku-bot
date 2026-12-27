package dev.drahan.ponemnozhku;

import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    /** One picture at a time. */
    @Bean
    ExecutorService paintingExecutor() {
        return Executors.newSingleThreadExecutor(Thread.ofPlatform().name("painting").factory());
    }
}
