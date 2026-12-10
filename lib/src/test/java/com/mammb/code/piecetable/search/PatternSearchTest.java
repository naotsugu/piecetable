/*
 * Copyright 2022-2025 the original author or authors.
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
package com.mammb.code.piecetable.search;

import com.mammb.code.piecetable.PieceTable;
import com.mammb.code.piecetable.text.Reader;
import com.mammb.code.piecetable.text.SearchSourceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The test of {@link PatternSearch}.
 * @author Naotsugu Kobayashi
 */
public class PatternSearchTest {

    @Test
    void forward(@TempDir Path dir) throws IOException {

        Path path = dir.resolve(UUID.randomUUID() + ".txt");
        try (var writer = Files.newBufferedWriter(path)) {
            var line0 = "0".repeat(99) + "\n";
            var line1 = "0123" + "0".repeat(95) + "\n";
            for (int i = 1; i <= 5000; i++) {
                if (i % 100 == 0) {
                    writer.write(line1);
                } else {
                    writer.write(line0);
                }
            }
        }

        var pt = PieceTable.of(path);
        var index = Reader.of(path).index();
        var source = new SearchSourceImpl(pt, index, StandardCharsets.UTF_8, 0);
        var search = new PatternSearch(source, Pattern.LITERAL);

        var list = new ArrayList<FoundsInChunk>();
        search.forward("123", 0, 0, list::add);
        assertEquals(2, list.size());

        var founds = list.stream()
            .map(FoundsInChunk::founds)
            .flatMap(Collection::stream).toList();

        assertEquals(50, founds.size());

        int offset = 0;
        for (var found : founds) {
            offset += 100 * 99;
            assertEquals(offset + 1, found.offset());
            assertEquals(3, found.len());
            offset += 100;
        }
    }

}
