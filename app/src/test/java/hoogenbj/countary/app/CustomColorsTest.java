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
import javafx.scene.control.ColorPicker;
import javafx.scene.paint.Color;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The colour pickers' custom colours are kept in the settings.
 */
public class CustomColorsTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    private final ControllerHelpers helpers = new ControllerHelpers() {
    };

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    @Test
    public void removingTheLastColourIsSaved() {
        Settings settings = context.mock(Settings.class);
        context.checking(new Expectations() {{
            allowing(settings).getCustomColors();
            will(returnValue("#98C89C,#FF0000"));
            oneOf(settings).setCustomColors("#FF0000");
            oneOf(settings).setCustomColors("");
        }});
        ColorPicker picker = new ColorPicker();
        helpers.manageCustomColors(settings, picker);
        assertEquals(2, picker.getCustomColors().size());

        picker.getCustomColors().remove(0);
        picker.getCustomColors().remove(0);
    }

    @Test
    public void blankOrUnreadableSavedColoursAreSkipped() {
        assertEquals(List.of(Color.web("#98C89C"), Color.web("#FF0000")),
                ControllerHelpers.customColors("#98C89C,, not a colour ,#FF0000"));
        assertEquals(List.of(), ControllerHelpers.customColors(""));
    }
}
