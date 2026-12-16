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

package hoogenbj.countary.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Objects;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The Capitec transaction history CSV. The fixture is made up, in the layout of a download from December 2026.
 */
public class CapitecCsvStatementParserTest {
    private static final String HEADER = "Nr,Account,Posting Date,Transaction Date,Description,Original Description," +
            "Parent Category,Category,Money In,Money Out,Fee,Balance";

    @TempDir
    Path tempDir;

    private static ParsedStatement parseFixture() throws Exception {
        return new Capitec_CSVStatementParser().parse(Objects.requireNonNull(CapitecCsvStatementParserTest.class
                .getResource("CapitecBankTransactionHistory_csv.csv")).toURI());
    }

    private ParsedStatement parse(String... lines) throws Exception {
        Path file = tempDir.resolve("statement.csv");
        Files.write(file, List.of(lines), StandardCharsets.UTF_8);
        return new Capitec_CSVStatementParser().parse(file.toUri());
    }

    private static Calendar day(int year, int month, int day) {
        return GregorianCalendar.from(LocalDate.of(year, month, day).atStartOfDay(ZoneId.systemDefault()));
    }

    @Test
    public void parsesEveryTransaction() throws Exception {
        ParsedStatement statement = parseFixture();
        assertEquals("1234567890", statement.getAccountNumber());
        List<ParsedStatement.Line> lines = statement.getLines();
        assertEquals(List.of(new BigDecimal("-350.25"), new BigDecimal("-2.00"), new BigDecimal("12000.00"),
                        new BigDecimal("-2000.00"), new BigDecimal("12.34"), new BigDecimal("-507.50")),
                lines.stream().map(ParsedStatement.Line::getAmount).toList());
        assertEquals(new BigDecimal("14152.59"), lines.get(5).getBalance());
    }

    @Test
    public void amountsAgreeWithTheBalances() throws Exception {
        List<ParsedStatement.Line> lines = parseFixture().getLines();
        for (int i = 1; i < lines.size(); i++)
            assertEquals(lines.get(i - 1).getBalance().add(lines.get(i).getAmount()), lines.get(i).getBalance(),
                    "line " + (i + 1));
    }

    @Test
    public void datesIgnoreTheTimeOfDay() throws Exception {
        ParsedStatement.Line line = parseFixture().getLines().get(0);
        assertEquals(day(2026, 11, 3).getTime(), line.getPostedOn().getTime());
        assertEquals(day(2026, 11, 2).getTime(), line.getTransactionDate().getTime());
    }

    @Test
    public void descriptions() throws Exception {
        List<ParsedStatement.Line> lines = parseFixture().getLines();
        assertEquals("Groceries (Card 1234)", lines.get(0).getDescription());
        assertEquals("Salary, November", lines.get(2).getDescription()); // quoted, with a comma
        assertEquals("DEBIT ORDER INSURER", lines.get(5).getDescription()); // falls back to the original description
    }

    @Test
    public void feeIsAChargeWhateverItsSign() throws Exception {
        List<ParsedStatement.Line> lines = parse(HEADER,
                "1,1234567890,2026-11-03,2026-11-03 09:00,Payment Fee,,Fees,Fees,,,2.00,98.00",
                "2,1234567890,2026-11-04,2026-11-04 09:00,Payment Fee,,Fees,Fees,,,-2.00,96.00").getLines();
        assertEquals(new BigDecimal("-2.00"), lines.get(0).getAmount());
        assertEquals(new BigDecimal("-2.00"), lines.get(1).getAmount());
    }

    @Test
    public void columnsAreFoundByName() throws Exception {
        // A byte order mark, reordered columns and an extra column.
        ParsedStatement statement = parse("\uFEFFBalance,Nr,Account,Posting Date,Transaction Date,Description," +
                        "Original Description,Parent Category,Category,Money In,Money Out,Fee,Reference",
                "172780.58,1,1234567890,2026-11-19,2026-11-19 10:37,Transfer,Transfer,Transfer,Transfer,,-20000.00,,X1");
        ParsedStatement.Line line = statement.getLines().get(0);
        assertEquals(new BigDecimal("-20000.00"), line.getAmount());
        assertEquals(new BigDecimal("172780.58"), line.getBalance());
        assertEquals("1234567890", statement.getAccountNumber());
    }

    @Test
    public void otherFilesAreRejected() {
        StatementParseException e = assertThrows(StatementParseException.class, () -> parse(
                "Sequence Number,Account,Posting Date,Transaction Date,Statement Description,Long Description," +
                        "Parent Category,Sub-category,Debit Amount,Credit Amount,Balance",
                "1,1234567890,06/04/2023,06/04/2023,Payment,PAYMENT,Fees,Fees,255.00,,20217.50"));
        assertThat(e.getMessage(), containsString("Not a Capitec transaction history"));
        assertThat(e.getMessage(), containsString("Money In"));
    }

    @Test
    public void badValuesAreReportedWithTheirLine() {
        StatementParseException e = assertThrows(StatementParseException.class, () -> parse(HEADER,
                "1,1234567890,2026-11-19,2026-11-19 10:37,Transfer,Transfer,Transfer,Transfer,,-20000.00,,172780.58",
                "2,1234567890,2026-11-25,2026-11-25 17:00,Transfer,Transfer,Transfer,Transfer,,-2O000.00,,152780.58"));
        assertThat(e.getMessage(), containsString("at line 3 in field 10"));
        assertThat(e.getCause().getMessage(), containsString("-2O000.00"));
    }

    @Test
    public void transactionWithoutAmountIsRejected() {
        assertThrows(StatementParseException.class, () -> parse(HEADER,
                "1,1234567890,2026-11-19,2026-11-19 10:37,Transfer,Transfer,Transfer,Transfer,,,,172780.58"));
    }

    @Test
    public void isOfferedForImport() {
        assertEquals(Capitec_CSVStatementParser.class, StatementParsers.CAPITECCSV.parser());
        assertEquals("*.csv", StatementParsers.CAPITECCSV.fileExt());
    }
}
