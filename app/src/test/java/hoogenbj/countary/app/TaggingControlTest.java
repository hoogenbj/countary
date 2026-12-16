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
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.embed.swing.JFXPanel;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.jmock.lib.concurrent.Synchroniser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * On the Items screen every row has its own TaggingControl, and all of them share one list of tags.
 */
public class TaggingControlTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery() {{
        setThreadingPolicy(new Synchroniser()); // the controls run on the JavaFX thread
    }};

    private static final Category category = new Category(1L, "Food", "", Kind.Monthly, null);
    private static final Item itemA = new Item(1L, "Groceries", Kind.Monthly, category);
    private static final Item itemB = new Item(2L, "Takeaways", Kind.Monthly, category);
    private static final Tag food = new Tag(10L, "food");

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    private interface FxAction {
        void run() throws Exception;
    }

    private static void onFxThread(FxAction action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(10, TimeUnit.SECONDS);
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(TaggingControl control, String name) throws Exception {
        Field field = TaggingControl.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(control);
    }

    private static void invoke(TaggingControl control, String name, Class<?> type, Object argument) throws Exception {
        Method method = TaggingControl.class.getDeclaredMethod(name, type);
        method.setAccessible(true);
        try {
            method.invoke(control, argument);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause)
                throw cause;
            throw (Error) e.getCause();
        }
    }

    /** Picks the tag from the control's popup list, as a user would. */
    private static void pickTag(TaggingControl control, TagHolder tag) throws Exception {
        ListView<TagHolder> listView = field(control, "listView");
        listView.getSelectionModel().select(tag);
    }

    /** Clicks the 'x' on the control's chip for the tag. */
    private static void closeTag(TaggingControl control, TagHolder tag) throws Exception {
        Map<TagHolder, TagControl> tags = field(control, "tags");
        invoke(control, "closeTag", TagControl.class, tags.get(tag));
    }

    @Test
    public void closingATagOnlyUntagsThatControlsItem() throws Exception {
        DataModel model = context.mock(DataModel.class);
        UserInterface ui = context.mock(UserInterface.class);
        TagHolder sharedFood = new TagHolder(food.name(), food.id());
        ObservableList<TagHolder> sharedList = FXCollections.observableArrayList(sharedFood);
        context.checking(new Expectations() {{
            allowing(model).getTagsForItem(with(any(Item.class)));
            will(returnValue(Set.of()));
            allowing(model).getTag(food.name());
            will(returnValue(food));
            allowing(model).createTagForItemIfNotExist(with(any(Item.class)), with(any(Tag.class)));
            oneOf(model).deleteTagForItem(itemA, food.id());
            never(model).deleteTagForItem(itemB, food.id());
        }});
        onFxThread(() -> {
            TaggingControl controlA = TaggingControl.getInstance(ui, model, Set.of(itemA), sharedList);
            TaggingControl controlB = TaggingControl.getInstance(ui, model, Set.of(itemB), sharedList);
            pickTag(controlA, sharedFood);
            pickTag(controlB, sharedFood);
            closeTag(controlA, sharedFood);
        });
    }

    @Test
    public void enteringAnExistingTagDoesNotDuplicateItInTheSharedList() throws Exception {
        DataModel model = context.mock(DataModel.class);
        UserInterface ui = context.mock(UserInterface.class);
        ObservableList<TagHolder> sharedList = FXCollections.observableArrayList(new TagHolder(food.name(), food.id()));
        context.checking(new Expectations() {{
            allowing(model).getTagsForItem(with(any(Item.class)));
            will(returnValue(Set.of()));
            allowing(model).getTag(food.name());
            will(returnValue(food));
            oneOf(model).createTagForItemIfNotExist(itemA, food);
            allowing(model).searchTags(with(any(String.class)), with(any(String.class))); // typing searches
            will(returnValue(Set.of(food.id())));
        }});
        onFxThread(() -> {
            TaggingControl control = TaggingControl.getInstance(ui, model, Set.of(itemA), sharedList);
            TextField tagText = field(control, "tagText");
            tagText.setText(food.name());
            invoke(control, "onKeyReleased", KeyEvent.class, new KeyEvent(KeyEvent.KEY_RELEASED, "", "",
                    KeyCode.ENTER, false, false, false, false));
        });
        assertEquals(List.of(food.id()), sharedList.stream().map(TagHolder::getId).toList());
    }
}
