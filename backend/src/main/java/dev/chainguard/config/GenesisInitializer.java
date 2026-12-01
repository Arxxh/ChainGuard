package dev.chainguard.config;

import dev.chainguard.service.BlockchainService;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class GenesisInitializer implements ApplicationRunner {
    private final BlockchainService blockchain;

    public GenesisInitializer(BlockchainService blockchain) {
        this.blockchain = blockchain;
    }

    @Override
    public void run(ApplicationArguments args) {
        blockchain.initializeGenesis();
    }
}
