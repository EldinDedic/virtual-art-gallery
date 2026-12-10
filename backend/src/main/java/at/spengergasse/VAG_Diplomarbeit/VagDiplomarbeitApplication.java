package at.spengergasse.VAG_Diplomarbeit;



import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

@SpringBootApplication

public class VagDiplomarbeitApplication {

    @Bean
    Clock businessClock() {
        return Clock.system(ZoneId.of("Europe/Vienna"));
    }

	public static void main(String[] args) {
		SpringApplication.run(VagDiplomarbeitApplication.class, args);
	}
}

