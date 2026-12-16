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

import hoogenbj.countary.model.*;
import javafx.embed.swing.JFXPanel;
import javafx.scene.text.Text;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The totals at the top of the allocation views follow the allocations that are left after one is deleted.
 */
public class AllocationDeleteTotalsTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    private final Account account = new Account(1L, "Cheque", "1234567890", "250655", "Bank", "#98C89C");
    private final Budget budget = new Budget(1L, null, "January", Kind.Monthly, false);

    private Transaction transaction(long id, String amount) {
        return new Transaction(id, account, new Date(), null, new BigDecimal(amount), new BigDecimal("1000.00"),
                "Shopping", id, true, false, false);
    }

    private BudgetItem budgetItem(long id, String name) {
        return new BudgetItem(id, budget, new Item(id, name, Kind.Monthly, null), "", new BigDecimal("500.00"),
                Set.of(), false);
    }

    private static String text(javafx.scene.Parent root, String id) {
        return ((Text) root.lookup("#" + id)).getText();
    }

    @Test
    public void transactionBalanceGrowsWhenAnAllocationIsDeleted() throws Exception {
        DataModel model = context.mock(DataModel.class);
        Transaction tx = transaction(1L, "-300.00");
        Allocation food = new Allocation(1L, tx, budgetItem(1L, "Food"), new BigDecimal("-200.00"), "");
        Allocation soap = new Allocation(2L, tx, budgetItem(2L, "Soap"), new BigDecimal("-50.00"), "");
        context.checking(new Expectations() {{
            oneOf(model).deleteAllocation(food);
        }});
        List<Allocation> deleted = new ArrayList<>();
        AllocationTransactionToItemController view = AllocationTransactionToItemController.getInstance(model,
                new ArrayList<>(List.of(food, soap)), deleted::add);
        assertEquals("-50.00", text(view, "balance"));

        view.deleteAllocation(food);

        assertEquals(List.of(food), deleted);
        assertEquals("-300.00", text(view, "amount"));
        assertEquals("-250.00", text(view, "balance"));
    }

    @Test
    public void itemActualShrinksWhenAnAllocationIsDeleted() throws Exception {
        DataModel model = context.mock(DataModel.class);
        BudgetItem food = budgetItem(1L, "Food");
        Allocation first = new Allocation(1L, transaction(1L, "-200.00"), food, new BigDecimal("-200.00"), "");
        Allocation second = new Allocation(2L, transaction(2L, "-75.50"), food, new BigDecimal("-75.50"), "");
        context.checking(new Expectations() {{
            oneOf(model).deleteAllocation(second);
        }});
        AllocationItemToTransactionController view = AllocationItemToTransactionController.getInstance(model,
                new ArrayList<>(List.of(first, second)), allocation -> {
                });
        assertEquals("Actual: -275.50", text(view, "amount"));

        view.deleteAllocation(second);

        assertEquals("Actual: -200.00", text(view, "amount"));
        assertEquals("Planned: 500.00", text(view, "planned"));
    }
}
