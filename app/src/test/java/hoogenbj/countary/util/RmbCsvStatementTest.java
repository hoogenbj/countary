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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * RMB Private Bank CSV statements whose descriptions contain commas.
 */
public class RmbCsvStatementTest {
    @TempDir
    Path tempDir;

    private ParsedStatement parse(String... transactions) throws Exception {
        StringBuilder text = new StringBuilder("""
                ACCOUNT TRANSACTION HISTORY

                Name:, Joe, Soap
                Account:, 1234567890, Cheque
                Balance:, 100.00, 100.00

                Date, Amount, Balance, Description
                """);
        for (String transaction : transactions)
            text.append(transaction).append("\n");
        Path file = tempDir.resolve("statement.csv");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return new RMBPB_CSVStatementParser().parse(file.toUri());
    }

    @Test
    public void descriptionKeepsItsCommas() throws Exception {
        ParsedStatement statement = parse(
                "2021/12/13, -43.90, 100.00, Coffee, cake and tea",
                "2021/12/12, -10.00, 143.90, \"Shop, Main Road\"",
                "2021/12/11, 20.00, 153.90, \"Says \"\"hi\"\", friend\"  08 DEC");
        assertEquals("Joe Soap", statement.getAccountHolder());
        assertEquals("1234567890", statement.getAccountNumber());
        List<ParsedStatement.Line> lines = statement.getLines();
        assertEquals(3, lines.size());
        assertEquals("Coffee, cake and tea", lines.get(0).getDescription());
        assertEquals(0, new BigDecimal("-43.90").compareTo(lines.get(0).getAmount()));
        assertEquals(0, new BigDecimal("100.00").compareTo(lines.get(0).getBalance()));
        assertEquals("Shop, Main Road", lines.get(1).getDescription());
        assertEquals("Says \"hi\", friend  08 DEC", lines.get(2).getDescription());
        assertNotNull(lines.get(2).getTransactionDate());
    }

    @Test
    public void amountThatIsNotANumberIsAnError() {
        assertThrows(StatementParseException.class, () -> parse("2021/12/13, -43.9O, 100.00, Coffee"));
    }

    @Test
    public void fieldsSplitsOnlyUpToTheLimit() {
        assertEquals(List.of("a", "b", "c, d"), RMBPB_CSVStatementParser.fields("a, b, c, d", 3));
        assertEquals(List.of("a, b", "c"), RMBPB_CSVStatementParser.fields("\"a, b\", c", 3));
        assertEquals(List.of("only"), RMBPB_CSVStatementParser.fields("only", 4));
    }
}
