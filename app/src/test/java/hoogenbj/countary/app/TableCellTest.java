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

import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.embed.swing.JFXPanel;
import javafx.scene.control.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Table cells are reused for other rows as the table scrolls, so they must not keep what an earlier row showed, and
 * must not make the screen wait while their contents are made.
 */
public class TableCellTest {
    private final ControllerHelpers helpers = new ControllerHelpers() {
    };

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    /**
     * Puts the cell in a table of these values and shows the row at the index.
     */
    private static <T> void show(TableCell<T, T> cell, TableView<T> table, int index) {
        TableRow<T> row = new TableRow<>();
        row.updateTableView(table);
        row.updateIndex(index);
        cell.updateTableView(table);
        cell.updateTableColumn(column(table));
        cell.updateTableRow(row);
        cell.updateIndex(index);
    }

    @SuppressWarnings("unchecked")
    private static <T> TableColumn<T, T> column(TableView<T> table) {
        return (TableColumn<T, T>) table.getColumns().get(0);
    }

    @SafeVarargs
    private static <T> TableView<T> table(Function<T, javafx.beans.value.ObservableValue<T>> value, T... rows) {
        TableView<T> table = new TableView<>(FXCollections.observableArrayList(rows));
        TableColumn<T, T> column = new TableColumn<>();
        column.setCellValueFactory(features -> value.apply(features.getValue()));
        table.getColumns().add(column);
        return table;
    }

    @Test
    public void textCellForgetsTheLastRow() {
        TableView<String> table = table(SimpleStringProperty::new, "Groceries", "");
        TableCell<String, String> cell = helpers.makeStringCell(column(table));
        show(cell, table, 0);
        assertEquals("Groceries", cell.getText());
        assertEquals("Groceries", cell.getTooltip().getText());

        show(cell, table, 1); // a row with no text
        assertNull(cell.getText());
        assertNull(cell.getTooltip());

        show(cell, table, 0);
        show(cell, table, 5); // past the last row: an empty cell
        assertNull(cell.getText());
        assertNull(cell.getTooltip());
    }

    @Test
    public void amountCellForgetsTheLastRow() {
        TableView<BigDecimal> table = table(SimpleObjectProperty::new, new BigDecimal("1500.00"));
        TableCell<BigDecimal, BigDecimal> cell = helpers.makeBigDecimalCell(column(table));
        show(cell, table, 0);
        assertEquals("1,500.00", cell.getText());
        assertNotNull(cell.getTooltip());

        show(cell, table, 3);
        assertNull(cell.getText());
        assertNull(cell.getTooltip());
    }

    private static void waitForUiThread() throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(done::countDown);
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }

    @Test
    public void controlThatIsReadyIsShownAtOnce() {
        ListCell<String> cell = new ListCell<>();
        Button button = new Button();
        ControllerHelpers.showWhenReady(cell, CompletableFuture.completedFuture(button), () -> true);
        assertSame(button, cell.getGraphic());
    }

    @Test
    public void controlStillBeingMadeIsShownLaterWithoutWaiting() throws Exception {
        ListCell<String> cell = new ListCell<>();
        CompletableFuture<Button> beingMade = new CompletableFuture<>();
        ControllerHelpers.showWhenReady(cell, beingMade, () -> true); // returns even though it isn't made yet
        assertNull(cell.getGraphic());

        Button button = new Button();
        beingMade.complete(button);
        waitForUiThread();
        assertSame(button, cell.getGraphic());
    }

    @Test
    public void controlForARowTheCellNoLongerShowsIsNotShown() throws Exception {
        ListCell<String> cell = new ListCell<>();
        CompletableFuture<Button> beingMade = new CompletableFuture<>();
        AtomicBoolean stillShowingThatRow = new AtomicBoolean(true);
        ControllerHelpers.showWhenReady(cell, beingMade, stillShowingThatRow::get);
        stillShowingThatRow.set(false); // scrolled: the cell now shows another row
        beingMade.complete(new Button());
        waitForUiThread();
        assertNull(cell.getGraphic());
    }
}
