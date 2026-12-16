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
import hoogenbj.countary.util.Capitec_CSVStatementParser;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Duplicate detection against a real (temporary) SQLite database.
 */
public class DuplicateDetectionTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;
    private Account first;
    private Account second;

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
        first = model.createAccount(new Account(null, "First", "111", "1", "Bank", ""));
        second = model.createAccount(new Account(null, "Second", "222", "2", "Bank", ""));
    }

    private static ParsedStatement.Line line() {
        Calendar postedOn = new GregorianCalendar(2024, Calendar.JANUARY, 10);
        return new ParsedStatement.Line(postedOn, null, new BigDecimal("-50.00"), new BigDecimal("950.00"), "Coffee");
    }

    @Test
    public void matchesOnlyWithinTheSameAccount() throws Exception {
        ParsedStatement.Line line = line();
        model.saveTransactions(first, List.of(line));
        assertEquals(Set.of(line.duplicateKey()), model.getMatchingTransactionHashes(first, Set.of(line.duplicateKey())));
        assertEquals(Set.of(), model.getMatchingTransactionHashes(second, Set.of(line.duplicateKey())));
    }

    @Test
    public void recognisesTransactionsStoredWithTheOldHash() throws Exception {
        ParsedStatement.Line line = line();
        long legacyHash = line.hashCode();
        // Transactions imported before duplicateKey() was introduced were stored with hashCode().
        model.executeStatements(List.of(String.format(
                "insert into transactions(accountId, posting_date, amount, balance, description, hash) " +
                        "values (%d, 0, -50.00, 950.00, 'Coffee', %d)", first.id(), legacyHash)));
        assertEquals(Set.of(legacyHash),
                model.getMatchingTransactionHashes(first, Set.of(line.duplicateKey(), legacyHash)));
        assertEquals(Set.of(), model.getMatchingTransactionHashes(second, Set.of(line.duplicateKey(), legacyHash)));
    }

    /**
     * The lines an import would save: the same filter as TransactionController.onLoadStatement.
     */
    private List<ParsedStatement.Line> notYetImported(Account account, ParsedStatement statement) throws Exception {
        Set<Long> hashes = new HashSet<>();
        statement.getLines().forEach(line -> {
            hashes.add(line.duplicateKey());
            hashes.add((long) line.hashCode());
        });
        Set<Long> matching = model.getMatchingTransactionHashes(account, hashes);
        return statement.getLines().stream()
                .filter(line -> !matching.contains(line.duplicateKey()) && !matching.contains((long) line.hashCode()))
                .toList();
    }

    @Test
    public void capitecCsvOverlappingDownloadImportsOnlyNewTransactions() throws Exception {
        Path statement = Path.of(Objects.requireNonNull(
                Capitec_CSVStatementParser.class.getResource("CapitecBankTransactionHistory_csv.csv")).toURI());
        Capitec_CSVStatementParser parser = new Capitec_CSVStatementParser();
        ParsedStatement firstDownload = parser.parse(statement.toUri());
        assertEquals(6, notYetImported(first, firstDownload).size());
        model.saveTransactions(first, notYetImported(first, firstDownload));

        // The same file again: nothing to import.
        assertTrue(notYetImported(first, parser.parse(statement.toUri())).isEmpty());

        // A later download overlapping the first: its last three transactions and one new one.
        List<String> rows = Files.readAllLines(statement).stream().filter(row -> !row.isBlank()).toList();
        List<String> later = new ArrayList<>(List.of(rows.get(0)));
        later.addAll(rows.subList(rows.size() - 3, rows.size()));
        later.add("7,1234567890,2026-12-05,2026-12-05 12:00,Groceries (Card 1234),SPAR ROODEPOORT,Food,Groceries," +
                ",-100.00,,14052.59");
        Path laterFile = Files.write(tempDir.resolve("later.csv"), later, StandardCharsets.UTF_8);
        List<ParsedStatement.Line> toImport = notYetImported(first, parser.parse(laterFile.toUri()));
        assertEquals(List.of(new BigDecimal("14052.59")), toImport.stream().map(ParsedStatement.Line::getBalance).toList());
    }

    @Test
    public void emptyHashesMatchNothing() throws Exception {
        assertEquals(Set.of(), model.getMatchingTransactionHashes(first, Set.of()));
    }
}
