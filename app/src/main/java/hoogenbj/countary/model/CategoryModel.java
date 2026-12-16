/*
 * Copyright (c) 2022-2023. Johan Hoogenboezem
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

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;

/**
 * Maintains planned and actual totals for every category in a budget's category tree.
 * <p>
 * A category's total is the sum of the budget items directly in that category plus the totals of all its
 * child categories, at any depth. The budget balance is the sum of the actual totals of the root categories.
 */
public class CategoryModel {
    private final Map<Category, CategoryHolder> categoryLookup = new HashMap<>();
    private final Map<Category, Set<Category>> childrenLookup = new HashMap<>();
    private final Set<Category> roots = new HashSet<>();
    private final Map<Category, Set<BudgetItemHolder>> categoryItems;
    private final Set<Category> categories;
    private final BudgetHolder budgetHolder;

    public CategoryModel(BudgetHolder budgetHolder, Set<Category> categories, Map<Category, Set<BudgetItemHolder>> categoryItems) {
        this.categoryItems = categoryItems;
        this.categories = categories;
        this.budgetHolder = budgetHolder;
        // Walk from every category that holds budget items up to its root, recording parent -> child links.
        categoryItems.keySet().forEach(category -> {
            Set<Category> visited = new HashSet<>();
            Category current = category;
            while (current != null && visited.add(current)) {
                categoryLookup.computeIfAbsent(current, CategoryHolder::new);
                Category parent = current.parent();
                if (parent == null) {
                    roots.add(current);
                } else {
                    childrenLookup.computeIfAbsent(parent, p -> new HashSet<>()).add(current);
                }
                current = parent;
            }
        });
        updatePlannedTotals();
        updateActualTotals();
    }

    public Set<Category> getCategories() {
        return categories;
    }

    public void updateActual(BudgetItemHolder budgetItemHolder) {
        updateActualTotals();
    }

    public void updatePlanned(BudgetItemHolder budgetItemHolder) {
        updatePlannedTotals();
    }

    private void updateActualTotals() {
        Map<Category, BigDecimal> totals = calculateTotals(BudgetItemHolder::getActual);
        totals.forEach((category, total) -> categoryLookup.get(category).setActual(total));
        BigDecimal balance = roots.stream()
                .map(totals::get)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        budgetHolder.balanceProperty().set(balance);
    }

    private void updatePlannedTotals() {
        Map<Category, BigDecimal> totals = calculateTotals(BudgetItemHolder::getPlanned);
        totals.forEach((category, total) -> categoryLookup.get(category).setPlanned(total));
    }

    private Map<Category, BigDecimal> calculateTotals(Function<BudgetItemHolder, BigDecimal> amount) {
        Map<Category, BigDecimal> totals = new HashMap<>();
        roots.forEach(root -> calculateTotal(root, amount, totals, new HashSet<>()));
        // Categories in a parent cycle are not reachable from a root; give them their own item totals.
        categoryLookup.keySet().forEach(category -> {
            if (!totals.containsKey(category))
                calculateTotal(category, amount, totals, new HashSet<>());
        });
        return totals;
    }

    private BigDecimal calculateTotal(Category category, Function<BudgetItemHolder, BigDecimal> amount,
                                      Map<Category, BigDecimal> totals, Set<Category> path) {
        BigDecimal known = totals.get(category);
        if (known != null)
            return known;
        if (!path.add(category))
            return BigDecimal.ZERO; // guards against a cycle in the parent links
        BigDecimal total = categoryItems.getOrDefault(category, Collections.emptySet()).stream()
                .map(amount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        for (Category child : childrenLookup.getOrDefault(category, Collections.emptySet())) {
            total = total.add(calculateTotal(child, amount, totals, path));
        }
        path.remove(category);
        totals.put(category, total);
        return total;
    }

    public Map<Category, CategoryHolder> getCategoryLookup() {
        return categoryLookup;
    }

    public BudgetHolder getBudgetHolder() {
        return budgetHolder;
    }
}
