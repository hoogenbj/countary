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
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Items read back with their categories show category changes straight away, not after a restart.
 */
public class CategoryCacheTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;
    private Category parent;
    private Category child;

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
        model.clearCache(); // the cache is static, as when the app switches database
        model.executeStatements(IOUtils.readLines(Objects.requireNonNull(
                DbUtils.class.getResourceAsStream("database.sql")), StandardCharsets.UTF_8));
        parent = model.createCategory("Household", Kind.Monthly, "#112233", null);
        child = model.addCategoryChild(parent, "Groceries");
        model.createItem(new Item(null, "Milk", Kind.Monthly, child));
        assertEquals("Groceries", itemCategory().name()); // fills the cache
    }

    private Category itemCategory() throws Exception {
        return model.getItems().stream().filter(item -> item.name().equals("Milk")).findFirst().orElseThrow()
                .category();
    }

    @Test
    public void rename() throws Exception {
        model.renameCategory(child, "Food");
        assertEquals("Food", itemCategory().name());
    }

    @Test
    public void renameParent() throws Exception {
        model.renameCategory(parent, "Home");
        assertEquals("Home", itemCategory().parent().name());
    }

    @Test
    public void colour() throws Exception {
        model.updateCategoryBgColor(child, "#445566");
        assertEquals("#445566", itemCategory().bgColor());
    }

    @Test
    public void restore() throws Exception {
        Path backup = tempDir.resolve("before.backup");
        model.backup(backup.toString());
        model.renameCategory(child, "Food");
        assertEquals("Food", itemCategory().name());
        model.restore(backup.toString());
        assertEquals("Groceries", itemCategory().name());
    }

    @Test
    public void placeholder() {
        assertEquals(true, Category.placeholder().isPlaceholder());
        assertEquals(false, child.isPlaceholder());
    }
}
