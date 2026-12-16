/*
 * Copyright (c) 2023-2026. Johan Hoogenboezem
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

import hoogenbj.countary.util.ofx.ComplexTag;
import hoogenbj.countary.util.ofx.Sgml;
import hoogenbj.countary.util.ofx.Tag;
import org.apache.commons.text.StringEscapeUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses OFX 1 (SGML) statements: a header of {@code KEY:VALUE} lines, then the {@code <OFX>} body.
 */
public class OFXStatementParser implements StatementParser {
    // Probably specific to RMBPB
    private static final Pattern txDatePattern = Pattern.compile("(\\d{2} (JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC))$");
    public static final String BANKTRANLIST = "BANKTRANLIST";
    public static final String BANKACCTFROM = "BANKACCTFROM";
    public static final String LEDGERBAL = "LEDGERBAL";
    public static final String STMTTRN = "STMTTRN";
    public static final String BALAMT = "BALAMT";
    public static final String ACCTID = "ACCTID";

    @Override
    public ParsedStatement parse(URI uri) throws IOException, StatementParseException {
        String path = Path.of(uri).toString();
        byte[] bytes = Files.readAllBytes(Path.of(uri));
        if (StatementText.startsWithBom(bytes))
            bytes = Arrays.copyOfRange(bytes, 3, bytes.length);
        int bodyStart = indexOf(bytes, (byte) '<');
        if (bodyStart < 0)
            throw new StatementParseException("No OFX content (is the file empty?)", path);
        Map<String, String> headers = headers(new String(bytes, 0, bodyStart, StandardCharsets.ISO_8859_1));
        String body = StatementText.decode(Arrays.copyOfRange(bytes, bodyStart, bytes.length), declaredCharset(headers));
        ComplexTag root = Sgml.parse(body);

        ComplexTag accountFrom = required(root, BANKACCTFROM, path);
        ComplexTag transactionList = required(root, BANKTRANLIST, path);
        ComplexTag ledger = required(root, LEDGERBAL, path);

        ParsedStatement parsedStatement = new ParsedStatement();
        String accountNumber = Sgml.values(accountFrom).getOrDefault(ACCTID, "").trim();
        if (accountNumber.isEmpty())
            throw new StatementParseException(String.format("No account number in %s/%s", BANKACCTFROM, ACCTID), path);
        parsedStatement.setAccountNumber(accountNumber);
        BigDecimal ledgerBalance;
        try {
            ledgerBalance = OfxValues.amount(Sgml.values(ledger).get(BALAMT));
        } catch (IllegalArgumentException e) {
            throw new StatementParseException(String.format("No balance in %s/%s", LEDGERBAL, BALAMT), path);
        }

        // The memo's date has English month names (08 DEC), whatever the computer's language.
        DateFormat txDateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH);
        txDateFormat.setLenient(false);
        List<ParsedStatement.Line> statementLines = new ArrayList<>();
        int transactionCount = 0;
        for (Tag tag : transactionList.getChildren()) {
            if (!(tag instanceof ComplexTag transaction) || !transaction.getName().equals(STMTTRN))
                continue;
            transactionCount++;
            Map<String, String> values = Sgml.values(transaction);
            ParsedStatement.Line line = new ParsedStatement.Line();
            try {
                line.setPostedOn(OfxDates.parseDay(values.get("DTPOSTED")));
                line.setAmount(OfxValues.amount(values.get("TRNAMT")));
            } catch (IllegalArgumentException e) {
                throw new StatementParseException(String.format("Transaction %d needs DTPOSTED and TRNAMT, but has " +
                        "%s", transactionCount, values), path);
            }
            // MEMO is optional; NAME (the payee) describes the transaction when there is no MEMO.
            String memo = values.getOrDefault("MEMO", "");
            String description = StringEscapeUtils.unescapeXml(memo.isEmpty() ? values.getOrDefault("NAME", "") : memo);
            line.setDescription(description);
            String fitid = values.getOrDefault("FITID", "").trim();
            line.setBankTransactionId(fitid.isEmpty() ? null : fitid);
            Matcher matcher = txDatePattern.matcher(description);
            if (matcher.find()) {
                Calendar postingDate = line.getPostedOn();
                String completeDate = matcher.group(1) + " " + postingDate.get(Calendar.YEAR);
                Calendar txDate = Calendar.getInstance();
                try {
                    txDate.setTime(txDateFormat.parse(completeDate));
                } catch (ParseException e) {
                    throw new StatementParseException(String.format("Unable to parse date from %s in transaction %d",
                            completeDate, transactionCount), path);
                }
                if (postingDate.get(Calendar.MONTH) == Calendar.JANUARY &&
                        txDate.get(Calendar.MONTH) == Calendar.DECEMBER) {
                    // transaction date is in the previous year
                    txDate.set(Calendar.YEAR, postingDate.get(Calendar.YEAR) - 1);
                }
                line.setTransactionDate(txDate);
            }
            statementLines.add(line);
        }
        OfxValues.assignBalances(statementLines, ledgerBalance);
        parsedStatement.setLines(statementLines);
        return parsedStatement;
    }

    private static ComplexTag required(ComplexTag root, String name, String path) {
        return Sgml.find(root, name).orElseThrow(() ->
                new StatementParseException(String.format("Not an OFX 1 statement: no %s", name), path));
    }

    private static int indexOf(byte[] bytes, byte b) {
        for (int i = 0; i < bytes.length; i++)
            if (bytes[i] == b)
                return i;
        return -1;
    }

    /**
     * The {@code KEY:VALUE} header lines, such as CHARSET:1252.
     */
    static Map<String, String> headers(String text) {
        Map<String, String> headers = new HashMap<>();
        for (String line : text.split("\\R")) {
            int colon = line.indexOf(':');
            if (colon > 0)
                headers.put(line.substring(0, colon).trim().toUpperCase(Locale.ROOT), line.substring(colon + 1).trim());
        }
        return headers;
    }

    /**
     * The character set to use when the body isn't valid UTF-8. OFX 1 files usually declare CHARSET:1252.
     */
    static Charset declaredCharset(Map<String, String> headers) {
        String charset = headers.getOrDefault("CHARSET", "").toUpperCase(Locale.ROOT);
        if (charset.equals("ISO-8859-1") || charset.equals("8859-1"))
            return StandardCharsets.ISO_8859_1;
        return StatementText.WINDOWS_1252;
    }
}
