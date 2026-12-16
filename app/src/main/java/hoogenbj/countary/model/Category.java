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

package hoogenbj.countary.model;

import javafx.scene.paint.Color;

import java.util.List;
import java.util.Objects;

public record Category(Long id, String name, String bgColor, Kind kind, Category parent) {
    public static String DEFAULT_BACKGROUND_COLOR = "grey";

    /**
     * Shown in a category tree that has no categories yet. It isn't stored, so it has no id or kind.
     */
    public static Category placeholder() {
        return new Category(null, "<Empty>", "", null, null);
    }

    public boolean isPlaceholder() {
        return id == null;
    }

    public Color getBgColor() {
        if (bgColor.isBlank())
            return Color.web(DEFAULT_BACKGROUND_COLOR);
        else
            return Color.web(bgColor);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Category category = (Category) o;
        return id.equals(category.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
