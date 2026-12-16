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

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.GregorianCalendar;

/**
 * OFX dates: {@code YYYYMMDD}, optionally followed by a 24-hour time {@code HHMM} or {@code HHMMSS}, then optional
 * milliseconds {@code .XXX} and a time zone such as {@code [+2:SAST]}. The milliseconds and time zone are ignored;
 * the date and time are taken as local, like the other statement formats.
 */
public class OfxDates {

    /**
     * The date at the start of the day, ignoring any time.
     */
    public static Calendar parseDay(String value) {
        return toCalendar(date(value).atStartOfDay());
    }

    /**
     * The date and time, at the start of the day if there is no time.
     */
    public static Calendar parseDateTime(String value) {
        String digits = leadingDigits(value);
        LocalDate date = date(value);
        try {
            int hour = digits.length() >= 10 ? Integer.parseInt(digits.substring(8, 10)) : 0;
            int minute = digits.length() >= 12 ? Integer.parseInt(digits.substring(10, 12)) : 0;
            int second = digits.length() >= 14 ? Integer.parseInt(digits.substring(12, 14)) : 0;
            return toCalendar(LocalDateTime.of(date, LocalTime.of(hour, minute, second)));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(String.format("\"%s\" is not a valid OFX date and time", value), e);
        }
    }

    private static LocalDate date(String value) {
        String digits = leadingDigits(value);
        if (digits.length() < 8)
            throw new IllegalArgumentException(String.format("\"%s\" is not an OFX date (YYYYMMDD)", value));
        try {
            return LocalDate.of(Integer.parseInt(digits.substring(0, 4)), Integer.parseInt(digits.substring(4, 6)),
                    Integer.parseInt(digits.substring(6, 8)));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(String.format("\"%s\" is not a valid OFX date", value), e);
        }
    }

    private static String leadingDigits(String value) {
        String trimmed = value == null ? "" : value.trim();
        int end = 0;
        while (end < trimmed.length() && Character.isDigit(trimmed.charAt(end)) && trimmed.charAt(end) < 128)
            end++;
        return trimmed.substring(0, end);
    }

    private static Calendar toCalendar(LocalDateTime dateTime) {
        return GregorianCalendar.from(dateTime.atZone(ZoneId.systemDefault()));
    }
}
