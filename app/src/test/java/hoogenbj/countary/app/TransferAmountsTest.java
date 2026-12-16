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

package hoogenbj.countary.app;

import hoogenbj.countary.util.ParseUtils;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static hoogenbj.countary.app.TransferAmounts.*;
import static org.junit.jupiter.api.Assertions.*;

public class TransferAmountsTest {

    private static BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    @Test
    public void positiveBalanceAcceptsUpToTheBalance() {
        assertTrue(isValidTransferAmount(amount("100.00"), amount("100.00")));
        assertTrue(isValidTransferAmount(amount("40.00"), amount("100.00")));
        assertTrue(isValidTransferAmount(amount("0"), amount("100.00")));
        assertFalse(isValidTransferAmount(amount("100.01"), amount("100.00")));
        assertFalse(isValidTransferAmount(amount("5000"), amount("100.00")));
        assertFalse(isValidTransferAmount(amount("-50"), amount("100.00")));
    }

    @Test
    public void negativeBalanceAcceptsUpToTheBalance() {
        assertTrue(isValidTransferAmount(amount("-50.00"), amount("-100.00")));
        assertTrue(isValidTransferAmount(amount("-100.00"), amount("-100.00")));
        assertFalse(isValidTransferAmount(amount("-150.00"), amount("-100.00")));
        assertFalse(isValidTransferAmount(amount("50.00"), amount("-100.00")));
    }

    @Test
    public void nullIsNotValid() {
        assertFalse(isValidTransferAmount(null, amount("100.00")));
    }

    @Test
    public void parsesWholeTextOnly() {
        assertEquals(0, amount("1234.56").compareTo(parseAmount("1,234.56")));
        assertEquals(0, amount("1234.56").compareTo(parseAmount("1234.56")));
        assertEquals(0, amount("-50").compareTo(parseAmount(" -50 ")));
        assertNull(parseAmount("abc"));
        assertNull(parseAmount("12abc"));
        assertNull(parseAmount(""));
        assertNull(parseAmount(null));
    }

    @Test
    public void negativeBalanceResolvesSmallerAmountsOnly() {
        // The old check accepted -150 and rejected -50 against a balance of -100.
        assertEquals(amount("-50"), resolveTransferAmount("-50", amount("-100.00")));
        assertNull(resolveTransferAmount("-150", amount("-100.00")));
        assertNull(resolveTransferAmount("50", amount("-100.00")));
    }

    @Test
    public void displayedBalanceOfAThousandOrMoreTransfersTheExactBalance() {
        BigDecimal balance = amount("1234.5678");
        // The dialog prefills the balance without thousands separators.
        String prefilled = ParseUtils.formatBigDecimalSimple(balance);
        assertEquals("1234.57", prefilled);
        assertSame(balance, resolveTransferAmount(prefilled, balance));
        assertSame(balance, resolveTransferAmount("1,234.57", balance));
    }

    @Test
    public void displayedBalanceWithHiddenDecimalsTransfersTheExactBalance() {
        BigDecimal balance = amount("123.999999999");
        assertSame(balance, resolveTransferAmount("124.00", balance));
        BigDecimal negative = amount("-2500.004");
        assertSame(negative, resolveTransferAmount("-2,500.00", negative));
    }

    @Test
    public void resolvesNothingForInvalidText() {
        assertNull(resolveTransferAmount("0", amount("100.00")));
        assertNull(resolveTransferAmount("abc", amount("100.00")));
        assertNull(resolveTransferAmount("", amount("100.00")));
        assertNull(resolveTransferAmount("100.01", amount("100.00")));
    }
}
