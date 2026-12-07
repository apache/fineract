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
package org.apache.fineract.infrastructure.bulkimport.importhandler.office;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.infrastructure.bulkimport.constants.OfficeConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.infrastructure.bulkimport.importhandler.BulkImportTemplateLayout;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandler;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils.MandatoryColumn;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.command.OfficeCreateCommand;
import org.apache.fineract.organisation.office.data.OfficeCreateRequest;
import org.apache.fineract.organisation.office.data.OfficeCreateResponse;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class OfficeImportHandler implements ImportHandler {

    private static final Logger LOG = LoggerFactory.getLogger(OfficeImportHandler.class);
    static final String PARENT_OFFICE_ID_NOT_POSITIVE = "Parent OfficeId must be a positive number";
    private final CommandDispatcher dispatcher;
    private final PlatformSecurityContext context;

    @Autowired
    public OfficeImportHandler(final CommandDispatcher dispatcher, final PlatformSecurityContext context) {
        this.dispatcher = dispatcher;
        this.context = context;
    }

    @Override
    public Count process(final Workbook workbook, final String locale, final String dateFormat) {
        if (this.context.authenticatedUser().hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CREATE_OFFICE")) {
            return ImportHandlerUtils.rejectUnauthorizedRows(workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME),
                    OfficeConstants.STATUS_COL, "User has no authority to create offices", GlobalEntityType.OFFICES);
        }
        AtomicInteger errorCount = new AtomicInteger();
        Map<Integer, String> rowErrors = new HashMap<>();
        List<OfficeData> offices = readExcelFile(workbook, locale, dateFormat, errorCount, rowErrors);
        return importEntity(workbook, offices, dateFormat, locale, errorCount.get(), rowErrors);
    }

    private List<OfficeData> readExcelFile(final Workbook workbook, final String locale, final String dateFormat,
            final AtomicInteger errorCount, final Map<Integer, String> rowErrors) {
        List<OfficeData> offices = new ArrayList<>();
        Sheet officeSheet = workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
        Integer noOfEntries = BulkImportTemplateLayout.of(GlobalEntityType.OFFICES).countRows(officeSheet);
        for (int rowIndex = 1; rowIndex <= noOfEntries; rowIndex++) {
            Row row = officeSheet.getRow(rowIndex);
            if (ImportHandlerUtils.isNotImported(row, OfficeConstants.STATUS_COL)) {
                try {
                    offices.add(readOffice(row, locale, dateFormat, rowErrors));
                } catch (RuntimeException re) {
                    ImportHandlerUtils.logReadExcelError(re, officeSheet, rowIndex, OfficeConstants.STATUS_COL, errorCount);
                }
            }
        }
        return offices;
    }

    private OfficeData readOffice(final Row row, final String locale, final String dateFormat, final Map<Integer, String> rowErrors) {
        final String missingColumns = ImportHandlerUtils.missingColumnsError(row,
                new MandatoryColumn(OfficeConstants.OFFICE_NAME_COL, "Office Name"),
                new MandatoryColumn(OfficeConstants.OPENED_ON_COL, "Opened On Date"));
        if (missingColumns != null) {
            rowErrors.putIfAbsent(row.getRowNum(), missingColumns);
        }
        String officeName = ImportHandlerUtils.readAsString(OfficeConstants.OFFICE_NAME_COL, row);
        Long parentId = readParentOffice(row, rowErrors);
        if (parentId == null) {
            final String parentOffice = ImportHandlerUtils.readAsString(OfficeConstants.PARENT_OFFICE_NAME_COL, row);
            rowErrors.putIfAbsent(row.getRowNum(),
                    parentOffice == null ? "Parent Office is mandatory" : "Parent Office '" + parentOffice + "' not found");
        }
        LocalDate openedDate = ImportHandlerUtils.readAsDate(OfficeConstants.OPENED_ON_COL, row, dateFormat, locale);
        String externalId = ImportHandlerUtils.readAsString(OfficeConstants.EXTERNAL_ID_COL, row);
        OfficeData office = OfficeData.importInstance(officeName, parentId, openedDate, ExternalIdFactory.produce(externalId));
        office.setImportFields(row.getRowNum(), locale, dateFormat);
        return office;
    }

    static Long readParentOffice(final Row row, final Map<Integer, String> rowErrors) {
        final Long parentId = readParentOfficeId(row, rowErrors);
        final Cell parentIdCell = row.getCell(OfficeConstants.PARENT_OFFICE_ID_COL);
        if (parentId == null || parentIdCell == null || parentIdCell.getCellType() == CellType.FORMULA) {
            return parentId;
        }
        final String parentName = ImportHandlerUtils.readAsString(OfficeConstants.PARENT_OFFICE_NAME_COL, row);
        if (parentName != null && hasOfficeList(row.getSheet())) {
            final Long namedId = findListedOfficeId(row.getSheet(), parentName);
            if (namedId == null) {
                rowErrors.putIfAbsent(row.getRowNum(), "Parent Office '" + parentName + "' not found");
            } else if (!namedId.equals(parentId)) {
                rowErrors.putIfAbsent(row.getRowNum(), "Parent Office '" + parentName + "' does not match Parent OfficeId " + parentId);
            }
        }
        return parentId;
    }

    private static Long findListedOfficeId(final Sheet sheet, final String officeName) {
        for (Row lookupRow : sheet) {
            if (lookupRow.getRowNum() > 0
                    && officeName.equals(ImportHandlerUtils.readAsString(OfficeConstants.LOOKUP_OFFICE_COL, lookupRow))) {
                return ImportHandlerUtils.readAsLong(OfficeConstants.LOOKUP_OFFICE_ID_COL, lookupRow);
            }
        }
        return null;
    }

    private static boolean hasOfficeList(final Sheet sheet) {
        for (Row lookupRow : sheet) {
            if (lookupRow.getRowNum() > 0 && ImportHandlerUtils.readAsLong(OfficeConstants.LOOKUP_OFFICE_ID_COL, lookupRow) != null) {
                return true;
            }
        }
        return false;
    }

    private static Long readParentOfficeId(final Row row, final Map<Integer, String> rowErrors) {
        final Cell cell = row.getCell(OfficeConstants.PARENT_OFFICE_ID_COL);
        if (cell != null && cell.getCellType() == CellType.NUMERIC) {
            final double value = cell.getNumericCellValue();
            if (value >= 1 && value == Math.rint(value) && value <= Long.MAX_VALUE) {
                return (long) value;
            }
            rowErrors.putIfAbsent(row.getRowNum(), PARENT_OFFICE_ID_NOT_POSITIVE);
            return null;
        }
        final String text = ImportHandlerUtils.readAsString(OfficeConstants.PARENT_OFFICE_ID_COL, row);
        if (text == null) {
            return null;
        }
        if (text.matches("0*[1-9][0-9]{0,17}")) {
            return Long.parseLong(text);
        }
        rowErrors.putIfAbsent(row.getRowNum(), PARENT_OFFICE_ID_NOT_POSITIVE);
        return null;
    }

    private Count importEntity(final Workbook workbook, final List<OfficeData> offices, final String dateFormat, final String locale,
            final int readErrorCount, final Map<Integer, String> rowErrors) {
        Sheet officeSheet = workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
        int successCount = 0;
        int errorCount = readErrorCount;
        String errorMessage;
        for (OfficeData office : offices) {
            try {
                final String rowError = rowErrors.get(office.getRowIndex());
                if (rowError != null) {
                    throw new IllegalArgumentException(rowError);
                }
                final var command = new OfficeCreateCommand();
                final String openingDateStr = office.getOpeningDate() != null ? office.getOpeningDate().toString() : null;
                final var request = OfficeCreateRequest.builder().name(office.getName()).parentId(office.getParentId())
                        .openingDate(openingDateStr).externalId(office.getExternalId() != null ? office.getExternalId().getValue() : null)
                        .build();
                command.setPayload(request);
                final Supplier<OfficeCreateResponse> response = dispatcher.dispatch(command);
                log.debug("Imported office {}", response.get().getResourceId());
                successCount++;
                Cell statusCell = officeSheet.getRow(office.getRowIndex()).createCell(OfficeConstants.STATUS_COL);
                statusCell.setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
                statusCell.setCellStyle(ImportHandlerUtils.getCellStyle(workbook, IndexedColors.LIGHT_GREEN));
            } catch (RuntimeException ex) {
                errorCount++;
                LOG.error("Problem occurred in importEntity function", ex);
                errorMessage = ImportHandlerUtils.getErrorMessage(ex);
                ImportHandlerUtils.writeErrorMessage(officeSheet, office.getRowIndex(), errorMessage, OfficeConstants.STATUS_COL);
            }
        }
        officeSheet.setColumnWidth(OfficeConstants.STATUS_COL, TemplatePopulateImportConstants.SMALL_COL_SIZE);
        ImportHandlerUtils.writeString(OfficeConstants.STATUS_COL, officeSheet.getRow(0),
                TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
        return Count.instance(successCount, errorCount);
    }
}
