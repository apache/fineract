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
package org.apache.fineract.infrastructure.bulkimport.importhandler.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.AllArgsConstructor;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.CommandWrapperBuilder;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.ClientEntityConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.infrastructure.bulkimport.importhandler.BulkImportTemplateLayout;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandler;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils.MandatoryColumn;
import org.apache.fineract.infrastructure.bulkimport.importhandler.helper.DateSerializer;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.portfolio.address.data.AddressData;
import org.apache.fineract.portfolio.client.api.ClientApiConstants;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.data.ClientNonPersonData;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class ClientEntityImportHandler implements ImportHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ClientEntityImportHandler.class);
    private final PortfolioCommandSourceWritePlatformService commandsSourceWritePlatformService;
    private final ExternalIdFactory externalIdFactory;
    private final ClientDatatableImportService clientDatatableImportService;

    @Override
    public Count process(final Workbook workbook, final String locale, final String dateFormat) {

        AtomicInteger errorCount = new AtomicInteger();
        Map<Integer, JsonArray> datatables = new HashMap<>();
        List<ClientData> clients = readExcelFile(workbook, locale, dateFormat, errorCount, datatables);
        return importEntity(workbook, clients, dateFormat, locale, errorCount.get(), datatables);
    }

    private List<ClientData> readExcelFile(final Workbook workbook, final String locale, final String dateFormat,
            final AtomicInteger errorCount, final Map<Integer, JsonArray> datatables) {
        List<ClientData> clients = new ArrayList<>();
        Sheet clientSheet = workbook.getSheet(TemplatePopulateImportConstants.CLIENT_ENTITY_SHEET_NAME);
        Integer noOfEntries = BulkImportTemplateLayout.of(GlobalEntityType.CLIENTS_ENTITY).countRows(clientSheet);
        List<ClientDatatableImportService.Column> datatableColumns = clientDatatableImportService.readHeader(clientSheet,
                ClientEntityConstants.DATATABLE_START_COL, LegalForm.ENTITY);
        for (int rowIndex = 1; rowIndex <= noOfEntries; rowIndex++) {
            Row row;
            row = clientSheet.getRow(rowIndex);
            if (ImportHandlerUtils.isNotImported(row, ClientEntityConstants.STATUS_COL)) {
                try {
                    ClientData client = readClient(workbook, row, locale, dateFormat);
                    JsonArray clientDatatables = clientDatatableImportService.readDatatables(row, datatableColumns, dateFormat, locale);
                    clients.add(client);
                    if (!clientDatatables.isEmpty()) {
                        datatables.put(client.getRowIndex(), clientDatatables);
                    }
                } catch (RuntimeException re) {
                    ImportHandlerUtils.logReadExcelError(re, clientSheet, rowIndex, ClientEntityConstants.STATUS_COL, errorCount);
                }
            }
        }
        return clients;
    }

    private ClientData readClient(final Workbook workbook, final Row row, final String locale, final String dateFormat) {
        ImportHandlerUtils.requireColumns(row, new MandatoryColumn(ClientEntityConstants.OFFICE_NAME_COL, "Office"),
                new MandatoryColumn(ClientEntityConstants.ACTIVE_COL, "Active"));
        Long legalFormId = 2L;
        String name = ImportHandlerUtils.readAsString(ClientEntityConstants.NAME_COL, row);
        String officeName = ImportHandlerUtils.readAsString(ClientEntityConstants.OFFICE_NAME_COL, row);
        Long officeId = ImportHandlerUtils.requireLookupId(
                ImportHandlerUtils.getIdByName(workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME), officeName), "Office",
                officeName);
        String staffName = ImportHandlerUtils.readAsString(ClientEntityConstants.STAFF_NAME_COL, row);
        Long staffId = null;
        if (staffName != null) {
            staffId = ImportHandlerUtils.getIdByName(workbook.getSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME), staffName);
        }
        LocalDate incorportionDate = ImportHandlerUtils.readAsDate(ClientEntityConstants.INCOPORATION_DATE_COL, row, dateFormat, locale);
        LocalDate incorporationTill = ImportHandlerUtils.readAsDate(ClientEntityConstants.INCOPORATION_VALID_TILL_COL, row, dateFormat,
                locale);
        String mobileNo = ImportHandlerUtils.readAsDigits(ClientEntityConstants.MOBILE_NO_COL, row, "Mobile number");

        Long clientTypeId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.CLIENT_TYPE_COL, row);
        Long clientClassicationId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.CLIENT_CLASSIFICATION_COL, row);
        String incorporationNo = ImportHandlerUtils.readAsString(ClientEntityConstants.INCOPORATION_NUMBER_COL, row);

        Long mainBusinessId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.MAIN_BUSINESS_LINE, row);
        Long constitutionId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.CONSTITUTION_COL, row);
        String remarks = ImportHandlerUtils.readAsString(ClientEntityConstants.REMARKS_COL, row);

        ClientNonPersonData clientNonPersonData = ClientNonPersonData.importInstance(incorporationNo, incorporationTill, remarks,
                mainBusinessId, constitutionId, locale, dateFormat);

        ExternalId externalId = externalIdFactory.create(ImportHandlerUtils.readAsString(ClientEntityConstants.EXTERNAL_ID_COL, row));

        Boolean active = ImportHandlerUtils.readAsMandatoryBoolean(ClientEntityConstants.ACTIVE_COL, row, "Active");

        LocalDate submittedOn = ImportHandlerUtils.readAsDate(ClientEntityConstants.SUBMITTED_ON_COL, row, dateFormat, locale);

        LocalDate activationDate = ImportHandlerUtils.readAsDate(ClientEntityConstants.ACTIVATION_DATE_COL, row, dateFormat, locale);
        if (!active) {
            activationDate = submittedOn;
        } else {
            ImportHandlerUtils.requireSubmittedOnNotAfterActivation(submittedOn, activationDate);
        }
        AddressData addressDataObj;
        Collection<AddressData> addressList = null;
        if (ImportHandlerUtils.readAsBoolean(ClientEntityConstants.ADDRESS_ENABLED, row)) {
            Long addressTypeId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.ADDRESS_TYPE_COL, row);
            String street = ImportHandlerUtils.readAsString(ClientEntityConstants.STREET_COL, row);
            String addressLine1 = ImportHandlerUtils.readAsString(ClientEntityConstants.ADDRESS_LINE_1_COL, row);
            String addressLine2 = ImportHandlerUtils.readAsString(ClientEntityConstants.ADDRESS_LINE_2_COL, row);
            String addressLine3 = ImportHandlerUtils.readAsString(ClientEntityConstants.ADDRESS_LINE_3_COL, row);
            String city = ImportHandlerUtils.readAsString(ClientEntityConstants.CITY_COL, row);

            String postalCode = ImportHandlerUtils.readAsString(ClientEntityConstants.POSTAL_CODE_COL, row);
            Boolean isActiveAddress = ImportHandlerUtils.readAsBoolean(ClientEntityConstants.IS_ACTIVE_ADDRESS_COL, row);

            Long stateProvinceId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.STATE_PROVINCE_COL, row);
            Long countryId = ImportHandlerUtils.readDropdownId(ClientEntityConstants.COUNTRY_COL, row);
            addressDataObj = new AddressData(addressTypeId, street, addressLine1, addressLine2, addressLine3, city, postalCode,
                    isActiveAddress, stateProvinceId, countryId);
            addressList = new ArrayList<>(List.of(addressDataObj));
        }
        return ClientData.importClientEntityInstance(legalFormId, row.getRowNum(), name, officeId, clientTypeId, clientClassicationId,
                staffId, active, activationDate, submittedOn, externalId, incorportionDate, mobileNo, clientNonPersonData, addressList,
                locale, dateFormat);
    }

    private Count importEntity(final Workbook workbook, final List<ClientData> clients, final String dateFormat, final String locale,
            final int readErrorCount, final Map<Integer, JsonArray> datatables) {
        Sheet clientSheet = workbook.getSheet(TemplatePopulateImportConstants.CLIENT_ENTITY_SHEET_NAME);

        int successCount = 0;
        int errorCount = readErrorCount;
        String errorMessage;

        GsonBuilder gsonBuilder = GoogleGsonSerializerHelper.createGsonBuilder();
        gsonBuilder.registerTypeAdapter(LocalDate.class, new DateSerializer(dateFormat, locale));

        for (ClientData client : clients) {
            try {
                JsonObject payload = gsonBuilder.create().toJsonTree(client).getAsJsonObject();
                JsonArray clientDatatables = datatables.get(client.getRowIndex());
                if (clientDatatables != null) {
                    payload.add(ClientApiConstants.datatables, clientDatatables);
                }
                final CommandWrapper commandRequest = new CommandWrapperBuilder() //
                        .createClient() //
                        .withJson(payload.toString()) //
                        .build(); //
                commandsSourceWritePlatformService.logCommandSource(commandRequest);
                successCount++;
                Cell statusCell = clientSheet.getRow(client.getRowIndex()).createCell(ClientEntityConstants.STATUS_COL);
                statusCell.setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
                statusCell.setCellStyle(ImportHandlerUtils.getCellStyle(workbook, IndexedColors.LIGHT_GREEN));
            } catch (RuntimeException ex) {
                errorCount++;
                LOG.error("Problem occurred in importEntity function", ex);
                errorMessage = ImportHandlerUtils.getErrorMessage(ex);
                ImportHandlerUtils.writeErrorMessage(clientSheet, client.getRowIndex(), errorMessage, ClientEntityConstants.STATUS_COL);
            }
        }
        clientSheet.setColumnWidth(ClientEntityConstants.STATUS_COL, TemplatePopulateImportConstants.SMALL_COL_SIZE);
        ImportHandlerUtils.writeString(ClientEntityConstants.STATUS_COL,
                clientSheet.getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX), TemplatePopulateImportConstants.STATUS_COLUMN_HEADER);

        return Count.instance(successCount, errorCount);
    }

}
