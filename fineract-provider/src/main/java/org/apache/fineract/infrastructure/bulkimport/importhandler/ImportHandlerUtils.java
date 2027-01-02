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
package org.apache.fineract.infrastructure.bulkimport.importhandler;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.exception.AbstractPlatformException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.JsonParserHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.calendar.data.CalendarCreateRequest;
import org.apache.fineract.portfolio.calendar.data.CalendarData;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.CellValue;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.SheetVisibility;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellReference;

@Slf4j
public final class ImportHandlerUtils {

    private static final String NOT_A_NUMBER = " must be a number";
    private static final String ROW_VALUE_MISSING = "A value in this row is missing or invalid";
    private static final String ROW_NUMBER_INVALID = "A number in this row is empty or not a number";
    private static final Pattern WHOLE_NUMBER_WITH_EMPTY_DECIMAL = Pattern.compile("-?\\d+\\.0");

    private ImportHandlerUtils() {

    }

    public static void logReadExcelError(final RuntimeException re, final Sheet sheet, final int rowIndex, final int statusCol,
            final AtomicInteger errorCount) {
        log.error("Problem occurred in readExcelFile function", re);
        errorCount.incrementAndGet();
        String errorMessage = getErrorMessage(re);
        writeErrorMessage(sheet, rowIndex, errorMessage, statusCol);
    }

    /**
     * Marks every unimported row in {@code sheet} as failed with {@code authorizationMessage} without reading or
     * mapping row cells. Rows are counted the same way as the import itself ({@link BulkImportTemplateLayout}), so the
     * reported error count matches the Total Records of the import report.
     */
    public static Count rejectUnauthorizedRows(final Sheet sheet, final int statusCol, final String authorizationMessage,
            final GlobalEntityType entityType) {
        final int noOfEntries = BulkImportTemplateLayout.of(entityType).countRows(sheet);
        int errorCount = 0;
        for (int rowIndex = 1; rowIndex <= noOfEntries; rowIndex++) {
            final Row row = sheet.getRow(rowIndex);
            if (isNotImported(row, statusCol)) {
                errorCount++;
                writeErrorMessage(sheet, rowIndex, authorizationMessage, statusCol);
            }
        }
        sheet.setColumnWidth(statusCol, TemplatePopulateImportConstants.SMALL_COL_SIZE);
        final Row headerRow = sheet.getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        if (headerRow != null) {
            writeString(statusCol, headerRow, TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
        }
        return Count.instance(0, errorCount);
    }

    /**
     * Like {@link #rejectUnauthorizedRows(Sheet, int, String, GlobalEntityType)}, for the templates that write the
     * progress of a row to {@code statusCol} and its error to {@code failureCol} (groups and centers). A row whose
     * entity an earlier run already created ({@value TemplatePopulateImportConstants#STATUS_MEETING_FAILED}) keeps that
     * status, so a later run by a user with the permission does not create the entity again.
     */
    public static Count rejectUnauthorizedRows(final Sheet sheet, final int statusCol, final int failureCol,
            final String authorizationMessage, final GlobalEntityType entityType) {
        final int noOfEntries = BulkImportTemplateLayout.of(entityType).countRows(sheet);
        int errorCount = 0;
        for (int rowIndex = 1; rowIndex <= noOfEntries; rowIndex++) {
            final Row row = sheet.getRow(rowIndex);
            if (isNotImported(row, statusCol)) {
                errorCount++;
                final String status = TemplatePopulateImportConstants.STATUS_MEETING_FAILED.equals(readAsString(statusCol, row))
                        ? TemplatePopulateImportConstants.STATUS_MEETING_FAILED
                        : TemplatePopulateImportConstants.STATUS_CREATION_FAILED;
                final Cell statusCell = row.createCell(statusCol);
                statusCell.setCellValue(status);
                statusCell.setCellStyle(getCellStyle(sheet.getWorkbook(), IndexedColors.RED));
                row.createCell(failureCol).setCellValue(authorizationMessage);
            }
        }
        return Count.instance(0, errorCount);
    }

    public static Integer getNumberOfRows(Sheet sheet, int primaryColumn) {
        Integer noOfEntries = 0;
        // getLastRowNum and getPhysicalNumberOfRows showing false values
        // sometimes
        int maxRows = sheet.getLastRowNum();
        while (noOfEntries < maxRows) {
            Row row = sheet.getRow(noOfEntries + 1);
            if (row == null) {
                break;
            }
            Cell cell = row.getCell(primaryColumn);
            if (cell == null || cell.getCellType() == CellType.BLANK) {
                break;
            }
            noOfEntries++;
        }
        return noOfEntries;
    }

    public static Integer getNumberOfRows(Sheet sheet, List<Integer> columns) {
        int noOfEntries = 0;
        int maxRows = sheet.getLastRowNum();
        while (noOfEntries < maxRows) {
            Row row = sheet.getRow(noOfEntries + 1);
            if (row == null || isBlankRow(row, columns)) {
                break;
            }
            noOfEntries++;
        }
        return noOfEntries;
    }

    private static boolean isBlankRow(Row row, List<Integer> columns) {
        for (int column : columns) {
            if (!isBlankCell(row, column)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isNotImported(Row row, int statusColumn) {
        if (readAsString(statusColumn, row) != null) {
            return !readAsString(statusColumn, row).equals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        } else {
            return true;
        }
    }

    public static Long readAsLong(int colIndex, Row row) {
        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return null;
        }
        if (c.getCellType() == CellType.FORMULA) {
            FormulaEvaluator eval = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
            if (eval != null) {
                try {
                    CellValue value = eval.evaluate(c);
                    if (value != null) {
                        if (value.getCellType() == CellType.BLANK) {
                            return null;
                        } else if (value.getCellType() == CellType.NUMERIC) {
                            return ((Double) value.getNumberValue()).longValue();
                        } else if (value.getCellType() == CellType.STRING) {
                            String str = value.getStringValue();
                            return StringUtils.isBlank(str) ? null : parseLong(str.trim(), colIndex, row);
                        }
                    }
                } catch (NumberFormatException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Cell evaluation error: ", e);
                }
            }
            CellType cachedType = c.getCachedFormulaResultType();
            if (cachedType == CellType.NUMERIC) {
                return ((Double) c.getNumericCellValue()).longValue();
            } else if (cachedType == CellType.STRING) {
                String val = c.getStringCellValue().trim();
                return StringUtils.isBlank(val) ? null : parseLong(val, colIndex, row);
            } else if (cachedType == CellType.BLANK) {
                return null;
            }
            return null;
        } else if (c.getCellType() == CellType.NUMERIC) {
            return ((Double) c.getNumericCellValue()).longValue();
        } else if (c.getCellType() == CellType.STRING) {
            String text = c.getStringCellValue().trim();
            if (StringUtils.isBlank(text)) {
                return null;
            }
            return parseLong(text, colIndex, row);
        } else {
            return null;
        }
    }

    private static Long parseLong(String text, int colIndex, Row row) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw notANumber(colIndex, row, ex);
        }
    }

    private static Integer parseInt(String text, int colIndex, Row row) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            throw notANumber(colIndex, row, ex);
        }
    }

    private static Double parseDouble(String text, int colIndex, Row row) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException ex) {
            throw notANumber(colIndex, row, ex);
        }
    }

    public static String columnLabel(int colIndex, Row row) {
        Row header = row.getSheet().getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        Cell cell = header == null ? null : header.getCell(colIndex);
        String label = cell != null && cell.getCellType() == CellType.STRING ? cell.getStringCellValue().trim() : "";
        label = Strings.CS.removeEnd(label, "*").trim();
        return label.isEmpty() ? "Column " + CellReference.convertNumToColString(colIndex) : label;
    }

    private static CellNotANumberException notANumber(int colIndex, Row row, NumberFormatException cause) {
        CellNotANumberException exception = new CellNotANumberException(columnLabel(colIndex, row) + NOT_A_NUMBER);
        exception.initCause(cause);
        return exception;
    }

    public static String readAsDigits(int colIndex, Row row, String label) {
        Cell c = row.getCell(colIndex);
        if (c != null && (c.getCellType() == CellType.NUMERIC
                || (c.getCellType() == CellType.FORMULA && c.getCachedFormulaResultType() == CellType.NUMERIC))) {
            Long number = readAsLong(colIndex, row);
            return number == null ? null : number.toString();
        }
        String text = readAsString(colIndex, row);
        if (StringUtils.isBlank(text)) {
            return null;
        }
        String digits = Strings.CS.removeStart(text, "+");
        if (!digits.matches("[0-9]+")) {
            throw new IllegalArgumentException(label + " must contain digits only");
        }
        return digits;
    }

    public static Long readDropdownId(int colIndex, Row row) {
        String value = readAsString(colIndex, row);
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String id = StringUtils.substringAfterLast(value, "-").trim();
        if (!id.matches("[0-9]+")) {
            throw new IllegalArgumentException(columnLabel(colIndex, row) + " '" + value.trim() + "' not found");
        }
        return Long.parseLong(id);
    }

    private static final MathContext EXCEL_PRECISION = new MathContext(15);

    public static String amountDigitsError(final BigDecimal amount, final Integer currencyDigits) {
        if (amount != null && currencyDigits != null && amount.round(EXCEL_PRECISION).stripTrailingZeros().scale() > currencyDigits) {
            return "Amount has more decimal places than the currency allows (" + currencyDigits + ")";
        }
        return null;
    }

    public static void requireAmountWithinCurrencyDigits(final BigDecimal amount, final Integer currencyDigits) {
        final String error = amountDigitsError(amount, currencyDigits);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
    }

    public static void requireSubmittedOnNotAfterActivation(final LocalDate submittedOn, final LocalDate activationDate) {
        if (submittedOn != null && activationDate != null && DateUtils.isAfter(submittedOn, activationDate)) {
            throw new IllegalArgumentException("Submitted On date cannot be after the Activation date");
        }
    }

    public static Long requireLookupId(Long id, String label, String name) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(name == null ? label + " is mandatory" : label + " '" + name + "' not found");
        }
        return id;
    }

    public static String readAsString(int colIndex, Row row) {

        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return null;
        }
        if (c.getCellType() == CellType.FORMULA) {
            FormulaEvaluator eval = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
            if (eval != null) {
                try {
                    CellValue value = eval.evaluate(c);
                    if (value != null) {
                        if (value.getCellType() == CellType.BLANK) {
                            return null;
                        } else if (value.getCellType() == CellType.STRING) {
                            String res = trimEmptyDecimalPortion(value.getStringValue().trim());
                            return StringUtils.isNotEmpty(res) ? res.trim() : null;
                        } else if (value.getCellType() == CellType.NUMERIC) {
                            return ((Double) value.getNumberValue()).intValue() + "";
                        } else if (value.getCellType() == CellType.BOOLEAN) {
                            return value.getBooleanValue() + "";
                        }
                    }
                } catch (Exception e) {
                    log.error("Cell evaluation error: ", e);
                }
            }
            CellType cachedType = c.getCachedFormulaResultType();
            if (cachedType == CellType.STRING) {
                String res = trimEmptyDecimalPortion(c.getStringCellValue().trim());
                return StringUtils.isNotEmpty(res) ? res.trim() : null;
            } else if (cachedType == CellType.NUMERIC) {
                return ((Double) c.getNumericCellValue()).intValue() + "";
            } else if (cachedType == CellType.BOOLEAN) {
                return c.getBooleanCellValue() + "";
            } else if (cachedType == CellType.BLANK) {
                return null;
            }
            return null;
        } else if (c.getCellType() == CellType.STRING) {
            String res = trimEmptyDecimalPortion(c.getStringCellValue().trim());
            return StringUtils.isNotEmpty(res) ? res.trim() : null;

        } else if (c.getCellType() == CellType.NUMERIC) {
            return ((Double) row.getCell(colIndex).getNumericCellValue()).intValue() + "";
        } else if (c.getCellType() == CellType.BOOLEAN) {
            return c.getBooleanCellValue() + "";
        } else {
            return null;
        }
    }

    public static String trimEmptyDecimalPortion(String result) {
        if (result != null && WHOLE_NUMBER_WITH_EMPTY_DECIMAL.matcher(result).matches()) {
            return result.substring(0, result.length() - 2);
        } else {
            return result;
        }
    }

    public static LocalDate readAsDate(int colIndex, Row row) {
        return readAsDate(colIndex, row, null, null);
    }

    public static LocalDate readAsDate(int colIndex, Row row, String dateFormat, String locale) {
        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return null;
        }
        if (c.getCellType() == CellType.FORMULA) {
            CellType cachedType = c.getCachedFormulaResultType();
            if (cachedType == CellType.NUMERIC) {
                LocalDateTime ldt = c.getLocalDateTimeCellValue();
                return ldt == null ? null : ldt.toLocalDate();
            } else if (cachedType == CellType.STRING) {
                return parseDateString(c.getStringCellValue(), dateFormat, locale, row.getRowNum(), colIndex);
            } else if (cachedType == CellType.BLANK) {
                return null;
            } else if (cachedType == CellType.ERROR) {
                throw new IllegalArgumentException(
                        "Formula at row " + (row.getRowNum() + 1) + ", column " + (colIndex + 1) + " resulted in an error");
            } else {
                return null;
            }
        } else if (c.getCellType() == CellType.NUMERIC) {
            LocalDateTime ldt = c.getLocalDateTimeCellValue();
            return ldt == null ? null : ldt.toLocalDate();
        } else if (c.getCellType() == CellType.STRING) {
            return parseDateString(c.getStringCellValue(), dateFormat, locale, row.getRowNum(), colIndex);
        } else {
            return null;
        }
    }

    private static LocalDate parseDateString(String dateStr, String dateFormat, String locale, int rowNum, int colIndex) {
        if (StringUtils.isBlank(dateStr)) {
            return null;
        }
        String trimmed = dateStr.trim();
        if (StringUtils.isNotBlank(dateFormat)) {
            try {
                return DateUtils.toLocalDate(locale != null ? locale : "en", trimmed, dateFormat);
            } catch (Exception e) {
                log.debug("Date string '{}' did not match format '{}': {}", trimmed, dateFormat, e.getMessage());
            }
        }
        try {
            return LocalDate.parse(trimmed, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            log.debug("Date string '{}' did not match ISO_LOCAL_DATE: {}", trimmed, e.getMessage());
        }
        throw new IllegalArgumentException("Unable to parse date '" + trimmed + "' at row " + (rowNum + 1) + ", column " + (colIndex + 1)
                + (StringUtils.isNotBlank(dateFormat) ? " (expected format: " + dateFormat + ")" : ""));
    }

    public static void requireColumns(Row row, MandatoryColumn... columns) {
        String error = missingColumnsError(row, columns);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
    }

    public static String missingColumnsError(Row row, MandatoryColumn... columns) {
        List<String> missing = new ArrayList<>();
        for (MandatoryColumn column : columns) {
            if (isBlankCell(row, column.index())) {
                missing.add(column.label() + " is mandatory");
            }
        }
        return missing.isEmpty() ? null : String.join(", ", missing);
    }

    public record MandatoryColumn(int index, String label) {
    }

    public static boolean readAsMandatoryBoolean(int colIndex, Row row, String label) {
        if (isBlankCell(row, colIndex)) {
            throw new IllegalArgumentException(label + " is mandatory");
        }
        Cell c = row.getCell(colIndex);
        if (c.getCellType() == CellType.BOOLEAN) {
            return c.getBooleanCellValue();
        }
        String value = null;
        if (c.getCellType() == CellType.STRING) {
            value = c.getStringCellValue().trim();
        } else if (c.getCellType() == CellType.FORMULA) {
            value = readAsString(colIndex, row);
        }
        if ("TRUE".equalsIgnoreCase(value)) {
            return true;
        }
        if ("FALSE".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException(label + " must be TRUE or FALSE");
    }

    private static boolean isBlankCell(Row row, int colIndex) {
        Cell c = row.getCell(colIndex);
        return c == null || c.getCellType() == CellType.BLANK
                || (c.getCellType() == CellType.STRING && StringUtils.isBlank(c.getStringCellValue()));
    }

    public static Boolean readAsBoolean(int colIndex, Row row) {
        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return false;
        }
        if (c.getCellType() == CellType.FORMULA) {
            FormulaEvaluator eval = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
            if (eval != null) {
                try {
                    CellValue value = eval.evaluate(c);
                    if (value != null) {
                        if (value.getCellType() == CellType.BLANK) {
                            return false;
                        } else if (value.getCellType() == CellType.BOOLEAN) {
                            return value.getBooleanValue();
                        } else if (value.getCellType() == CellType.STRING && StringUtils.isNotBlank(value.getStringValue())) {
                            return Boolean.parseBoolean(value.getStringValue().trim());
                        } else if (value.getCellType() == CellType.NUMERIC) {
                            return value.getNumberValue() != 0;
                        }
                    }
                } catch (Exception e) {
                    log.error("Cell evaluation error: ", e);
                }
            }
            CellType cachedType = c.getCachedFormulaResultType();
            if (cachedType == CellType.BOOLEAN) {
                return c.getBooleanCellValue();
            } else if (cachedType == CellType.STRING) {
                String val = c.getStringCellValue().trim();
                return Boolean.parseBoolean(val);
            } else if (cachedType == CellType.NUMERIC) {
                return c.getNumericCellValue() != 0;
            } else if (cachedType == CellType.BLANK) {
                return false;
            }
            return false;
        } else if (c.getCellType() == CellType.BOOLEAN) {
            return c.getBooleanCellValue();
        } else if (c.getCellType() == CellType.STRING) {
            String booleanString = c.getStringCellValue().trim();
            return booleanString.equalsIgnoreCase("TRUE");
        } else {
            return false;
        }
    }

    public static Integer readAsInt(int colIndex, Row row) {
        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return null;
        }
        if (c.getCellType() == CellType.FORMULA) {
            FormulaEvaluator eval = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
            if (eval != null) {
                try {
                    CellValue value = eval.evaluate(c);
                    if (value != null) {
                        if (value.getCellType() == CellType.BLANK) {
                            return null;
                        } else if (value.getCellType() == CellType.NUMERIC) {
                            return ((Double) value.getNumberValue()).intValue();
                        } else if (value.getCellType() == CellType.STRING) {
                            String str = value.getStringValue();
                            return StringUtils.isBlank(str) ? null : parseInt(str.trim(), colIndex, row);
                        }
                    }
                } catch (NumberFormatException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Cell evaluation error: ", e);
                }
            }
            CellType cachedType = c.getCachedFormulaResultType();
            if (cachedType == CellType.NUMERIC) {
                return ((Double) c.getNumericCellValue()).intValue();
            } else if (cachedType == CellType.STRING) {
                String val = c.getStringCellValue().trim();
                return StringUtils.isBlank(val) ? null : parseInt(val, colIndex, row);
            } else if (cachedType == CellType.BLANK) {
                return null;
            }
            return null;
        } else if (c.getCellType() == CellType.NUMERIC) {
            return ((Double) c.getNumericCellValue()).intValue();
        } else if (c.getCellType() == CellType.STRING) {
            String text = c.getStringCellValue().trim();
            if (StringUtils.isBlank(text)) {
                return null;
            }
            return parseInt(text, colIndex, row);
        } else {
            return null;
        }
    }

    /**
     * Reads an optional decimal amount, keeping blank cells distinct from explicit zero amounts.
     */
    public static BigDecimal readAsBigDecimal(int colIndex, Row row) {
        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return null;
        }
        if (c.getCellType() == CellType.FORMULA) {
            FormulaEvaluator eval = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
            if (eval != null) {
                try {
                    CellValue value = eval.evaluate(c);
                    if (value != null) {
                        return switch (value.getCellType()) {
                            case NUMERIC -> BigDecimal.valueOf(value.getNumberValue());
                            case STRING -> parseBigDecimal(value.getStringValue(), colIndex, row);
                            default -> null;
                        };
                    }
                } catch (NumberFormatException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Cell evaluation error: ", e);
                }
            }
        }
        CellType type = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        return switch (type) {
            case NUMERIC -> BigDecimal.valueOf(c.getNumericCellValue());
            case STRING -> parseBigDecimal(c.getStringCellValue(), colIndex, row);
            default -> null;
        };
    }

    private static BigDecimal parseBigDecimal(String text, int colIndex, Row row) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException ex) {
            throw notANumber(colIndex, row, ex);
        }
    }

    public static Double readAsDouble(int colIndex, Row row) {
        Cell c = row.getCell(colIndex);
        if (c == null || c.getCellType() == CellType.BLANK) {
            return 0.0;
        }
        if (c.getCellType() == CellType.FORMULA) {
            FormulaEvaluator eval = row.getSheet().getWorkbook().getCreationHelper().createFormulaEvaluator();
            if (eval != null) {
                try {
                    CellValue value = eval.evaluate(c);
                    if (value != null) {
                        if (value.getCellType() == CellType.BLANK) {
                            return 0.0;
                        } else if (value.getCellType() == CellType.NUMERIC) {
                            return value.getNumberValue();
                        } else if (value.getCellType() == CellType.STRING) {
                            String str = value.getStringValue();
                            return StringUtils.isBlank(str) ? 0.0 : parseDouble(str.trim(), colIndex, row);
                        }
                    }
                } catch (NumberFormatException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Cell evaluation error: ", e);
                }
            }
            CellType cachedType = c.getCachedFormulaResultType();
            if (cachedType == CellType.NUMERIC) {
                return c.getNumericCellValue();
            } else if (cachedType == CellType.STRING) {
                String val = c.getStringCellValue().trim();
                return StringUtils.isBlank(val) ? 0.0 : parseDouble(val, colIndex, row);
            } else if (cachedType == CellType.BLANK) {
                return 0.0;
            }
            return 0.0;
        } else if (c.getCellType() == CellType.NUMERIC) {
            return row.getCell(colIndex).getNumericCellValue();
        } else if (c.getCellType() == CellType.STRING) {
            String text = c.getStringCellValue().trim();
            if (StringUtils.isBlank(text)) {
                return 0.0;
            }
            return parseDouble(text, colIndex, row);
        } else {
            return 0.0;
        }
    }

    public static void writeString(int colIndex, Row row, String value) {
        if (value != null) {
            row.createCell(colIndex).setCellValue(value);
        }
    }

    public static CellStyle getCellStyle(Workbook workbook, IndexedColors color) {
        CellReference cellReference = new CellReference("A1");
        Sheet predefined = workbook.getSheet(color.toString());
        // if we have already defined this style, return it and don't create
        // another one
        if (predefined != null) {
            Row row = predefined.getRow(cellReference.getRow());
            Cell cell = row.getCell(cellReference.getCol());
            return cell.getCellStyle();
        }
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(color.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        Sheet cache = workbook.createSheet(color.toString());
        workbook.setSheetVisibility(workbook.getSheetIndex(cache), SheetVisibility.VERY_HIDDEN);
        Row row = cache.createRow(cellReference.getRow());
        Cell cell = row.createCell(cellReference.getCol());
        cell.setCellStyle(style);

        return style;
    }

    public static String getDefaultUserMessages(List<ApiParameterError> ApiParameterErrorList) {
        StringBuilder defaultUserMessages = new StringBuilder();
        for (ApiParameterError error : ApiParameterErrorList) {
            defaultUserMessages = defaultUserMessages.append(error.getDefaultUserMessage() + '\t');
        }
        return defaultUserMessages.toString();
    }

    public static String getErrorList(List<String> errorList) {
        StringBuilder errors = new StringBuilder();
        for (String error : errorList) {
            errors = errors.append(error);
        }
        return errors.toString();
    }

    public static void writeErrorMessage(Sheet sheet, Integer rowIndex, String errorMessage, int statusColumn) {
        Cell statusCell = sheet.getRow(rowIndex).createCell(statusColumn);
        statusCell.setCellValue(errorMessage);
        statusCell.setCellStyle(getCellStyle(sheet.getWorkbook(), IndexedColors.RED));
    }

    public static String getErrorMessage(RuntimeException re) {
        if (re instanceof PlatformApiDataValidationException validationException && !validationException.getErrors().isEmpty()) {
            return getDefaultUserMessages(validationException.getErrors());
        } else if (re instanceof AbstractPlatformException abstractPlatformException) {
            return abstractPlatformException.getDefaultUserMessage();
        } else if (re instanceof UnsupportedParameterException unsupportedParameterException) {
            return getErrorList(unsupportedParameterException.getUnsupportedParameters());
        } else if (re instanceof NullPointerException) {
            return ROW_VALUE_MISSING;
        } else if (re instanceof NumberFormatException && !(re instanceof CellNotANumberException)) {
            return ROW_NUMBER_INVALID;
        } else {
            if (re.getMessage() != null) {
                return re.getMessage();
            } else {
                return re.getClass().getCanonicalName();
            }
        }
    }

    public static Long getIdByName(Sheet sheet, String name) {
        String sheetName = sheet.getSheetName();
        if (!sheetName.equals(TemplatePopulateImportConstants.PRODUCT_SHEET_NAME)) {
            for (Row row : sheet) {
                for (Cell cell : row) {
                    if (name != null) {
                        if (cell.getCellType() == CellType.STRING && cell.getRichStringCellValue().getString().trim().equals(name)) {
                            if (sheetName.equals(TemplatePopulateImportConstants.OFFICE_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.GL_ACCOUNTS_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.EXTRAS_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.CHARGE_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.SHARED_PRODUCTS_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.ROLES_SHEET_NAME)) {
                                if (row.getCell(cell.getColumnIndex() - 1).getCellType() == CellType.NUMERIC) {
                                    return ((Double) row.getCell(cell.getColumnIndex() - 1).getNumericCellValue()).longValue();
                                }
                                return 0L;
                            } else if (sheetName.equals(TemplatePopulateImportConstants.CLIENT_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.CENTER_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.GROUP_SHEET_NAME)
                                    || sheetName.equals(TemplatePopulateImportConstants.STAFF_SHEET_NAME)) {
                                if (row.getCell(cell.getColumnIndex() + 1).getCellType() == CellType.NUMERIC) {
                                    return ((Double) row.getCell(cell.getColumnIndex() + 1).getNumericCellValue()).longValue();
                                }
                            }
                            return 0L;
                        }
                    } else {
                        return null;
                    }
                }
            }
        } else {
            for (Row row : sheet) {
                for (int i = 0; i < 2; i++) {
                    if (name != null) {
                        Cell cell = row.getCell(i);
                        if (cell.getCellType() == CellType.STRING && cell.getRichStringCellValue().getString().trim().equals(name)) {
                            return ((Double) row.getCell(cell.getColumnIndex() - 1).getNumericCellValue()).longValue();
                        }
                    } else {
                        return 0L;
                    }
                }
            }
        }
        return 0L;
    }

    public static EnumOptionData getChargeTimeTypeEmun(Sheet sheet, String name) {
        String sheetName = sheet.getSheetName();
        String chargeTimeType = "";
        EnumOptionData chargeTimeTypeEnum = null;
        if (sheetName.equals(TemplatePopulateImportConstants.CHARGE_SHEET_NAME)) {
            for (Row row : sheet) {
                for (Cell cell : row) {
                    if (name != null) {
                        if (cell.getCellType() == CellType.STRING && cell.getRichStringCellValue().getString().trim().equals(name)) {
                            chargeTimeType = row.getCell(cell.getColumnIndex() + 3).getStringCellValue().toString();

                        }
                    }
                }
            }
        }
        if (!chargeTimeType.equals("")) {
            String chargeTimeTypeId = "";
            if (chargeTimeType.equalsIgnoreCase("Disbursement")) {
                chargeTimeTypeId = "1";
            }
            chargeTimeTypeEnum = new EnumOptionData(null, null, chargeTimeTypeId);
        }
        return chargeTimeTypeEnum;
    }

    public static EnumOptionData getChargeAmountTypeEnum(final String chargeAmountType) {
        EnumOptionData chargeAmountTypeEnum = null;
        if (chargeAmountType != null) {
            String chargeAmountTypeId = "";
            if (chargeAmountType.equalsIgnoreCase("Flat")) {
                chargeAmountTypeId = "1";
            } else if (chargeAmountType.equalsIgnoreCase("% Amount")) {
                chargeAmountTypeId = "2";
            } else {
                chargeAmountTypeId = chargeAmountType;
            }
            chargeAmountTypeEnum = new EnumOptionData(null, null, chargeAmountTypeId);
        }
        return chargeAmountTypeEnum;
    }

    public static String getCodeByName(Sheet sheet, String name) {
        String sheetName = sheet.getSheetName();
        if (sheetName.equals(TemplatePopulateImportConstants.EXTRAS_SHEET_NAME)) {
            for (Row row : sheet) {
                for (Cell cell : row) {
                    if (name != null) {
                        if (cell.getCellType() == CellType.STRING && cell.getRichStringCellValue().getString().trim().equals(name)) {
                            return row.getCell(cell.getColumnIndex() - 1).getStringCellValue().toString();

                        }
                    }
                }
            }
        }
        return "";
    }

    public static String getFrequencyId(String frequency) {
        if (frequency != null) {
            if (frequency.equalsIgnoreCase(TemplatePopulateImportConstants.FREQUENCY_DAILY)) {
                frequency = "1";
            } else if (frequency.equalsIgnoreCase(TemplatePopulateImportConstants.FREQUENCY_WEEKLY)) {
                frequency = "2";
            } else if (frequency.equalsIgnoreCase(TemplatePopulateImportConstants.FREQUENCY_MONTHLY)) {
                frequency = "3";
            } else if (frequency.equalsIgnoreCase(TemplatePopulateImportConstants.FREQUENCY_YEARLY)) {
                frequency = "4";
            }
            return frequency;
        } else {
            return null;
        }
    }

    public static String getRepeatsOnDayId(String repeatsOnDay) {
        if (repeatsOnDay != null) {
            if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.MONDAY)) {
                repeatsOnDay = "1";
            } else if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.TUESDAY)) {
                repeatsOnDay = "2";
            } else if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.WEDNESDAY)) {
                repeatsOnDay = "3";
            } else if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.THURSDAY)) {
                repeatsOnDay = "4";
            } else if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.FRIDAY)) {
                repeatsOnDay = "5";
            } else if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.SATURDAY)) {
                repeatsOnDay = "6";
            } else if (repeatsOnDay.equalsIgnoreCase(TemplatePopulateImportConstants.SUNDAY)) {
                repeatsOnDay = "7";
            }
            return repeatsOnDay;
        } else {
            return null;
        }
    }

    /**
     * Turns a meeting read from an import sheet into the request that creates it. The frequency is only sent for a
     * repeating meeting, and the start date is written with the sheet's date format and locale so the write service
     * parses it back to the same date.
     */
    public static CalendarCreateRequest toCalendarCreateRequest(final CalendarData meeting, final CalendarEntityType entityType,
            final Long entityId, final String dateFormat) {
        final Locale locale = StringUtils.isBlank(meeting.getLocale()) ? null : JsonParserHelper.localeFromString(meeting.getLocale());
        return CalendarCreateRequest.builder() //
                .entityType(entityType.name()) //
                .entityId(entityId) //
                .title(meeting.getTitle()) //
                .description(meeting.getDescription()) //
                .startDate(DateUtils.format(meeting.getStartDate(), dateFormat, locale)) //
                .typeId(meeting.getTypeId() == null ? null : Integer.valueOf(meeting.getTypeId())) //
                .repeating(meeting.isRepeating()) //
                .frequency(meeting.isRepeating() ? enumOptionId(meeting.getFrequency()) : null) //
                .interval(meeting.getInterval()) //
                .repeatsOnDay(enumOptionId(meeting.getRepeatsOnDay())) //
                .dateFormat(dateFormat) //
                .locale(meeting.getLocale()) //
                .build();
    }

    /**
     * The sheet readers build these options as {@code new EnumOptionData(null, null, "2")}, so the number is in the
     * value, not the id (the legacy JSON path sent the value too).
     */
    private static Integer enumOptionId(final EnumOptionData option) {
        if (option == null) {
            return null;
        }
        if (option.getId() != null) {
            return option.getId().intValue();
        }
        return StringUtils.isNumeric(option.getValue()) ? Integer.valueOf(option.getValue()) : null;
    }
}
