package com.ledgercore.common.money;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Money helpers. All amounts are INR stored as {@code long} paise (1 rupee = 100 paise).
 * <p>
 * Why integers: {@code double} cannot represent 0.10 exactly, so repeated arithmetic drifts
 * (0.1 + 0.2 != 0.3). Paise in a {@code long} are exact, and {@code Math.addExact} turns a silent
 * overflow into an {@link ArithmeticException}. The database stores the same value as BIGINT.
 * <p>
 * Rupee strings are only for display and for parsing human input (e.g. a CSV or admin form).
 * The API itself always exchanges integer {@code amountPaise}.
 */
public final class Money {

    public static final long PAISE_PER_RUPEE = 100L;

    /** Plain rupees with at most two decimals: "1500", "1500.5", "1500.50". No sign, commas or exponents. */
    private static final Pattern RUPEES = Pattern.compile("\\d{1,17}(\\.\\d{1,2})?");

    private Money() {
    }

    /**
     * Parses a non-negative rupee amount into paise, exactly.
     *
     * @throws IllegalArgumentException for blanks, signs, commas, exponents, more than two
     *                                  decimals, or a value that does not fit in a {@code long}
     */
    public static long parseRupees(String rupees) {
        if (rupees == null || !RUPEES.matcher(rupees.strip()).matches()) {
            throw new IllegalArgumentException("Invalid rupee amount: " + rupees);
        }
        try {
            return new BigDecimal(rupees.strip()).movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Rupee amount out of range: " + rupees, e);
        }
    }

    /**
     * Formats paise as rupees with Indian digit grouping, e.g. 12345678 → "₹1,23,456.78".
     * Negative values (only SYSTEM accounts can be negative) get a leading minus: "-₹5.00".
     */
    public static String format(long paise) {
        long rupees = paise / PAISE_PER_RUPEE;                     // truncates toward zero
        long fraction = Math.abs(paise % PAISE_PER_RUPEE);
        String digits = Long.toString(rupees).replace("-", "");   // safe even for Long.MIN_VALUE
        String sign = paise < 0 ? "-" : "";
        return sign + "₹" + groupIndian(digits) + "." + (fraction < 10 ? "0" : "") + fraction;
    }

    /** Overflow-safe addition. */
    public static long add(long a, long b) {
        return Math.addExact(a, b);
    }

    /** Overflow-safe subtraction. */
    public static long subtract(long a, long b) {
        return Math.subtractExact(a, b);
    }

    /** Overflow-safe sum of any number of amounts. */
    public static long sum(long... amounts) {
        long total = 0;
        for (long amount : amounts) {
            total = Math.addExact(total, amount);
        }
        return total;
    }

    /** Indian grouping: the last three digits, then groups of two (1,00,00,000). */
    private static String groupIndian(String digits) {
        int len = digits.length();
        if (len <= 3) {
            return digits;
        }
        StringBuilder out = new StringBuilder(digits.substring(len - 3));
        int end = len - 3;
        while (end > 0) {
            int start = Math.max(0, end - 2);
            out.insert(0, digits.substring(start, end) + ",");
            end = start;
        }
        return out.toString();
    }
}
