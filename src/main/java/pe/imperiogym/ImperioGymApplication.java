package pe.imperiogym;

import java.time.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ImperioGymApplication {

    public static void main(String[] args) {
        SpringApplication.run(ImperioGymApplication.class, args);
    }

    @Bean
    Clock businessClock() {
        return Clock.system(ZoneId.of("America/Lima"));
    }
}
