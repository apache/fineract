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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.assertj.core.api.Assertions.assertThat;

import liquibase.sql.Sql;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.junit.jupiter.api.Test;

class DatatableSchemaServiceImplTest {

    @Test
    void createsNonUniquePostgresIndexWithQuotedIdentifiers() {
        Sql[] statements = DatatableSchemaServiceImpl.createIndexSql(DatabaseType.POSTGRESQL, "idx\"Order", "Client Data", "order");

        assertThat(statements).extracting(Sql::toSql).containsExactly("CREATE INDEX \"idx\"\"Order\" ON \"Client Data\"(\"order\")");
    }

    @Test
    void createsNonUniqueMySqlIndexWithQuotedIdentifiers() {
        Sql[] statements = DatatableSchemaServiceImpl.createIndexSql(DatabaseType.MYSQL, "idx`Order", "Client Data", "order");

        assertThat(statements).extracting(Sql::toSql).containsExactly("CREATE INDEX `idx``Order` ON `Client Data`(`order`)");
    }
}
