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
import org.sqlite.SQLiteErrorCode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Errors from {@link DatabaseDataModel#executeStatements(List)}, against a real (temporary) SQLite database.
 */
public class ExecuteStatementsTest {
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

    @Test
    public void failingStatementThrowsSqlExceptionWithSqliteErrorCode() {
        String duplicate = "insert into category(name, kind, bgColor) values('Food', 'Monthly', '')";
        SQLException e = assertThrows(SQLException.class, () -> model.executeStatements(List.of(
                "insert into category(name, kind, bgColor) values('Food', 'Monthly', '')",
                duplicate))); // breaks the unique index on (kind, name)
        assertTrue(e.getMessage().contains(duplicate), e.getMessage());
        SQLException cause = (SQLException) e.getCause();
        assertEquals(cause.getErrorCode(), e.getErrorCode());
        assertEquals(cause.getSQLState(), e.getSQLState());
        // The code DbUtils.handleException checks for "already exists" errors.
        assertEquals(SQLiteErrorCode.SQLITE_CONSTRAINT.code, e.getErrorCode());
    }

    @Test
    public void failedBatchSavesNothing() throws Exception {
        assertThrows(SQLException.class, () -> model.executeStatements(List.of(
                "insert into category(name, kind, bgColor) values('Food', 'Monthly', '')",
                "this is not sql")));
        assertEquals(List.of(), model.getCategoryRoots(Kind.Monthly));
    }
}
