/*
 * Copyright (c) 2026. Johan Hoogenboezem
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package hoogenbj.countary.model;

import com.google.inject.Guice;
import hoogenbj.countary.app.Settings;
import hoogenbj.countary.app.UserInterface;
import hoogenbj.countary.util.DbUtils;
import hoogenbj.countary.util.ParsedStatement;
import org.apache.commons.io.IOUtils;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.*;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The "Rebuild virtual tables" action, against a real (temporary) SQLite database.
 */
public class RebuildVirtualTablesTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;
    private UserInterface userInterface;
    private Account account;

    @BeforeEach
    void before() throws Exception {
        Settings settings = context.mock(Settings.class);
        userInterface = context.mock(UserInterface.class);
        String url = "jdbc:sqlite:" + tempDir.resolve("test.sqlite").toAbsolutePath();
        context.checking(new Expectations() {{
            allowing(settings).getDatabaseUrl();
            will(returnValue(url));
        }});
        model = Guice.createInjector(binder -> binder.bind(Settings.class).toInstance(settings))
                .getInstance(DatabaseDataModel.class);
        model.executeStatements(IOUtils.readLines(Objects.requireNonNull(
                DbUtils.class.getResourceAsStream("database.sql")), StandardCharsets.UTF_8));
        account = model.createAccount(new Account(null, "Cheque", "111", "1", "Bank", ""));
        model.saveTransactions(account, List.of(new ParsedStatement.Line(
                new GregorianCalendar(2024, Calendar.JANUARY, 10), null,
                new BigDecimal("-50.00"), new BigDecimal("950.00"), "Coffee shop")));
    }

    private List<Transaction> searchCoffee() throws Exception {
        return model.searchTransactions(account, true, "description", "\"Coffee*\"");
    }

    @Test
    public void rebuildRepairsDamagedIndexes() throws Exception {
        assertEquals(Set.of(account.id()), model.searchAccounts("Cheque"));
        assertEquals(1, searchCoffee().size());
        // Damage two indexes by removing their entries directly, bypassing the triggers.
        long transactionId = searchCoffee().get(0).id();
        model.executeStatements(List.of(
                String.format("insert into account_idx(account_idx, rowid, name, number, branchCode, bank) " +
                        "values('delete', %d, 'Cheque', '111', '1', 'Bank')", account.id()),
                String.format("insert into transactions_idx(transactions_idx, rowid, description) " +
                        "values('delete', %d, 'Coffee shop')", transactionId)));
        assertEquals(Set.of(), model.searchAccounts("Cheque"));
        assertEquals(0, searchCoffee().size());

        context.checking(new Expectations() {{
            oneOf(userInterface).showNotification(
                    "Rebuilt the search indexes: account_idx, budget_idx, item_idx, tag_idx, transactions_idx");
        }});
        model.rebuildVirtualTables(userInterface);

        assertEquals(Set.of(account.id()), model.searchAccounts("Cheque"));
        assertEquals(1, searchCoffee().size());
    }

    @Test
    public void corruptIndexErrorSuggestsRebuildingVirtualTables() throws Exception {
        model.executeStatements(List.of(String.format("insert into account_idx(account_idx, rowid, name, number, " +
                "branchCode, bank) values('delete', %d, 'Cheque', '111', '1', 'Bank')", account.id())));
        // The full integrity check reports the damage as SQLITE_CORRUPT_VTAB.
        SQLException e = assertThrows(SQLException.class, () -> model.executeStatements(List.of(
                "insert into account_idx(account_idx, rank) values('integrity-check', 1)")));
        context.checking(new Expectations() {{
            oneOf(userInterface).showError(with(containsString("Rebuild virtual tables")));
        }});
        DbUtils.handleException(userInterface, "account", e);
    }

    @Test
    public void duplicateNameErrorIsNotTakenForACorruptIndex() throws Exception {
        SQLException e = assertThrows(SQLException.class, () -> model.executeStatements(List.of(
                "insert into category(name, kind, bgColor) values('Food', 'Monthly', '')",
                "insert into category(name, kind, bgColor) values('Food', 'Monthly', '')")));
        context.checking(new Expectations() {{
            oneOf(userInterface).showError("A category with that name already exists");
        }});
        DbUtils.handleException(userInterface, "category", e);
    }

    @Test
    public void rebuildingHealthyIndexesKeepsSearchWorking() throws Exception {
        context.checking(new Expectations() {{
            oneOf(userInterface).showNotification(with(any(String.class)));
        }});
        model.rebuildVirtualTables(userInterface);
        assertEquals(Set.of(account.id()), model.searchAccounts("Cheque"));
        assertEquals(1, searchCoffee().size());
    }
}
