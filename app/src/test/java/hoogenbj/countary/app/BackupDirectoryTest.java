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

import javafx.embed.swing.JFXPanel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static hoogenbj.countary.app.UserInterfaceImpl.backupDirectory;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The folder the backup and restore file choosers start in.
 */
public class BackupDirectoryTest {
    @TempDir
    Path tempDir;

    private static final File home = new File(System.getProperty("user.home"));

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    @Test
    public void existingFolderIsUsed() {
        assertEquals(tempDir.toFile(), backupDirectory(tempDir.toString()));
    }

    @Test
    public void missingFolderFallsBackToHome() {
        // e.g. a USB drive that has been removed
        assertEquals(home, backupDirectory(tempDir.resolve("gone").toString()));
    }

    @Test
    public void fileInsteadOfFolderFallsBackToHome() throws Exception {
        Path file = Files.createFile(tempDir.resolve("countary.backup"));
        assertEquals(home, backupDirectory(file.toString()));
    }

    @Test
    public void noRememberedFolderLeavesTheDefault() {
        assertNull(backupDirectory(null));
    }
}
