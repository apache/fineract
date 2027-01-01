/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The message of a database error can contain the values of the row. It belongs in the log and not in the response.
 */
class ErrorMessageConventionTest {

    private static final String CAUSE_TEXT = "(getMessage|getLocalizedMessage|getMostSpecificCause|getRootCause)\\s*\\(";

    private static final List<Pattern> CAUSE_IN_RESPONSE = List.of(Pattern.compile("\\bgetMappable\\s*\\([^;]*?" + CAUSE_TEXT),
            Pattern.compile("\"Unknown data integrity issue[^\"]*\"\\s*\\+[^;]*?(" + CAUSE_TEXT + "|\\bmessage\\b)"));

    @Test
    void databaseErrorsMustNotReturnTheMessageOfTheirCause() throws IOException {
        final List<String> violations = new ArrayList<>();
        int callers = 0;
        for (Path file : mainFiles()) {
            final String source = Files.readString(file);
            if (source.contains("getMappable(")) {
                callers++;
            }
            if (CAUSE_IN_RESPONSE.stream().anyMatch(pattern -> pattern.matcher(source).find())) {
                violations.add(file.getFileName().toString());
            }
        }
        assertThat(callers).isGreaterThan(50);
        assertThat(violations).isEmpty();
    }

    private static List<Path> mainFiles() throws IOException {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("settings.gradle"))) {
            root = root.getParent();
        }
        assertThat(root).as("root of the repository").isNotNull();

        final List<Path> result = new ArrayList<>();
        try (Stream<Path> modules = Files.list(root)) {
            for (Path sources : modules.map(module -> module.resolve("src/main/java")).filter(Files::isDirectory).toList()) {
                try (Stream<Path> files = Files.walk(sources)) {
                    files.filter(file -> file.toString().endsWith(".java")).forEach(result::add);
                }
            }
        }
        return result;
    }
}
