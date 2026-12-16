/*
 * Copyright (c) 2023. Johan Hoogenboezem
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

package hoogenbj.countary.util.ofx2;

import hoogenbj.countary.util.OfxDates;
import hoogenbj.countary.util.OfxValues;
import hoogenbj.countary.util.ParsedStatement;
import hoogenbj.countary.util.StatementParseException;
import org.apache.commons.text.StringEscapeUtils;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Parser {
    /**
     * The {@code <?OFX OFXHEADER="200" VERSION="220" ...?>} processing instruction. Only OFXHEADER and VERSION are
     * checked; the other attributes (SECURITY, OLDFILEUID, NEWFILEUID) can have any value or be missing.
     */
    public static Header parseHeader(Node node, String path) {
        Map<String, String> map = getPseudoAttributes(node.getNodeValue() == null ? "" : node.getNodeValue());
        return new Header(number(map, "OFXHEADER", path), number(map, "VERSION", path),
                map.get("SECURITY"), map.get("OLDFILEUID"), map.get("NEWFILEUID"));
    }

    private static int number(Map<String, String> map, String name, String path) {
        String value = map.get(name);
        if (value == null)
            throw new StatementParseException(String.format("The OFX processing instruction has no %s", name), path);
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new StatementParseException(String.format("%s=\"%s\" in the OFX processing instruction is not a " +
                    "number", name, value), path);
        }
    }

    private static Map<String, String> getPseudoAttributes(String text) {
        Map<String, String> map = new HashMap<>();
        Matcher matcher = Pattern.compile("([A-Za-z]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')").matcher(text);
        while (matcher.find())
            map.put(matcher.group(1).toUpperCase(Locale.ROOT), matcher.group(2) != null ? matcher.group(2) : matcher.group(3));
        return map;
    }

    /**
     * The root must be {@code <OFX>}. The {@code <?OFX ...?>} header is optional, but if present must be for OFX 2.
     */
    public static void validate(Header header, Node body, String path) {
        if (body == null || !body.getNodeName().equals("OFX"))
            throw new StatementParseException(String.format("Not an OFX 2 statement: the root element is %s, not OFX",
                    body == null ? "missing" : body.getNodeName()), path);
        if (header == null)
            return;
        if (header.ofxHeader() != 200)
            throw new StatementParseException(String.format("Expected OFXHEADER to have value 200 but found %d", header.ofxHeader()), path);
        if (header.version() < 200)
            throw new StatementParseException(String.format("Expected VERSION to have a value greater or equal to 200 but found %d (an OFX 1 file?)", header.version()), path);
    }

    public static ParsedStatement parseBody(Node body, String path) {
        NodeList nodes = body.getChildNodes();
        ParsedStatement statement = new ParsedStatement();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i).getNodeName().equals("BANKMSGSRSV1")) {
                NodeList msgNodes = nodes.item(i).getChildNodes();
                for (int j=0; j<msgNodes.getLength(); j++) {
                    if (msgNodes.item(j).getNodeName().equals("STMTTRNRS")) {
                        parseStatement(msgNodes.item(j), statement, path);
                    }
                }
            }
        }
        return statement;
    }

    private static void parseStatement(Node item, ParsedStatement statement, String path) {
        BigDecimal balance = null;
        List<StatementTransaction> transactionList = null;
        for (int i=0; i<item.getChildNodes().getLength(); i++) {
            if (item.getChildNodes().item(i).getNodeName().equals("STMTRS")) {
                NodeList stmtrs = item.getChildNodes().item(i).getChildNodes();
                for (int j=0; j<stmtrs.getLength(); j++) {
                    if (stmtrs.item(j).getNodeName().equals("BANKACCTFROM")) {
                        if (!parseBankAccount(stmtrs.item(j), statement))
                            throw new StatementParseException("Could not find bank account number", path);
                    } else if (stmtrs.item(j).getNodeName().equals("BANKTRANLIST")) {
                        transactionList = parseTransactions(stmtrs.item(j), path);
                    } else if (stmtrs.item(j).getNodeName().equals("LEDGERBAL")) {
                        balance = parseBalance(stmtrs.item(j), statement);
                        if (balance == null)
                            throw new StatementParseException("Could not find balance", path);
                    }
                }
            }
        }
        if (transactionList == null || transactionList.isEmpty())
            throw new StatementParseException("No transactions found in statement", path);
        if (balance == null)
            throw new StatementParseException("No balance: the statement has no LEDGERBAL/BALAMT", path);
        List<ParsedStatement.Line> transactions = new ArrayList<>();
        AtomicInteger transactionCount = new AtomicInteger();
        transactionList.forEach(trn -> {
            transactionCount.getAndIncrement();
            TransactionLine transaction = new TransactionLine();
            try {
                transaction.setPostedOn(OfxDates.parseDay(trn.dtposted()));
            } catch (IllegalArgumentException e) {
                throw new RuntimeException(String.format("Unable to parse date %s in transaction " +
                                "%d of statement at %s ", trn.dtposted(), transactionCount.get(),
                        path), e);
            }
            // DTUSER, the date the user made the transaction, is optional.
            if (trn.dtuser() != null && !trn.dtuser().isBlank()) {
                try {
                    transaction.setTransactionDate(OfxDates.parseDateTime(trn.dtuser()));
                } catch (IllegalArgumentException e) {
                    throw new RuntimeException(String.format("Unable to parse date-time %s in transaction " +
                                    "%d of statement at %s ", trn.dtuser(), transactionCount.get(),
                            path), e);
                }
            }
            try {
                transaction.setAmount(OfxValues.amount(trn.trnamt()));
            } catch (IllegalArgumentException e) {
                throw new StatementParseException(String.format("Unable to parse amount %s in transaction %d",
                        trn.trnamt(), transactionCount.get()), path);
            }
            // MEMO is optional; NAME (the payee) describes the transaction when there is no MEMO.
            String memo = trn.memo() == null ? "" : trn.memo();
            transaction.setDescription(StringEscapeUtils.unescapeXml(
                    memo.isEmpty() ? (trn.name() == null ? "" : trn.name()) : memo));
            transaction.setFitid(trn.fitid());
            transactions.add(transaction);
        });
        OfxValues.assignBalances(transactions, balance);
        statement.setLines(transactions);
    }

    private static BigDecimal parseBalance(Node item, ParsedStatement statement) {
        BigDecimal balance = null;
        for (int i=0; i<item.getChildNodes().getLength(); i++) {
            if (item.getChildNodes().item(i).getNodeName().equals("BALAMT")) {
                Node balamt = item.getChildNodes().item(i);
                try {
                    return OfxValues.amount(balamt.getTextContent());
                } catch (IllegalArgumentException e) {
                    return null;
                }
            }
        }
        return balance;
    }

    private static List<StatementTransaction> parseTransactions(Node item, String path) {
        List<StatementTransaction> transactionList = new ArrayList<>();
        int transactionCount = 0;
        for (int i=0; i<item.getChildNodes().getLength(); i++) {
            if (item.getChildNodes().item(i).getNodeName().equals("STMTTRN")) {
                transactionCount++;
                Map<String, String> fields = getTransactionFields(item.getChildNodes().item(i));
                if (validTransaction(fields)) {
                    transactionList.add(new StatementTransaction(fields.get("TRNTYPE"), fields.get("DTPOSTED"),
                            fields.get("DTUSER"), fields.get("TRNAMT"), fields.get("FITID"), fields.get("MEMO"),
                            fields.get("NAME")));
                } else
                    throw new StatementParseException(String.format("Transaction number %d is invalid", transactionCount), path);
            }
        }
        return transactionList;
    }

    private static void pluck(String key, Node node, Map<String, String> fields) {
        if (node.getNodeName().equals(key))
            fields.put(key, node.getTextContent());
    }

    private static final Set<String> fieldNames = Set.of("TRNTYPE", "DTPOSTED", "DTUSER", "TRNAMT", "FITID", "MEMO", "NAME");
    // DTUSER, MEMO and NAME are optional.
    private static final Set<String> requiredFieldNames = Set.of("TRNTYPE", "DTPOSTED", "TRNAMT", "FITID");
    private static Map<String, String> getTransactionFields(Node item) {
        Map<String, String> fields = new HashMap<>();
        for (int i=0; i<item.getChildNodes().getLength(); i++) {
            Node node = item.getChildNodes().item(i);
            fieldNames.forEach(name -> {if (node.getNodeName().equals(name)) fields.put(name, node.getTextContent().trim());});
        }
        return fields;
    }

    private static boolean validTransaction(Map<String, String> fields) {
        return fields.keySet().containsAll(requiredFieldNames);
    }

    private static boolean parseBankAccount(Node item, ParsedStatement statement) {
        boolean found = false;
        for (int i=0; i<item.getChildNodes().getLength(); i++) {
            if (item.getChildNodes().item(i).getNodeName().equals("ACCTID")) {
                Node acctid = item.getChildNodes().item(i);
                statement.setAccountNumber(acctid.getTextContent().trim());
                found = statement.getAccountNumber() != null && statement.getAccountNumber().length() > 0;
            }
        }
        return found;
    }
}
