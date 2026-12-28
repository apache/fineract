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
package org.apache.fineract.infrastructure.core.service.migration.aggregation;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AggregatedChangelogGeneratorTest {

    @Test
    void requiresMysqlForGenerationEvenWhenUsingTheMysqlDriver() {
        assertThatCode(() -> AggregatedChangelogGenerator.checkMysqlServer("8.4.0", "MySQL Community Server - GPL"))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> AggregatedChangelogGenerator.checkMysqlServer("5.5.5-12.2.0-MariaDB", "Distribution"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JSON");
        assertThatThrownBy(() -> AggregatedChangelogGenerator.checkMysqlServer("12.2.0", "MariaDB Server"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("MySQL");
    }

    @Test
    void acceptsTheCollationTheChangelogsSwitchTo() {
        assertThatCode(() -> AggregatedChangelogGenerator.checkMysqlCollation("utf8mb4_unicode_ci")).doesNotThrowAnyException();
    }

    @Test
    void refusesTheMysql8DefaultCollation() {
        assertThatThrownBy(() -> AggregatedChangelogGenerator.checkMysqlCollation("utf8mb4_0900_ai_ci"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("utf8mb4_0900_ai_ci")
                .hasMessageContaining("COLLATE utf8mb4_unicode_ci");
    }
}
