package ma.badr.conciergerie;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ConciergerieApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConciergerieApplication.class, args);
    }
}
