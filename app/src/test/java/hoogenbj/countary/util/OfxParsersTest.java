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
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;

/**
 * OFX 1 and OFX 2 files that are valid, or at least common, but which the parsers used to reject or misread.
 */
public class OfxParsersTest {
    @TempDir
    Path tempDir;

    private static final String OFX1_HEADER = """
            OFXHEADER:100
            DATA:OFXSGML
            VERSION:102
            SECURITY:NONE
            ENCODING:USASCII
            CHARSET:1252
            COMPRESSION:NONE
            OLDFILEUID:NONE
            NEWFILEUID:NONE

            """;

    private static String ofx1(String transactions) {
        return OFX1_HEADER + """
                <OFX>
                <BANKMSGSRSV1>
                <STMTTRNRS>
                <STMTRS>
                <CURDEF>ZAR
                <BANKACCTFROM>
                <BANKID>Bank
                <ACCTID>1234567890
                <ACCTTYPE>SAVINGS
                </BANKACCTFROM>
                <BANKTRANLIST>
                <DTSTART>20240101
                <DTEND>20240131
                """ + transactions + """
                </BANKTRANLIST>
                <LEDGERBAL>
                <BALAMT>1000.00
                <DTASOF>20240131
                </LEDGERBAL>
                </STMTRS>
                </STMTTRNRS>
                </BANKMSGSRSV1>
                </OFX>
                """;
    }

    private static String transaction(String date, String amount, String fitid, String extra) {
        return "<STMTTRN>\n<TRNTYPE>DEBIT\n<DTPOSTED>" + date + "\n<TRNAMT>" + amount + "\n<FITID>" + fitid + "\n"
                + extra + "</STMTTRN>\n";
    }

    private ParsedStatement parseOfx1(String text, Charset charset) throws Exception {
        Path file = Files.write(tempDir.resolve("statement.ofx"), text.getBytes(charset));
        return new OFXStatementParser().parse(file.toUri());
    }

    private ParsedStatement parseOfx1(byte[] bytes) throws Exception {
        Path file = Files.write(tempDir.resolve("statement.ofx"), bytes);
        return new OFXStatementParser().parse(file.toUri());
    }

    private static List<String> descriptions(ParsedStatement statement) {
        return statement.getLines().stream().map(ParsedStatement.Line::getDescription).toList();
    }

    // Item 35

    @Test
    public void ofx1EmptyOrHeaderOnlyFileIsReported() {
        assertThrows(StatementParseException.class, () -> parseOfx1(new byte[0]));
        StatementParseException e = assertThrows(StatementParseException.class,
                () -> parseOfx1(OFX1_HEADER, StandardCharsets.US_ASCII));
        assertThat(e.getMessage(), containsString("No OFX content"));
    }

    @Test
    public void ofx1WithoutTransactionListIsReported() {
        StatementParseException e = assertThrows(StatementParseException.class,
                () -> parseOfx1(OFX1_HEADER + "<OFX>\n</OFX>\n", StandardCharsets.US_ASCII));
        assertThat(e.getMessage(), containsString("no BANKACCTFROM"));
    }

    // Item 19

    @Test
    public void ofx1Windows1252() throws Exception {
        ParsedStatement statement = parseOfx1(ofx1(transaction("20240110", "-50.00", "1", "<MEMO>Café Crème\n")),
                Charset.forName("windows-1252"));
        assertEquals(List.of("Café Crème"), descriptions(statement));
    }

    @Test
    public void ofx1Utf8WithByteOrderMark() throws Exception {
        byte[] text = ofx1(transaction("20240110", "-50.00", "1", "<MEMO>Café Crème\n")).getBytes(StandardCharsets.UTF_8);
        byte[] bytes = new byte[text.length + 3];
        bytes[0] = (byte) 0xEF;
        bytes[1] = (byte) 0xBB;
        bytes[2] = (byte) 0xBF;
        System.arraycopy(text, 0, bytes, 3, text.length);
        assertEquals(List.of("Café Crème"), descriptions(parseOfx1(bytes)));
        assertEquals("1234567890", parseOfx1(bytes).getAccountNumber());
    }

    // Item 21

    @Test
    public void ofx1EmptyAndMissingMemos() throws Exception {
        ParsedStatement statement = parseOfx1(ofx1(
                transaction("20240110", "-50.00", "1", "<MEMO>\n")
                        + transaction("20240111", "-20.00", "2", "<NAME>Corner Shop\n")
                        + transaction("20240112", "-10.00", "3", "<MEMO></MEMO>\n<NAME>Kiosk\n")
                        + transaction("20240113", "-5.00", "4", "")), StandardCharsets.US_ASCII);
        assertEquals(List.of("", "Corner Shop", "Kiosk", ""), descriptions(statement));
        assertEquals(List.of("1", "2", "3", "4"),
                statement.getLines().stream().map(ParsedStatement.Line::getBankTransactionId).toList());
    }

    @Test
    public void ofx1ClosingTagsOnElementsAreNotPartOfTheValue() throws Exception {
        ParsedStatement statement = parseOfx1(ofx1("<STMTTRN><TRNTYPE>DEBIT</TRNTYPE><DTPOSTED>20240110</DTPOSTED>" +
                "<TRNAMT>-50.00</TRNAMT><FITID>1</FITID><MEMO>Coffee shop</MEMO></STMTTRN>\n"), StandardCharsets.US_ASCII);
        ParsedStatement.Line line = statement.getLines().get(0);
        assertEquals("Coffee shop", line.getDescription());
        assertEquals(new BigDecimal("-50.00"), line.getAmount());
        assertEquals("1", line.getBankTransactionId());
    }

    @Test
    public void ofx1AllOnOneLine() throws Exception {
        String oneLine = ofx1(transaction("20240110", "-50.00", "1", "<MEMO>Coffee\n")
                + transaction("20240115", "+20.00", "2", "<MEMO>Refund\n")).replace("\n", "");
        ParsedStatement statement = parseOfx1(oneLine.replace("NEWFILEUID:NONE", "NEWFILEUID:NONE\n"),
                StandardCharsets.US_ASCII);
        assertEquals(List.of("Coffee", "Refund"), descriptions(statement));
        assertEquals(new BigDecimal("20.00"), statement.getLines().get(1).getAmount());
        assertEquals(new BigDecimal("1000.00"), statement.getLines().get(1).getBalance());
        assertEquals(new BigDecimal("980.00"), statement.getLines().get(0).getBalance());
    }

    // OFX 2

    private static String ofx2Fixture() throws Exception {
        return Files.readString(Path.of(Objects.requireNonNull(
                OfxParsersTest.class.getResource("CapitecBankTransactionHistory_OFX2.ofx")).toURI()), StandardCharsets.UTF_8);
    }

    private ParsedStatement parseOfx2(String text) throws Exception {
        Path file = Files.writeString(tempDir.resolve("statement.ofx"), text, StandardCharsets.UTF_8);
        return new OFX2StatementParser().parse(file.toUri());
    }

    private static Map<String, BigDecimal> balancesByFitid(ParsedStatement statement) {
        Map<String, BigDecimal> balances = new HashMap<>();
        statement.getLines().forEach(line -> balances.put(line.getBankTransactionId(), line.getBalance()));
        return balances;
    }

    // Item 34

    @Test
    public void ofx2WithoutProcessingInstruction() throws Exception {
        String ofx = ofx2Fixture().replaceFirst("<\\?OFX [^>]*\\?>", "");
        assertEquals(parseOfx2(ofx2Fixture()).getLines().size(), parseOfx2(ofx).getLines().size());
    }

    @Test
    public void ofx2HeaderValuesCanBeAnything() throws Exception {
        String ofx = ofx2Fixture().replaceFirst("<\\?OFX [^>]*\\?>", "<?OFX OFXHEADER=\"200\" VERSION=\"220\" " +
                "SECURITY=\"NONE\" OLDFILEUID=\"NONE\" NEWFILEUID=\"a1b2c3d4-0001\"?>");
        assertFalse(parseOfx2(ofx).getLines().isEmpty());
    }

    @Test
    public void ofx2Version1IsReported() {
        StatementParseException e = assertThrows(StatementParseException.class, () -> parseOfx2(
                ofx2Fixture().replaceFirst("VERSION=\"200\"", "VERSION=\"102\"")));
        assertThat(e.getMessage(), containsString("OFX 1"));
    }

    @Test
    public void ofx2WithoutLedgerBalanceIsReported() {
        StatementParseException e = assertThrows(StatementParseException.class, () -> parseOfx2(
                ofx2Fixture().replaceAll("(?s)<LEDGERBAL>.*?</LEDGERBAL>", "")));
        assertThat(e.getMessage(), containsString("LEDGERBAL"));
    }

    // Item 1's note: OFX 2 assumed oldest first

    @Test
    public void ofx2BalancesWhateverTheOrder() throws Exception {
        String ofx = ofx2Fixture();
        Matcher matcher = Pattern.compile("(?s)\\s*<STMTTRN>.*?</STMTTRN>").matcher(ofx);
        List<String> blocks = new ArrayList<>();
        while (matcher.find())
            blocks.add(matcher.group());
        assertTrue(blocks.size() > 2);
        List<String> reversed = new ArrayList<>(blocks);
        Collections.reverse(reversed);
        String newestFirst = ofx.replace(String.join("", blocks), String.join("", reversed));
        assertNotEquals(ofx, newestFirst);
        assertEquals(balancesByFitid(parseOfx2(ofx)), balancesByFitid(parseOfx2(newestFirst)));
    }

    @Test
    public void ofx2MemoIsOptional() throws Exception {
        String ofx = ofx2Fixture().replaceFirst("<MEMO>Transfer</MEMO>", "<NAME>Main account</NAME>");
        assertTrue(descriptions(parseOfx2(ofx)).contains("Main account"));
    }

    @Test
    public void ofxAmounts() {
        assertEquals(new BigDecimal("15000.00"), OfxValues.amount("+15000.00"));
        assertEquals(new BigDecimal("-63.97"), OfxValues.amount(" -63,97 "));
        assertThrows(IllegalArgumentException.class, () -> OfxValues.amount("12abc"));
    }
}
