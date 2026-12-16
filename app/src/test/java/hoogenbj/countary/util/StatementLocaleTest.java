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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Calendar;
import java.util.Locale;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Statements have English month names (08 DEC), which must parse whatever the computer's language.
 */
public class StatementLocaleTest {
    private Locale defaultLocale;
    private Locale defaultFormatLocale;

    @BeforeEach
    void useAfrikaans() {
        defaultLocale = Locale.getDefault();
        defaultFormatLocale = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(Locale.forLanguageTag("af-ZA")); // December is "Des."
    }

    @AfterEach
    void restore() {
        Locale.setDefault(defaultLocale);
        Locale.setDefault(Locale.Category.FORMAT, defaultFormatLocale);
    }

    @Test
    public void rmbCsvOnAnAfrikaansComputer() throws Exception {
        ParsedStatement statement = new RMBPB_CSVStatementParser().parse(Objects.requireNonNull(
                getClass().getResource("rmbpb_account.csv")).toURI());
        assertEquals(17, statement.getLines().size());
        ParsedStatement.Line december = statement.getLines().stream()
                .filter(line -> line.getDescription().endsWith("08 DEC")).findFirst().orElseThrow();
        assertEquals(8, december.getTransactionDate().get(Calendar.DAY_OF_MONTH));
        assertEquals(Calendar.DECEMBER, december.getTransactionDate().get(Calendar.MONTH));
    }

    @Test
    public void ofx1OnAnAfrikaansComputer() throws Exception {
        ParsedStatement statement = new OFXStatementParser().parse(Objects.requireNonNull(
                getClass().getResource("rmbpb_account.ofx")).toURI());
        assertNotNull(statement.getLines().stream().filter(line -> line.getTransactionDate() != null)
                .findFirst().orElseThrow());
    }
}
