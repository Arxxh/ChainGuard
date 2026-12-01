package dev.chainguard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ChainGuardApplication {
    public static void main(String[] args) {
        SpringApplication.run(ChainGuardApplication.class, args);
    }
}
