package com.ledgercore.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class TransactionReferenceGeneratorTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-16T23:30:00Z"), ZoneOffset.UTC);
    private final TransactionReferenceGenerator generator = new TransactionReferenceGenerator(clock);

    @Test
    void formatIsTxnUtcDateAndTenCrockfordCharacters() {
        assertThat(generator.next()).matches("TXN-20261216-[0-9A-HJKMNP-TV-Z]{10}").hasSizeLessThanOrEqualTo(40);
    }

    @Test
    void referencesAreUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 10_000; i++) {
            assertThat(seen.add(generator.next())).isTrue();
        }
    }
}
