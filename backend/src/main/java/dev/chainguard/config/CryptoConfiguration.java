package dev.chainguard.config;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.Provider;

@Configuration
public class CryptoConfiguration {
    @Bean
    Provider cryptoProvider() {
        // Explicit provider injection avoids silently falling back to a different provider.
        return new BouncyCastleProvider();
    }
}
