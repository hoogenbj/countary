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
package hoogenbj.countary.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Holders of the same transaction are equal and have the same hash code, so sets and maps find them.
 */
public class TransactionHolderEqualityTest {
    private final Account account = new Account(1L, "Cheque", "1234567890", "250655", "Bank", "#98C89C");

    private Transaction transaction(long id, String description) {
        return new Transaction(id, account, new Date(0), null, new BigDecimal("-12.50"), new BigDecimal("100.00"),
                description, id, false, false, true);
    }

    @Test
    public void equalHoldersHaveEqualHashCodes() {
        TransactionHolder first = new TransactionHolder(transaction(7L, "Coffee"));
        TransactionHolder second = new TransactionHolder(transaction(7L, "Coffee"));
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());

        Set<TransactionHolder> holders = new HashSet<>(Set.of(first));
        assertTrue(holders.contains(second));
        assertNotEquals(first, new TransactionHolder(transaction(8L, "Coffee")));
    }
}
