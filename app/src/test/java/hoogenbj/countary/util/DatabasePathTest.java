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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Getting the database file back out of the JDBC URL.
 */
public class DatabasePathTest {
    @TempDir
    Path tempDir;

    @Test
    public void windowsPathKeepsItsDriveLetter() {
        assertEquals("D:\\Users\\x\\countary.sqlite",
                DbUtils.databasePath(DbUtils.databaseUrl("D:\\Users\\x\\countary.sqlite")));
    }

    @Test
    public void macPathMayContainAColon() {
        assertEquals("/Users/x/Budget 2026: home.sqlite",
                DbUtils.databasePath(DbUtils.databaseUrl("/Users/x/Budget 2026: home.sqlite")));
    }

    @Test
    public void existingFileIsFound() throws Exception {
        // Windows does not allow ':' in file names; macOS and Linux do.
        Path db = Files.createFile(tempDir.resolve(isWindows() ? "countary.sqlite" : "Budget 2026: home.sqlite"));
        assertTrue(DbUtils.validUrl(DbUtils.databaseUrl(db.toAbsolutePath().toString())));
    }

    @Test
    public void missingFileIsNotFound() {
        String url = DbUtils.databaseUrl(tempDir.resolve("missing.sqlite").toAbsolutePath().toString());
        assertTrue(DbUtils.dbFileNotFound(url));
        assertFalse(DbUtils.validUrl(url));
        assertFalse(DbUtils.validUrl(null));
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().startsWith("windows");
    }
}
