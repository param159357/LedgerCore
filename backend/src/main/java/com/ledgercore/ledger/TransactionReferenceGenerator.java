package com.ledgercore.ledger;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

/**
 * Human-readable transaction references (D1), e.g. {@code TXN-20261216-7KQ2M9XHAD}: used in
 * statements and for settlement matching (Day 7). Ten Crockford base-32 characters give 50 random
 * bits per day, so a collision (which the UNIQUE constraint would reject) is practically impossible.
 */
@Component
public class TransactionReferenceGenerator {

    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray(); // no I, L, O, U
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    static final int RANDOM_CHARS = 10;

    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TransactionReferenceGenerator(Clock clock) {
        this.clock = clock;
    }

    public String next() {
        StringBuilder sb = new StringBuilder("TXN-")
                .append(LocalDate.now(clock.withZone(ZoneOffset.UTC)).format(DAY))
                .append('-');
        for (int i = 0; i < RANDOM_CHARS; i++) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }
}
