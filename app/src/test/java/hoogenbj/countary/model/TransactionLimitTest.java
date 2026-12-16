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
import hoogenbj.countary.util.DbUtils;
import hoogenbj.countary.util.ParsedStatement;
import org.apache.commons.io.IOUtils;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The transaction list is limited to {@link DbUtils#MAX_TRANSACTION_ROWS} rows; it must show the most recent ones.
 */
public class TransactionLimitTest {
    private static final int LIMIT = 5;

    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;
    private Account account;
    private Integer originalLimit;

    @BeforeEach
    void before() throws Exception {
        originalLimit = DbUtils.MAX_TRANSACTION_ROWS;
        DbUtils.MAX_TRANSACTION_ROWS = LIMIT;
        Settings settings = context.mock(Settings.class);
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
        // A newer statement imported before an older one, so import order and date order differ.
        model.saveTransactions(account, List.of(line(6, "-6"), line(7, "-7"), line(8, "-8"), line(8, "-8.50")));
        model.saveTransactions(account, List.of(line(1, "-1"), line(2, "-2"), line(3, "-3"), line(4, "4"), line(5, "-5")));
    }

    @AfterEach
    void after() {
        DbUtils.MAX_TRANSACTION_ROWS = originalLimit;
    }

    /** A line posted on the given day of January 2024. */
    private static ParsedStatement.Line line(int day, String amount) {
        Calendar postedOn = new GregorianCalendar(2024, Calendar.JANUARY, day);
        return new ParsedStatement.Line(postedOn, null, new BigDecimal(amount), BigDecimal.ZERO, "Coffee shop");
    }

    private static List<String> amounts(List<Transaction> transactions) {
        return transactions.stream().map(t -> t.amount().stripTrailingZeros().toPlainString()).sorted().toList();
    }

    private static final List<String> MOST_RECENT = List.of("-5", "-6", "-7", "-8", "-8.5");

    @Test
    public void listShowsTheMostRecentTransactions() throws Exception {
        assertEquals(MOST_RECENT, amounts(model.getTransactions(account, true)));
        assertEquals(MOST_RECENT, amounts(model.getTransactions(account, false)));
    }

    @Test
    public void searchShowsTheMostRecentMatches() throws Exception {
        assertEquals(MOST_RECENT, amounts(model.searchTransactions(account, true, "description", "\"Coffee*\"")));
        assertEquals(MOST_RECENT, amounts(model.searchTransactions(account, false, "description", "\"Coffee*\"")));
    }

    @Test
    public void unallocatedAmountsAreNotLimited() throws Exception {
        List<BigDecimal> amounts = model.getUnallocatedAmounts(account);
        assertEquals(9, amounts.size());
        assertEquals(0, new BigDecimal("-36.50").compareTo(amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add)));
    }
}
