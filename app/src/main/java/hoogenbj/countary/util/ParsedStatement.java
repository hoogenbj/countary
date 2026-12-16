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

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Objects;

public class ParsedStatement {
    private String accountHolder;
    private String accountNumber;
    private List<Line> lines;

    public ParsedStatement() {
    }

    public static class Line {
        private Calendar postedOn;
        private Calendar transactionDate;
        private BigDecimal amount;
        private BigDecimal balance;
        private String description;
        private String bankTransactionId;

        public Line(Calendar postedOn, Calendar transactionDate, BigDecimal amount, BigDecimal balance, String description) {
            this.postedOn = postedOn;
            this.transactionDate = transactionDate;
            this.amount = amount;
            this.balance = balance;
            this.description = description;
        }

        public Line() {
        }

        public Calendar getPostedOn() {
            return postedOn;
        }

        public Calendar getTransactionDate() {
            return transactionDate;
        }

        public BigDecimal getAmount() {
            return amount;
        }

        public BigDecimal getBalance() {
            return balance;
        }

        public void setPostedOn(Calendar postedOn) {
            this.postedOn = postedOn;
        }

        public void setTransactionDate(Calendar transactionDate) {
            this.transactionDate = transactionDate;
        }

        public void setAmount(BigDecimal amount) {
            this.amount = amount;
        }

        public void setBalance(BigDecimal balance) {
            this.balance = balance;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }

        /**
         * The bank's own unique id for the transaction (OFX FITID), or null when the statement format has none.
         */
        public String getBankTransactionId() {
            return bankTransactionId;
        }

        public void setBankTransactionId(String bankTransactionId) {
            this.bankTransactionId = bankTransactionId;
        }

        @Override
        public String toString() {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            return "Line{" +
                    "postedOn=" + format.format(postedOn.getTime()) +
                    ", transactionDate=" + (transactionDate != null ? format.format(transactionDate.getTime()) : null) +
                    ", amount=" + amount +
                    ", balance=" + balance +
                    ", description='" + description + '\'' +
                    '}';
        }

        /**
         * The hash stored with transactions imported before {@link #duplicateKey()} was introduced. It depends on
         * the JVM's time zone and locale (through {@link Calendar#hashCode()}) and on the scale of the amounts, so
         * it is only used to recognise those older transactions when a statement is imported again.
         */
        @Override
        public int hashCode() {
            return Objects.hash(postedOn, description, amount, transactionDate, balance);
        }

        /**
         * A 64-bit key identifying this line for duplicate detection.
         * <p>
         * When the bank supplies its own transaction id (OFX FITID) the key is derived from that alone, so it doesn't
         * depend on the computed balance or the wording of the description. Otherwise it is derived from the line's
         * content. Unlike {@link #hashCode()} it gives the same value regardless of time zone, locale, or the number
         * of decimals an amount is written with. Dates contribute their calendar day only.
         */
        public long duplicateKey() {
            if (bankTransactionId != null && !bankTransactionId.isBlank())
                return toKey("FITID\u001F" + bankTransactionId.trim());
            return toKey(String.join("\u001F",
                    day(postedOn),
                    day(transactionDate),
                    decimal(amount),
                    decimal(balance),
                    description == null ? "" : description));
        }

        /**
         * Hashes a canonical text form of a line to a 64-bit key.
         */
        private static long toKey(String canonical) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
                return ByteBuffer.wrap(digest, 0, Long.BYTES).getLong();
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 is not available", e);
            }
        }

        private static String day(Calendar calendar) {
            if (calendar == null)
                return "";
            return String.format("%04d-%02d-%02d", calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH));
        }

        private static String decimal(BigDecimal value) {
            return value == null ? "" : value.stripTrailingZeros().toPlainString();
        }
    }

    public String getAccountHolder() {
        return accountHolder;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public void setAccountHolder(String accountHolder) {
        this.accountHolder = accountHolder;
    }

    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber;
    }

    public void setLines(List<Line> lines) {
        this.lines = lines;
    }

    public List<Line> getLines() {
        return lines;
    }
}
