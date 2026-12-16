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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The dates of a manually created transaction, which must stay on the day picked in any time zone.
 */
public class ManualTransactionDateTest {
    @BeforeAll
    static void beforeAll() {
        new JFXPanel(); // starts the JavaFX toolkit
    }

    @Test
    public void pickedDayIsKeptEastAndWestOfUtc() {
        TimeZone defaultZone = TimeZone.getDefault();
        try {
            for (String zone : new String[]{"Pacific/Auckland", "Asia/Tokyo", "Africa/Johannesburg", "UTC",
                    "America/Los_Angeles"}) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone));
                LocalDate day = LocalDate.of(2024, 1, 10);
                LocalDateTime stored = LocalDateTime.ofInstant(
                        CreateTransactionDlgController.startOfDay(day).toInstant(), ZoneId.systemDefault());
                assertEquals(day.atStartOfDay(), stored, zone);
            }
        } finally {
            TimeZone.setDefault(defaultZone);
        }
    }
}
