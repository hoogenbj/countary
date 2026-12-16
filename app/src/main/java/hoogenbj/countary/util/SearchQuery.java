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

import java.util.ArrayList;
import java.util.List;

/**
 * Turns text typed in a search box into an SQLite FTS5 query, so that characters FTS5 treats as syntax
 * (quotes, apostrophes, brackets, '-', ':' and so on) are searched for like any other text.
 * <p>
 * Each word becomes a quoted FTS5 string, and all words must match. A word ending in '*' matches anything starting
 * with it. If no word ends in '*', the last word does, so results appear while the user is still typing it.
 */
public class SearchQuery {
    /**
     * An empty phrase, which matches nothing. An empty query would be an FTS5 syntax error.
     */
    static final String NOTHING = "\"\"";

    /**
     * A query for the words in the text, the last (or each starred) word matching as a prefix.
     * For example {@code O'Brien} becomes {@code "O'Brien"*} and {@code coffee sh} becomes {@code "coffee" "sh"*}.
     */
    public static String prefix(String text) {
        List<String> words = words(text);
        if (words.isEmpty())
            return NOTHING;
        boolean starred = words.stream().anyMatch(word -> word.endsWith("*"));
        List<String> terms = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            boolean isPrefix = starred ? word.endsWith("*") : i == words.size() - 1;
            terms.add(quote(stripTrailingStars(word)) + (isPrefix ? "*" : ""));
        }
        return String.join(" ", terms);
    }

    /**
     * A query for the text as one exact phrase, for example an amount such as {@code 12.50}.
     */
    public static String phrase(String text) {
        return quote(text.trim());
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        for (String word : text.trim().split("\\s+")) {
            if (!stripTrailingStars(word).isEmpty())
                words.add(word);
        }
        return words;
    }

    private static String stripTrailingStars(String word) {
        int end = word.length();
        while (end > 0 && word.charAt(end - 1) == '*')
            end--;
        return word.substring(0, end);
    }

    private static String quote(String text) {
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
