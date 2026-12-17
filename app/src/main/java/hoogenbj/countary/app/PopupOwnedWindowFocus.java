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
import javafx.collections.ListChangeListener;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Works around a JavaFX problem with windows opened from a drop-down, such as a colour picker's "Custom Color..."
 * window. That window belongs to the drop-down, which closes first, so when the window itself closes Windows has no
 * owner to go back to and brings some other application to the front. This puts the app window that the drop-down
 * belonged to back in front instead.
 */
public class PopupOwnedWindowFocus {
    private static final Object HANDLED = new Object();

    /**
     * Call once, when the app starts.
     */
    public static void install() {
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window added : change.getAddedSubList())
                    watch(added);
            }
        });
    }

    static void watch(Window window) {
        if (!(window instanceof Stage stage) || !(stage.getOwner() instanceof PopupWindow popup))
            return;
        // The same window is shown again each time, so only add the handler once.
        if (stage.getProperties().putIfAbsent(HANDLED, HANDLED) != null)
            return;
        stage.addEventHandler(WindowEvent.WINDOW_HIDDEN, event -> Platform.runLater(() -> bringToFront(popup)));
    }

    /**
     * The app window that a drop-down (perhaps inside another drop-down) belongs to.
     */
    static Window appWindow(Window window) {
        while (window instanceof PopupWindow popup)
            window = popup.getOwnerWindow();
        return window;
    }

    private static void bringToFront(PopupWindow popup) {
        Window window = appWindow(popup);
        if (window == null || !window.isShowing())
            return;
        if (window instanceof Stage stage)
            stage.toFront();
        window.requestFocus();
    }
}
