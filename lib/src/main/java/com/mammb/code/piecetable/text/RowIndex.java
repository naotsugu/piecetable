/*
 * Copyright 2022-2026 the original author or authors.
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

import java.nio.charset.Charset;
import java.util.Arrays;

import static java.nio.charset.StandardCharsets.*;

/**
 * The RowIndex.
 * This class represents a data structure that manages and tracks the row index
 * with detailed support for operations like adding, inserting, deleting, and
 * calculating lengths within rows. It also supports caching to optimize access to row data.
 * <p>
 * Holds the byte length of each row as an index. To minimize memory usage in the common
 * case where lines are shorter than {@code 65,536} bytes, row lengths are initially stored
 * in an unsigned 16-bit {@code short[]} array ({@code 0} to {@code 65,535}). If any row
 * length exceeds {@code 65,535}, the storage is automatically promoted to a 32-bit
 * {@code int[]} array.
 * <pre>
 *     |0|1|2|3|4|5|
 *  0|  a b $         rowLengths[0] = 3     stCache[0] = 0
 *  1|  c d e $       rowLengths[1] = 4           ^
 *  2|  f g h i $     rowLengths[2] = 5           |
 *  3|  1 $           rowLengths[3] = 2      cacheInterval = 5
 *  4|  1 2 $         rowLengths[4] = 3           |
 *  5|  1 2 3 $       rowLengths[5] = 4     stCache[1] = 17
 * </pre>
 * @author Naotsugu Kobayashi
 */
public class RowIndex {

    /** Maximum byte length representable as an unsigned 16-bit {@code short}. */
    private static final int MAX_SHORT_LENGTH = 0xFFFF;

    /** The unsigned 16-bit row lengths; {@code null} once promoted to {@link #iRowLengths}. */
    private short[] sRowLengths;
    /** The 32-bit row lengths; {@code null} while compact {@link #sRowLengths} is sufficient. */
    private int[] iRowLengths;
    /** The number of active rows. */
    private int length;

    /** The subtotal cache storing cumulative byte offsets at multiples of {@link #cacheInterval}. */
    private long[] stCache;
    /** The number of valid entries in {@link #stCache}. */
    private int cacheLength;
    /** The row interval between consecutive entries in {@link #stCache}. */
    private final int cacheInterval;

    /** The byte width per character unit (1 for UTF-8, 2 for UTF-16, 4 for UTF-32). */
    private final int byteUnits;
    /** Whether multibyte encodings use big-endian byte order ({@code UTF_16} and {@code UTF_32} default to BE). */
    private final boolean bigEndian;

    /**
     * Create a new {@code RowIndex}.
     * @param cacheInterval the subtotal cache interval
     * @param prefRows the preferred initial row capacity
     * @param charset the charset used to determine character byte width and endianness
     */
    private RowIndex(int cacheInterval, int prefRows, Charset charset) {
        this.sRowLengths = new short[Math.max(1, prefRows)];
        this.iRowLengths = null;
        this.length = 1;

        this.stCache = new long[Math.max(1, prefRows / cacheInterval)];
        this.cacheLength = 1;
        this.cacheInterval = cacheInterval;

        this.byteUnits = (charset == null || UTF_8.equals(charset)) ? 1
            : (UTF_16.equals(charset) || UTF_16BE.equals(charset) || UTF_16LE.equals(charset)) ? 2
            : (UTF_32.equals(charset) || UTF_32BE.equals(charset) || UTF_32LE.equals(charset)) ? 4
            : 1;
        this.bigEndian = !(UTF_16LE.equals(charset) || UTF_32LE.equals(charset));
    }

    /**
     * Create a new {@link RowIndex} with default settings (UTF-8, cache interval 100).
     * @return a new {@link RowIndex}
     */
    public static RowIndex of() {
        return new RowIndex(100, 0, UTF_8);
    }

    /**
     * Creates a new {@link RowIndex} with the specified {@link Charset}.
     * @param charset the charset to be used in creating the {@link RowIndex}
     * @return a new {@link RowIndex} instance
     */
    public static RowIndex of(Charset charset) {
        return new RowIndex(100, 0, charset);
    }

    /**
     * Create a new {@link RowIndex}.
     * @param cacheInterval the subtotal cache interval
     * @param prefRows the preferred initial row capacity
     * @param charset the charset to be used in creating the {@link RowIndex}
     * @return a new {@link RowIndex}
     */
    static RowIndex of(int cacheInterval, int prefRows, Charset charset) {
        return new RowIndex(cacheInterval, prefRows, charset);
    }

    /**
     * Adds the processed rows obtained from a byte array to the index and returns the line-break
     * character counts.
     * @param bytes the byte array to be processed into rows, where each line is separated
     *              based on the encoding (e.g., CR, LF, or CRLF)
     * @return an array of two integers containing the counts of CR and LF characters
     */
    int[] add(byte[] bytes) {
        int[][] rets = rows(bytes);
        add(rets[0]);
        return rets[1];
    }

    /**
     * Appends the specified row byte-length array to this index.
     * The first element is added to the current last row, and subsequent elements
     * start new rows. Automatically promotes storage to {@code int[]} if any row
     * exceeds {@link #MAX_SHORT_LENGTH}.
     * @param rows the row byte-length array to append
     */
    void add(int[] rows) {
        if (rows == null || rows.length == 0) {
            return;
        }
        if (length == 0) {
            length++;
        }

        if (iRowLengths != null) {
            if (length + rows.length > iRowLengths.length) {
                growInt(length + rows.length);
            }
            iRowLengths[length - 1] += rows[0];
            for (int i = 1; i < rows.length; i++) {
                iRowLengths[length++] = rows[i];
            }
            return;
        }

        int first = (sRowLengths[length - 1] & 0xFFFF) + rows[0];
        if (isOverflow(first)) {
            promoteToInt(length + rows.length);
            iRowLengths[length - 1] = first;
            for (int i = 1; i < rows.length; i++) {
                iRowLengths[length++] = rows[i];
            }
            return;
        }

        if (length + rows.length > sRowLengths.length) {
            growShort(length + rows.length);
        }
        sRowLengths[length - 1] = (short) first;
        for (int i = 1; i < rows.length; i++) {
            int val = rows[i];
            if (isOverflow(val)) {
                promoteToInt(length + (rows.length - i));
                for (int j = i; j < rows.length; j++) {
                    iRowLengths[length++] = rows[j];
                }
                return;
            }
            sRowLengths[length++] = (short) val;
        }
    }

    /**
     * Rebuilds the entire subtotal cache across all active rows.
     */
    public void buildStCache() {
        long st = 0;
        cacheLength = 0;
        stCache = new long[1 + (length / cacheInterval)];
        if (iRowLengths != null) {
            final int[] lens = iRowLengths;
            for (int i = 0; i < length; ) {
                stCache[cacheLength++] = st;
                int end = Math.min(i + cacheInterval, length);
                for (; i < end; i++) {
                    st += lens[i];
                }
            }
        } else {
            final short[] lens = sRowLengths;
            for (int i = 0; i < length; ) {
                stCache[cacheLength++] = st;
                int end = Math.min(i + cacheInterval, length);
                for (; i < end; i++) {
                    st += lens[i] & 0xFFFF;
                }
            }
        }
    }

    /**
     * Gets the total byte length preceding the specified row from the head of the text.
     * <pre>
     *   0  | * | * |
     *   2  | * | * |
     *   4  | * | * |
     * </pre>
     * @param row the specified zero-based row index
     * @return the cumulative byte offset at the start of the specified row
     */
    public long get(int row) {
        if (row <= 0) {
            return 0;
        }

        int startRow = 0;
        long startPos = 0;

        int cacheIndex = row / cacheInterval;
        if (cacheLength > 0 && cacheIndex > 0) {
            int point = Math.min(cacheIndex, cacheLength - 1);
            startRow = point * cacheInterval;
            startPos = stCache[point];
        }

        int limit = Math.min(length, row);
        if (cacheIndex < cacheLength) {
            if (iRowLengths != null) {
                final int[] lens = iRowLengths;
                for (int i = startRow; i < limit; i++) {
                    startPos += lens[i];
                }
            } else {
                final short[] lens = sRowLengths;
                for (int i = startRow; i < limit; i++) {
                    startPos += lens[i] & 0xFFFF;
                }
            }
        } else {
            if (iRowLengths != null) {
                final int[] lens = iRowLengths;
                for (int i = startRow; i < limit; i++) {
                    cacheStIfNeeded(i, startPos);
                    startPos += lens[i];
                }
            } else {
                final short[] lens = sRowLengths;
                for (int i = startRow; i < limit; i++) {
                    cacheStIfNeeded(i, startPos);
                    startPos += lens[i] & 0xFFFF;
                }
            }
            if (row < length) {
                cacheStIfNeeded(row, startPos);
            }
        }
        return startPos;
    }

    /**
     * Inserts the specified byte array at the given row and column offset in the index.
     * Automatically promotes storage to {@code int[]} if any resulting row length
     * exceeds {@link #MAX_SHORT_LENGTH}.
     * @param row the specified zero-based row index
     * @param col the specified byte offset within the row
     * @param bytes the byte array to be inserted
     */
    public void insert(int row, int col, byte[] bytes) {

        int[] rows = rows(bytes)[0];
        if (rows.length == 0) {
            return;
        }

        cacheLength = Math.clamp(row / cacheInterval, 1, cacheLength);

        if (iRowLengths != null) {
            if (length + rows.length > iRowLengths.length) {
                growInt(length + rows.length);
            }
            if (rows.length == 1) {
                // insert operation within a single row
                iRowLengths[row] += rows[0];
            } else {
                // insert operation across multiple rows
                int head = col + rows[0];
                int tail = (iRowLengths[row] - col) + rows[rows.length - 1];

                System.arraycopy(iRowLengths, row + 1,
                    iRowLengths, row + rows.length,
                    length - (row + 1));

                iRowLengths[row] = head;
                System.arraycopy(rows, 1, iRowLengths, row + 1, rows.length - 2);
                iRowLengths[row + rows.length - 1] = tail;
            }
            length += rows.length - 1;
            return;
        }

        if (rows.length == 1) {
            // insert operation within a single row
            int newLen = (sRowLengths[row] & 0xFFFF) + rows[0];
            if (isOverflow(newLen)) {
                promoteToInt(length);
                iRowLengths[row] = newLen;
            } else {
                sRowLengths[row] = (short) newLen;
            }
            return;
        }

        // insert operation across multiple rows
        int head = col + rows[0];
        int tail = ((sRowLengths[row] & 0xFFFF) - col) + rows[rows.length - 1];
        boolean overflow = isOverflow(head) || isOverflow(tail);
        if (!overflow) {
            for (int i = 1; i < rows.length - 1; i++) {
                if (isOverflow(rows[i])) {
                    overflow = true;
                    break;
                }
            }
        }

        if (overflow) {
            promoteToInt(length + rows.length);
            System.arraycopy(iRowLengths, row + 1,
                iRowLengths, row + rows.length,
                length - (row + 1));
            iRowLengths[row] = head;
            System.arraycopy(rows, 1, iRowLengths, row + 1, rows.length - 2);
            iRowLengths[row + rows.length - 1] = tail;
        } else {
            if (length + rows.length > sRowLengths.length) {
                growShort(length + rows.length);
            }
            System.arraycopy(sRowLengths, row + 1,
                sRowLengths, row + rows.length,
                length - (row + 1));
            sRowLengths[row] = (short) head;
            for (int i = 1; i < rows.length - 1; i++) {
                sRowLengths[row + i] = (short) rows[i];
            }
            sRowLengths[row + rows.length - 1] = (short) tail;
        }

        length += rows.length - 1;
    }

    /**
     * Deletes the specified byte length starting at the given row and column offset.
     * If merging rows across a line break produces a line exceeding {@link #MAX_SHORT_LENGTH},
     * storage is automatically promoted to {@code int[]}.
     * @param row the specified zero-based row index
     * @param col the specified byte offset within the row
     * @param len the byte length to be deleted
     */
    public void delete(int row, int col, int len) {

        if (len <= 0) {
            return;
        }

        cacheLength = Math.clamp(row / cacheInterval, 1, cacheLength);

        if (iRowLengths != null) {
            if ((iRowLengths[row] - col) > len) {
                // delete operation within a single row
                // |a|b|c|d|$|       ->        |a|d|$|
                //   ^---  col:1, len:2
                iRowLengths[row] -= len;
            } else {
                // delete operation across multiple rows
                // 0 |a|b|$|    delete(        ->   |a|f|$|
                // 1 |c|d|$|      row = 0,          |g|h|$|
                // 2 |e|f|$|      col = 1,
                // 3 |g|h|$|      len = 6)
                len -= iRowLengths[row] - col;
                iRowLengths[row] = col;
                int lines = 0;
                do {
                    if ((row + lines + 1) >= length) break;
                    len -= iRowLengths[row + ++lines];
                } while (len >= 0);

                iRowLengths[row] += (-len); // merge the rest to the first row

                if (lines > 0) {
                    System.arraycopy(
                        iRowLengths, row + 1 + lines,
                        iRowLengths, row + 1,
                        length - (row + 1 + lines));
                    length -= lines;
                }
            }
            return;
        }

        int rowLen = sRowLengths[row] & 0xFFFF;
        if ((rowLen - col) > len) {
            // delete operation within a single row
            sRowLengths[row] = (short) (rowLen - len);
        } else {
            // delete operation across multiple rows
            len -= rowLen - col;
            int lines = 0;
            do {
                if ((row + lines + 1) >= length) break;
                len -= sRowLengths[row + ++lines] & 0xFFFF;
            } while (len >= 0);

            int mergedLen = col + (-len); // merge the rest to the first row
            if (isOverflow(mergedLen)) {
                promoteToInt(length);
                iRowLengths[row] = mergedLen;
                if (lines > 0) {
                    System.arraycopy(
                        iRowLengths, row + 1 + lines,
                        iRowLengths, row + 1,
                        length - (row + 1 + lines));
                    length -= lines;
                }
            } else {
                sRowLengths[row] = (short) mergedLen;
                if (lines > 0) {
                    System.arraycopy(
                        sRowLengths, row + 1 + lines,
                        sRowLengths, row + 1,
                        length - (row + 1 + lines));
                    length -= lines;
                }
            }
        }
    }

    /**
     * Trims the internal row-length and subtotal-cache arrays to their active sizes.
     */
    public void trimToSize() {
        int minLen = Math.max(1, length);
        if (iRowLengths != null) {
            if (minLen < iRowLengths.length) {
                iRowLengths = Arrays.copyOf(iRowLengths, minLen);
            }
        } else {
            if (minLen < sRowLengths.length) {
                sRowLengths = Arrays.copyOf(sRowLengths, minLen);
            }
        }
        int minCacheLen = Math.max(1, cacheLength);
        if (minCacheLen < stCache.length) {
            stCache = Arrays.copyOf(stCache, minCacheLen);
        }
    }

    /**
     * Gets the number of rows tracked by this index.
     * @return the number of rows
     */
    public int rowSize() {
        return length;
    }

    /**
     * Gets the byte length of the specified row, or {@code 0} if {@code row >= rowSize()}.
     * @param row the specified zero-based row index
     * @return the byte length of the row
     */
    public int rowLength(int row) {
        if (row >= length) {
            return 0;
        }
        return (iRowLengths != null) ? iRowLengths[row] : (sRowLengths[row] & 0xFFFF);
    }

    /**
     * Gets the cumulative byte offset for the specified row and column position.
     * Length of BOM is excluded.
     * @param row the specified zero-based row index
     * @param col the specified byte offset within the row
     * @return the cumulative byte offset
     */
    public long offset(int row, int col) {
        int len = (iRowLengths != null) ? iRowLengths[row] : (sRowLengths[row] & 0xFFFF);
        return get(row) + Math.min(len, col);
    }

    /**
     * Gets the starting byte offset of the row containing the specified offset
     * (the greatest row start offset less than or equal to {@code offset}).
     * @param offset the base byte offset
     * @return the row floor offset position
     */
    public long rowFloorOffset(long offset) {
        int result = Arrays.binarySearch(stCache, 0, cacheLength, offset);
        if (result >= 0) {
            return stCache[result];
        }
        int point = Math.max(~result - 1, 0);
        long st = stCache[point];
        int start = point * cacheInterval;
        if (iRowLengths != null) {
            final int[] lens = iRowLengths;
            for (int i = start; i < length; i++) {
                cacheStIfNeeded(i, st);
                long nextSt = st + lens[i];
                if (i + 1 < length) {
                    cacheStIfNeeded(i + 1, nextSt);
                }
                if (nextSt > offset) return st;
                st = nextSt;
            }
        } else {
            final short[] lens = sRowLengths;
            for (int i = start; i < length; i++) {
                cacheStIfNeeded(i, st);
                long nextSt = st + (lens[i] & 0xFFFF);
                if (i + 1 < length) {
                    cacheStIfNeeded(i + 1, nextSt);
                }
                if (nextSt > offset) return st;
                st = nextSt;
            }
        }
        return st;
    }

    /**
     * Gets the row ceiling byte offset for the specified offset
     * (the smallest row boundary offset greater than or equal to {@code offset}).
     * @param offset the base byte offset
     * @return the row ceil offset position
     */
    public long rowCeilOffset(long offset) {
        if (offset <= 0) return 0;
        int result = Arrays.binarySearch(stCache, 0, cacheLength, offset);
        if (result >= 0) {
            return stCache[result];
        }
        int point = Math.max(~result - 1, 0);
        long st = stCache[point];
        int start = point * cacheInterval;
        if (iRowLengths != null) {
            final int[] lens = iRowLengths;
            for (int i = start; i < length; i++) {
                cacheStIfNeeded(i, st);
                st += lens[i];
                if (i + 1 < length) {
                    cacheStIfNeeded(i + 1, st);
                }
                if (st >= offset) return st;
            }
        } else {
            final short[] lens = sRowLengths;
            for (int i = start; i < length; i++) {
                cacheStIfNeeded(i, st);
                st += lens[i] & 0xFFFF;
                if (i + 1 < length) {
                    cacheStIfNeeded(i + 1, st);
                }
                if (st >= offset) return st;
            }
        }
        return st;
    }

    /**
     * Caches the subtotal offset at the specified row if it aligns with the cache interval
     * and has not been cached yet.
     * @param row the row index
     * @param st the cumulative byte offset at the start of the row
     */
    private void cacheStIfNeeded(int row, long st) {
        if (row % cacheInterval == 0) {
            int chIndex = row / cacheInterval;
            if (chIndex >= cacheLength) {
                if (chIndex >= stCache.length) {
                    stCache = growCache(chIndex + 1);
                }
                stCache[chIndex] = st;
                cacheLength = chIndex + 1;
            }
        }
    }

    /**
     * Converts a cumulative byte offset into a {@code [row, col]} position.
     * @param offset the cumulative byte offset
     * @return a two-element array {@code {row, col}}
     */
    public int[] pos(long offset) {
        int result = Arrays.binarySearch(stCache, 0, cacheLength, offset);
        if (result >= 0) {
            return new int[] { result * cacheInterval, 0 };
        }
        int point = Math.max(~result - 1, 0);
        long st = stCache[point];
        int start = point * cacheInterval;
        if (iRowLengths != null) {
            final int[] lens = iRowLengths;
            for (int i = start; i < length; i++) {
                int len = lens[i];
                if (st + len > offset) {
                    return new int[] { i, (int) (offset - st) };
                }
                st += len;
            }
            return new int[] { length - 1, lens[length - 1] };
        } else {
            final short[] lens = sRowLengths;
            for (int i = start; i < length; i++) {
                int len = lens[i] & 0xFFFF;
                if (st + len > offset) {
                    return new int[] { i, (int) (offset - st) };
                }
                st += len;
            }
            return new int[] { length - 1, lens[length - 1] & 0xFFFF };
        }
    }

    /**
     * Processes the given byte array to determine the byte lengths of lines and counts of
     * carriage return (CR) and line feed (LF) characters.
     * @param bytes the byte array to be analyzed, where each line is separated
     *              by CR, LF, or CRLF depending on the encoding
     * @return a two-dimensional array of integers, where the first sub-array contains the
     *         byte lengths of each line, and the second sub-array contains the counts of
     *         CR and LF characters
     */
    int[][] rows(byte[] bytes) {

        if (bytes == null || bytes.length == 0) {
            return new int[][] { {}, {0, 0} };
        }
        IntArray intArray = IntArray.of();
        int[] crlf = traversRow(bytes, intArray);
        return new int[][] { intArray.get(), crlf };
    }

    /**
     * Scans the given byte array according to {@link #byteUnits} and {@link #bigEndian},
     * appending each line's byte length into {@code intArray} and counting CR and LF characters.
     * @param bytes the byte array to scan
     * @param intArray the accumulator receiving line byte lengths
     * @return a two-element array {@code {crCount, lfCount}}
     */
    int[] traversRow(byte[] bytes, IntArray intArray) {

        int crCount = 0, lfCount = 0, n = 0;

        if (byteUnits == 1) {

            for (byte aByte : bytes) {
                n++;
                if (aByte == '\r') {
                    crCount++;
                } else if (aByte == '\n') {
                    lfCount++;
                    intArray.add(n);
                    n = 0;
                }
            }
            intArray.add(n);

        } else if (byteUnits == 2) {
            if (bigEndian) {
                // UTF-16BE / UTF-16 (BE+BOM)  \r\n: 00 0D 00 0A    \n: 00 0A
                for (int i = 0; i < bytes.length; i += 2) {
                    byte aByte1 = bytes[i];
                    byte aByte2 = bytes[i + 1];
                    n += 2;
                    if (aByte1 == 0) {
                        if (aByte2 == '\r') {
                            crCount++;
                        } else if (aByte2 == '\n') {
                            lfCount++;
                            intArray.add(n);
                            n = 0;
                        }
                    }
                }
            } else {
                // UTF-16LE  \r\n: 0D 00 0A 00    \n: 0A 00
                for (int i = 0; i < bytes.length; i += 2) {
                    byte aByte1 = bytes[i];
                    byte aByte2 = bytes[i + 1];
                    n += 2;
                    if (aByte2 == 0) {
                        if (aByte1 == '\r') {
                            crCount++;
                        } else if (aByte1 == '\n') {
                            lfCount++;
                            intArray.add(n);
                            n = 0;
                        }
                    }
                }
            }
            intArray.add(n);

        } else if (byteUnits == 4) {
            if (bigEndian) {
                // UTF-32BE / UTF-32  \r\n: 00 00 00 0D 00 00 00 0A    \n: 00 00 00 0A
                for (int i = 0; i < bytes.length; i += 4) {
                    byte aByte1 = bytes[i];
                    byte aByte2 = bytes[i + 1];
                    byte aByte3 = bytes[i + 2];
                    byte aByte4 = bytes[i + 3];
                    n += 4;
                    if (aByte1 == 0 && aByte2 == 0 && aByte3 == 0) {
                        if (aByte4 == '\r') {
                            crCount++;
                        } else if (aByte4 == '\n') {
                            lfCount++;
                            intArray.add(n);
                            n = 0;
                        }
                    }
                }
            } else {
                // UTF-32LE  \r\n: 0D 00 00 00 0A 00 00 00    \n: 0A 00 00 00
                for (int i = 0; i < bytes.length; i += 4) {
                    byte aByte1 = bytes[i];
                    byte aByte2 = bytes[i + 1];
                    byte aByte3 = bytes[i + 2];
                    byte aByte4 = bytes[i + 3];
                    n += 4;
                    if (aByte2 == 0 && aByte3 == 0 && aByte4 == 0) {
                        if (aByte1 == '\r') {
                            crCount++;
                        } else if (aByte1 == '\n') {
                            lfCount++;
                            intArray.add(n);
                            n = 0;
                        }
                    }
                }
            }
            intArray.add(n);

        } else {
            throw new IllegalStateException("Unsupported byte width: " + byteUnits);
        }

        return new int[] { crCount, lfCount };
    }

    /**
     * Checks whether the given row byte length overflows the unsigned 16-bit {@code short} range.
     * @param value the row byte length to check
     * @return {@code true} if {@code value < 0} or {@code value > MAX_SHORT_LENGTH}
     */
    private static boolean isOverflow(int value) {
        return (value & ~MAX_SHORT_LENGTH) != 0;
    }

    /**
     * Promotes row-length storage from unsigned {@code short[]} ({@link #sRowLengths})
     * to 32-bit {@code int[]} ({@link #iRowLengths}), preserving existing unsigned values
     * and releasing {@link #sRowLengths}.
     * @param minCapacity the minimum required capacity of the new {@code int[]} array
     */
    private void promoteToInt(int minCapacity) {
        int oldCapacity = sRowLengths.length;
        int newCapacity = (minCapacity <= oldCapacity)
            ? oldCapacity
            : calcNewCapacity(oldCapacity, minCapacity, 100);
        int[] grown = new int[newCapacity];
        for (int i = 0; i < length; i++) {
            grown[i] = sRowLengths[i] & 0xFFFF;
        }
        iRowLengths = grown;
        sRowLengths = null;
    }

    /**
     * Grows {@link #sRowLengths} to at least {@code minCapacity}.
     * @param minCapacity the minimum required capacity
     */
    private void growShort(int minCapacity) {
        sRowLengths = Arrays.copyOf(
            sRowLengths, calcNewCapacity(sRowLengths.length, minCapacity, 100));
    }

    /**
     * Grows {@link #iRowLengths} to at least {@code minCapacity}.
     * @param minCapacity the minimum required capacity
     */
    private void growInt(int minCapacity) {
        iRowLengths = Arrays.copyOf(
            iRowLengths, calcNewCapacity(iRowLengths.length, minCapacity, 100));
    }

    /**
     * Calculates a grown array capacity using a 1.5x growth factor.
     * @param oldCapacity the current array capacity
     * @param minCapacity the minimum required capacity
     * @param defaultCapacity the fallback capacity if {@code oldCapacity == 0}
     * @return the new array capacity
     */
    private static int calcNewCapacity(int oldCapacity, int minCapacity, int defaultCapacity) {
        if (oldCapacity > 0) {
            return Math.min(
                Math.max(minCapacity, oldCapacity + (oldCapacity >> 1)),
                Integer.MAX_VALUE - 8);
        }
        return Math.max(defaultCapacity, minCapacity);
    }

    /**
     * Grow this subtotal cache array.
     * @param minCapacity the growth capacity
     * @return the grown long array
     */
    private long[] growCache(int minCapacity) {
        int oldCapacity = stCache.length;
        if (oldCapacity > 0) {
            int newCapacity = Math.min(
                Math.max(minCapacity, oldCapacity + (oldCapacity >> 2)),
                Integer.MAX_VALUE - 8);
            return stCache = Arrays.copyOf(stCache, newCapacity);
        } else {
            return stCache = new long[Math.max(10, minCapacity)];
        }
    }

    /**
     * Gets a copy of the row lengths as an {@code int[]} array.
     * @return a copy of the active row lengths
     */
    int[] rowLengths() {
        if (iRowLengths != null) {
            return Arrays.copyOf(iRowLengths, length);
        }
        int[] result = new int[length];
        for (int i = 0; i < length; i++) {
            result[i] = sRowLengths[i] & 0xFFFF;
        }
        return result;
    }

    /**
     * Gets a copy of the subtotal cache array.
     * @return a copy of the active subtotal cache entries
     */
    long[] stCache() {
        return Arrays.copyOf(stCache, cacheLength);
    }

    /**
     * Returns whether row lengths are currently stored in the compact unsigned {@code short[]} array.
     * @return {@code true} if compact {@code short[]} storage is in use, {@code false} if promoted to {@code int[]}
     */
    boolean isCompact() {
        return iRowLengths == null;
    }

}
