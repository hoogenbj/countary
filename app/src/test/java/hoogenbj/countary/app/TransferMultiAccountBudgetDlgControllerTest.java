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

import hoogenbj.countary.model.Account;
import hoogenbj.countary.model.AccountBalanceHolder;
import javafx.embed.swing.JFXPanel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static hoogenbj.countary.app.TransferMultiAccountBudgetDlgController.*;
import static org.junit.jupiter.api.Assertions.*;

public class TransferMultiAccountBudgetDlgControllerTest {
    private static final Account account = new Account(1L, "Cheque", "123", "1", "Bank", "");

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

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
    public void rejectedAmountIsNotStored() {
        AccountBalanceHolder holder = new AccountBalanceHolder(account, amount("100.00"));
        assertFalse(commitAmount(holder, amount("5000")));
        assertEquals(amount("100.00"), holder.getAmount());
        assertFalse(commitAmount(holder, null)); // text that isn't a number
        assertEquals(amount("100.00"), holder.getAmount());
    }

    @Test
    public void acceptedAmountIsStored() {
        AccountBalanceHolder holder = new AccountBalanceHolder(account, amount("100.00"));
        assertTrue(commitAmount(holder, amount("40.00")));
        assertEquals(amount("40.00"), holder.getAmount());
        assertEquals(amount("100.00"), holder.getOriginalAmount());
    }

    @Test
    public void parsesWholeTextOnly() {
        assertEquals(0, amount("1234.56").compareTo(parseAmount("1,234.56")));
        assertEquals(0, amount("-50").compareTo(parseAmount(" -50 ")));
        assertNull(parseAmount("abc"));
        assertNull(parseAmount("12abc"));
        assertNull(parseAmount(""));
        assertNull(parseAmount(null));
    }
}
