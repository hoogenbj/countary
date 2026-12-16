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

import za.co.clock24.dsvparser.DsvParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Parses the transaction history CSV downloaded from the Capitec banking app:
 * <pre>
 * Nr,Account,Posting Date,Transaction Date,Description,Original Description,Parent Category,Category,Money In,Money Out,Fee,Balance
 * 1,1234567890,2026-11-19,2026-11-19 10:37,Banking App Transfer to Main Account: Transfer,Transfer,...,,-20000.00,,172780.58
 * </pre>
 * Columns are found by their header, so a reordered or extra column does not matter. Money In is positive, Money Out
 * is negative. A fee always reduces the balance, whichever sign it is written with. Transactions are listed oldest
 * first, and the Balance column is the balance after each one.
 */
public class Capitec_CSVStatementParser implements StatementParser {
    static final String ACCOUNT = "Account";
    static final String POSTING_DATE = "Posting Date";
    static final String TRANSACTION_DATE = "Transaction Date";
    static final String DESCRIPTION = "Description";
    static final String ORIGINAL_DESCRIPTION = "Original Description";
    static final String MONEY_IN = "Money In";
    static final String MONEY_OUT = "Money Out";
    static final String FEE = "Fee";
    static final String BALANCE = "Balance";

    private static final List<String> REQUIRED = List.of(ACCOUNT, POSTING_DATE, TRANSACTION_DATE, DESCRIPTION,
            ORIGINAL_DESCRIPTION, MONEY_IN, MONEY_OUT, FEE, BALANCE);

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Override
    public ParsedStatement parse(URI uri) throws IOException, StatementParseException {
        String path = Path.of(uri).toString();
        List<String[]> records;
        try (Reader reader = new InputStreamReader(Files.newInputStream(Path.of(uri)), StandardCharsets.UTF_8)) {
            records = DsvParser.createWithDefaultParser(reader).readAll();
        }
        if (records.isEmpty())
            throw new StatementParseException("No header line (empty file?)", path);
        Map<String, Integer> columns = columns(records.get(0));
        List<String> missing = REQUIRED.stream().filter(name -> !columns.containsKey(name)).toList();
        if (!missing.isEmpty())
            throw new StatementParseException(String.format(
                    "Not a Capitec transaction history: no %s column", String.join(", ", missing)), path);

        ParsedStatement parsedStatement = new ParsedStatement();
        List<ParsedStatement.Line> lines = new ArrayList<>();
        String accountNumber = null;
        for (int i = 1; i < records.size(); i++) {
            String[] fields = records.get(i);
            if (isBlank(fields))
                continue;
            int lineNumber = i + 1;
            Field field = new Field(fields, columns);
            try {
                String account = field.get(ACCOUNT);
                if (accountNumber == null)
                    accountNumber = account;
                else if (!accountNumber.equals(account))
                    throw new IllegalArgumentException(String.format("Account %s differs from account %s on the " +
                            "first line", account, accountNumber));
                ParsedStatement.Line line = new ParsedStatement.Line();
                line.setPostedOn(date(field.get(POSTING_DATE)));
                line.setTransactionDate(date(field.get(TRANSACTION_DATE)));
                String description = field.get(DESCRIPTION);
                line.setDescription(description.isEmpty() ? field.get(ORIGINAL_DESCRIPTION) : description);
                line.setAmount(amount(field));
                BigDecimal balance = amount(field.get(BALANCE));
                if (balance == null)
                    throw new IllegalArgumentException("No balance");
                line.setBalance(balance);
                lines.add(line);
            } catch (RuntimeException e) {
                throw new StatementParseException(path, lineNumber, field.current + 1, e);
            }
        }
        parsedStatement.setLines(lines);
        parsedStatement.setAccountNumber(accountNumber);
        return parsedStatement;
    }

    private static Map<String, Integer> columns(String[] header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.length; i++) {
            String name = header[i].replace("\uFEFF", "").trim(); // a byte order mark may precede the first one
            columns.putIfAbsent(name, i);
        }
        return columns;
    }

    private static boolean isBlank(String[] fields) {
        return Arrays.stream(fields).allMatch(f -> f == null || f.isBlank());
    }

    /**
     * The amount of a transaction: money in, money out (negative) and any fee (always a charge).
     */
    private static BigDecimal amount(Field field) {
        BigDecimal moneyIn = amount(field.get(MONEY_IN));
        BigDecimal moneyOut = amount(field.get(MONEY_OUT));
        BigDecimal fee = amount(field.get(FEE));
        if (moneyIn == null && moneyOut == null && fee == null)
            throw new IllegalArgumentException("No amount in Money In, Money Out or Fee");
        BigDecimal amount = BigDecimal.ZERO;
        if (moneyIn != null)
            amount = amount.add(moneyIn);
        if (moneyOut != null)
            amount = amount.subtract(moneyOut.abs());
        if (fee != null)
            amount = amount.subtract(fee.abs());
        return amount;
    }

    /**
     * A plain decimal such as -20000.00, or null for an empty field.
     */
    static BigDecimal amount(String text) {
        String value = text.replace(" ", "").replace(",", "");
        if (value.isEmpty())
            return null;
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(String.format("\"%s\" is not an amount", text), e);
        }
    }

    /**
     * The date at the start of the day, ignoring a time of day such as the one in "2026-11-19 10:37".
     */
    static Calendar date(String text) {
        String date = text.length() > 10 ? text.substring(0, 10) : text;
        return GregorianCalendar.from(LocalDate.parse(date, DATE_FORMAT).atStartOfDay(ZoneId.systemDefault()));
    }

    /**
     * Looks up fields by column name, remembering the last column looked up for error messages.
     */
    private static class Field {
        private final String[] fields;
        private final Map<String, Integer> columns;
        int current = 0;

        Field(String[] fields, Map<String, Integer> columns) {
            this.fields = fields;
            this.columns = columns;
        }

        String get(String name) {
            current = columns.get(name);
            return current < fields.length && fields[current] != null ? fields[current].trim() : "";
        }
    }
}
