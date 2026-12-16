package app.finapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/** The database itself refuses unbalanced, cross-user, cross-currency or edited journal data. */
@SpringBootTest
@Import(TestInfrastructure.class)
class JournalConstraintsTest {

    @Autowired JdbcClient jdbc;
    @Autowired TransactionTemplate tx;

    @Test
    void unbalancedTransactionCannotCommit() {
        UUID user = newUser();
        UUID account = newAccount(user, "EGP");
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            UUID txn = newTxn(user);
            line(txn, user, 1, account, null, "EGP", 1000);
            line(txn, user, 2, null, "INCOME", "EGP", -999);
        })).isInstanceOf(DataAccessException.class).hasMessageContaining("do not balance");
    }

    @Test
    void singleLineTransactionCannotCommit() {
        UUID user = newUser();
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> newTxn(user)))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("at least two");
    }

    @Test
    void balancedTransactionCommits() {
        UUID user = newUser();
        UUID account = newAccount(user, "EGP");
        tx.executeWithoutResult(s -> {
            UUID txn = newTxn(user);
            line(txn, user, 1, account, null, "EGP", 1000);
            line(txn, user, 2, null, "INCOME", "EGP", -1000);
        });
        assertThat(jdbc.sql("select count(*) from journal_line where user_id = :u").param("u", user)
                .query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void lineCurrencyMustMatchTheAccountCurrency() {
        UUID user = newUser();
        UUID account = newAccount(user, "EGP");
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            UUID txn = newTxn(user);
            line(txn, user, 1, account, null, "SAR", 1000);
            line(txn, user, 2, null, "INCOME", "SAR", -1000);
        })).isInstanceOf(DataAccessException.class);
    }

    @Test
    void linesCannotPointAtAnotherUsersAccount() {
        UUID owner = newUser();
        UUID intruder = newUser();
        UUID account = newAccount(owner, "EGP");
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            UUID txn = newTxn(intruder);
            line(txn, intruder, 1, account, null, "EGP", 1000);
            line(txn, intruder, 2, null, "INCOME", "EGP", -1000);
        })).isInstanceOf(DataAccessException.class);
    }

    @Test
    void journalLinesAreAppendOnly() {
        UUID user = newUser();
        UUID account = newAccount(user, "EGP");
        tx.executeWithoutResult(s -> {
            UUID txn = newTxn(user);
            line(txn, user, 1, account, null, "EGP", 1000);
            line(txn, user, 2, null, "INCOME", "EGP", -1000);
        });
        assertThatThrownBy(() -> jdbc.sql("update journal_line set amount_minor = 5 where user_id = :u")
                .param("u", user).update())
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("delete from journal_line where user_id = :u").param("u", user).update())
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
    }

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into app_user (id, subject, time_zone) values (:id, :s, 'Africa/Cairo')")
                .param("id", id).param("s", "constraints|" + id).update();
        return id;
    }

    private UUID newAccount(UUID user, String currency) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into account (id, user_id, name, type, kind, currency) values (:id, :u, 'A', 'CASH', 'ASSET', :c)")
                .param("id", id).param("u", user).param("c", currency).update();
        return id;
    }

    private UUID newTxn(UUID user) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into txn (id, user_id, type, effective_date) values (:id, :u, 'INCOME', date '2026-12-16')")
                .param("id", id).param("u", user).update();
        return id;
    }

    private void line(UUID txn, UUID user, int no, UUID account, String system, String currency, long amount) {
        jdbc.sql("""
                        insert into journal_line (txn_id, user_id, line_no, account_id, system_account, currency, amount_minor)
                        values (:t, :u, :n, :a, :s, :c, :m)
                        """)
                .param("t", txn).param("u", user).param("n", no).param("a", account).param("s", system)
                .param("c", currency).param("m", amount).update();
    }
}
