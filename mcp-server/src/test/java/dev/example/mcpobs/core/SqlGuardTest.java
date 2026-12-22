package dev.example.mcpobs.core;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Тул 1 guard: read-only, мульти-стейтменты, обфускации, граница слов, allowlist таблиц. */
class SqlGuardTest {

    @Test
    void plainSelect_allowed() {
        var c = SqlGuard.check("SELECT payment_id FROM payments");
        assertTrue(c.allowed());
        assertTrue(c.normalized().toLowerCase().contains("limit"));
    }

    @Test
    void withSelect_allowed() {
        assertTrue(SqlGuard.check("WITH t AS (SELECT 1) SELECT * FROM t").allowed());
    }

    @Test
    void secondStatement_rejected() {
        assertFalse(SqlGuard.check("SELECT 1; DELETE FROM payments").allowed());
    }

    @Test
    void semicolonInsideLiteral_notMultistatement() {
        var c = SqlGuard.check("SELECT * FROM payments WHERE order_id = 'a;b'");
        assertTrue(c.allowed());
    }

    @Test
    void commentsObfuscation_revealed() {
        // INSERT спрятан в комментарии-обфускации: комментарии вырезаются до проверки,
        // поэтому запрос разрешён, а запрещённых слов в остатке нет
        assertTrue(SqlGuard.check("SELECT 1 /* INSERT */").allowed());
        var c = SqlGuard.check("SELECT col -- UPDATE\nFROM payments");
        assertTrue(c.allowed()); // UPDATE внутри комментария вырезан до проверки
    }

    @Test
    void wordBoundary_deletedNotDeleted() {
        var c = SqlGuard.check("SELECT * FROM payments FINAL WHERE deleted = 0");
        assertTrue(c.allowed());
    }

    @Test
    void explicitDelete_rejected() {
        assertFalse(SqlGuard.check("DELETE FROM payments WHERE id = 1").allowed());
    }

    @Test
    void insert_rejected_andDrop_rejected() {
        assertFalse(SqlGuard.check("INSERT INTO payments VALUES (1)").allowed());
        assertFalse(SqlGuard.check("DROP TABLE payments").allowed());
    }

    @Test
    void pgSleep_rejected() {
        assertFalse(SqlGuard.check("SELECT pg_sleep(10)").allowed());
    }

    @Test
    void limitNotDuplicated() {
        var c = SqlGuard.check("SELECT * FROM payments LIMIT 10");
        assertTrue(c.allowed());
        // \\b в Java-литерале — двойной слэш: одиночный \b даёт backspace-символ
        assertEquals(1, c.normalized().toLowerCase().split("\\blimit\\b").length - 1);
    }

    @Test
    void subquery_rejected() {
        assertFalse(SqlGuard.check(
                "SELECT * FROM payments WHERE user_id IN (SELECT user_id FROM payments)").allowed());
    }

    @Test
    void unknownTable_rejected() {
        assertFalse(SqlGuard.check("SELECT * FROM secret_table").allowed());
    }

    @Test
    void systemSchema_rejected() {
        assertFalse(SqlGuard.check("SELECT * FROM information_schema.tables").allowed());
    }

    @Test
    void tableFunction_rejected() {
        assertFalse(SqlGuard.check("SELECT * FROM url('http://evil')").allowed());
    }

    @Test
    void limitClampedToMax() {
        var c = SqlGuard.check("SELECT * FROM payments LIMIT 10000", 100, Set.of("payments"));
        assertTrue(c.allowed());
        assertTrue(c.normalized().matches("(?i).*limit\\s+100.*"));
        assertFalse(c.normalized().contains("10000"));
    }
}
