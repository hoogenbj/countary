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

import javafx.scene.paint.Color;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ParseUtils {

    public static String DECIMAL_FORMAT_SYMBOLS = "#,###,###,##0.00";
    public static String SIMPLE_DECIMAL_FORMAT_SYMBOLS = "#########0.00";
    public static final String DATE_FORMAT_SYMBOLS = "yyyy/MM/dd";

    public static String toRGBCode(Color color) {
        double red = color.getRed() * 255;
        double green = color.getGreen() * 255;
        double blue = color.getBlue() * 255;
        return String.format("#%02X%02X%02X",
                Double.valueOf(red).intValue(),
                Double.valueOf(green).intValue(),
                Double.valueOf(blue).intValue());
    }

    public static String stripQuotesAndWhiteSpace(String field) {
        String[] parts = field.split("'|\"|\\s");
        return String.join("", parts);
    }

    private static final Pattern AMOUNT = Pattern.compile("([+-]?)(\\d{1,3}(?:,\\d{3})+|\\d+)(\\.\\d+)?");
    private static final Pattern BRACKETED = Pattern.compile("\\((.*)\\)");

    /**
     * Parses the whole of the text as an amount: "1,234.56", "1234.56", "-50", "+5.00", or "(5.00)" for -5.00.
     * Commas must separate groups of three digits. Returns null if the text is blank or isn't an amount, for
     * example "12abc" or "1.234,56", rather than reading as much of it as looks like a number.
     */
    public static BigDecimal parseBigDecimal(String val) {
        if (val == null)
            return null;
        String text = val.trim();
        boolean negate = false;
        Matcher bracketed = BRACKETED.matcher(text);
        if (bracketed.matches()) {
            text = bracketed.group(1).trim();
            negate = true;
        }
        Matcher amount = AMOUNT.matcher(text);
        if (!amount.matches() || (negate && !amount.group(1).isEmpty()))
            return null;
        String digits = amount.group(2).replace(",", "") + (amount.group(3) == null ? "" : amount.group(3));
        BigDecimal value = new BigDecimal(digits);
        return negate || amount.group(1).equals("-") ? value.negate() : value;
    }

    /**
     * Like {@link #parseBigDecimal(String)}, but throws if the text isn't an amount, for reading statements.
     */
    public static BigDecimal requireBigDecimal(String val, String what) {
        BigDecimal value = parseBigDecimal(val);
        if (value == null)
            throw new IllegalArgumentException(String.format("%s \"%s\" is not an amount", what, val));
        return value;
    }

    public static String formatBigDecimal(BigDecimal value) {
        DecimalFormat format = new DecimalFormat(DECIMAL_FORMAT_SYMBOLS, DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return format.format(value);
    }

    public static String formatBigDecimalSimple(BigDecimal value) {
        DecimalFormat format = new DecimalFormat(SIMPLE_DECIMAL_FORMAT_SYMBOLS, DecimalFormatSymbols.getInstance(Locale.ENGLISH));
        return format.format(value);
    }
}
