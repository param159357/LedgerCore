package com.ledgercore.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Day 3 acceptance: only the posting engine writes the financial tables. Scans the production
 * sources for any SQL that inserts into, updates or deletes from {@code transactions} or
 * {@code journal_entries}, or that touches {@code balance_paise}; the only allowed file is
 * {@link LedgerRepository}, whose write methods are package-private and called only by
 * {@link LedgerPostingService}.
 */
class FinancialWritePathTest {

    private static final Pattern FINANCIAL_WRITE = Pattern.compile(
            "(?i)(insert\\s+into|update|delete\\s+from)\\s+(public\\.)?(transactions|journal_entries)\\b"
                    + "|set\\s+balance_paise");

    @Test
    void onlyLedgerRepositoryWritesFinancialTables() throws IOException {
        Path root = Path.of("src/main/java");
        try (Stream<Path> files = Files.walk(root)) {
            List<String> writers = files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> FINANCIAL_WRITE.matcher(read(p)).find())
                    .map(p -> p.getFileName().toString())
                    .toList();
            assertThat(writers).containsExactly("LedgerRepository.java");
        }
    }

    @Test
    void ledgerRepositoryWriteMethodsAreCalledOnlyByThePostingService() throws IOException {
        Path root = Path.of("src/main/java");
        try (Stream<Path> files = Files.walk(root)) {
            List<String> callers = files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.getFileName().toString().equals("LedgerRepository.java"))
                    .filter(p -> Pattern.compile("\\.(insertTransaction|insertEntry|lockAccounts)\\(")
                            .matcher(read(p)).find())
                    .map(p -> p.getFileName().toString())
                    .toList();
            assertThat(callers).containsExactly("LedgerPostingService.java");
        }
    }

    private static String read(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
