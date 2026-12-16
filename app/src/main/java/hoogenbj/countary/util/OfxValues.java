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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Amounts and running balances, shared by the OFX 1 and OFX 2 parsers.
 */
public class OfxValues {

    /**
     * An OFX amount such as {@code -63.97} or {@code +15000.00}. OFX allows a comma as the decimal separator.
     */
    public static BigDecimal amount(String text) {
        String value = text == null ? "" : text.trim();
        if (value.indexOf('.') < 0)
            value = value.replace(',', '.');
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(String.format("\"%s\" is not an amount", text), e);
        }
    }

    /**
     * Gives each line the account balance after it was applied, working back from the ledger balance, which is the
     * balance after the most recent transaction.
     * <p>
     * Banks list transactions in different orders: RMB Private Bank lists the newest first, Capitec the oldest
     * first. The order is detected by comparing the posting dates of the first and last transactions. When they
     * fall on the same day the order can't be told, and newest first is assumed.
     */
    public static void assignBalances(List<? extends ParsedStatement.Line> lines, BigDecimal ledgerBalance) {
        if (lines.isEmpty())
            return;
        boolean oldestFirst = lines.get(0).getPostedOn().before(lines.get(lines.size() - 1).getPostedOn());
        List<ParsedStatement.Line> newestFirst = new ArrayList<>(lines);
        if (oldestFirst)
            Collections.reverse(newestFirst);
        BigDecimal balance = ledgerBalance;
        for (ParsedStatement.Line line : newestFirst) {
            line.setBalance(balance);
            balance = balance.subtract(line.getAmount());
        }
    }
}
