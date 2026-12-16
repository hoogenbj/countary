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

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SearchQueryTest {
    @Test
    public void lastWordIsAPrefix() {
        assertEquals("\"coffee\"*", SearchQuery.prefix("coffee"));
        assertEquals("\"coffee\" \"sh\"*", SearchQuery.prefix("  coffee   sh "));
    }

    @Test
    public void starredWordsAreThePrefixes() {
        assertEquals("\"cof\"* \"shop\"", SearchQuery.prefix("cof* shop"));
        assertEquals("\"cof\"*", SearchQuery.prefix("cof**"));
    }

    @Test
    public void quotesAndApostrophesAreText() {
        assertEquals("\"O'Brien\"*", SearchQuery.prefix("O'Brien"));
        assertEquals("\"5\"\"\"*", SearchQuery.prefix("5\""));
        assertEquals("\"(a\" \"OR\" \"b)\"*", SearchQuery.prefix("(a OR b)"));
    }

    @Test
    public void noWordsMatchesNothing() {
        assertEquals(SearchQuery.NOTHING, SearchQuery.prefix("   "));
        assertEquals(SearchQuery.NOTHING, SearchQuery.prefix("**"));
    }

    @Test
    public void phrase() {
        assertEquals("\"12.5\"", SearchQuery.phrase(" 12.5 "));
    }
}
