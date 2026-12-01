package org.example.sourcecodeanalyser.analyzer.frontend;

import com.caoccao.javet.swc4j.span.Swc4jSpan;

import java.util.ArrayList;
import java.util.List;

/**
 * Maps SWC4J spans onto the original source text.
 *
 * <p>SWC4J span offsets are 0-based Unicode <b>code point</b> indices (not UTF-16 units),
 * so slicing a Java {@link String} directly would misalign as soon as the file contains
 * a supplementary character such as an emoji. This class converts correctly.</p>
 */
public final class SourceIndex {

    private final String text;
    private final boolean hasSupplementary;
    private final int[] lineStartsCp;

    public SourceIndex(String text) {
        this.text = text == null ? "" : text;
        this.hasSupplementary = this.text.length() != this.text.codePointCount(0, this.text.length());

        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        int cp = 0;
        for (int i = 0; i < this.text.length(); ) {
            int c = this.text.codePointAt(i);
            i += Character.charCount(c);
            cp++;
            if (c == '\n') {
                starts.add(cp);
            }
        }
        lineStartsCp = starts.stream().mapToInt(Integer::intValue).toArray();
    }

    public String slice(Swc4jSpan span) {
        if (span == null || text.isEmpty()) {
            return "";
        }
        int start = toCharIndex(span.getStart());
        int end = toCharIndex(span.getEnd());
        if (start < 0 || end > text.length() || start > end) {
            return "";
        }
        return text.substring(start, end);
    }

    /** Converts a code point index to a UTF-16 index into the source text. */
    public int toCharIndex(int codePointIndex) {
        if (!hasSupplementary) {
            return codePointIndex;
        }
        try {
            return text.offsetByCodePoints(0, codePointIndex);
        } catch (IndexOutOfBoundsException exception) {
            return text.length() + 1;
        }
    }

    /** 1-based line of the span start. */
    public int startLine(Swc4jSpan span) {
        return lineOf(span == null ? 0 : span.getStart());
    }

    /** 1-based line of the last character of the span (end is exclusive). */
    public int endLine(Swc4jSpan span) {
        if (span == null) {
            return 1;
        }
        return lineOf(Math.max(span.getStart(), span.getEnd() - 1));
    }

    private int lineOf(int codePointIndex) {
        int low = 0;
        int high = lineStartsCp.length - 1;
        int line = 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (lineStartsCp[mid] <= codePointIndex) {
                line = mid + 1;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }
        return line;
    }
}
