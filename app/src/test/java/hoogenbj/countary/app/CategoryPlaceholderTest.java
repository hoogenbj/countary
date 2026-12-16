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

import hoogenbj.countary.model.Category;
import hoogenbj.countary.model.CategoryLiteHolder;
import hoogenbj.countary.model.DataModel;
import hoogenbj.countary.model.Kind;
import javafx.embed.swing.JFXPanel;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import org.jmock.Expectations;
import org.jmock.junit5.JUnit5Mockery;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The {@code <Empty>} placeholder shown when there are no categories is not a category that can be chosen.
 */
public class CategoryPlaceholderTest {
    @RegisterExtension
    JUnit5Mockery context = new JUnit5Mockery();

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    @Test
    @SuppressWarnings("unchecked")
    public void pickerDoesNotOfferThePlaceholder() throws Exception {
        DataModel model = context.mock(DataModel.class);
        context.checking(new Expectations() {{
            allowing(model).getCategoryRoots(Kind.Monthly);
            will(returnValue(new ArrayList<Category>()));
        }});
        List<Object[]> choices = new ArrayList<>();
        CategoryLiteTreeView picker = CategoryLiteTreeView.getInstance(model, Kind.Monthly, null,
                (category, isLeaf) -> choices.add(new Object[]{category, isLeaf}));
        Field field = CategoryLiteTreeView.class.getDeclaredField("treeView");
        field.setAccessible(true);
        TreeView<CategoryLiteHolder> treeView = (TreeView<CategoryLiteHolder>) field.get(picker);
        TreeItem<CategoryLiteHolder> placeholder = treeView.getRoot().getChildren().get(0);
        assertTrue(placeholder.getValue().getCategory().isPlaceholder());

        treeView.getSelectionModel().select(placeholder);

        assertEquals(1, choices.size());
        assertNull(choices.get(0)[0]); // no category chosen, so the dialog's OK stays disabled
        assertEquals(false, choices.get(0)[1]);
    }
}
