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
package org.apache.fineract.infrastructure.core.service.migration;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.exception.DatabaseException;
import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringLiquibase;

public class ExtendedSpringLiquibase extends SpringLiquibase {

    private LiquibaseChangeSetSkipper changeSetSkipper = new LiquibaseChangeSetSkipper(null);

    public void changeLogSync() throws LiquibaseException {
        try (Connection connection = getDataSource().getConnection(); Liquibase liquibase = createLiquibase(connection)) {
            liquibase.changeLogSync(getContexts());
        } catch (SQLException e) {
            throw new DatabaseException(e);
        }
    }

    public void setSkippedChangeSets(Collection<String> skippedChangeSets) {
        this.changeSetSkipper = new LiquibaseChangeSetSkipper(skippedChangeSets);
    }

    @Override
    protected void performUpdate(Liquibase liquibase) throws LiquibaseException {
        if (!changeSetSkipper.isEmpty()) {
            // The parser selects the values of context-specific changelog properties (for example ${current_date}) with
            // these contexts. Liquibase.update() sets them only after it parses the changelog itself.
            liquibase.getChangeLogParameters().setContexts(new Contexts(getContexts()));
            liquibase.getChangeLogParameters().setLabels(new LabelExpression(getLabelFilter()));
            // Liquibase.update() uses the changelog that getDatabaseChangeLog() parses and keeps, with the changed
            // preconditions
            changeSetSkipper.apply(liquibase.getDatabaseChangeLog());
        }
        super.performUpdate(liquibase);
    }
}
