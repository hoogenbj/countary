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

import com.google.inject.Guice;
import hoogenbj.countary.model.DatabaseDataModel;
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

import static org.junit.jupiter.api.Assertions.*;

/**
 * A database the app creates, new or demo, is already at the version the app expects, so it isn't migrated.
 */
public class NewDatabaseVersionTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @TempDir
    Path tempDir;

    private DatabaseDataModel model;

    @BeforeEach
    void before() {
        Settings settings = context.mock(Settings.class);
        String url = "jdbc:sqlite:" + tempDir.resolve("test.sqlite").toAbsolutePath();
        context.checking(new Expectations() {{
            allowing(settings).getDatabaseUrl();
            will(returnValue(url));
        }});
        model = Guice.createInjector(binder -> binder.bind(Settings.class).toInstance(settings))
                .getInstance(DatabaseDataModel.class);
        model.clearCache();
    }

    private static List<String> script(String name) {
        return IOUtils.readLines(Objects.requireNonNull(DbUtils.class.getResourceAsStream(name)),
                StandardCharsets.UTF_8);
    }

    @Test
    public void newDatabaseIsAtTheCurrentVersion() throws Exception {
        model.executeStatements(script("database.sql"));
        assertTrue(model.tableExists("db_version"));
        assertEquals(CountaryApp.DBVERSION, model.getDbVersion());
    }

    @Test
    public void demoDatabaseIsAtTheCurrentVersion() throws Exception {
        model.createDemoDatabase(script("database.sql"), script("demo.sql"));
        assertTrue(model.tableExists("db_version"));
        assertEquals(CountaryApp.DBVERSION, model.getDbVersion());
        assertFalse(model.getAccounts().isEmpty()); // the demo data went in too
    }
}
