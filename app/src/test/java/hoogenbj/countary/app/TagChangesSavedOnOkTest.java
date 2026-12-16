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

import hoogenbj.countary.model.*;
import javafx.embed.swing.JFXPanel;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import org.jmock.Expectations;
import org.jmock.Sequence;
import org.jmock.States;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

/**
 * In the tagging dialogs, tag changes are saved on OK and forgotten on Cancel. Elsewhere they are saved at once.
 */
public class TagChangesSavedOnOkTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    private final Item item = new Item(1L, "Food", Kind.Monthly, null);
    private final Tag weekly = new Tag(1L, "weekly");
    private final Tag fresh = new Tag(2L, "fresh");
    private DataModel model;
    private States okPressed;

    @BeforeEach
    void setUp() throws Exception {
        model = context.mock(DataModel.class);
        okPressed = context.states("ok").startsAs("no");
        context.checking(new Expectations() {{
            allowing(model).getTagsForItem(item);
            will(returnValue(Set.of(weekly)));
            allowing(model).getTags();
            will(returnValue(List.of(new TagHolder(weekly.name(), weekly.id()), new TagHolder(fresh.name(), fresh.id()))));
            allowing(model).searchTags(with(any(String.class)), with(any(String.class)));
            will(returnValue(Set.of()));
            allowing(model).getTag("fresh");
            will(returnValue(fresh));
        }});
    }

    /**
     * Removes the item's tag by clicking its 'x', then adds another by typing its name and pressing Enter.
     */
    private static void removeTagAndAddAnother(TaggingControl control) throws Exception {
        GridPane tagGroup = (GridPane) control.lookup("#tagGroup");
        TagControl shown = (TagControl) tagGroup.getChildren().get(0);
        Method closeTag = TaggingControl.class.getDeclaredMethod("closeTag", TagControl.class);
        closeTag.setAccessible(true);
        closeTag.invoke(control, shown);

        TextField tagText = (TextField) control.lookup("#tagText");
        tagText.setText("fresh");
        tagText.fireEvent(new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
    }

    @Test
    public void changesAreSavedInOrderOnOk() throws Exception {
        Sequence order = context.sequence("order");
        context.checking(new Expectations() {{
            oneOf(model).deleteTagForItem(item, weekly.id());
            when(okPressed.is("yes"));
            inSequence(order);
            oneOf(model).createTagForItemIfNotExist(item, fresh);
            when(okPressed.is("yes"));
            inSequence(order);
        }});
        TaggingControl control = TaggingControl.getInstanceSavedOnRequest(null, model, Set.of(item));
        removeTagAndAddAnother(control); // nothing may be saved yet

        okPressed.become("yes");
        control.saveChanges();
        control.saveChanges(); // already saved, so nothing more
    }

    @Test
    public void nothingIsSavedOnCancel() throws Exception {
        TaggingControl control = TaggingControl.getInstanceSavedOnRequest(null, model, Set.of(item));
        removeTagAndAddAnother(control);
        // Cancel: saveChanges isn't called, and the mock fails the test if anything was saved.
    }

    @Test
    public void outsideADialogChangesAreSavedAtOnce() throws Exception {
        context.checking(new Expectations() {{
            oneOf(model).deleteTagForItem(item, weekly.id());
            oneOf(model).createTagForItemIfNotExist(item, fresh);
        }});
        removeTagAndAddAnother(TaggingControl.getInstance(null, model, Set.of(item)));
    }
}
