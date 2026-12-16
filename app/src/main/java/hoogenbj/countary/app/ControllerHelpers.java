/*
 * Copyright (c) 2022. Johan Hoogenboezem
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

import hoogenbj.countary.model.BudgetHolder;
import hoogenbj.countary.model.BudgetItemHolder;
import hoogenbj.countary.util.ParseUtils;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import static hoogenbj.countary.util.ParseUtils.DECIMAL_FORMAT_SYMBOLS;

public interface ControllerHelpers {

    default Node getLabeledNode(String s) {
        Label label = new Label(s);
        label.setAlignment(Pos.CENTER);
        Font bigFont = new Font(18);
        label.setFont(bigFont);
        anchorLayout(label);
        return label;
    }

    default <S> TableCell<S, String> makeStringCell(TableColumn<S, String> tableColumn) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                // Cells are reused for other rows, so clear what the last row showed.
                setText(null);
                setTooltip(null);
                if (!empty && item != null && !item.isEmpty()) {
                    setText(item);
                    setTooltip(new Tooltip(item));
                }
            }
        };
    }

    default <S> TableCell<S, BigDecimal> makeBigDecimalCell(TableColumn<S, BigDecimal> tableColumn) {
        return new TableCell<>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                this.setText(null);
                this.setGraphic(null);
                this.setTooltip(null);
                if (!empty && item != null) {
                    setText(ParseUtils.formatBigDecimal(item));
                    setTooltip(new Tooltip(item.toString()));
                }
            }
        };
    }

    /**
     * A cell with the row's delete button. The button may still be being made (for example while the database is
     * asked whether the row can be deleted); it appears when ready, without the screen waiting for it.
     */
    default <S, T> TableCell<S, T> makeDeleteButton(TableColumn<S, T> tableColumn,
                                                    Function<S, CompletableFuture<Button>> buttonGraphicMaker) {
        return new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                this.setText(null);
                this.setGraphic(null);
                if (!empty && item != null) {
                    S itemHolder = getTableRow().getItem();
                    if (itemHolder != null)
                        showWhenReady(this, buttonGraphicMaker.apply(itemHolder),
                                () -> !isEmpty() && getTableRow().getItem() == itemHolder);
                }
            }
        };
    }

    /**
     * Shows the node in the cell once it has been made, on the UI thread, if the cell still shows the row it was made
     * for (cells are reused as the table scrolls). A failure to make it goes to the error dialog.
     */
    static void showWhenReady(Cell<?> cell, CompletableFuture<? extends Node> node, BooleanSupplier stillWanted) {
        if (node.isDone() && !node.isCompletedExceptionally() && !node.isCancelled()) {
            cell.setGraphic(node.join());
            return;
        }
        node.whenComplete((made, error) -> Platform.runLater(() -> {
            if (error != null)
                throw new RuntimeException("Unable to show a control in the table", error);
            if (stillWanted.getAsBoolean())
                cell.setGraphic(made);
        }));
    }

    default void anchorLayout(Node node) {
        AnchorPane.setTopAnchor(node, 0.0);
        AnchorPane.setLeftAnchor(node, 0.0);
        AnchorPane.setBottomAnchor(node, 0.0);
        AnchorPane.setRightAnchor(node, 0.0);
    }

    default Node makeBusyIndicator() {
        ProgressIndicator busy = new ProgressIndicator();
        busy.setMaxHeight(50);
        busy.setMaxWidth(50);
        VBox vbox = new VBox(busy);
        vbox.setAlignment(Pos.CENTER);
        anchorLayout(vbox);
        return vbox;
    }

    default void manageCustomColors(Settings settings, ColorPicker colorPicker) {
        colorPicker.getCustomColors().addAll(customColors(settings.getCustomColors()));
        // Saved on every change, including removing the last one, which saves an empty list.
        colorPicker.getCustomColors().addListener((ListChangeListener<? super Color>) change ->
                settings.setCustomColors(String.join(",",
                        change.getList().stream().map(ParseUtils::toRGBCode).toList())));
    }

    /**
     * The saved custom colours, such as "#98C89C,#FF0000". A blank or unreadable entry is skipped.
     */
    static List<Color> customColors(String saved) {
        List<Color> colors = new ArrayList<>();
        if (saved == null)
            return colors;
        for (String color : saved.split(",")) {
            if (color.isBlank())
                continue;
            try {
                colors.add(Color.web(color.trim()));
            } catch (IllegalArgumentException e) {
                // Not a colour; leave it out.
            }
        }
        return colors;
    }

    default <T> StringConverter<BigDecimal> getDecimalStringConverter(TableCell<T, BigDecimal> cell) {
        return new StringConverter<>() {
            final DecimalFormat format = new DecimalFormat(DECIMAL_FORMAT_SYMBOLS, DecimalFormatSymbols.getInstance(Locale.ENGLISH));

            public String toString(BigDecimal object) {
                return format.format(object);
            }

            public BigDecimal fromString(String string) {
                try {
                    Number number = format.parse(string);
                    if (number instanceof Long)
                        return new BigDecimal((Long) number);
                    else if (number instanceof Double)
                        return BigDecimal.valueOf((Double) number);
                    else
                        throw new IllegalStateException("Unexpected value: " + number);
                } catch (Throwable e) {
                    cell.cancelEdit();
                    throw new RuntimeException("Unexpected error editing planned value", e);
                }
            }
        };
    }

    default StringConverter<BudgetHolder> getBudgetStringConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(BudgetHolder object) {
                if (object != null) return object.getName();
                else
                    return null;
            }

            @Override
            public BudgetHolder fromString(String string) {
                return null;
            }
        };
    }

    default StringConverter<BudgetItemHolder> getBudgetItemStringConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(BudgetItemHolder object) {
                if (object != null) return object.getName();
                else
                    return null;
            }

            @Override
            public BudgetItemHolder fromString(String string) {
                return null;
            }
        };
    }
}
