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

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Amounts typed in dialogs or read from statements: the whole text must be an amount.
 */
public class AmountParsingTest {
    private static void assertAmount(String expected, String text) {
        BigDecimal parsed = ParseUtils.parseBigDecimal(text);
        assertNotNull(parsed, text);
        assertEquals(0, new BigDecimal(expected).compareTo(parsed), text);
    }

    @Test
    public void acceptsPlainAndGroupedAmounts() {
        assertAmount("1500", "1500");
        assertAmount("1500", "1,500");
        assertAmount("1234567.89", "1,234,567.89");
        assertAmount("1234.56", " 1234.56 ");
        assertAmount("-50", "-50");
        assertAmount("0.05", "0.05");
    }

    @Test
    public void acceptsExplicitPlusAndBracketsForNegative() {
        assertAmount("5.00", "+5.00");
        assertAmount("-5.00", "(5.00)");
        assertAmount("-1234.50", "(1,234.50)");
    }

    @Test
    public void rejectsTextThatIsOnlyPartlyAnAmount() {
        for (String text : new String[]{"12abc", "abc", "1.234,56", "1,23", "12,3456", "1..2", "--5", "(-5)",
                "5-", "1 000", "", "   ", "R100", "(5.00"})
            assertNull(ParseUtils.parseBigDecimal(text), text);
        assertNull(ParseUtils.parseBigDecimal(null));
    }

    @Test
    public void requireThrowsForStatementsInsteadOfReturningNull() {
        assertEquals(0, new BigDecimal("1536").compareTo(ParseUtils.requireBigDecimal("1,536.00", "Balance")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ParseUtils.requireBigDecimal("12abc", "Amount"));
        assertTrue(e.getMessage().contains("12abc"));
    }

    @Test
    public void dialogValidators() {
        assertTrue(InputUtils.isNotBlank("Groceries"));
        assertFalse(InputUtils.isNotBlank(""));
        assertFalse(InputUtils.isNotBlank("   "));
        assertFalse(InputUtils.isNotBlank(null));
        assertTrue(InputUtils.isAmount("1,500.00"));
        assertFalse(InputUtils.isAmount("1,5OO"));
        assertFalse(InputUtils.isAmount(""));
    }
}
