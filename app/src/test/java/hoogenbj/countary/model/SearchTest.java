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
import hoogenbj.countary.util.SearchQuery;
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
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Searching as the search boxes do, against a real (temporary) SQLite database.
 */
public class SearchTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;
    private Account account;
    private TransactionModel transactionModel;
    private List<Transaction> found;

    @BeforeEach
    void before() throws Exception {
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
        account = model.createAccount(new Account(null, "O'Brien Savings", "111", "1", "Bank", ""));
        model.saveTransactions(account, List.of(
                line(10, "-50.00", "950.00", "O'Brien Plumbing"),
                line(11, "-12.50", "937.50", "Hardware 5\" pipe"),
                line(12, "1200.00", "2137.50", "Salary"),
                line(13, "-7.25", "2130.25", "7-Eleven (Card 1234)")));
        transactionModel = new TransactionModel(model, settings, transactions -> found = transactions, clearable -> {
        });
        transactionModel.setAccount(account);
        transactionModel.setShowCompleted(true);
    }

    private static ParsedStatement.Line line(int day, String amount, String balance, String description) {
        return new ParsedStatement.Line(new GregorianCalendar(2024, Calendar.JANUARY, day), null,
                new BigDecimal(amount), new BigDecimal(balance), description);
    }

    private List<String> descriptions() {
        return found.stream().map(Transaction::description).sorted().toList();
    }

    @Test
    public void descriptionWithApostrophe() {
        transactionModel.searchByDescription("O'Brien");
        assertEquals(List.of("O'Brien Plumbing"), descriptions());
        transactionModel.searchByDescription("o'bri");
        assertEquals(List.of("O'Brien Plumbing"), descriptions());
    }

    @Test
    public void descriptionWithDoubleQuote() {
        transactionModel.searchByDescription("5\" pi");
        assertEquals(List.of("Hardware 5\" pipe"), descriptions());
    }

    @Test
    public void descriptionWithFtsSyntax() {
        transactionModel.searchByDescription("7-Eleven (Card");
        assertEquals(List.of("7-Eleven (Card 1234)"), descriptions());
        transactionModel.searchByDescription("\"");
        assertEquals(List.of(), descriptions());
    }

    @Test
    public void amountAsDisplayed() {
        transactionModel.searchByAmount(new BigDecimal("12.50"));
        assertEquals(List.of("Hardware 5\" pipe"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("50.00"));
        assertEquals(List.of("O'Brien Plumbing"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("1200.00"));
        assertEquals(List.of("Salary"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("-7.25"));
        assertEquals(List.of("7-Eleven (Card 1234)"), descriptions());
    }

    @Test
    public void amountIsAnExactMatch() throws Exception {
        model.saveTransactions(account, List.of(
                line(14, "112.50", "2242.75", "Refund"),
                line(15, "-5.00", "2237.75", "Parking"),
                line(16, "-19.99", "2217.76", "Streaming")));
        transactionModel.searchByAmount(new BigDecimal("5"));
        assertEquals(List.of("Parking"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("12.5"));
        assertEquals(List.of("Hardware 5\" pipe"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("19.99"));
        assertEquals(List.of("Streaming"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("1,200.00".replace(",", "")));
        assertEquals(List.of("Salary"), descriptions());
        transactionModel.searchByAmount(new BigDecimal("2.5"));
        assertEquals(List.of(), descriptions());
    }

    @Test
    public void amountSearchHidesCompletedTransactionsWhenAsked() throws Exception {
        Transaction plumbing = model.searchTransactionsByAmount(account, true, new BigDecimal("50")).get(0);
        model.executeStatements(List.of("update transactions set allocated = 1 where id = " + plumbing.id()));
        transactionModel.searchByAmount(new BigDecimal("50"));
        assertEquals(List.of("O'Brien Plumbing"), descriptions());
        transactionModel.setShowCompleted(false);
        assertEquals(List.of(), descriptions());
    }

    @Test
    public void dateFindsEachTransactionOnce() throws Exception {
        model.saveTransactions(account, List.of(new ParsedStatement.Line(
                new GregorianCalendar(2024, Calendar.JANUARY, 20), new GregorianCalendar(2024, Calendar.JANUARY, 20),
                new BigDecimal("-30.00"), new BigDecimal("2100.25"), "Same day")));
        transactionModel.searchByDate(LocalDate.of(2024, 1, 20));
        assertEquals(List.of("Same day"), descriptions());
    }

    @Test
    public void dateFindsTransactionDatesWithATime() throws Exception {
        // OFX2 transaction dates include the time of day.
        model.saveTransactions(account, List.of(new ParsedStatement.Line(
                new GregorianCalendar(2024, Calendar.JANUARY, 22),
                new GregorianCalendar(2024, Calendar.JANUARY, 21, 13, 45, 10),
                new BigDecimal("-30.00"), new BigDecimal("2100.25"), "Card purchase")));
        transactionModel.searchByDate(LocalDate.of(2024, 1, 21));
        assertEquals(List.of("Card purchase"), descriptions());
        transactionModel.searchByDate(LocalDate.of(2024, 1, 22));
        assertEquals(List.of("Card purchase"), descriptions());
        transactionModel.searchByDate(LocalDate.of(2024, 1, 10));
        assertEquals(List.of("O'Brien Plumbing"), descriptions());
    }

    @Test
    public void otherSearchBoxes() throws Exception {
        assertEquals(Set.of(account.id()), model.searchAccounts(SearchQuery.prefix("O'Bri")));
        Tag tag = model.createTag("Kid's \"stuff\"");
        assertEquals(Set.of(tag.id()), model.searchTags("name", SearchQuery.prefix("kid's \"st")));
    }
}
