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

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Category tree operations against a real (temporary) SQLite database.
 */
public class CategoryDatabaseTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;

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
        model.executeStatements(IOUtils.readLines(Objects.requireNonNull(
                DbUtils.class.getResourceAsStream("database.sql")), StandardCharsets.UTF_8));
    }

    private static List<String> names(List<Category> categories) {
        return categories.stream().map(Category::name).sorted().toList();
    }

    @Test
    public void childrenKnowTheirParent() throws Exception {
        Category food = model.createCategory("Food", Kind.Monthly, "", null);
        model.addCategoryChild(food, "Groceries");
        List<Category> children = model.getCategoryChildren(food);
        assertEquals(1, children.size());
        assertEquals(food.id(), children.get(0).parent().id());
    }

    @Test
    public void siblingOfALoadedChildHasTheSameParent() throws Exception {
        Category food = model.createCategory("Food", Kind.Monthly, "", null);
        model.addCategoryChild(food, "Groceries");
        // The category screen builds its tree from getCategoryChildren, then adds the sibling to the selected child.
        Category groceries = model.getCategoryChildren(food).get(0);
        Category takeaways = model.addCategorySibling(groceries, "Takeaways");
        assertEquals(food.id(), takeaways.parent().id());
        assertEquals(List.of("Groceries", "Takeaways"), names(model.getCategoryChildren(food)));
        assertEquals(List.of("Food"), names(model.getCategoryRoots(Kind.Monthly)));
        // A sibling of the new sibling stays under Food too.
        model.addCategorySibling(takeaways, "Restaurants");
        assertEquals(List.of("Groceries", "Restaurants", "Takeaways"), names(model.getCategoryChildren(food)));
    }

    @Test
    public void siblingOfARootIsARoot() throws Exception {
        Category food = model.createCategory("Food", Kind.Monthly, "", null);
        model.addCategorySibling(food, "Transport");
        assertEquals(List.of("Food", "Transport"), names(model.getCategoryRoots(Kind.Monthly)));
    }
}
