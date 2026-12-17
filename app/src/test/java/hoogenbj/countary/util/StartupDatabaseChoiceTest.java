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
package hoogenbj.countary.util;

import com.google.inject.Guice;
import hoogenbj.countary.app.Settings;
import hoogenbj.countary.app.UserInterface;
import hoogenbj.countary.model.DatabaseDataModel;
import org.apache.commons.io.IOUtils;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Choosing the database when the app starts, including when the user cancels.
 */
public class StartupDatabaseChoiceTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    /**
     * Settings that remember the database URL and path, like the real ones, so the data model follows them.
     */
    private final String[] remembered = new String[2];
    private final Settings settings = (Settings) Proxy.newProxyInstance(Settings.class.getClassLoader(),
            new Class<?>[]{Settings.class}, (proxy, method, args) -> switch (method.getName()) {
                case "getDatabaseUrl" -> remembered[0];
                case "setDatabaseUrl" -> remembered[0] = (String) args[0];
                case "getDatabasePath" -> remembered[1];
                case "setDatabasePath" -> remembered[1] = (String) args[0];
                default -> throw new UnsupportedOperationException(method.getName());
            });

    private UserInterface ui;
    private DatabaseDataModel model;
    private Path countaryDb;
    private Path missing;

    @BeforeEach
    void before() throws Exception {
        ui = context.mock(UserInterface.class);
        context.checking(new Expectations() {{
            allowing(ui).showNotification(with(any(String.class)));
        }});
        model = Guice.createInjector(binder -> binder.bind(Settings.class).toInstance(settings))
                .getInstance(DatabaseDataModel.class);
        model.clearCache();
        countaryDb = tempDir.resolve("countary.sqlite");
        settings.setDatabaseUrl(DbUtils.databaseUrl(countaryDb.toString()));
        model.executeStatements(IOUtils.readLines(Objects.requireNonNull(
                DbUtils.class.getResourceAsStream("database.sql")), StandardCharsets.UTF_8));
        missing = tempDir.resolve("moved away.sqlite");
    }

    private void remember(Path database) {
        settings.setDatabaseUrl(DbUtils.databaseUrl(database.toString()));
    }

    @Test
    public void cancellingOpenThenChoosingNothingOpensNothing() throws Exception {
        remember(missing);
        context.checking(new Expectations() {{
            exactly(2).of(ui).chooseDB();
            will(onConsecutiveCalls(returnValue("Open Database"), returnValue("Nothing")));
            oneOf(ui).openDatabaseFile();
            will(returnValue(null)); // cancelled
        }});
        assertNull(DbUtils.chooseDatabaseAtStartup(settings, ui, model));
        assertFalse(Files.exists(missing), "the missing database must not be created as an empty file");
    }

    @Test
    public void cancellingOpenGoesBackToTheChoice() throws Exception {
        remember(missing);
        context.checking(new Expectations() {{
            exactly(2).of(ui).chooseDB();
            will(returnValue("Open Database"));
            exactly(2).of(ui).openDatabaseFile();
            will(onConsecutiveCalls(returnValue(null), returnValue(countaryDb.toString())));
        }});
        assertEquals(DbUtils.databaseUrl(countaryDb.toString()), DbUtils.chooseDatabaseAtStartup(settings, ui, model));
        assertFalse(Files.exists(missing));
    }

    @Test
    public void emptyFileLeftByTheOldBugIsNotMigrated() throws Exception {
        Path empty = Files.createFile(tempDir.resolve("empty.sqlite"));
        remember(empty);
        context.checking(new Expectations() {{
            oneOf(ui).showWarning(with(containsString("is not a Countary database")));
            oneOf(ui).chooseDB();
            will(returnValue("Open Database"));
            oneOf(ui).openDatabaseFile();
            will(returnValue(countaryDb.toString()));
        }});
        assertEquals(DbUtils.databaseUrl(countaryDb.toString()), DbUtils.chooseDatabaseAtStartup(settings, ui, model));
    }

    @Test
    public void databaseUsedLastTimeOpensWithoutAsking() {
        remember(countaryDb);
        // No expectations on the user interface: nothing may be asked.
        assertEquals(DbUtils.databaseUrl(countaryDb.toString()), DbUtils.chooseDatabaseAtStartup(settings, ui, model));
        assertEquals(countaryDb.toString(), settings.getDatabasePath());
    }

    @Test
    public void fileThatIsNotADatabaseIsRefused() throws Exception {
        Path notes = Files.writeString(tempDir.resolve("notes.txt"), "Not a database at all, just some text.");
        remember(missing);
        context.checking(new Expectations() {{
            exactly(2).of(ui).chooseDB();
            will(onConsecutiveCalls(returnValue("Open Database"), returnValue("Nothing")));
            oneOf(ui).openDatabaseFile();
            will(returnValue(notes.toString()));
            oneOf(ui).showWarning(with(containsString("is not a Countary database")));
        }});
        assertNull(DbUtils.chooseDatabaseAtStartup(settings, ui, model));
    }
}
