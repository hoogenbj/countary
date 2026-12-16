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

import java.math.BigDecimal;
import java.util.List;

import static hoogenbj.countary.app.CalculateDlgController.average;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class CalculateDlgControllerTest {

    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    private static List<BigDecimal> amounts(String... values) {
        return java.util.Arrays.stream(values).map(BigDecimal::new).toList();
    }

    @Test
    public void averagesItsOwnValues() {
        // Two budget items with planned 100 and 200, actual 50 and 60.
        assertEquals(0, new BigDecimal("150").compareTo(average(amounts("100.00", "200.00"))));
        assertEquals(0, new BigDecimal("55").compareTo(average(amounts("50.00", "60.00"))));
    }

    @Test
    public void averageRoundsDown() {
        assertEquals(new BigDecimal("33.33"), average(amounts("100.00", "0.00", "0.00")));
    }

    @Test
    public void averageOfNothingIsZero() {
        assertEquals(BigDecimal.ZERO, average(List.of()));
    }
}
