/*
 * Copyright (c) 2022. Johan Hoogenboezem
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

import java.math.BigDecimal;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static hoogenbj.countary.util.ParseUtils.stripQuotesAndWhiteSpace;
import static org.junit.jupiter.api.Assertions.*;

public class StatementParserTest {

    @Test
    public void parseCapitecCsvTest() throws Exception {
        ParsedStatement parsedStatement = new Capitec_CSVStatementParser()
                .parse(this.getClass().getResource("CapitecBankTransactionHistory_123-123.csv").toURI());
        assertEquals("1234567890", parsedStatement.getAccountNumber());
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        Calendar expectedDate = GregorianCalendar.from(dateFormat.parse("18/04/2023", LocalDate::from)
                .atStartOfDay(ZoneId.systemDefault()));
        int checked = 0;
        assertEquals(32, parsedStatement.getLines().size());
        for (ParsedStatement.Line line :
                parsedStatement.getLines()) {
            if (expectedDate.getTime().equals(line.getPostedOn().getTime())) {
                assertEquals("Total Johannesburg (Card 1234)", line.getDescription());
                assertEquals(GregorianCalendar.from(dateFormat.parse("14/04/2023", LocalDate::from)
                        .atStartOfDay(ZoneId.systemDefault())).getTime(), line.getTransactionDate().getTime());
                assertEquals(new BigDecimal("-65.90"), line.getAmount());
                assertEquals(new BigDecimal("17144.59"), line.getBalance());
                checked++;
            }
        }
        assertEquals(1, checked);
    }

    @Test
    public void parseCapitecCsvSortOrderTest() throws Exception {
        ParsedStatement parsedStatement = new Capitec_CSVStatementParser()
                .parse(this.getClass().getResource("CapitecBankTransactionHistory_123-123.csv").toURI());
        List<ParsedStatement.Line> lines = parsedStatement.getLines();
        lines.sort(Comparator.comparing(item -> item.getPostedOn().getTime()));
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        Calendar expectedDate = GregorianCalendar.from(dateFormat.parse("01/05/2023", LocalDate::from)
                .atStartOfDay(ZoneId.systemDefault()));
        System.out.println(lines.get(27).getPostedOn().getTime());
        assertEquals(expectedDate.getTime(), lines.get(27).getPostedOn().getTime());
        assertEquals(expectedDate.getTime(), lines.get(28).getPostedOn().getTime());
        assertEquals(expectedDate.getTime(), lines.get(29).getPostedOn().getTime());
        assertEquals(expectedDate.getTime(), lines.get(30).getPostedOn().getTime());
    }

    @Test
    public void testHash() throws Exception {
        String[] fields = List.of("3", "1234567890", "08/04/2023", "05/04/2023", "Cx Roodepoort (Card 1234)",
                        "Cx Roodepoort         Roodepoort   ZA", "Food", "Groceries", "63.97", "", "20151.53")
                .toArray(new String[0]);
        ParsedStatement.Line line1 = parseLine(fields);
        Thread.sleep(2000);
        ParsedStatement.Line line2 = parseLine(fields);
        System.out.println(line2.hashCode());
        assertEquals(line2.hashCode(), line1.hashCode());
    }

    private static ParsedStatement.Line sampleLine(String amount, String balance) {
        // Built the way the parsers build lines: dates at the start of the day in the default time zone.
        Calendar postedOn = GregorianCalendar.from(LocalDate.of(2024, 3, 8).atStartOfDay(ZoneId.systemDefault()));
        Calendar transactionDate = GregorianCalendar.from(LocalDate.of(2024, 3, 5).atStartOfDay(ZoneId.systemDefault()));
        return new ParsedStatement.Line(postedOn, transactionDate, new BigDecimal(amount), new BigDecimal(balance),
                "Groceries (Card 1234)");
    }

    @Test
    public void duplicateKeyIgnoresTimeZoneAndLocaleTest() {
        TimeZone defaultZone = TimeZone.getDefault();
        Locale defaultLocale = Locale.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Africa/Johannesburg"));
            Locale.setDefault(Locale.forLanguageTag("en-ZA"));
            ParsedStatement.Line inSouthAfrica = sampleLine("-63.97", "20151.53");
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
            Locale.setDefault(Locale.US);
            ParsedStatement.Line inNewYork = sampleLine("-63.97", "20151.53");
            assertEquals(inSouthAfrica.duplicateKey(), inNewYork.duplicateKey());
        } finally {
            TimeZone.setDefault(defaultZone);
            Locale.setDefault(defaultLocale);
        }
    }

    @Test
    public void duplicateKeyIgnoresTrailingZerosTest() {
        assertEquals(sampleLine("-100.00", "500.00").duplicateKey(), sampleLine("-100.0", "500").duplicateKey());
    }

    @Test
    public void duplicateKeyDistinguishesSameAmountOnSameDayTest() {
        // Two identical purchases on the same day differ only in the balance after each.
        assertNotEquals(sampleLine("-63.97", "20151.53").duplicateKey(), sampleLine("-63.97", "20087.56").duplicateKey());
    }

    private static hoogenbj.countary.util.ofx2.TransactionLine ofx2Line(String fitid, String balance) {
        hoogenbj.countary.util.ofx2.TransactionLine line = new hoogenbj.countary.util.ofx2.TransactionLine();
        ParsedStatement.Line sample = sampleLine("-63.97", balance);
        line.setPostedOn(sample.getPostedOn());
        line.setTransactionDate(sample.getTransactionDate());
        line.setAmount(sample.getAmount());
        line.setBalance(sample.getBalance());
        line.setDescription(sample.getDescription());
        line.setFitid(fitid);
        return line;
    }

    @Test
    public void ofx2DuplicateKeyUsesFitidTest() {
        // Same FITID: the same transaction, even if the computed balance differs between statements.
        assertEquals(ofx2Line("89359135403", "20151.53").duplicateKey(), ofx2Line("89359135403", "999.99").duplicateKey());
        // Different FITID: different transactions, even with identical content.
        assertNotEquals(ofx2Line("89359135403", "20151.53").duplicateKey(), ofx2Line("89390997034", "20151.53").duplicateKey());
        // No FITID: falls back to the content-based key.
        assertEquals(sampleLine("-63.97", "20151.53").duplicateKey(), ofx2Line(null, "20151.53").duplicateKey());
    }

    @Test
    public void ofx2StatementLinesHaveFitidKeysTest() throws Exception {
        ParsedStatement parsedStatement = new OFX2StatementParser().parse(Objects.requireNonNull(this.getClass()
                .getResource("CapitecBankTransactionHistory_OFX2.ofx")).toURI());
        Set<Long> keys = new HashSet<>();
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            hoogenbj.countary.util.ofx2.TransactionLine ofx2 = (hoogenbj.countary.util.ofx2.TransactionLine) line;
            assertNotNull(ofx2.getFitid());
            assertEquals(ofx2Line(ofx2.getFitid(), "0").duplicateKey(), line.duplicateKey());
            keys.add(line.duplicateKey());
        }
        assertEquals(parsedStatement.getLines().size(), keys.size());
    }

    private static long fitidKey(String fitid) {
        ParsedStatement.Line line = new ParsedStatement.Line();
        line.setBankTransactionId(fitid);
        return line.duplicateKey();
    }

    private void assertOfx1LinesUseFitid(String resource, int expectedLines) throws Exception {
        ParsedStatement parsedStatement = new OFXStatementParser().parse(Objects.requireNonNull(this.getClass()
                .getResource(resource)).toURI());
        assertEquals(expectedLines, parsedStatement.getLines().size());
        Set<Long> keys = new HashSet<>();
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            assertNotNull(line.getBankTransactionId());
            assertEquals(fitidKey(line.getBankTransactionId()), line.duplicateKey());
            // The old hash stays content-based, so OFX1 transactions imported before are still recognised.
            assertEquals(Objects.hash(line.getPostedOn(), line.getDescription(), line.getAmount(),
                    line.getTransactionDate(), line.getBalance()), line.hashCode());
            keys.add(line.duplicateKey());
        }
        assertEquals(expectedLines, keys.size());
    }

    @Test
    public void ofx1CapitecLinesUseFitidTest() throws Exception {
        assertOfx1LinesUseFitid("CapitecBankTransactionHistory_OFX1.ofx", 36);
    }

    @Test
    public void ofx1RmbLinesUseFitidTest() throws Exception {
        assertOfx1LinesUseFitid("rmbpb_account.ofx", 35);
    }

    @Test
    public void ofx1AndOfx2ShareFitidKeysTest() {
        // The same FITID gives the same key whichever OFX version the statement was downloaded in.
        assertEquals(fitidKey("89359135403"), ofx2Line("89359135403", "1.00").duplicateKey());
    }

    private static ParsedStatement.Line parseLine(String[] fields) {
        final int[] fieldCount = {0};
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        ParsedStatement.Line line = new ParsedStatement.Line();
        fieldCount[0] += 2;
        fieldCount[0] += 1;
        Calendar postingDate = GregorianCalendar.from(dateFormat.parse(fields[2], LocalDate::from)
                .atStartOfDay(ZoneId.systemDefault()));
        fieldCount[0] += 1;
        Calendar transactionDate = GregorianCalendar.from(dateFormat.parse(fields[3], LocalDate::from)
                .atStartOfDay(ZoneId.systemDefault()));
        fieldCount[0] += 1;
        String description = fields[4];
        fieldCount[0] += 4;
        BigDecimal debitAmount = ParseUtils.parseBigDecimal(stripQuotesAndWhiteSpace(fields[8]));
        fieldCount[0] += 1;
        BigDecimal creditAmount = ParseUtils.parseBigDecimal(stripQuotesAndWhiteSpace(fields[9]));
        BigDecimal amount;
        if (debitAmount != null)
            amount = debitAmount.negate();
        else
            amount = creditAmount;
        fieldCount[0] += 1;
        BigDecimal balance = ParseUtils.parseBigDecimal(stripQuotesAndWhiteSpace(fields[10]));
        line.setPostedOn(postingDate);
        line.setTransactionDate(transactionDate);
        line.setDescription(description);
        line.setBalance(balance);
        line.setAmount(amount);
        return line;
    }

    @Test
    public void parseRMBPBTest() throws Exception {
        ParsedStatement parsedStatement = new RMBPB_CSVStatementParser()
                .parse(this.getClass().getResource("rmbpb_account.csv").toURI());
        assertEquals("Joe Soap", parsedStatement.getAccountHolder());
        assertEquals("123412341234", parsedStatement.getAccountNumber());
        assertEquals(17, parsedStatement.getLines().size());
        DateFormat dateFormat = new SimpleDateFormat("yyyy/MM/dd");
        DateFormat txDateFormat = new SimpleDateFormat("dd MMM yyyy");
        int checked = 0;
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            if (dateFormat.parse("2021/12/11").equals(line.getPostedOn().getTime())) {
                assertEquals("Pharmacy 470720*1112  08 DEC", line.getDescription());
                assertEquals(txDateFormat.parse("08 DEC 2021"), line.getTransactionDate().getTime());
                assertEquals(new BigDecimal("-534.63"), line.getAmount());
                assertEquals(new BigDecimal("8081.49"), line.getBalance());
                checked++;
            }
        }
        assertEquals(1, checked);
    }

    @Test
    public void parseBankZeroTest() throws Exception {
        ParsedStatement parsedStatement = new BankZeroStatementParser().parse(this.getClass()
                .getResource("bankzero_account.csv").toURI());
        DateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            if (dateFormat.parse("04/12/2021 11:55").equals(line.getPostedOn().getTime())) {
                assertEquals("Pay in,Capitec bank limited,CAPITEC  JANE", line.getDescription());
                assertEquals(new BigDecimal("600.00"), line.getAmount());
                assertEquals(new BigDecimal("1536.00"), line.getBalance());
            } else if (dateFormat.parse("27/12/2021 11:44").equals(line.getPostedOn().getTime())) {
                assertEquals("Card purchase,Exclusive Books Sandton,Sandton Dip Transaction",
                        line.getDescription());
                assertEquals(new BigDecimal("-206.00"), line.getAmount());
                assertEquals(ParseUtils.parseBigDecimal("1,330.00"), line.getBalance());
            } else if (dateFormat.parse("31/12/2021 18:38").equals(line.getPostedOn().getTime())) {
                assertEquals("Card purchase,Loot Online,Johannesburg Online Transaction",
                        line.getDescription());
                assertEquals(ParseUtils.parseBigDecimal("-1,189.00"), line.getAmount());
                assertEquals(new BigDecimal("141.00"), line.getBalance());
            } else {
                fail("Should not get here");
            }
        }
    }

    @Test
    public void parseBankZeroHistoryTest() throws Exception {
        ParsedStatement parsedStatement = new BankZeroStatementHistoryParser().parse(this.getClass()
                .getResource("bankzero_account_history.csv").toURI());
        DateFormat dateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm");
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            System.out.println(line);
            if (dateFormat.parse("09/10/2023 18:17").equals(line.getPostedOn().getTime())) {
                assertEquals("Payment In,Firstrand bank,SINGLE FACILITY", line.getDescription());
                assertEquals(new BigDecimal("1848.55"), line.getAmount());
                assertEquals(new BigDecimal("6054.97"), line.getBalance());
            } else if (dateFormat.parse("01/10/2023 14:03").equals(line.getPostedOn().getTime())) {
                assertEquals("Card Purchase,Apple.com/bill, Ireland,44.99 ZAR (@ rate R1.00), Online transaction",
                        line.getDescription());
                assertEquals(new BigDecimal("-44.99"), line.getAmount());
                assertEquals(ParseUtils.parseBigDecimal("3108.42"), line.getBalance());
            } else if (dateFormat.parse("01/10/2023 03:51").equals(line.getPostedOn().getTime())) {
                assertEquals("Card Purchase,Netflix.com, Netherlands,159.00 ZAR (@ rate R1.00), Online transaction",
                        line.getDescription());
                assertEquals(ParseUtils.parseBigDecimal("-159.00"), line.getAmount());
                assertEquals(new BigDecimal("3153.41"), line.getBalance());
            } else {
                fail("Should not get here");
            }
        }
    }

    @Test
    public void testParseBigDecimal() throws Exception {
        assertEquals(new BigDecimal("1536.00"), ParseUtils.parseBigDecimal("1,536.00"));
    }

    @Test
    public void parseRMBPB_OFXTest() throws Exception {
        ParsedStatement parsedStatement = new OFXStatementParser().parse(this.getClass()
                .getResource("rmbpb_account.ofx").toURI());
        assertEquals("62012345678", parsedStatement.getAccountNumber());
        assertEquals(35, parsedStatement.getLines().size());
        DateFormat dateFormat = new SimpleDateFormat("yyyy/MM/dd");
        DateFormat txDateFormat = new SimpleDateFormat("dd MMM yyyy");
        int checked = 0;
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            if (dateFormat.parse("2022/11/03").getTime() == line.getPostedOn().getTime().getTime()) {
                assertEquals("TOTAL FAERIEGLEN 470720*5678  01 NOV", line.getDescription());
                assertEquals(txDateFormat.parse("01 NOV 2022"), line.getTransactionDate().getTime());
                assertEquals(new BigDecimal("-532.60"), line.getAmount());
                assertEquals(new BigDecimal("70216.72"), line.getBalance());
                checked++;
            }
        }
        assertEquals(1, checked);
    }

    @Test
    public void parseOFX2Test() throws Exception {
        ParsedStatement parsedStatement = new OFX2StatementParser().parse(Objects.requireNonNull(this.getClass()
                .getResource("CapitecBankTransactionHistory_OFX2.ofx")).toURI());
        assertEquals("1234567890", parsedStatement.getAccountNumber());
        assertEquals(4, parsedStatement.getLines().size());
        assertEquals("Transfer Engeland 2024",
                parsedStatement.getLines().get(0).getDescription());
        assertEquals(new BigDecimal("67576.34"),
                parsedStatement.getLines().get(parsedStatement.getLines().size()-1).getBalance());
    }

    @Test
    public void parseOFX1Test() throws Exception {
        ParsedStatement parsedStatement = new OFXStatementParser().parse(this.getClass()
                .getResource("CapitecBankTransactionHistory_OFX1.ofx").toURI());
        assertEquals("1234567890", parsedStatement.getAccountNumber());
        assertEquals(36, parsedStatement.getLines().size());
        DateFormat dateFormat = new SimpleDateFormat("yyyyMMdd");
        int checked = 0;
        for (ParsedStatement.Line line : parsedStatement.getLines()) {
            if (dateFormat.parse("20230401").getTime() == line.getPostedOn().getTime().getTime()) {
                assertEquals("Superspar Johannesburg (Card 1234)", line.getDescription());
                assertEquals(new BigDecimal("-112.88"), line.getAmount());
                // Capitec lists the oldest transaction first, so the balance is the ledger balance less the
                // amounts of all later transactions.
                assertEquals(new BigDecimal("21958.26"), line.getBalance());
                checked++;
            }
        }
        assertEquals(1, checked);
        // The most recent (last) transaction carries the ledger balance.
        List<ParsedStatement.Line> lines = parsedStatement.getLines();
        assertEquals(new BigDecimal("19497.55"), lines.get(lines.size() - 1).getBalance());
    }

    private static OFXStatementParser.OFXTransaction ofxTransaction(String postedOn, String amount) throws Exception {
        OFXStatementParser.OFXTransaction transaction = new OFXStatementParser.OFXTransaction();
        transaction.postingDate = Calendar.getInstance();
        transaction.postingDate.setTime(new SimpleDateFormat("yyyyMMdd").parse(postedOn));
        transaction.amount = new BigDecimal(amount);
        transaction.description = "test";
        return transaction;
    }

    private static List<String> balances(List<OFXStatementParser.OFXTransaction> transactions) {
        return transactions.stream().map(t -> t.balance.toPlainString()).toList();
    }

    @Test
    public void ofxBalancesOldestFirstTest() throws Exception {
        List<OFXStatementParser.OFXTransaction> transactions = List.of(
                ofxTransaction("20240101", "-200.00"),
                ofxTransaction("20240105", "-100.00"),
                ofxTransaction("20240110", "-300.00"),
                ofxTransaction("20240110", "50.00"),
                ofxTransaction("20240115", "-25.50"));
        OFXStatementParser.assignBalances(transactions, new BigDecimal("1000.00"));
        assertEquals(List.of("1375.50", "1275.50", "975.50", "1025.50", "1000.00"), balances(transactions));
    }

    @Test
    public void ofxBalancesNewestFirstTest() throws Exception {
        List<OFXStatementParser.OFXTransaction> transactions = List.of(
                ofxTransaction("20240115", "-25.50"),
                ofxTransaction("20240110", "50.00"),
                ofxTransaction("20240110", "-300.00"),
                ofxTransaction("20240105", "-100.00"),
                ofxTransaction("20240101", "-200.00"));
        OFXStatementParser.assignBalances(transactions, new BigDecimal("1000.00"));
        assertEquals(List.of("1000.00", "1025.50", "975.50", "1275.50", "1375.50"), balances(transactions));
    }

    @Test
    public void ofxBalancesSingleTransactionTest() throws Exception {
        List<OFXStatementParser.OFXTransaction> transactions = List.of(ofxTransaction("20240115", "-25.50"));
        OFXStatementParser.assignBalances(transactions, new BigDecimal("1000.00"));
        assertEquals(List.of("1000.00"), balances(transactions));
    }

    @Test
    public void detectDuplicatesTest() throws Exception {
        String linea1 = "Netflix.com, Netherlands";
        String linea2 = "159.00 ZAR (@ rate R1.00), Online transaction";
        String lineb1 = "Netflix com Netherlands";
        String lineb2 = "159 00 ZAR  rate R1 00  Online transaction";
        linea2 = strip(linea2);
        linea2 = collapseSpaces(linea2);
        lineb2 = collapseSpaces(lineb2);
        System.out.println(linea2);
        System.out.println(lineb2);
        assertEquals(linea2, lineb2);
        linea1 = strip(linea1);
        linea2 = collapseSpaces(linea1);
        lineb2 = collapseSpaces(lineb1);
        System.out.println(linea2);
        System.out.println(lineb2);
        assertEquals(linea2, lineb2);
    }

    private String strip(String fromThis) {
        char[] chars = new char[fromThis.length()];
        fromThis.getChars(0, fromThis.length(), chars, 0);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < chars.length; i++) {
            switch (chars[i]) {
                case ' ':
                    if (i < chars.length - 1 && chars[i + 1] == ' ') {
                        builder.append(' ');
                        i++;
                    } else builder.append(' ');
                    break;
                case '.': builder.append(' ');
                    break;
                case '(':
                case ')':
                case '@':
                case ',':
                    break;
                default:
                    builder.append(chars[i]);
            }
        }
        return builder.toString();
    }

    private String collapseSpaces(String fromThis) {
        char[] chars = new char[fromThis.length()];
        fromThis.getChars(0, fromThis.length(), chars, 0);
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] == ' ') {
                if (i < chars.length - 1 && chars[i + 1] == ' ') {
                    builder.append(' ');
                    i++;
                } else builder.append(' ');
            } else builder.append(chars[i]);
        }
        return builder.toString();
    }

}
