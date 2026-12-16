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

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RMBPB_CSVStatementParser implements StatementParser {
    private final Pattern txDatePattern = Pattern.compile("(\\d{2} (JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC))$");

    @Override
    public ParsedStatement parse(URI uri) throws IOException {
        // UTF-8, or Windows-1252 for files with accented characters from older systems.
        List<String> lines = StatementText.decode(Files.readAllBytes(Path.of(uri)), StatementText.WINDOWS_1252)
                .lines().toList();
        if (lines.isEmpty() || !lines.get(0).equals("ACCOUNT TRANSACTION HISTORY")) {
            throw new RuntimeException("First line of file should read: \"ACCOUNT TRANSACTION HISTORY\". Wrong file?");
        }
        ParsedStatement parsedStatement = new ParsedStatement();
        List<ParsedStatement.Line> statementLines = new ArrayList<>();
        parsedStatement.setLines(statementLines);
        DateFormat dateFormat = new SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH);
        dateFormat.setLenient(false);
        // The description's date has English month names (08 DEC), whatever the computer's language.
        DateFormat txDateFormat = new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH);
        txDateFormat.setLenient(false);
        int lineCount = 0;
        try {
            for (String line : lines) {
                switch (lineCount) {
                    case 0:
                    case 1:
                        // ignore first two lines.
                        break;
                    case 2: {
                        List<String> fields = fields(line, 3);
                        parsedStatement.setAccountHolder(fields.get(1) + " " + fields.get(2));
                        break;
                    }
                    case 3: {
                        List<String> fields = fields(line, 3);
                        parsedStatement.setAccountNumber(fields.get(1));
                        break;
                    }
                    case 4:
                    case 5:
                    case 6:
                        // ignore these lines
                        break;
                    default: {
                        if (line.isBlank())
                            break;
                        ParsedStatement.Line l = new ParsedStatement.Line();
                        // Date, Amount, Balance, Description: the description is the rest of the line, commas and all.
                        List<String> fields = fields(line, 4);
                        if (fields.size() < 4)
                            throw new IllegalArgumentException("Expected Date, Amount, Balance and Description");
                        Calendar postingDate = Calendar.getInstance();
                        postingDate.setTime(dateFormat.parse(fields.get(0)));
                        l.setPostedOn(postingDate);
                        l.setAmount(ParseUtils.requireBigDecimal(fields.get(1), "Amount"));
                        l.setBalance(ParseUtils.requireBigDecimal(fields.get(2), "Balance"));
                        l.setDescription(fields.get(3));
                        Matcher matcher = txDatePattern.matcher(fields.get(3));
                        if (matcher.find()) {
                            String dateField = matcher.group(1);
                            String yearPortion = String.valueOf(postingDate.get(Calendar.YEAR));
                            Calendar txDate = Calendar.getInstance();
                            txDate.setTime(txDateFormat.parse(dateField + " " + yearPortion));
                            if (postingDate.get(Calendar.MONTH) == Calendar.JANUARY && txDate.get(Calendar.MONTH) == Calendar.DECEMBER) {
                                // transaction date is in the previous year
                                txDate.set(Calendar.YEAR, postingDate.get(Calendar.YEAR)-1);
                            }
                            l.setTransactionDate(txDate);
                        }
                        statementLines.add(l);
                    }
                }
                lineCount++;
            }
        } catch (Exception e) {
            throw new StatementParseException(uri.getPath(), lineCount + 1, e);
        }
        return parsedStatement;
    }

    /**
     * Splits a CSV line into at most {@code limit} trimmed fields; the last takes the rest of the line. A comma inside
     * double quotes is part of the field, and the quotes are removed ("" inside quotes is one quote).
     */
    static List<String> fields(String line, int limit) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted && fields.size() < limit - 1) {
                fields.add(field.toString().trim());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        fields.add(field.toString().trim());
        return fields;
    }
}
