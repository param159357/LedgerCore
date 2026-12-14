package com.ledgercore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * LedgerCore: a modular-monolith double-entry payments ledger.
 * Educational portfolio prototype, not a certified banking system.
 */
@SpringBootApplication
public class LedgerCoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(LedgerCoreApplication.class, args);
    }
}
