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

package hoogenbj.countary.util.ofx;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the SGML body of an OFX 1 file into a tree of tags.
 * <p>
 * In OFX 1 an aggregate ({@code <STMTTRN>}) always has a closing tag, while an element ({@code <MEMO>Coffee}) has a
 * value and its closing tag is optional. Line breaks don't matter: a file may have one tag per line, several on a
 * line, or everything on one line. A tag with no value is an aggregate if it is closed later, and otherwise an empty
 * element, such as {@code <MEMO>} in a transaction without a description.
 */
public class Sgml {
    private static final Pattern TOKEN = Pattern.compile("<(/?)([A-Za-z0-9._]+)>([^<]*)");

    public static ComplexTag parse(String body) {
        ComplexTag root = new ComplexTag("ROOT");
        Deque<ComplexTag> open = new ArrayDeque<>();
        open.push(root);
        String previousElement = null;
        Matcher token = TOKEN.matcher(body);
        while (token.find()) {
            boolean closing = !token.group(1).isEmpty();
            String name = token.group(2);
            String value = token.group(3).trim();
            if (closing) {
                // The optional closing tag of the element just read, as in <MEMO>Coffee</MEMO>.
                if (!name.equals(previousElement))
                    close(open, name);
                previousElement = null;
            } else if (!value.isEmpty()) {
                open.peek().getChildren().add(new SimpleTag(name, value));
                previousElement = name;
            } else {
                ComplexTag aggregate = new ComplexTag(name);
                open.peek().getChildren().add(aggregate);
                open.push(aggregate);
                previousElement = null;
            }
        }
        while (open.size() > 1)
            emptyElement(open);
        return root;
    }

    /**
     * Closes the named aggregate. Tags opened inside it and never closed were empty elements. A closing tag that
     * matches nothing open is ignored.
     */
    private static void close(Deque<ComplexTag> open, String name) {
        ComplexTag root = open.peekLast();
        boolean isOpen = open.stream().anyMatch(tag -> tag != root && tag.getName().equals(name));
        if (!isOpen)
            return;
        while (!open.peek().getName().equals(name))
            emptyElement(open);
        open.pop();
    }

    /**
     * The innermost open tag was never closed, so it is an empty element: whatever was read after it belongs to its
     * parent.
     */
    private static void emptyElement(Deque<ComplexTag> open) {
        ComplexTag unclosed = open.pop();
        List<Tag> siblings = open.peek().getChildren();
        int index = siblings.lastIndexOf(unclosed);
        List<Tag> replacement = new ArrayList<>();
        replacement.add(new SimpleTag(unclosed.getName(), ""));
        replacement.addAll(unclosed.getChildren());
        siblings.remove(index);
        siblings.addAll(index, replacement);
    }

    /**
     * The first aggregate with this name, searching depth first.
     */
    public static Optional<ComplexTag> find(ComplexTag tag, String name) {
        for (Tag child : tag.getChildren()) {
            if (child instanceof ComplexTag complex) {
                if (complex.getName().equals(name))
                    return Optional.of(complex);
                Optional<ComplexTag> found = find(complex, name);
                if (found.isPresent())
                    return found;
            }
        }
        return Optional.empty();
    }

    /**
     * The values of the elements directly in this aggregate, by name; the first wins if a name repeats. An aggregate
     * that was opened and closed with nothing in it, such as {@code <MEMO></MEMO>}, is an empty value.
     */
    public static Map<String, String> values(ComplexTag tag) {
        Map<String, String> values = new HashMap<>();
        for (Tag child : tag.getChildren()) {
            if (child instanceof SimpleTag simple)
                values.putIfAbsent(simple.getName(), simple.getContent());
            else if (child instanceof ComplexTag complex && complex.getChildren().isEmpty())
                values.putIfAbsent(complex.getName(), "");
        }
        return values;
    }
}
