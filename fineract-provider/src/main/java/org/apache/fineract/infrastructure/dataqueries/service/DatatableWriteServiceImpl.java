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

import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;

@RequiredArgsConstructor
public class DatatableWriteServiceImpl implements DatatableWriteService {

    protected final DatatableSchemaService datatableSchemaService;
    protected final DatatableEntryWriteService datatableEntryWriteService;

    // --- DbUtils ---

    @Override
    public void registerDatatable(final String dataTableName, final String entityName, final String entitySubType) {
        datatableSchemaService.registerDatatable(dataTableName, entityName, entitySubType);
    }

    @Override
    public void registerDatatable(final JsonCommand command) {
        datatableSchemaService.registerDatatable(command);
    }

    @Override
    public void registerDatatable(final JsonCommand command, final String permissionSql) {
        datatableSchemaService.registerDatatable(command, permissionSql);
    }

    @Override
    public void deregisterDatatable(final String datatable) {
        datatableSchemaService.deregisterDatatable(datatable);
    }

    @Override
    public CommandProcessingResult createDatatable(final JsonCommand command) {
        return datatableSchemaService.createDatatable(command);
    }

    @Override
    public void updateDatatable(final String datatableName, final JsonCommand command) {
        datatableSchemaService.updateDatatable(datatableName, command);
    }

    @Override
    public void deleteDatatable(final String datatableName) {
        datatableSchemaService.deleteDatatable(datatableName);
    }

    @Override
    public CommandProcessingResult createNewDatatableEntry(final String dataTableName, final Long appTableId, final JsonCommand command) {
        return datatableEntryWriteService.createNewDatatableEntry(dataTableName, appTableId, command);
    }

    @Override
    public CommandProcessingResult createNewDatatableEntry(final String dataTableName, final Long appTableId, final String json) {
        return datatableEntryWriteService.createNewDatatableEntry(dataTableName, appTableId, json);
    }

    @Override
    public CommandProcessingResult createPPIEntry(final String dataTableName, final Long appTableId, final JsonCommand command) {
        return datatableEntryWriteService.createPPIEntry(dataTableName, appTableId, command);
    }

    @Override
    public CommandProcessingResult updateDatatableEntryOneToOne(final String dataTableName, final Long appTableId,
            final JsonCommand command) {
        return datatableEntryWriteService.updateDatatableEntryOneToOne(dataTableName, appTableId, command);
    }

    @Override
    public CommandProcessingResult updateDatatableEntryOneToMany(final String dataTableName, final Long appTableId, final Long datatableId,
            final JsonCommand command) {
        return datatableEntryWriteService.updateDatatableEntryOneToMany(dataTableName, appTableId, datatableId, command);
    }

    @Override
    public CommandProcessingResult deleteDatatableEntries(final String dataTableName, final Long appTableId, JsonCommand command) {
        return datatableEntryWriteService.deleteDatatableEntries(dataTableName, appTableId, command);
    }

    @Override
    public CommandProcessingResult deleteDatatableEntry(final String dataTableName, final Long appTableId, final Long datatableId,
            JsonCommand command) {
        return datatableEntryWriteService.deleteDatatableEntry(dataTableName, appTableId, datatableId, command);
    }

    @Override
    public void deleteDatatableEntriesOfEntity(final EntityTables entityTable, final Long appTableId) {
        datatableEntryWriteService.deleteDatatableEntriesOfEntity(entityTable, appTableId);
    }
}
