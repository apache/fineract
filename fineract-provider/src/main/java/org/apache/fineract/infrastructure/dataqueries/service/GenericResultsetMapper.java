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

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;
import java.sql.Time;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData.DisplayType;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetRowData;
import org.postgresql.util.PGInterval;
import org.postgresql.util.PGobject;

/**
 * Builds the datatable read responses as plain values, with exactly the formats the hand-written JSON writer
 * ({@code GenericDataServiceImpl#generateJsonFromGenericResultsetData}) and the Gson serializer produce. Dates are
 * written as number lists because the Jersey mapper would write {@code LocalDateTime} and {@code LocalTime} as ISO
 * strings.
 */
public final class GenericResultsetMapper {

    private GenericResultsetMapper() {}

    /**
     * One row of a datatable read, keyed by column name. The Jersey mapper omits null values of a plain {@code Map},
     * but the hand-written JSON always wrote {@code "column":null}, so this row writes its nulls explicitly.
     */
    @JsonSerialize(using = RowSerializer.class)
    public static final class Row extends LinkedHashMap<String, Object> {

        private static final long serialVersionUID = 1L;
    }

    public static final class RowSerializer extends StdSerializer<Row> {

        public RowSerializer() {
            super(Row.class);
        }

        @Override
        public void serialize(final Row row, final JsonGenerator gen, final SerializerProvider provider) throws IOException {
            gen.writeStartObject();
            for (final Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getValue() == null) {
                    gen.writeNullField(entry.getKey());
                } else {
                    provider.defaultSerializeField(entry.getKey(), entry.getValue(), gen);
                }
            }
            gen.writeEndObject();
        }
    }

    /** The response of a datatable read without genericResultSet: one map per row, keyed by column name. */
    public static List<Row> toRows(final GenericResultsetData grs) {
        final List<ResultsetColumnHeaderData> columnHeaders = grs.getColumnHeaders();
        final List<Row> rows = new ArrayList<>();
        for (final ResultsetRowData rowData : grs.getData()) {
            final List<Object> row = rowData.getRow();
            final Row values = new Row();
            for (int j = 0; j < row.size(); j++) {
                final ResultsetColumnHeaderData columnHeader = columnHeaders.get(j);
                values.put(columnHeader.getColumnName(), toRowValue(columnHeader, row.get(j)));
            }
            rows.add(values);
        }
        return rows;
    }

    /** The response of a datatable read with genericResultSet=true: column headers and the rows as value lists. */
    public static Map<String, Object> toGenericResultSet(final GenericResultsetData grs) {
        final List<Map<String, Object>> data = new ArrayList<>();
        for (final ResultsetRowData rowData : grs.getData()) {
            final List<Object> values = new ArrayList<>();
            for (final Object value : rowData.getRow()) {
                values.add(toGenericValue(value));
            }
            data.add(Map.of("row", values));
        }
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("columnHeaders", grs.getColumnHeaders());
        result.put("data", data);
        return result;
    }

    private static Object toRowValue(final ResultsetColumnHeaderData columnHeader, final Object value) {
        DisplayType displayType = columnHeader.getColumnDisplayType();
        if (displayType == null) {
            displayType = ResultsetColumnHeaderData.calcColumnDisplayType(columnHeader.getColumnType());
        }
        if (value == null || displayType == null) {
            return null;
        }
        return switch (displayType) {
            case DATE -> {
                final LocalDate date = (LocalDate) value;
                yield List.of(date.getYear(), date.getMonthValue(), date.getDayOfMonth());
            }
            case DATETIME -> {
                final LocalDateTime dateTime = (LocalDateTime) value;
                yield List.of(dateTime.getYear(), dateTime.getMonthValue(), dateTime.getDayOfMonth(), dateTime.getHour(),
                        dateTime.getMinute(), dateTime.getSecond(), dateTime.getNano());
            }
            case TIME -> {
                final LocalTime time = (LocalTime) value;
                yield List.of(time.getHour(), time.getMinute(), time.getSecond(), time.getNano());
            }
            case DECIMAL, INTEGER, CODELOOKUP -> value;
            default -> String.valueOf(value);
        };
    }

    private static Object toGenericValue(final Object value) {
        if (value instanceof LocalDate date) {
            return List.of(date.get(ChronoField.YEAR_OF_ERA), date.getMonthValue(), date.getDayOfMonth());
        }
        if (value instanceof LocalDateTime dateTime) {
            return List.of(dateTime.get(ChronoField.YEAR_OF_ERA), dateTime.getMonthValue(), dateTime.getDayOfMonth(), dateTime.getHour(),
                    dateTime.getMinute(), dateTime.getSecond());
        }
        if (value instanceof LocalTime time) {
            return List.of(time.getHour(), time.getMinute(), time.getSecond());
        }
        // The driver types below are written as Gson wrote them
        if (value instanceof Timestamp timestamp) {
            return DateTimeFormatter.ISO_INSTANT.format(timestamp.toInstant());
        }
        if (value instanceof Time time) {
            return new SimpleDateFormat("hh:mm:ss a", Locale.getDefault(Locale.Category.FORMAT)).format(time);
        }
        if (value instanceof PGInterval interval) {
            final Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("years", interval.getYears());
            fields.put("months", interval.getMonths());
            fields.put("days", interval.getDays());
            fields.put("hours", interval.getHours());
            fields.put("minutes", interval.getMinutes());
            fields.put("wholeSeconds", interval.getWholeSeconds());
            fields.put("microSeconds", interval.getMicroSeconds());
            fields.put("isNull", interval.isNull());
            fields.put("type", interval.getType());
            return fields;
        }
        if (value instanceof PGobject object && object.getClass() == PGobject.class) {
            final Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("type", object.getType());
            fields.put("value", object.getValue());
            return fields;
        }
        if (value instanceof byte[] bytes) {
            final List<Byte> numbers = new ArrayList<>(bytes.length);
            for (final byte b : bytes) {
                numbers.add(b);
            }
            return numbers;
        }
        return value;
    }
}
