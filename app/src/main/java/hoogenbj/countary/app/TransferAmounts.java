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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParsePosition;
import java.util.Locale;

/**
 * Rules for the amounts entered in the dialogs that transfer a budget's balance to another budget.
 */
final class TransferAmounts {
    private TransferAmounts() {
    }

    /**
     * An amount may be transferred if it is zero (nothing is transferred for that account), or has the same sign as
     * the account's balance in the budget and is no larger in size.
     */
    static boolean isValidTransferAmount(BigDecimal amount, BigDecimal balance) {
        if (amount == null || balance == null)
            return false;
        return amount.signum() == 0 ||
                (amount.signum() == balance.signum() && amount.abs().compareTo(balance.abs()) <= 0);
    }

    /**
     * Whether the amount is the balance as it is displayed, i.e. rounded to cents. Balances can carry more decimals
     * than are shown (e.g. 123.999999 shows as 124.00); when the user keeps or retypes the displayed balance, the
     * exact balance should be transferred so nothing is left behind.
     */
    static boolean isDisplayedBalance(BigDecimal amount, BigDecimal balance) {
        return amount != null && balance != null &&
                amount.compareTo(balance.setScale(2, RoundingMode.HALF_EVEN)) == 0;
    }

    /**
     * The amount to transfer for the given text: the exact balance if the text is the displayed balance, otherwise
     * the typed amount if it is valid and not zero. Returns null if nothing valid can be transferred.
     */
    static BigDecimal resolveTransferAmount(String text, BigDecimal balance) {
        BigDecimal typed = parseAmount(text);
        if (typed == null || balance == null)
            return null;
        if (isDisplayedBalance(typed, balance))
            return balance;
        if (typed.signum() == 0 || !isValidTransferAmount(typed, balance))
            return null;
        return typed;
    }

    /**
     * Parses the whole of the text as an amount, e.g. "1,234.56", "1234.56" or "-50". Returns null instead of
     * throwing when the text isn't a number, so that a typing mistake is rejected like any other invalid amount.
     */
    static BigDecimal parseAmount(String text) {
        if (text == null || text.isBlank())
            return null;
        DecimalFormat format = new DecimalFormat(ParseUtils.DECIMAL_FORMAT_SYMBOLS,
                DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        format.setParseBigDecimal(true);
        String trimmed = text.trim();
        ParsePosition position = new ParsePosition(0);
        Number number = format.parse(trimmed, position);
        if (number == null || position.getIndex() != trimmed.length())
            return null;
        return (BigDecimal) number;
    }
}
