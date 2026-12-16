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

import javafx.embed.swing.JFXPanel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The planned amount typed when adding an item to a budget.
 */
public class BudgetItemPlannedTest {
    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    @Test
    public void groupedAmountIsAccepted() {
        assertEquals(0, new BigDecimal("1500").compareTo(CreateBudgetItemDlgController.planned("1,500")));
        assertEquals(0, new BigDecimal("1500.25").compareTo(CreateBudgetItemDlgController.planned("1,500.25")));
    }

    @Test
    public void nothingTypedIsZero() {
        assertEquals(0, BigDecimal.ZERO.compareTo(CreateBudgetItemDlgController.planned("")));
        assertEquals(0, BigDecimal.ZERO.compareTo(CreateBudgetItemDlgController.planned("  ")));
    }

    @Test
    public void textThatIsNotAnAmountIsRejected() {
        assertNull(CreateBudgetItemDlgController.planned("1,5OO"));
        assertNull(CreateBudgetItemDlgController.planned("12abc"));
    }
}
