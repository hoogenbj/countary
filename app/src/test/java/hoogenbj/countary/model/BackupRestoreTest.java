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
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Backup and restore against a real (temporary) SQLite database.
 */
public class BackupRestoreTest {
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
        model.createAccount(new Account(null, "Cheque", "111", "1", "Bank", ""));
    }

    private List<String> accountNames() throws SQLException {
        return model.getAccounts().stream().map(Account::name).sorted().toList();
    }

    private void assertBackupAndRestoreWork(Path backup) throws Exception {
        Files.createDirectories(backup.getParent());
        model.backup(backup.toAbsolutePath().toString());
        assertTrue(Files.size(backup) > 0, "backup written to " + backup);
        model.createAccount(new Account(null, "Savings", "222", "2", "Bank", ""));
        assertEquals(List.of("Cheque", "Savings"), accountNames());
        model.restore(backup.toAbsolutePath().toString());
        assertEquals(List.of("Cheque"), accountNames());
    }

    @Test
    public void pathWithSpaces() throws Exception {
        assertBackupAndRestoreWork(tempDir.resolve("My Backups").resolve("countary 2026.backup"));
    }

    @Test
    public void pathWithApostrophe() throws Exception {
        assertBackupAndRestoreWork(tempDir.resolve("John's backups").resolve("countary.backup"));
    }

    @Test
    public void quotesWithTheKindOfQuoteThePathDoesNotContain() throws Exception {
        assertEquals("\"C:\\My Backups\\x.backup\"", DatabaseDataModel.quoteFilePath("C:\\My Backups\\x.backup"));
        assertEquals("'/Users/x/a \"b\".backup'", DatabaseDataModel.quoteFilePath("/Users/x/a \"b\".backup"));
        assertThrows(SQLException.class, () -> DatabaseDataModel.quoteFilePath("/Users/x/John's \"b\".backup"));
    }
}
