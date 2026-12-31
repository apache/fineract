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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils;
import org.apache.fineract.infrastructure.dataqueries.api.DataTableApiConstant;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.EntityTables;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.StatusEnum;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecks;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecksRepository;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableReadService;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.apache.fineract.portfolio.search.SearchConstants;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ClientDatatableImportService {

    static final String DATE_FORMAT = "yyyy-MM-dd";
    static final String DATE_TIME_FORMAT = "yyyy-MM-dd HH:mm:ss";
    private static final String LOCALE = "en";
    private static final String REGISTERED_TABLE_NAME = "registeredTableName";
    private static final String DATA = "data";

    private static final Set<String> SYSTEM_COLUMNS = Set.of(EntityTables.CLIENT.getForeignKeyColumnNameOnDatatable(),
            DataTableApiConstant.CREATEDAT_FIELD_NAME, DataTableApiConstant.UPDATEDAT_FIELD_NAME);

    private final EntityDatatableChecksRepository entityDatatableChecksRepository;
    private final DatatableReadService datatableReadService;

    public List<DatatableData> requiredDatatables(final LegalForm legalForm) {
        return entityDatatableChecksRepository
                .findByEntityAndStatusAndSubtype(EntityTables.CLIENT.getName(), StatusEnum.CREATE.getValue(), legalForm.getLabel()).stream()
                .map(EntityDatatableChecks::getDatatableName).distinct().map(datatableReadService::retrieveDatatable).toList();
    }

    public static List<ResultsetColumnHeaderData> inputColumns(final DatatableData datatable) {
        return datatable.getColumnHeaderData().stream().filter(column -> !column.getIsColumnPrimaryKey())
                .filter(column -> !SYSTEM_COLUMNS.contains(column.getColumnName().toLowerCase(Locale.ROOT))).toList();
    }

    public static String header(final DatatableData datatable, final ResultsetColumnHeaderData column) {
        return datatable.getRegisteredTableName() + "." + column.getColumnName() + (column.isMandatory() ? "*" : "");
    }

    public List<Column> readHeader(final Sheet sheet, final int firstColumn, final LegalForm legalForm) {
        final Map<String, Column> byHeader = new HashMap<>();
        for (DatatableData datatable : requiredDatatables(legalForm)) {
            for (ResultsetColumnHeaderData column : inputColumns(datatable)) {
                byHeader.put(Strings.CS.removeEnd(header(datatable, column), "*"),
                        new Column(-1, datatable.getRegisteredTableName(), column));
            }
        }
        final List<Column> columns = new ArrayList<>();
        final Row headerRow = sheet.getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        if (headerRow == null || byHeader.isEmpty()) {
            return columns;
        }
        for (int index = firstColumn; index < headerRow.getLastCellNum(); index++) {
            final String label = ImportHandlerUtils.readAsString(index, headerRow);
            final Column column = label == null ? null : byHeader.get(Strings.CS.removeEnd(label.trim(), "*").trim());
            if (column != null) {
                columns.add(new Column(index, column.datatable(), column.header()));
            }
        }
        return columns;
    }

    public JsonArray readDatatables(final Row row, final List<Column> columns, final String dateFormat, final String locale) {
        final Map<String, JsonObject> dataByDatatable = new LinkedHashMap<>();
        for (Column column : columns) {
            final String value = readValue(row, column, dateFormat, locale);
            if (value != null) {
                dataByDatatable.computeIfAbsent(column.datatable(), datatable -> newEntryData())
                        .addProperty(column.header().getColumnName(), value);
            }
        }
        final JsonArray datatables = new JsonArray();
        dataByDatatable.forEach((datatable, data) -> {
            final JsonObject entry = new JsonObject();
            entry.addProperty(REGISTERED_TABLE_NAME, datatable);
            entry.add(DATA, data);
            datatables.add(entry);
        });
        return datatables;
    }

    private static JsonObject newEntryData() {
        final JsonObject data = new JsonObject();
        data.addProperty(SearchConstants.API_PARAM_LOCALE, LOCALE);
        data.addProperty(SearchConstants.API_PARAM_DATE_FORMAT, DATE_FORMAT);
        data.addProperty(SearchConstants.API_PARAM_DATETIME_FORMAT, DATE_TIME_FORMAT);
        return data;
    }

    private static String readValue(final Row row, final Column column, final String dateFormat, final String locale) {
        final int index = column.index();
        final Cell cell = row.getCell(index);
        if (isBlank(cell)) {
            return null;
        }
        final ResultsetColumnHeaderData header = column.header();
        if (header.isCodeLookupDisplayType()) {
            return String.valueOf(ImportHandlerUtils.readDropdownId(index, row));
        }
        if (header.isDateDisplayType()) {
            return ImportHandlerUtils.readAsDate(index, row, dateFormat, locale).format(DateTimeFormatter.ofPattern(DATE_FORMAT));
        }
        if (header.isDateTimeDisplayType() && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().format(DateTimeFormatter.ofPattern(DATE_TIME_FORMAT));
        }
        if (header.isBooleanDisplayType()) {
            return readBoolean(cell, index, row).toString();
        }
        if (header.isIntegerDisplayType()) {
            return ImportHandlerUtils.readAsLong(index, row).toString();
        }
        if (header.isDecimalDisplayType()) {
            return BigDecimal.valueOf(ImportHandlerUtils.readAsDouble(index, row)).stripTrailingZeros().toPlainString();
        }
        return ImportHandlerUtils.readAsString(index, row);
    }

    private static Boolean readBoolean(final Cell cell, final int index, final Row row) {
        if (cell.getCellType() == CellType.BOOLEAN) {
            return cell.getBooleanCellValue();
        }
        final Boolean value = BooleanUtils.toBooleanObject(StringUtils.trim(ImportHandlerUtils.readAsString(index, row)));
        if (value == null) {
            throw new IllegalArgumentException(ImportHandlerUtils.columnLabel(index, row) + " must be TRUE or FALSE");
        }
        return value;
    }

    private static boolean isBlank(final Cell cell) {
        return cell == null || cell.getCellType() == CellType.BLANK
                || (cell.getCellType() == CellType.STRING && StringUtils.isBlank(cell.getStringCellValue()));
    }

    public record Column(int index, String datatable, ResultsetColumnHeaderData header) {
    }
}
