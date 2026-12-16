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

package hoogenbj.countary.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

public class OfxDatesTest {
    @TempDir
    Path tempDir;

    private static LocalDateTime local(Calendar calendar) {
        return LocalDateTime.ofInstant(calendar.toInstant(), ZoneId.systemDefault());
    }

    @Test
    public void timeUsesA24HourClock() {
        assertEquals(LocalDateTime.of(2025, 1, 6, 12, 25, 1), local(OfxDates.parseDateTime("20250106122501")));
        assertEquals(LocalDateTime.of(2025, 1, 6, 0, 25, 1), local(OfxDates.parseDateTime("20250106002501")));
        assertEquals(LocalDateTime.of(2025, 1, 6, 23, 59, 0), local(OfxDates.parseDateTime("202501062359")));
    }

    @Test
    public void millisecondsAndTimeZoneAreIgnored() {
        assertEquals(LocalDateTime.of(2025, 1, 6, 13, 25, 1),
                local(OfxDates.parseDateTime("20250106132501.000[+2:SAST]")));
    }

    @Test
    public void dateWithoutTimeIsTheStartOfTheDay() {
        assertEquals(LocalDateTime.of(2025, 1, 31, 0, 0), local(OfxDates.parseDateTime("20250131")));
        assertEquals(LocalDateTime.of(2025, 1, 31, 0, 0), local(OfxDates.parseDay("20250131232020")));
    }

    @Test
    public void invalidDatesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> OfxDates.parseDay("2025013"));
        assertThrows(IllegalArgumentException.class, () -> OfxDates.parseDay("20251301"));
        assertThrows(IllegalArgumentException.class, () -> OfxDates.parseDateTime("20250106250000"));
    }

    @Test
    public void ofx2TransactionDates() throws Exception {
        String ofx = Files.readString(Path.of(Objects.requireNonNull(
                getClass().getResource("CapitecBankTransactionHistory_OFX2.ofx")).toURI()), StandardCharsets.UTF_8);
        ofx = ofx.replace("<DTUSER>20250106132501</DTUSER>", "<DTUSER>20250106122501</DTUSER>") // half past noon
                .replace("<DTUSER>20250107053608</DTUSER>", "") // DTUSER is optional
                .replace("<DTUSER>20250131232020</DTUSER>", "<DTUSER>20250131</DTUSER>"); // date only
        Path file = Files.writeString(tempDir.resolve("statement.ofx"), ofx, StandardCharsets.UTF_8);
        List<ParsedStatement.Line> lines = new OFX2StatementParser().parse(file.toUri()).getLines();
        assertEquals(LocalDateTime.of(2025, 1, 6, 12, 25, 1), local(lines.get(0).getTransactionDate()));
        assertNull(lines.get(1).getTransactionDate());
        assertEquals(LocalDateTime.of(2025, 1, 7, 0, 0), local(lines.get(1).getPostedOn()));
        assertEquals(LocalDateTime.of(2025, 1, 31, 0, 0), local(lines.get(2).getTransactionDate()));
    }
}
