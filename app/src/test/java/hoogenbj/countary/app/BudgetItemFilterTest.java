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
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.embed.swing.JFXPanel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The budget summary's tag toggles and the budget item search box filter the same list, and neither may undo the
 * other.
 */
public class BudgetItemFilterTest {
    private static final Tag FUN = new Tag(1L, "Fun");
    private static final Tag BILLS = new Tag(2L, "Bills");

    private BudgetItemWorksheetController controller;
    private FilteredList<BudgetItemHolder> shown;

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    private static BudgetItemHolder holder(long id, String name, Tag tag) {
        Budget budget = new Budget(1L, null, "January", Kind.Monthly, false);
        Category category = new Category(1L, "Household", "", Kind.Monthly, null);
        BudgetItem budgetItem = new BudgetItem(id, budget, new Item(id, name, Kind.Monthly, category), "",
                BigDecimal.ZERO, Set.of(tag), true);
        return new BudgetItemHolder(budgetItem, (item, planned) -> item, (item, note) -> item);
    }

    @BeforeEach
    void before() throws Exception {
        controller = new BudgetItemWorksheetController(null, null, null, true, true);
        ObservableList<BudgetItemHolder> items = FXCollections.observableArrayList(
                holder(10L, "Cinema", FUN), holder(11L, "Electricity", BILLS), holder(12L, "Concert", FUN));
        shown = new FilteredList<>(items);
        set("filteredBudgetItemList", shown);
    }

    private void set(String name, Object value) throws Exception {
        Field field = BudgetItemWorksheetController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }

    /**
     * As the search box does when its text changes: the matching budget items, then the filter is reapplied.
     */
    private void search(Set<Long> matches) throws Exception {
        set("searchingText", matches != null);
        set("budgetItems", matches == null ? Set.of() : matches);
        Method updatePredicate = BudgetItemWorksheetController.class.getDeclaredMethod("updatePredicate");
        updatePredicate.setAccessible(true);
        updatePredicate.invoke(controller);
    }

    private List<String> names() {
        return shown.stream().map(BudgetItemHolder::getName).sorted().toList();
    }

    @Test
    public void searchKeepsItemsHiddenByATag() throws Exception {
        controller.setTagFilter(holder -> !holder.getBudgetItem().tags().contains(FUN));
        assertEquals(List.of("Electricity"), names());
        search(Set.of(10L, 11L)); // "Cinema" and "Electricity" match
        assertEquals(List.of("Electricity"), names());
        search(null); // search box cleared
        assertEquals(List.of("Electricity"), names());
    }

    @Test
    public void tagToggleKeepsTheSearch() throws Exception {
        search(Set.of(10L, 11L));
        assertEquals(List.of("Cinema", "Electricity"), names());
        controller.setTagFilter(holder -> !holder.getBudgetItem().tags().contains(BILLS));
        assertEquals(List.of("Cinema"), names());
        controller.setTagFilter(holder -> true); // all tags on again
        assertEquals(List.of("Cinema", "Electricity"), names());
    }
}
