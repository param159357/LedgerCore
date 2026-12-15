package com.ledgercore.account;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/** Account numbers are {@code LC} + 10 random digits (Day 2 task 4). Random, so not enumerable. */
@Component
public class AccountNumberGenerator {

    private final SecureRandom random = new SecureRandom();

    public String next() {
        StringBuilder sb = new StringBuilder("LC");
        for (int i = 0; i < 10; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }
}
