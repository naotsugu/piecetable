/*
 * Copyright 2022-2024 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.mammb.code.piecetable.text;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The test of {@link RowIndex}.
 * @author Naotsugu Kobayashi
 */
class RowIndexTest {

    @Test
    void add() {

        var index = RowIndex.of();

        index.add("a".getBytes());
        // a
        assertEquals(1, index.rowLengths().length);
        assertEquals(1, index.rowLengths()[0]);      // |a|

        index.add("b".getBytes());
        // ab
        assertEquals(1, index.rowLengths().length);
        assertEquals(2, index.rowLengths()[0]);      // |a|b|

        index.add("\n".getBytes());
        // ab$
        assertEquals(2, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);      // |a|b|$|
        assertEquals(0, index.rowLengths()[1]);      // |

        index.add("cd".getBytes());
        // ab$cd
        assertEquals(2, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);      // |a|b|$|
        assertEquals(2, index.rowLengths()[1]);      // |c|d|

        index.add("ef\n\ngh".getBytes());
        // ab$cdef$$ij
        assertEquals(4, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);      // |a|b|$|
        assertEquals(5, index.rowLengths()[1]);      // |c|d|e|f|$|
        assertEquals(1, index.rowLengths()[2]);      // |$|
        assertEquals(2, index.rowLengths()[3]);      // |g|h|

    }

    @Test
    void get() {
        var index = RowIndex.of(5, 0, null);
        index.add("ab\n\ncde\nf\ng\nhi\njkl\nmn".getBytes());
        assertEquals(0, index.get(0));  // |a|b|$|    3    3
        assertEquals(3, index.get(1));  // |$|        1    4
        assertEquals(4, index.get(2));  // |c|d|e|$|  4    8
        assertEquals(8, index.get(3));  // |f|$|      2   10
        assertEquals(10, index.get(4));  // |g|$|      2   12
        assertEquals(12, index.get(5));  // |h|i|$|    3   15
        assertEquals(15, index.get(6));  // |j|k|l|$|  4   19
        assertEquals(19, index.get(7));  // |m|n|      2   21

        assertEquals(2, index.stCache().length);
        assertEquals(0, index.stCache()[0]);
        assertEquals(12, index.stCache()[1]);
    }

    @Test
    void insert() {
        var index = RowIndex.of(5, 0, null);
        index.add("ab\ncde\nfg\nhij\nk".getBytes());
        assertEquals(5, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);
        assertEquals(4, index.rowLengths()[1]);
        assertEquals(3, index.rowLengths()[2]);
        assertEquals(4, index.rowLengths()[3]);
        assertEquals(1, index.rowLengths()[4]);
        // |a|b|$|                    |a|b|$|
        // |c|d|e|$|   |1|2|$|        |c|d|1|2|$|
        //     ^------ |3|4|$|        |3|4|$|
        //             |5|6|          |5|6|e|$|
        // |f|g|$|                    |f|g|$|
        // |h|i|j|$|                  |h|i|j|$|
        // |k|                        |k|
        index.insert(1, 2, "12\n24\n56".getBytes());

        assertEquals(7, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);
        assertEquals(5, index.rowLengths()[1]);
        assertEquals(3, index.rowLengths()[2]);
        assertEquals(4, index.rowLengths()[3]);
        assertEquals(3, index.rowLengths()[4]);
        assertEquals(4, index.rowLengths()[5]);
        assertEquals(1, index.rowLengths()[6]);
    }

    @Test
    void insertMono() {
        var index = RowIndex.of(5, 0, null);
        index.insert(0, 0, "abc".getBytes());
        assertEquals(1, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);
    }

    @Test
    void insertDelete() {
        var index = RowIndex.of(5, 0, null);
        index.insert(0, 0, "abc".getBytes());
        index.delete(0, 0, 3);
        assertEquals(1, index.rowLengths().length);
        assertEquals(0, index.rowLengths()[0]);
        index.insert(0, 0, "123".getBytes());
        index.delete(0, 0, 3);
        assertEquals(1, index.rowLengths().length);
        assertEquals(0, index.rowLengths()[0]);
    }

    @Test
    void deleteEnd() {
        var index = RowIndex.of(5, 0, null);
        index.add("12".getBytes());
        index.delete(0, 1, 1);
        assertEquals(1, index.rowLengths().length);
        assertEquals(1, index.rowLengths()[0]);

        index.delete(0, 0, 1);
        assertEquals(1, index.rowLengths().length);
        assertEquals(0, index.rowLengths()[0]);
    }

    @Test
    void deleteEnd2() {
        var index = RowIndex.of(5, 0, null);
        index.add("abc\n12".getBytes());
        index.delete(1, 1, 1);
        assertEquals(2, index.rowLengths().length);
        assertEquals(4, index.rowLengths()[0]);
        assertEquals(1, index.rowLengths()[1]);
    }

    @Test
    void deleteWithinSingleLine() {
        var index = RowIndex.of(5, 0, null);
        index.add("abcd\n".getBytes());
        index.delete(0, 1, 2);
        // abcd$ -> ad$
        assertEquals(2, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);
        assertEquals(0, index.rowLengths()[1]);
        index.delete(0, 0, 3);
        // ad$ ->
        assertEquals(1, index.rowLengths().length);
        assertEquals(0, index.rowLengths()[0]);
    }

    @Test
    void deleteAcrossMultipleLines() {
        var index = RowIndex.of(5, 0, null);
        index.add("ab\ncd\nef\ngh\n".getBytes());
        index.delete(0, 1, 6);
        assertEquals(3, index.rowLengths().length);
        assertEquals(3, index.rowLengths()[0]);
        assertEquals(3, index.rowLengths()[1]);
        assertEquals(0, index.rowLengths()[2]);
    }

    @Test
    void rowSizeWithInsertAndDelete() {

        var index = RowIndex.of(5, 0, null);
        assertEquals(1, index.rowSize());

        index.insert(0, 0, "aaa\nbbb\nccc".getBytes(StandardCharsets.UTF_8));
        assertEquals(3, index.rowSize());

        int[] rowLengths = index.rowLengths();
        assertEquals(3, rowLengths.length);
        assertEquals(4, rowLengths[0]);
        assertEquals(4, rowLengths[1]);
        assertEquals(3, rowLengths[2]);

        assertEquals(0, index.get(0));
        assertEquals(4, index.get(1));
        assertEquals(8, index.get(2));

        index.delete(0, 0, 8);
        // aaa$bbb$ccc -> ccc
        // ^^^^^^^^
        // -------------------------
        // aaa$ : 4       ccc : 3
        // bbb$ : 4
        // ccc  : 3
        assertEquals(1, index.rowSize());

        rowLengths = index.rowLengths();
        assertEquals(1, rowLengths.length);
        assertEquals(3, rowLengths[0]);

        assertEquals(0, index.get(0));

    }

    @Test
    void rowSizeWithInsertAndDelete2() {

        var index = RowIndex.of(5, 0, null);
        assertEquals(1, index.rowSize());

        index.insert(0, 0, "aaa\nbbb\nccc".getBytes(StandardCharsets.UTF_8));
        assertEquals(3, index.rowSize());

        index.delete(0, 1, 8);
        // aaa$bbb$ccc -> acc
        //  ^^^^^^^^
        // -------------------------
        // aaa$ : 4       acc : 3
        // bbb$ : 4
        // ccc  : 3
        assertEquals(1, index.rowSize());

        int[] rowLengths = index.rowLengths();
        assertEquals(1, rowLengths.length);
        assertEquals(3, rowLengths[0]);

        assertEquals(0, index.get(0));

    }

    @Test
    void rowSizeWithInsertAndDelete3() {

        var index = RowIndex.of(5, 0, null);
        assertEquals(1, index.rowSize());

        index.insert(0, 0, "aaa\nbbb\nccc".getBytes(StandardCharsets.UTF_8));
        assertEquals(3, index.rowSize());

        index.delete(0, 3, 8);
        // aaa$bbb$ccc -> acc
        //    ^^^^^^^^
        // -------------------------
        // aaa$ : 4       aaa : 3
        // bbb$ : 4
        // ccc  : 3
        assertEquals(1, index.rowSize());

        int[] rowLengths = index.rowLengths();
        assertEquals(1, rowLengths.length);
        assertEquals(3, rowLengths[0]);

        assertEquals(0, index.get(0));

    }

    @Test
    void rowSizeWithInsertAndDelete4() {

        var index = RowIndex.of(5, 0, null);
        assertEquals(1, index.rowSize());

        index.insert(0, 0, "aaa\nbbb\nccc".getBytes(StandardCharsets.UTF_8));
        assertEquals(3, index.rowSize());

        index.delete(1, 0, 7);
        // aaa$bbb$ccc -> aaa$
        //     ^^^^^^^
        // -------------------------
        // aaa$ : 4       aaa$ : 4
        // bbb$ : 4            : 1
        // ccc  : 3
        assertEquals(2, index.rowSize());

        int[] rowLengths = index.rowLengths();
        assertEquals(2, rowLengths.length);
        assertEquals(4, rowLengths[0]);
        assertEquals(0, rowLengths[1]);

        assertEquals(0, index.get(0));
        assertEquals(4, index.get(1));

    }

    @Test
    void lines() {

        var rowIndex = RowIndex.of();
        int[] ret = rowIndex.rows("".getBytes())[0];
        assertEquals(0, ret.length);

        ret = rowIndex.rows("a".getBytes())[0];
        assertEquals(1, ret.length);
        assertEquals(1, ret[0]);

        ret = rowIndex.rows("ab".getBytes())[0];
        assertEquals(1, ret.length);
        assertEquals(2, ret[0]);

        ret = rowIndex.rows("ab\n".getBytes())[0];
        assertEquals(2, ret.length);
        assertEquals(3, ret[0]);
        assertEquals(0, ret[1]);

        ret = rowIndex.rows("\n".getBytes())[0];
        assertEquals(2, ret.length);
        assertEquals(1, ret[0]);
        assertEquals(0, ret[1]);

        ret = rowIndex.rows("\n\n".getBytes())[0];
        assertEquals(3, ret.length);
        assertEquals(1, ret[0]);
        assertEquals(1, ret[1]);
        assertEquals(0, ret[2]);

        ret = rowIndex.rows("abc\r\nde\r\nf".getBytes())[0];
        assertEquals(3, ret.length);
        assertEquals(5, ret[0]);
        assertEquals(4, ret[1]);
        assertEquals(1, ret[2]);
    }

    @Test
    void linesMixed() {
        var rowIndex = RowIndex.of();
        int[] ret = rowIndex.rows("ab\r\ncd\nef\r\ngh".getBytes())[0];
        assertEquals(4, ret.length);
        assertEquals(4, ret[0]);
        assertEquals(3, ret[1]);
        assertEquals(4, ret[2]);
        assertEquals(2, ret[3]);

        ret = rowIndex.rows("ab\ncd\r\nef\ngh".getBytes())[0];
        assertEquals(4, ret.length);
        assertEquals(3, ret[0]);
        assertEquals(4, ret[1]);
        assertEquals(3, ret[2]);
        assertEquals(2, ret[3]);
    }

    @Test
    void offset() {
        var index = RowIndex.of(3, 0, null);
        index.insert(0, 0, "a\nbb\nccc\ndddd\neeeee".getBytes(StandardCharsets.UTF_8));

        assertEquals(0L, index.offset(0, 0));
        assertEquals(1L, index.offset(0, 1));

        assertEquals(2L, index.offset(1, 0));
        assertEquals(3L, index.offset(1, 1));
        assertEquals(4L, index.offset(1, 2));

        assertEquals(5L, index.offset(2, 0));
        assertEquals(6L, index.offset(2, 1));
        assertEquals(7L, index.offset(2, 2));
        assertEquals(8L, index.offset(2, 3));

        assertEquals(9L, index.offset(3, 0));
        assertEquals(10L, index.offset(3, 1));
        assertEquals(11L, index.offset(3, 2));
        assertEquals(12L, index.offset(3, 3));
        assertEquals(13L, index.offset(3, 4));

        assertEquals(14L, index.offset(4, 0));
        assertEquals(15L, index.offset(4, 1));
        assertEquals(16L, index.offset(4, 2));
        assertEquals(17L, index.offset(4, 3));
        assertEquals(18L, index.offset(4, 4));
        assertEquals(19L, index.offset(4, 5));
    }

    @Test
    void rowFloorOffset() {
        var index = RowIndex.of(3, 0, null);
        index.insert(0, 0, "a\nbb\nccc\ndddd\neeeee".getBytes(StandardCharsets.UTF_8));

        assertEquals(0L, index.rowFloorOffset(0L));
        assertEquals(0L, index.rowFloorOffset(1L));

        assertEquals(2L, index.rowFloorOffset(2L));
        assertEquals(2L, index.rowFloorOffset(3L));
        assertEquals(2L, index.rowFloorOffset(4L));

        assertEquals(5L, index.rowFloorOffset(5L));
        assertEquals(5L, index.rowFloorOffset(6L));
        assertEquals(5L, index.rowFloorOffset(7L));
        assertEquals(5L, index.rowFloorOffset(8L));

        assertEquals(9L, index.rowFloorOffset(9L));
        assertEquals(9L, index.rowFloorOffset(10L));
        assertEquals(9L, index.rowFloorOffset(11L));
        assertEquals(9L, index.rowFloorOffset(12L));
        assertEquals(9L, index.rowFloorOffset(13L));

        assertEquals(14L, index.rowFloorOffset(14L));
        assertEquals(14L, index.rowFloorOffset(15L));
        assertEquals(14L, index.rowFloorOffset(16L));
        assertEquals(14L, index.rowFloorOffset(17L));
        assertEquals(14L, index.rowFloorOffset(18L));
        assertEquals(19L, index.rowFloorOffset(19L));
    }

    @Test
    void rowCeilOffset() {
        var index = RowIndex.of(3, 0, null);
        index.insert(0, 0, "a\nbb\nccc\ndddd\neeeee".getBytes(StandardCharsets.UTF_8));

        assertEquals(0L, index.rowCeilOffset(0L));

        assertEquals(2L, index.rowCeilOffset(1L));
        assertEquals(2L, index.rowCeilOffset(2L));

        assertEquals(5L, index.rowCeilOffset(3L));
        assertEquals(5L, index.rowCeilOffset(4L));
        assertEquals(5L, index.rowCeilOffset(5L));

        assertEquals(9L, index.rowCeilOffset(6L));
        assertEquals(9L, index.rowCeilOffset(7L));
        assertEquals(9L, index.rowCeilOffset(8L));
        assertEquals(9L, index.rowCeilOffset(9L));

        assertEquals(14L, index.rowCeilOffset(10L));
        assertEquals(14L, index.rowCeilOffset(11L));
        assertEquals(14L, index.rowCeilOffset(12L));
        assertEquals(14L, index.rowCeilOffset(13L));
        assertEquals(14L, index.rowCeilOffset(14L));

        assertEquals(19L, index.rowCeilOffset(15L));
        assertEquals(19L, index.rowCeilOffset(16L));
        assertEquals(19L, index.rowCeilOffset(17L));
        assertEquals(19L, index.rowCeilOffset(18L));
        assertEquals(19L, index.rowCeilOffset(19L));
    }

    @Test
    void rowFloorOffsetUpdatesCache() {
        var index = RowIndex.of(3, 0, null);
        // rows: 0:a$(2), 1:bb$(3), 2:ccc$(4), 3:dddd$(5), 4:eeeee$(6), 5:ff$(3), 6:ggg$(4), 7:h(1)
        // row start offsets: 0:0, 1:2, 2:5, 3:9, 4:14, 5:20, 6:23, 7:27 (eof:28)
        index.add("a\nbb\nccc\ndddd\neeeee\nff\nggg\nh".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new long[] { 0L }, index.stCache());

        assertEquals(5L, index.rowFloorOffset(7L));
        assertArrayEquals(new long[] { 0L, 9L }, index.stCache());

        assertEquals(23L, index.rowFloorOffset(25L));
        assertArrayEquals(new long[] { 0L, 9L, 23L }, index.stCache());

        assertEquals(23L, index.rowFloorOffset(23L));
        assertEquals(27L, index.rowFloorOffset(27L));
        assertEquals(28L, index.rowFloorOffset(28L));
        assertArrayEquals(new long[] { 0L, 9L, 23L }, index.stCache());

        // Edit row 4 -> invalidates cache from index 1 (row 3) onward
        index.insert(4, 0, "XX".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new long[] { 0L }, index.stCache());

        // Rebuilds cache on next lookup (row 6 now starts at 25)
        assertEquals(25L, index.rowFloorOffset(26L));
        assertArrayEquals(new long[] { 0L, 9L, 25L }, index.stCache());

        // Delete on row 6 -> keeps index 0..1 valid, invalidates index 2 onward
        index.delete(6, 0, 1);
        assertArrayEquals(new long[] { 0L, 9L }, index.stCache());
        assertEquals(25L, index.rowFloorOffset(26L));
        assertArrayEquals(new long[] { 0L, 9L, 25L }, index.stCache());
    }

    @Test
    void rowCeilOffsetUpdatesCache() {
        var index = RowIndex.of(3, 0, null);
        // rows: 0:a$(2), 1:bb$(3), 2:ccc$(4), 3:dddd$(5), 4:eeeee$(6), 5:ff$(3), 6:ggg(3)
        // row start offsets: 0:0, 1:2, 2:5, 3:9, 4:14, 5:20, 6:23 (eof:26)
        index.add("a\nbb\nccc\ndddd\neeeee\nff\nggg".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new long[] { 0L }, index.stCache());

        // Exact boundary of row 3 (offset 9) should cache stCache[1] = 9
        assertEquals(9L, index.rowCeilOffset(9L));
        assertArrayEquals(new long[] { 0L, 9L }, index.stCache());

        // Subsequent lookup past row 6 caches stCache[2] = 23
        assertEquals(26L, index.rowCeilOffset(24L));
        assertArrayEquals(new long[] { 0L, 9L, 23L }, index.stCache());

        // Edit at row 6 when cacheLength was shrunk does not over-advance cacheLength
        index.delete(0, 0, 1);
        assertArrayEquals(new long[] { 0L }, index.stCache());
        index.insert(6, 0, "Y".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new long[] { 0L }, index.stCache());

        // New row start offsets after delete on row 0 (-1) and insert on row 6 (+1):
        // 0:1, 1:3, 2:4, 3:5, 4:6, 5:3, 6:4 -> 0:0, 1:1, 2:4, 3:8, 4:13, 5:19, 6:22 (eof:26)
        assertEquals(22L, index.rowCeilOffset(20L));
        assertArrayEquals(new long[] { 0L, 8L, 22L }, index.stCache());
        assertEquals(22L, index.rowCeilOffset(22L));
        assertEquals(26L, index.rowCeilOffset(26L));
    }


    @Test
    void pos1() {
        var index = RowIndex.of(3, 0, null);
        index.insert(0, 0, "abc".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new int[] {0, 0}, index.pos(0));
        assertArrayEquals(new int[] {0, 1}, index.pos(1));
        assertArrayEquals(new int[] {0, 2}, index.pos(2));
        assertArrayEquals(new int[] {0, 3}, index.pos(3));
    }

    @Test
    void pos2() {
        var index = RowIndex.of(3, 0, null);
        index.insert(0, 0, "a\nbb\nccc\ndddd\neeeee".getBytes(StandardCharsets.UTF_8));

        assertArrayEquals(new int[] {0, 0}, index.pos(0));
        assertArrayEquals(new int[] {0, 1}, index.pos(1));

        assertArrayEquals(new int[] {1, 0}, index.pos(2));
        assertArrayEquals(new int[] {1, 1}, index.pos(3));
        assertArrayEquals(new int[] {1, 2}, index.pos(4));

        assertArrayEquals(new int[] {2, 0}, index.pos(5));
        assertArrayEquals(new int[] {2, 1}, index.pos(6));
        assertArrayEquals(new int[] {2, 2}, index.pos(7));
        assertArrayEquals(new int[] {2, 3}, index.pos(8));

        assertArrayEquals(new int[] {3, 0}, index.pos(9));
        assertArrayEquals(new int[] {3, 1}, index.pos(10));
        assertArrayEquals(new int[] {3, 2}, index.pos(11));
        assertArrayEquals(new int[] {3, 3}, index.pos(12));
        assertArrayEquals(new int[] {3, 4}, index.pos(13));

        assertArrayEquals(new int[] {4, 0}, index.pos(14));
        assertArrayEquals(new int[] {4, 1}, index.pos(15));
        assertArrayEquals(new int[] {4, 2}, index.pos(16));
        assertArrayEquals(new int[] {4, 3}, index.pos(17));
        assertArrayEquals(new int[] {4, 4}, index.pos(18));
        assertArrayEquals(new int[] {4, 5}, index.pos(19));
    }

    @Test
    void rows() {
        var index = RowIndex.of(StandardCharsets.UTF_16BE);
        var bytes = "ab\r\ncd\r\n".getBytes(StandardCharsets.UTF_16BE);
        var ret = index.rows(bytes);
        assertArrayEquals(new int[] {8, 8, 0}, ret[0]);
        assertArrayEquals(new int[] {2, 2}, ret[1]);
    }

    @Test
    void traversRowUtf16LE() {
        var index = RowIndex.of(StandardCharsets.UTF_16LE);
        var intArray = IntArray.of();
        var bytes = "ab\r\ncd\r\n".getBytes(StandardCharsets.UTF_16LE);
        var ret = index.traversRow(bytes, intArray);
        assertArrayEquals(new int[] {2, 2}, ret);
        assertArrayEquals(new int[] {8, 8, 0}, intArray.get());
    }

    @Test
    void traversRowUtf32LE() {
        var index = RowIndex.of(StandardCharsets.UTF_32LE);
        var intArray = IntArray.of();
        var bytes = "ab\r\ncd\r\n".getBytes(StandardCharsets.UTF_32LE);
        var ret = index.traversRow(bytes, intArray);
        assertArrayEquals(new int[] {2, 2}, ret);
        assertArrayEquals(new int[] {16, 16, 0}, intArray.get());
    }

}
