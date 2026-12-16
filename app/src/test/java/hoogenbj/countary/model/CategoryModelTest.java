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

package hoogenbj.countary.model;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

public class CategoryModelTest {
    private static long id = 1;
    private static final Budget budget = new Budget(1L, null, "Monthly", Kind.Monthly, false);

    @Test
    public void test() {
        Category expenses = new Category(id++, "expenses", "", Kind.Monthly, null);
        Category expected = new Category(id++, "expected", "", Kind.Monthly, expenses);
        Category adhoc = new Category(id++, "adhoc", "", Kind.Monthly, expenses);
        Category bills = new Category(id++, "bills", "", Kind.Monthly, expected);
        Category variable = new Category(id++, "variable", "", Kind.Monthly, expected);
        Category eatingOut = new Category(id++, "eatingOut", "", Kind.Monthly, adhoc);
        BudgetItemHolder insurance = makeBudgetItemHolder("Insurance", "2000.00", bills);
        BudgetItemHolder ratesAndTaxes = makeBudgetItemHolder("Municipality", "3000.00", bills);
        BudgetItemHolder groceries = makeBudgetItemHolder("Groceries", "4500.00", variable);
        BudgetItemHolder fuel = makeBudgetItemHolder("Fuel", "1500.00", variable);
        BudgetItemHolder chinese = makeBudgetItemHolder("Chinese", "200.00", eatingOut);
        BudgetItemHolder italian = makeBudgetItemHolder("Italian", "400.00", eatingOut);
        BudgetItemHolder mexican = makeBudgetItemHolder("Mexican", "150.00", eatingOut);
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(bills, Set.of(insurance, ratesAndTaxes));
        categoryItems.put(variable, Set.of(groceries, fuel));
        categoryItems.put(eatingOut, Set.of(chinese, italian, mexican));
        CategoryModel model = new CategoryModel(new BudgetHolder(budget, null), new HashSet<>(), categoryItems);
        Assertions.assertEquals(6, model.getCategoryLookup().size());
        model.getCategoryLookup().forEach((key, value) -> {
            System.out.printf("1 Category: %s total planned: %s\n", key.name(), value.getPlanned());
            switch (key.name()) {
                case "expenses" -> Assertions.assertEquals("11,750.00", value.getPlanned());
                case "expected" -> Assertions.assertEquals("11,000.00", value.getPlanned());
                case "adhoc" -> Assertions.assertEquals("750.00", value.getPlanned());
                case "bills" -> Assertions.assertEquals("5,000.00", value.getPlanned());
                case "variable" -> Assertions.assertEquals("6,000.00", value.getPlanned());
                case "eatingOut" -> Assertions.assertEquals("750.00", value.getPlanned());
            }
        });
        chinese.setPlanned(new BigDecimal("300.00"));
        model.updatePlanned(chinese);
        model.getCategoryLookup().forEach((key, value) -> {
            System.out.printf("2 Category: %s total planned: %s\n", key.name(), value.getPlanned());
            switch (key.name()) {
                case "expenses" -> Assertions.assertEquals("11,850.00", value.getPlanned());
                case "expected" -> Assertions.assertEquals("11,000.00", value.getPlanned());
                case "adhoc" -> Assertions.assertEquals("850.00", value.getPlanned());
                case "bills" -> Assertions.assertEquals("5,000.00", value.getPlanned());
                case "variable" -> Assertions.assertEquals("6,000.00", value.getPlanned());
                case "eatingOut" -> Assertions.assertEquals("850.00", value.getPlanned());
            }
        });
    }

    @Test
    public void testOneLevel() {
        Category bills = new Category(id++, "bills", "", Kind.Monthly, null);
        Category variable = new Category(id++, "variable", "", Kind.Monthly, null);
        Category eatingOut = new Category(id++, "eatingOut", "", Kind.Monthly, null);
        BudgetItemHolder insurance = makeBudgetItemHolder("Insurance", "2000.00", bills);
        BudgetItemHolder ratesAndTaxes = makeBudgetItemHolder("Municipality", "3000.00", bills);
        BudgetItemHolder groceries = makeBudgetItemHolder("Groceries", "4500.00", variable);
        BudgetItemHolder fuel = makeBudgetItemHolder("Fuel", "1500.00", variable);
        BudgetItemHolder chinese = makeBudgetItemHolder("Chinese", "200.00", eatingOut);
        BudgetItemHolder italian = makeBudgetItemHolder("Italian", "400.00", eatingOut);
        BudgetItemHolder mexican = makeBudgetItemHolder("Mexican", "150.00", eatingOut);
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(bills, Set.of(insurance, ratesAndTaxes));
        categoryItems.put(variable, Set.of(groceries, fuel));
        categoryItems.put(eatingOut, Set.of(chinese, italian, mexican));
        CategoryModel model = new CategoryModel(new BudgetHolder(budget, null), new HashSet<>(), categoryItems);
        Assertions.assertEquals(3, model.getCategoryLookup().size());
        model.getCategoryLookup().forEach((key, value) -> {
            System.out.printf("1 Category: %s total planned: %s\n", key.name(), value.getPlanned());
            switch (key.name()) {
                case "bills" -> Assertions.assertEquals("5,000.00", value.getPlanned());
                case "variable" -> Assertions.assertEquals("6,000.00", value.getPlanned());
                case "eatingOut" -> Assertions.assertEquals("750.00", value.getPlanned());
            }
        });
        chinese.setPlanned(new BigDecimal("300.00"));
        model.updatePlanned(chinese);
        model.getCategoryLookup().forEach((key, value) -> {
            System.out.printf("2 Category: %s total planned: %s\n", key.name(), value.getPlanned());
            switch (key.name()) {
                case "bills" -> Assertions.assertEquals("5,000.00", value.getPlanned());
                case "variable" -> Assertions.assertEquals("6,000.00", value.getPlanned());
                case "eatingOut" -> Assertions.assertEquals("850.00", value.getPlanned());
            }
        });
    }

    @Test
    public void parentCategoryWithOwnItemsIncludesThemInTotals() {
        Category food = new Category(id++, "food", "", Kind.Monthly, null);
        Category groceries = new Category(id++, "groceries", "", Kind.Monthly, food);
        BudgetItemHolder takeaways = makeBudgetItemHolder("Takeaways", "500.00", food);
        takeaways.setActual(new BigDecimal("-300.00"));
        BudgetItemHolder spar = makeBudgetItemHolder("Spar", "2000.00", groceries);
        spar.setActual(new BigDecimal("-1000.00"));
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(food, Set.of(takeaways));
        categoryItems.put(groceries, Set.of(spar));
        BudgetHolder budgetHolder = new BudgetHolder(budget, null);
        CategoryModel model = new CategoryModel(budgetHolder, new HashSet<>(), categoryItems);
        Assertions.assertEquals("2,500.00", model.getCategoryLookup().get(food).getPlanned());
        Assertions.assertEquals("-1,300.00", model.getCategoryLookup().get(food).getActual());
        Assertions.assertEquals("2,000.00", model.getCategoryLookup().get(groceries).getPlanned());
        Assertions.assertEquals("-1,000.00", model.getCategoryLookup().get(groceries).getActual());
        Assertions.assertEquals(0, new BigDecimal("-1300.00").compareTo(budgetHolder.getBalance()));

        takeaways.setActual(new BigDecimal("-450.00"));
        model.updateActual(takeaways);
        Assertions.assertEquals("-1,450.00", model.getCategoryLookup().get(food).getActual());
        Assertions.assertEquals(0, new BigDecimal("-1450.00").compareTo(budgetHolder.getBalance()));
    }

    @Test
    public void deepTreeAllocationReachesBudgetBalance() {
        // Repeat with fresh ids, because the old bug depended on HashSet iteration order.
        for (int run = 0; run < 50; run++) {
            Category level3 = new Category(id++, "level3", "", Kind.Monthly, null);
            Category level2 = new Category(id++, "level2", "", Kind.Monthly, level3);
            Category level1 = new Category(id++, "level1", "", Kind.Monthly, level2);
            Category level0 = new Category(id++, "level0", "", Kind.Monthly, level1);
            BudgetItemHolder item = makeBudgetItemHolder("Item", "100.00", level0);
            item.setActual(BigDecimal.ZERO);
            Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
            categoryItems.put(level0, Set.of(item));
            BudgetHolder budgetHolder = new BudgetHolder(budget, null);
            CategoryModel model = new CategoryModel(budgetHolder, new HashSet<>(), categoryItems);
            Assertions.assertEquals(4, model.getCategoryLookup().size());

            item.setActual(new BigDecimal("-500.00"));
            model.updateActual(item);
            for (Category category : List.of(level0, level1, level2, level3)) {
                Assertions.assertEquals("-500.00", model.getCategoryLookup().get(category).getActual(),
                        "actual for " + category.name());
                Assertions.assertEquals("100.00", model.getCategoryLookup().get(category).getPlanned(),
                        "planned for " + category.name());
            }
            Assertions.assertEquals(0, new BigDecimal("-500.00").compareTo(budgetHolder.getBalance()));
        }
    }

    @Test
    public void budgetBalanceSumsAllRoots() {
        Category income = new Category(id++, "income", "", Kind.Monthly, null);
        Category expenses = new Category(id++, "expenses", "", Kind.Monthly, null);
        Category bills = new Category(id++, "bills", "", Kind.Monthly, expenses);
        BudgetItemHolder salary = makeBudgetItemHolder("Salary", "10000.00", income);
        salary.setActual(new BigDecimal("10000.00"));
        BudgetItemHolder rent = makeBudgetItemHolder("Rent", "-6000.00", bills);
        rent.setActual(new BigDecimal("-6000.00"));
        BudgetItemHolder unallocated = makeBudgetItemHolder("Other", "0.00", bills);
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(income, Set.of(salary));
        categoryItems.put(bills, Set.of(rent, unallocated));
        BudgetHolder budgetHolder = new BudgetHolder(budget, null);
        new CategoryModel(budgetHolder, new HashSet<>(), categoryItems);
        Assertions.assertEquals(0, new BigDecimal("4000.00").compareTo(budgetHolder.getBalance()));
    }

    @Test
    public void addedBudgetItemIsIncludedInTotals() {
        Category food = new Category(id++, "food", "", Kind.Monthly, null);
        Category groceries = new Category(id++, "groceries", "", Kind.Monthly, food);
        BudgetItemHolder spar = makeBudgetItemHolder("Spar", "2000.00", groceries);
        spar.setActual(new BigDecimal("-1000.00"));
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(groceries, Set.of(spar)); // not modifiable, as in the other tests
        BudgetHolder budgetHolder = new BudgetHolder(budget, null);
        CategoryModel model = new CategoryModel(budgetHolder, new HashSet<>(Set.of(food, groceries)), categoryItems);

        // Added to a category the budget already has.
        BudgetItemHolder pnp = makeBudgetItemHolder("Pick n Pay", "500.00", groceries);
        pnp.setActual(new BigDecimal("-200.00"));
        model.addBudgetItem(pnp);
        Assertions.assertEquals("2,500.00", model.getCategoryLookup().get(groceries).getPlanned());
        Assertions.assertEquals("-1,200.00", model.getCategoryLookup().get(food).getActual());
        Assertions.assertEquals(0, new BigDecimal("-1200.00").compareTo(budgetHolder.getBalance()));

        // Editing the added item's planned amount updates the totals.
        pnp.setPlanned(new BigDecimal("800.00"));
        model.updatePlanned(pnp);
        Assertions.assertEquals("2,800.00", model.getCategoryLookup().get(food).getPlanned());
    }

    @Test
    public void addedBudgetItemInANewCategoryIsIncludedInTotals() {
        Category food = new Category(id++, "food", "", Kind.Monthly, null);
        Category groceries = new Category(id++, "groceries", "", Kind.Monthly, food);
        Category takeaways = new Category(id++, "takeaways", "", Kind.Monthly, food);
        Category transport = new Category(id++, "transport", "", Kind.Monthly, null);
        BudgetItemHolder spar = makeBudgetItemHolder("Spar", "2000.00", groceries);
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(groceries, Set.of(spar));
        Set<Category> categories = new HashSet<>(Set.of(food, groceries));
        BudgetHolder budgetHolder = new BudgetHolder(budget, null);
        CategoryModel model = new CategoryModel(budgetHolder, categories, categoryItems);

        // A new child of a category the budget has, and a new root.
        BudgetItemHolder pizza = makeBudgetItemHolder("Pizza", "300.00", takeaways);
        pizza.setActual(new BigDecimal("-150.00"));
        model.addBudgetItem(pizza);
        BudgetItemHolder fuel = makeBudgetItemHolder("Fuel", "1500.00", transport);
        fuel.setActual(new BigDecimal("-700.00"));
        model.addBudgetItem(fuel);

        Assertions.assertEquals("300.00", model.getCategoryLookup().get(takeaways).getPlanned());
        Assertions.assertEquals("2,300.00", model.getCategoryLookup().get(food).getPlanned());
        Assertions.assertEquals("1,500.00", model.getCategoryLookup().get(transport).getPlanned());
        Assertions.assertEquals(0, new BigDecimal("-850.00").compareTo(budgetHolder.getBalance()));
        Assertions.assertEquals(Set.of(food, groceries, takeaways, transport), categories);
    }

    @Test
    public void removedBudgetItemIsTakenOutOfTotals() {
        Category food = new Category(id++, "food", "", Kind.Monthly, null);
        Category groceries = new Category(id++, "groceries", "", Kind.Monthly, food);
        Category takeaways = new Category(id++, "takeaways", "", Kind.Monthly, food);
        BudgetItemHolder spar = makeBudgetItemHolder("Spar", "2000.00", groceries);
        spar.setActual(new BigDecimal("-1000.00"));
        BudgetItemHolder pnp = makeBudgetItemHolder("Pick n Pay", "500.00", groceries);
        BudgetItemHolder pizza = makeBudgetItemHolder("Pizza", "300.00", takeaways);
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(groceries, Set.of(spar, pnp)); // not modifiable, as in the other tests
        categoryItems.put(takeaways, Set.of(pizza));
        BudgetHolder budgetHolder = new BudgetHolder(budget, null);
        CategoryModel model = new CategoryModel(budgetHolder, new HashSet<>(), categoryItems);
        Assertions.assertEquals("2,800.00", model.getCategoryLookup().get(food).getPlanned());

        model.removeBudgetItem(pnp);
        Assertions.assertEquals("2,000.00", model.getCategoryLookup().get(groceries).getPlanned());
        Assertions.assertEquals("2,300.00", model.getCategoryLookup().get(food).getPlanned());

        // Removing a category's last item leaves the category with zero totals.
        model.removeBudgetItem(pizza);
        Assertions.assertEquals("0.00", model.getCategoryLookup().get(takeaways).getPlanned());
        Assertions.assertEquals("2,000.00", model.getCategoryLookup().get(food).getPlanned());
        Assertions.assertEquals(0, new BigDecimal("-1000.00").compareTo(budgetHolder.getBalance()));

        // Removing an item that isn't in the model changes nothing.
        model.removeBudgetItem(makeBudgetItemHolder("Unknown", "999.00", groceries));
        Assertions.assertEquals("2,000.00", model.getCategoryLookup().get(food).getPlanned());
    }

    @Test
    public void addedThenRemovedBudgetItemLeavesTotalsAsBefore() {
        Category food = new Category(id++, "food", "", Kind.Monthly, null);
        BudgetItemHolder spar = makeBudgetItemHolder("Spar", "2000.00", food);
        Map<Category, Set<BudgetItemHolder>> categoryItems = new HashMap<>();
        categoryItems.put(food, Set.of(spar));
        CategoryModel model = new CategoryModel(new BudgetHolder(budget, null), new HashSet<>(), categoryItems);
        BudgetItemHolder pnp = makeBudgetItemHolder("Pick n Pay", "500.00", food);
        model.addBudgetItem(pnp);
        Assertions.assertEquals("2,500.00", model.getCategoryLookup().get(food).getPlanned());
        model.removeBudgetItem(pnp);
        Assertions.assertEquals("2,000.00", model.getCategoryLookup().get(food).getPlanned());
    }

    private BudgetItemHolder makeBudgetItemHolder(String itemName, String planned, Category category) {
        Item item = new Item(id++, itemName, Kind.Monthly, category);
        BudgetItem budgetItem = new BudgetItem(id++, budget, item, "", planned, Collections.emptySet(), true);
        return new BudgetItemHolder(budgetItem, (one, two) -> one, (one, two) -> one);
    }
}
