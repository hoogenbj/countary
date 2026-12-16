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

import com.google.inject.Guice;
import hoogenbj.countary.app.Settings;
import hoogenbj.countary.util.DbUtils;
import org.apache.commons.io.IOUtils;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cloning, hiding and reading back budgets, against a real (temporary) SQLite database.
 */
public class BudgetCloneTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;
    private Account cheque;
    private Account savings;
    private Budget january;
    private BudgetItem groceries;
    private BudgetItem rent;

    @BeforeEach
    void before() throws Exception {
        Settings settings = context.mock(Settings.class);
        String url = "jdbc:sqlite:" + tempDir.resolve("test.sqlite").toAbsolutePath();
        context.checking(new Expectations() {{
            allowing(settings).getDatabaseUrl();
            will(returnValue(url));
        }});
        model = Guice.createInjector(binder -> binder.bind(Settings.class).toInstance(settings))
                .getInstance(DatabaseDataModel.class);
        model.clearCache();
        model.executeStatements(IOUtils.readLines(Objects.requireNonNull(
                DbUtils.class.getResourceAsStream("database.sql")), StandardCharsets.UTF_8));
        cheque = model.createAccount(new Account(null, "Cheque", "111", "1", "Bank", ""));
        savings = model.createAccount(new Account(null, "Savings", "222", "2", "Bank", ""));
        Category household = model.createCategory("Household", Kind.Monthly, "", null);
        Item food = model.createItem(new Item(null, "Groceries", Kind.Monthly, household));
        Item housing = model.createItem(new Item(null, "Rent", Kind.Monthly, household));
        january = model.createBudget(new Budget(null, null, "January", Kind.Monthly, false));
        groceries = model.addItemToBudget(january, food, new BigDecimal("500.00"), "");
        rent = model.addItemToBudget(january, housing, new BigDecimal("1000.00"), "");
        // Cheque: 1500 in, 1200.10 out, leaving 299.90 in January. Savings: 200 in and 200 out, leaving 0.
        allocate(cheque, "1500.00", groceries);
        allocate(cheque, "-1200.10", rent);
        allocate(savings, "200.00", groceries);
        allocate(savings, "-200.00", groceries);
    }

    private void allocate(Account account, String amount, BudgetItem budgetItem) throws Exception {
        Transaction transaction = model.createTransaction(new Transaction(null, account, new Date(), null,
                new BigDecimal(amount), BigDecimal.ZERO, "t " + amount, 0L, false, true, true));
        model.executeStatements(List.of(String.format(
                "insert into allocation(transactionId, budgetItemId, amount, note) values (%d, %d, %s, '')",
                transaction.id(), budgetItem.id(), amount)));
    }

    /**
     * To the cent: amounts are stored as floating point numbers, so 1500 - 1200.10 sums to 299.90000000000009.
     */
    private static BigDecimal cents(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_EVEN);
    }

    private Budget budgetNamed(String name) throws Exception {
        return model.getBudgets().stream().filter(b -> b.name().equals(name)).findFirst().orElse(null);
    }

    // Item 16

    @Test
    public void transferMovesOnlyNonZeroBalances() throws Exception {
        Budget february = model.cloneBudget(january, "February", false, true, groceries);
        Map<Account, BigDecimal> januaryBalances = model.calculateAccountBalances(january);
        Map<Account, BigDecimal> februaryBalances = model.calculateAccountBalances(february);
        assertEquals(new BigDecimal("0.00"), cents(januaryBalances.get(cheque)));
        assertEquals(new BigDecimal("299.90"), cents(februaryBalances.get(cheque)));
        assertFalse(februaryBalances.containsKey(savings), "no 0.00 transfer for an account with nothing left");
        long zeroTransactions = model.getTransactions(savings, true).stream()
                .filter(t -> t.amount().signum() == 0).count();
        assertEquals(0, zeroTransactions);
        assertEquals(2, model.getBudgetItems(february).size());
    }

    @Test
    public void failedTransferLeavesNoHalfBuiltBudget() throws Exception {
        // An item that isn't in the budget: the transfer fails after the clone and its items were inserted.
        Item other = model.createItem(new Item(null, "Holiday", Kind.Monthly, groceries.item().category()));
        BudgetItem notInBudget = new BudgetItem(999L, january, other, "", BigDecimal.ZERO, Set.of(), true);
        int budgetsBefore = model.getBudgets().size();
        assertThrows(RuntimeException.class, () -> model.cloneBudget(january, "February", false, true, notInBudget));
        assertEquals(budgetsBefore, model.getBudgets().size());
        assertNull(budgetNamed("February"));
        assertEquals(new BigDecimal("299.90"), cents(model.calculateAccountBalances(january).get(cheque)),
                "January's balance is untouched");
    }

    @Test
    public void cloneWithoutTransferCopiesTheItems() throws Exception {
        Budget february = model.cloneBudget(january, "February", true, false, null);
        Map<String, BigDecimal> planned = new HashMap<>();
        model.getBudgetItems(february).forEach(bi -> planned.put(bi.item().name(), bi.planned()));
        // "Copy actual to planned": groceries 1500 + 200 - 200, rent -1200.10.
        assertEquals(new BigDecimal("1500.00"), cents(planned.get("Groceries")));
        assertEquals(new BigDecimal("-1200.10"), cents(planned.get("Rent")));
    }

    // Item 15

    @Test
    public void hidingReturnsTheHiddenBudget() throws Exception {
        assertTrue(model.updateBudgetHidden(january, true).hidden());
        assertFalse(model.updateBudgetHidden(january, false).hidden());
    }

    @Test
    public void holderPassesTheCurrentBudget() {
        List<Boolean> passedIn = new ArrayList<>();
        BudgetHolder holder = new BudgetHolder(january, (budget, hidden) -> {
            passedIn.add(budget.hidden());
            return new Budget(budget.id(), budget.copyBudgetId(), budget.name(), budget.kind(), hidden);
        });
        holder.setHidden(true);
        holder.setHidden(false);
        assertEquals(List.of(false, true), passedIn);
        assertFalse(holder.getBudget().hidden());
    }

    // Item 45

    @Test
    public void budgetReadBackEqualsTheCreatedOne() throws Exception {
        Budget readBack = budgetNamed("January");
        assertNull(readBack.copyBudgetId());
        assertEquals(january, readBack);
        assertEquals(january.hashCode(), readBack.hashCode());
        // Still the same budget after it is hidden.
        assertEquals(january, model.updateBudgetHidden(january, true));
        assertEquals(january.id(), model.cloneBudget(january, "February", false, false, null).copyBudgetId());
    }
}
