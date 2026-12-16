package com.ledgercore.audit;

import static com.ledgercore.support.LedgerSql.assertSqlState;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ledgercore.support.IntegrationTestBase;

/** The Java {@link AuditAction} enum and the {@code audit_logs_action_ck} CHECK can never drift apart. */
class AuditActionContractIT extends IntegrationTestBase {

    private final JdbcTemplate app = new JdbcTemplate(appDataSource());

    @Test
    void enumValuesEqualTheDatabaseCheckValues() {
        String definition = app.queryForObject(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'audit_logs_action_ck'",
                String.class);
        Set<String> inDatabase = new TreeSet<>();
        Matcher m = Pattern.compile("'([A-Z_]+)'").matcher(definition);
        while (m.find()) {
            inDatabase.add(m.group(1));
        }
        Set<String> inJava = new TreeSet<>(Arrays.stream(AuditAction.values()).map(Enum::name).toList());
        assertThat(inDatabase).isEqualTo(inJava).hasSize(8);
    }

    @Test
    void unknownActionIsRejectedByTheCheck() {
        assertSqlState(() -> app.update("INSERT INTO audit_logs (action, entity_type, entity_id) VALUES (?, 'X', ?)",
                "MONEY_PRINTED", UUID.randomUUID()), "23514");
    }
}
