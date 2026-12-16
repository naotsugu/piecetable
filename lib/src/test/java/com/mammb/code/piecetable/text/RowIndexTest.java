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
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        assertEquals(0, index.get(0));   // |a|b|$|    3    3
        assertEquals(3, index.get(1));   // |$|        1    4
        assertEquals(4, index.get(2));   // |c|d|e|$|  4    8
        assertEquals(8, index.get(3));   // |f|$|      2   10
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

    @Test
    void unsignedShortRangeStaysCompact() {
        var index = RowIndex.of(3, 0, null);
        // 32767, 32768 (signed short MSB set), 50000, 65535 (0xFFFF), 10
        index.add(new int[] { 32767, 32768, 50000, 65535, 10 });

        assertTrue(index.isCompact());
        assertEquals(5, index.rowSize());
        assertArrayEquals(new int[] { 32767, 32768, 50000, 65535, 10 }, index.rowLengths());
        assertEquals(32767, index.rowLength(0));
        assertEquals(32768, index.rowLength(1));
        assertEquals(50000, index.rowLength(2));
        assertEquals(65535, index.rowLength(3));
        assertEquals(10, index.rowLength(4));
        assertEquals(0, index.rowLength(5));

        long r0 = 0L;
        long r1 = 32767L;
        long r2 = r1 + 32768L;
        long r3 = r2 + 50000L;
        long r4 = r3 + 65535L;
        long eof = r4 + 10L;

        assertEquals(r0, index.get(0));
        assertEquals(r1, index.get(1));
        assertEquals(r2, index.get(2));
        assertEquals(r3, index.get(3));
        assertEquals(r4, index.get(4));
        assertEquals(eof, index.get(5));
        assertArrayEquals(new long[] { 0L, r3 }, index.stCache());

        assertEquals(r3 + 40000L, index.offset(3, 40000));
        assertEquals(r4, index.offset(3, 70000));

        assertEquals(r3, index.rowFloorOffset(r3 + 40000L));
        assertEquals(r4, index.rowCeilOffset(r3 + 40000L));
        assertArrayEquals(new int[] { 3, 40000 }, index.pos(r3 + 40000L));
        assertArrayEquals(new int[] { 4, 10 }, index.pos(eof));

        index.buildStCache();
        assertArrayEquals(new long[] { 0L, r3 }, index.stCache());
        assertEquals(r4, index.get(4));

        index.trimToSize();
        assertTrue(index.isCompact());
        assertArrayEquals(new int[] { 32767, 32768, 50000, 65535, 10 }, index.rowLengths());
    }

    @Test
    void addIncrementalPromotesOnOverflow() {
        var index = RowIndex.of(2, 0, null);
        index.add(new int[] { 40000 });
        assertTrue(index.isCompact());

        // 40000 + 25535 = 65535 (max unsigned short, still compact)
        index.add(new int[] { 25535 });
        assertTrue(index.isCompact());
        assertEquals(65535, index.rowLength(0));

        // Adding 1 more byte overflows 0xFFFF -> promotes to int[]
        index.add(new int[] { 1, 32768, 70000 });
        assertFalse(index.isCompact());
        assertArrayEquals(new int[] { 65536, 32768, 70000 }, index.rowLengths());

        // Subsequent add in int[] mode
        index.add(new int[] { 1000, 80000 });
        assertFalse(index.isCompact());
        assertArrayEquals(new int[] { 65536, 32768, 71000, 80000 }, index.rowLengths());

        index.buildStCache();
        assertArrayEquals(new long[] { 0L, 65536L + 32768L }, index.stCache());
        assertEquals(65536L + 32768L + 71000L, index.get(3));
        assertArrayEquals(new int[] { 2, 50000 }, index.pos(65536L + 32768L + 50000L));

        index.trimToSize();
        assertArrayEquals(new int[] { 65536, 32768, 71000, 80000 }, index.rowLengths());
    }

    @Test
    void addMiddleElementPromotesOnOverflow() {
        var index = RowIndex.of(10, 2, null);
        index.add(new int[] { 50000, 65535, 65536, 123 });

        assertFalse(index.isCompact());
        assertArrayEquals(new int[] { 50000, 65535, 65536, 123 }, index.rowLengths());
    }

    @Test
    void addBytesLongLinePromotesToInt() {
        var index = RowIndex.of();
        byte[] chunk1 = new byte[40000];
        Arrays.fill(chunk1, (byte) 'a');
        index.add(chunk1);
        assertTrue(index.isCompact());
        assertEquals(40000, index.rowLength(0));

        byte[] chunk2 = new byte[30000];
        Arrays.fill(chunk2, (byte) 'b');
        index.add(chunk2);
        assertFalse(index.isCompact());
        assertEquals(70000, index.rowLength(0));
    }

    @Test
    void insertSingleAndMultiRowCompactAndOverflow() {
        var index = RowIndex.of(5, 0, null);
        index.add(new int[] { 40000, 50000 });
        assertTrue(index.isCompact());

        // Single-row insert staying within 0xFFFF
        byte[] part = new byte[25535];
        Arrays.fill(part, (byte) 'x');
        index.insert(0, 100, part);
        assertTrue(index.isCompact());
        assertEquals(65535, index.rowLength(0));

        // Multi-row insert staying within 0xFFFF (split row 1 at col 30000)
        index.insert(1, 30000, "abc\ndef".getBytes(StandardCharsets.UTF_8));
        assertTrue(index.isCompact());
        assertArrayEquals(new int[] { 65535, 30004, 20003 }, index.rowLengths());

        // Single-row insert overflowing 0xFFFF -> promotes to int[]
        index.insert(0, 0, "!".getBytes(StandardCharsets.UTF_8));
        assertFalse(index.isCompact());
        assertArrayEquals(new int[] { 65536, 30004, 20003 }, index.rowLengths());

        // Multi-row insert in int[] mode
        index.insert(0, 65536, "\nzz".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(new int[] { 65537, 2, 30004, 20003 }, index.rowLengths());
    }

    @Test
    void insertMultiRowPromotesOnHeadTailOrMiddleOverflow() {
        // Head overflow
        var headIdx = RowIndex.of();
        headIdx.add(new int[] { 40000 });
        byte[] headPayload = new byte[30001];
        Arrays.fill(headPayload, (byte) 'a');
        headPayload[30000] = '\n';
        headIdx.insert(0, 39000, headPayload);
        assertFalse(headIdx.isCompact());
        assertArrayEquals(new int[] { 39000 + 30001, 1000 }, headIdx.rowLengths());

        // Tail overflow
        var tailIdx = RowIndex.of();
        tailIdx.add(new int[] { 40000 });
        byte[] tailPayload = new byte[30001];
        Arrays.fill(tailPayload, (byte) 'a');
        tailPayload[0] = '\n';
        tailIdx.insert(0, 1000, tailPayload);
        assertFalse(tailIdx.isCompact());
        assertArrayEquals(new int[] { 1001, 39000 + 30000 }, tailIdx.rowLengths());

        // Middle row overflow
        var midIdx = RowIndex.of();
        midIdx.add(new int[] { 100, 200 });
        byte[] midPayload = new byte[70002];
        Arrays.fill(midPayload, (byte) 'a');
        midPayload[0] = '\n';
        midPayload[70001] = '\n';
        midIdx.insert(0, 10, midPayload);
        assertFalse(midIdx.isCompact());
        assertArrayEquals(new int[] { 11, 70001, 90, 200 }, midIdx.rowLengths());
    }

    @Test
    void deleteCompactAndMergeOverflow() {
        var index = RowIndex.of(5, 0, null);
        index.add(new int[] { 40000, 40000, 35000 });
        assertTrue(index.isCompact());

        // Delete within single row stays compact
        index.delete(2, 1000, 5000);
        assertTrue(index.isCompact());
        assertArrayEquals(new int[] { 40000, 40000, 30000 }, index.rowLengths());

        // Delete across row 0->1 merging 39999 + 30000 = 69999 > 0xFFFF -> promotes to int[]
        index.delete(0, 39999, 10001);
        assertFalse(index.isCompact());
        assertArrayEquals(new int[] { 69999, 30000 }, index.rowLengths());

        // Delete within single row in int[] mode
        index.delete(0, 10000, 9999);
        assertArrayEquals(new int[] { 60000, 30000 }, index.rowLengths());

        // Multi-row delete in int[] mode
        index.delete(0, 50000, 15000);
        assertArrayEquals(new int[] { 75000 }, index.rowLengths());
    }

    @Test
    void deleteMergeWithinUnsignedShortStaysCompact() {
        var index = RowIndex.of(5, 0, null);
        index.add(new int[] { 40000, 40000, 100 });
        index.delete(0, 30000, 20000);
        assertTrue(index.isCompact());
        assertArrayEquals(new int[] { 60000, 100 }, index.rowLengths());
    }

    @Test
    void utf16EndiannessDoesNotFalseMatchOppositeByteOrder() {
        // U+0A00 (00 0A in LE, 0A 00 in BE) and U+0D00 (00 0D in LE, 0D 00 in BE)
        String sample = "\u0A00\u0D00\r\n";

        var leIndex = RowIndex.of(StandardCharsets.UTF_16LE);
        var leRet = leIndex.rows(sample.getBytes(StandardCharsets.UTF_16LE));
        assertArrayEquals(new int[] { 8, 0 }, leRet[0]);
        assertArrayEquals(new int[] { 1, 1 }, leRet[1]);

        var beIndex = RowIndex.of(StandardCharsets.UTF_16BE);
        var beRet = beIndex.rows(sample.getBytes(StandardCharsets.UTF_16BE));
        assertArrayEquals(new int[] { 8, 0 }, beRet[0]);
        assertArrayEquals(new int[] { 1, 1 }, beRet[1]);

        // Charset.UTF_16 is treated as BE+BOM
        var utf16Index = RowIndex.of(StandardCharsets.UTF_16);
        var utf16Ret = utf16Index.rows(sample.getBytes(StandardCharsets.UTF_16));
        assertArrayEquals(new int[] { 10, 0 }, utf16Ret[0]);
        assertArrayEquals(new int[] { 1, 1 }, utf16Ret[1]);
        var utf16RawBeRet = utf16Index.rows(sample.getBytes(StandardCharsets.UTF_16BE));
        assertArrayEquals(new int[] { 8, 0 }, utf16RawBeRet[0]);
        assertArrayEquals(new int[] { 1, 1 }, utf16RawBeRet[1]);
    }

    @Test
    void utf32EndiannessDoesNotFalseMatchOppositeByteOrder() {
        byte[] oppositeForBe = new byte[] {
            0x0A, 0x00, 0x00, 0x00,
            0x0D, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, '\r',
            0x00, 0x00, 0x00, '\n'
        };
        var beIndex = RowIndex.of(StandardCharsets.UTF_32BE);
        var beRet = beIndex.rows(oppositeForBe);
        assertArrayEquals(new int[] { 16, 0 }, beRet[0]);
        assertArrayEquals(new int[] { 1, 1 }, beRet[1]);

        var utf32Index = RowIndex.of(StandardCharsets.UTF_32);
        var utf32Ret = utf32Index.rows(oppositeForBe);
        assertArrayEquals(new int[] { 16, 0 }, utf32Ret[0]);
        assertArrayEquals(new int[] { 1, 1 }, utf32Ret[1]);

        byte[] oppositeForLe = new byte[] {
            0x00, 0x00, 0x00, 0x0A,
            0x00, 0x00, 0x00, 0x0D,
            '\r', 0x00, 0x00, 0x00,
            '\n', 0x00, 0x00, 0x00
        };
        var leIndex = RowIndex.of(StandardCharsets.UTF_32LE);
        var leRet = leIndex.rows(oppositeForLe);
        assertArrayEquals(new int[] { 16, 0 }, leRet[0]);
        assertArrayEquals(new int[] { 1, 1 }, leRet[1]);
    }

    @Test
    void getCachesExactBoundaryAndExtendsFromLastCache() {
        var index = RowIndex.of(3, 0, null);
        // rows: 0:2, 1:3, 2:4 (sum=9) | 3:5, 4:6, 5:3 (sum=23) | 6:4, 7:2, 8:5 (sum=34) | 9:1 (eof=35)
        index.add(new int[] { 2, 3, 4, 5, 6, 3, 4, 2, 5, 1 });
        assertArrayEquals(new long[] { 0L }, index.stCache());

        // Exact cache boundary row (3 % 3 == 0) caches row 3 itself
        assertEquals(9L, index.get(3));
        assertArrayEquals(new long[] { 0L, 9L }, index.stCache());

        // Fast path within cached range does not alter cache
        assertEquals(14L, index.get(4));
        assertArrayEquals(new long[] { 0L, 9L }, index.stCache());

        // Beyond current cacheLength extends from stCache[1] (row 3) and caches row 6 and row 9
        assertEquals(34L, index.get(9));
        assertArrayEquals(new long[] { 0L, 9L, 23L, 34L }, index.stCache());

        // Same behavior after promotion to int[] mode
        index.add(new int[] { 70000, 10, 20 });
        assertFalse(index.isCompact());
        // Now rows = 12 (0..11). Row 9 has length 70001, row 10 has 10, row 11 has 20; eof at row 12
        long eof = 34L + 70001L + 10L + 20L;
        assertEquals(eof, index.get(12));
        assertArrayEquals(new long[] { 0L, 9L, 23L, 34L }, index.stCache());
        assertArrayEquals(new int[] { 11, 20 }, index.pos(eof));

        // Add one more row so row 12 becomes real (row 12 % 3 == 0), then get(12) caches stCache[4]
        index.add(new int[] { 0, 5 });
        assertEquals(eof, index.get(12));
        assertArrayEquals(new long[] { 0L, 9L, 23L, 34L, eof }, index.stCache());
    }

    @Test
    void getDoesNotCacheVirtualEofRowOnBoundary() {
        var index = RowIndex.of(3, 0, null);
        // 6 rows (0..5): total = 2+3+4+5+6+3 = 23
        index.add(new int[] { 2, 3, 4, 5, 6, 3 });
        assertEquals(23L, index.get(6));
        assertEquals(23L, index.get(10));
        // Row 6 == length, so only indices 0 (row 0) and 1 (row 3) may be cached
        assertArrayEquals(new long[] { 0L, 9L }, index.stCache());
        assertArrayEquals(new int[] { 5, 3 }, index.pos(23L));
    }

}
