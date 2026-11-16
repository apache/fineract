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
package org.apache.fineract.infrastructure.bulkimport.populator.client;

import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils;
import org.apache.fineract.infrastructure.bulkimport.importhandler.client.ClientDatatableImportService;
import org.apache.fineract.infrastructure.bulkimport.populator.AbstractWorkbookPopulator;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnValueData;
import org.apache.poi.hssf.usermodel.HSSFDataValidationHelper;
import org.apache.poi.hssf.usermodel.HSSFSheet;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.ss.util.CellReference;

public final class ClientDatatableTemplateWriter {

    private static final String[] BOOLEAN_VALUES = { "True", "False" };
    private static final String ANY_DATE = "=DATE(1900,1,1)";
    private static final String DEFAULT_DATE_FORMAT = "yyyy-MM-dd";

    private ClientDatatableTemplateWriter() {}

    public static void write(final Sheet sheet, final int firstColumn, final List<DatatableData> datatables, final String format) {
        final String dateFormat = StringUtils.isBlank(format) ? DEFAULT_DATE_FORMAT : format;
        int columnCount = 0;
        for (DatatableData datatable : datatables) {
            columnCount += ClientDatatableImportService.inputColumns(datatable).size();
        }
        if (columnCount == 0) {
            return;
        }
        final Row header = headerRow(sheet);
        final DataValidationHelper validationHelper = new HSSFDataValidationHelper((HSSFSheet) sheet);
        final CellStyle dateStyle = formatStyle(sheet, dateFormat);
        final CellStyle dateTimeStyle = formatStyle(sheet, dateFormat + " HH:mm");
        int column = firstColumn;
        int lookupColumn = firstColumn + columnCount;
        for (DatatableData datatable : datatables) {
            for (ResultsetColumnHeaderData input : ClientDatatableImportService.inputColumns(datatable)) {
                final String label = ClientDatatableImportService.header(datatable, input);
                ImportHandlerUtils.writeString(column, header, label);
                sheet.setColumnWidth(column, TemplatePopulateImportConstants.MEDIUM_COL_SIZE);
                DataValidationConstraint constraint = null;
                if ((input.isCodeLookupDisplayType() || input.isCodeValueDisplayType()) && input.hasColumnValues()) {
                    writeLookup(sheet, lookupColumn, label, input);
                    constraint = validationHelper.createFormulaListConstraint(lookupName(sheet, lookupColumn, input));
                    lookupColumn++;
                } else if (input.isDateDisplayType() || input.isDateTimeDisplayType()) {
                    sheet.setDefaultColumnStyle(column, input.isDateDisplayType() ? dateStyle : dateTimeStyle);
                    constraint = validationHelper.createDateConstraint(DataValidationConstraint.OperatorType.GREATER_OR_EQUAL, ANY_DATE,
                            null, dateFormat);
                } else if (input.isBooleanDisplayType()) {
                    constraint = validationHelper.createExplicitListConstraint(BOOLEAN_VALUES);
                }
                if (constraint != null) {
                    sheet.addValidationData(validationHelper.createValidation(constraint,
                            new CellRangeAddressList(1, SpreadsheetVersion.EXCEL97.getLastRowIndex(), column, column)));
                }
                column++;
            }
        }
    }

    private static void writeLookup(final Sheet sheet, final int lookupColumn, final String label, final ResultsetColumnHeaderData input) {
        ImportHandlerUtils.writeString(lookupColumn, headerRow(sheet), "Lookup " + label);
        sheet.setColumnWidth(lookupColumn, TemplatePopulateImportConstants.MEDIUM_COL_SIZE);
        int rowIndex = 0;
        for (ResultsetColumnValueData value : input.getColumnValues()) {
            Row row = sheet.getRow(++rowIndex);
            if (row == null) {
                row = sheet.createRow(rowIndex);
            }
            ImportHandlerUtils.writeString(lookupColumn, row,
                    input.isCodeLookupDisplayType() ? value.getValue() + "-" + value.getId() : value.getValue());
        }
    }

    private static String lookupName(final Sheet sheet, final int lookupColumn, final ResultsetColumnHeaderData input) {
        final String columnLetter = CellReference.convertNumToColString(lookupColumn);
        final Name name = sheet.getWorkbook().createName();
        name.setNameName(AbstractWorkbookPopulator.sanitizedName("DatatableLookup_" + columnLetter));
        name.setRefersToFormula(
                "'" + sheet.getSheetName() + "'!$" + columnLetter + "$2:$" + columnLetter + "$" + (input.getColumnValues().size() + 1));
        return name.getNameName();
    }

    private static Row headerRow(final Sheet sheet) {
        final Row header = sheet.getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        return header != null ? header : sheet.createRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
    }

    private static CellStyle formatStyle(final Sheet sheet, final String format) {
        final CellStyle style = sheet.getWorkbook().createCellStyle();
        style.setDataFormat(sheet.getWorkbook().getCreationHelper().createDataFormat().getFormat(format));
        return style;
    }
}
