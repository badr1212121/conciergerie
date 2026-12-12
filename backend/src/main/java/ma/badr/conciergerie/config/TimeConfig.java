package ma.badr.conciergerie.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The application never calls {@code LocalDate.now()} or {@code Instant.now()}
 * directly. Everything that needs the current time injects this Clock, so tests
 * can fix it to a known instant instead of waiting for the calendar.
 */
@Configuration
public class TimeConfig {

    /** Properties, guests and operators are all in Morocco. */
    public static final ZoneId MOROCCO = ZoneId.of("Africa/Casablanca");

    @Bean
    public Clock clock() {
        return Clock.system(MOROCCO);
    }
}
