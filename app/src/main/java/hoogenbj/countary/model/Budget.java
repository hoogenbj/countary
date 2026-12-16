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

import java.util.Objects;

/**
 * A budget. Two budgets are the same budget if they have the same id, even if one was read before the other was
 * renamed or hidden: the screens keep budgets for a long time, and budget items carry a copy of theirs.
 */
public record Budget(Long id, Long copyBudgetId, String name, Kind kind, Boolean hidden) {
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Budget that)) return false;
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
