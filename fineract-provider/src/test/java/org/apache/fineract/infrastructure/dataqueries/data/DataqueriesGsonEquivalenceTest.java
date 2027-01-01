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
package org.apache.fineract.infrastructure.dataqueries.data;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.data.StringEnumOptionData;
import org.apache.fineract.infrastructure.core.jersey.JerseyJacksonConverterConfig;
import org.apache.fineract.infrastructure.core.serialization.ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableQueryPageMapper;
import org.apache.fineract.infrastructure.dataqueries.service.GenericDataServiceImpl;
import org.apache.fineract.infrastructure.dataqueries.service.GenericResultsetMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Pins that the typed datatable and entity datatable check responses serialize to the same JSON tree as the legacy Gson
 * serializer did.
 */
class DataqueriesGsonEquivalenceTest {

    private final ObjectMapper mapper = new JerseyJacksonConverterConfig().objectMapper(List.of(), List.of(), List.of());
    private final ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson gson = new ExcludeNothingWithPrettyPrintingOffJsonSerializerGoogleGson();

    private JsonNode viaGson(Object o) throws Exception {
        return mapper.readTree(gson.serialize(o));
    }

    private JsonNode viaJackson(Object o) throws Exception {
        return mapper.readTree(mapper.writeValueAsString(o));
    }

    private static ResultsetColumnHeaderData fullHeader() {
        return ResultsetColumnHeaderData.detailed("status_cd", "int", 11L, true, false,
                List.of(new ResultsetColumnValueData(1, "Active"), new ResultsetColumnValueData(2, "Closed", 5)), "status_code", true, true,
                DatabaseType.POSTGRESQL);
    }

    private static List<ResultsetColumnHeaderData> headers() {
        return List.of(ResultsetColumnHeaderData.basic("id", "int", DatabaseType.POSTGRESQL), ResultsetColumnHeaderData.detailed("name",
                "varchar", 100L, false, false, List.of(), null, false, false, DatabaseType.POSTGRESQL), fullHeader());
    }

    @Test
    void datatableDataMatchesGson() throws Exception {
        DatatableData data = DatatableData.create("m_client", "extra_client_details", null, headers());
        assertThat(viaJackson(data)).isEqualTo(viaGson(data));
    }

    @Test
    void datatableDataWithSubTypeMatchesGson() throws Exception {
        DatatableData data = DatatableData.create("m_client", "extra_client_details", "PERSON", headers());
        assertThat(viaJackson(data)).isEqualTo(viaGson(data));
    }

    @Test
    void listOfDatatableDataMatchesGson() throws Exception {
        List<DatatableData> data = List.of(DatatableData.create("m_client", "dt_a", "PERSON", headers()),
                DatatableData.create("m_loan", "dt_b", null, List.of()));
        assertThat(viaJackson(data)).isEqualTo(viaGson(data));
    }

    @Test
    void columnHeaderWritesOnlyTheGsonFields() throws Exception {
        JsonNode header = viaJackson(fullHeader());
        assertThat(header.fieldNames()).toIterable().containsExactlyInAnyOrder("columnName", "columnType", "columnLength",
                "columnDisplayType", "isColumnNullable", "isColumnPrimaryKey", "isColumnUnique", "isColumnIndexed", "columnValues",
                "columnCode");
        assertThat(header).isEqualTo(viaGson(fullHeader()));
    }

    @Test
    void columnValueWritesOnlyTheGsonFields() throws Exception {
        JsonNode withScore = viaJackson(new ResultsetColumnValueData(2, "Closed", 5));
        assertThat(withScore.fieldNames()).toIterable().containsExactlyInAnyOrder("id", "value", "score");
        assertThat(withScore).isEqualTo(viaGson(new ResultsetColumnValueData(2, "Closed", 5)));
        assertThat(viaJackson(new ResultsetColumnValueData(1, "Active"))).isEqualTo(viaGson(new ResultsetColumnValueData(1, "Active")));
    }

    @Test
    void pageOfEntityDatatableChecksMatchesGson() throws Exception {
        EntityDataTableChecksData withProduct = new EntityDataTableChecksData(1L, "m_loan",
                new StringEnumOptionData("m_loan", "m_loan", "Loan"),
                new EnumOptionData(100L, "loanStatusType.submitted.and.pending.approval", "Submitted and pending approval"), "dt_loan",
                true, 7L, "Product A");
        EntityDataTableChecksData withoutProduct = new EntityDataTableChecksData(2L, "m_client",
                new StringEnumOptionData("m_client", "m_client", "Client"), new EnumOptionData(100L, "clientStatusType.pending", "Pending"),
                "dt_client", false, null, null);
        Page<EntityDataTableChecksData> page = new Page<>(List.of(withProduct, withoutProduct), 2);
        assertThat(viaJackson(page)).isEqualTo(viaGson(page));
    }

    private static ReportData report() {
        return new ReportData(1L, "Active Loans", "Table", null, "Loan", "d", "select * from m_loan where x < 5", true, true,
                List.of(new ReportParameterData(1L, 10L, "startDate", "Start Date"), new ReportParameterData(2L, 11L, "officeId", null)));
    }

    @Test
    void reportDataMatchesGson() throws Exception {
        assertThat(viaJackson(report())).isEqualTo(viaGson(report()));
    }

    @Test
    void listOfReportDataMatchesGson() throws Exception {
        List<ReportData> reports = List.of(report(), new ReportData());
        assertThat(viaJackson(reports)).isEqualTo(viaGson(reports));
    }

    @Test
    void reportDataWithTemplateMatchesGson() throws Exception {
        ReportData r = report();
        r.appendedTemplate(List.of(new ReportParameterData(null, 10L, null, "Start Date")), List.of("Table", "Pentaho"));
        assertThat(viaJackson(r)).isEqualTo(viaGson(r));
    }

    @Test
    void emptyReportTemplateMatchesGson() throws Exception {
        ReportData r = new ReportData();
        r.appendedTemplate(List.of(), List.of("Table"));
        assertThat(viaJackson(r)).isEqualTo(viaGson(r));
    }

    @Test
    void reportParameterWritesOnlyTheGsonFields() throws Exception {
        JsonNode p = viaJackson(new ReportParameterData(1L, 10L, "startDate", "Start Date"));
        assertThat(p.fieldNames()).toIterable().containsExactlyInAnyOrder("id", "parameterId", "parameterName", "reportParameterName");
    }

    @Test
    void emptyChangesAreOmittedByJacksonAndWrittenAsEmptyObjectByGson() throws Exception {
        CommandProcessingResult r = CommandProcessingResult.withChanges(7L, new LinkedHashMap<>());
        assertThat(viaJackson(r).has("changes")).isFalse();
        assertThat(viaGson(r).get("changes").isEmpty()).isTrue();
    }

    private static final ObjectMapper EXACT = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private static ResultsetColumnHeaderData column(String name, String type) {
        return ResultsetColumnHeaderData.detailed(name, type, 10L, false, false, List.of(), null, false, false, DatabaseType.POSTGRESQL);
    }

    private static GenericResultsetData sampleResultset() {
        List<ResultsetColumnHeaderData> headers = List.of(column("id", "bigint"), column("name", "text"), column("amount", "decimal"),
                column("ratio", "double precision"), column("flag", "boolean"), column("born", "date"), column("seen", "timestamp"),
                column("at", "time"));
        List<ResultsetRowData> rows = List.of(
                ResultsetRowData.create(Arrays.<Object>asList(1L, "say \"hi\"", new BigDecimal("12.50"), 1.5d, Boolean.TRUE,
                        LocalDate.of(2024, 3, 5), LocalDateTime.of(2024, 3, 5, 10, 15, 30, 123), LocalTime.of(10, 15, 30, 5))),
                ResultsetRowData.create(Arrays.<Object>asList(2L, null, null, null, null, null, null, null)));
        return new GenericResultsetData(headers, rows);
    }

    @Test
    void jerseyMapperDropsNullMapValues() throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("a", 1);
        row.put("b", null);
        assertThat(viaJackson(List.of(row)).toString()).doesNotContain("\"b\":null");
    }

    @Test
    void entryReadMapsMatchTheHandWrittenJson() throws Exception {
        GenericResultsetData grs = sampleResultset();
        GenericDataServiceImpl legacy = Mockito.mock(GenericDataServiceImpl.class, Mockito.CALLS_REAL_METHODS);
        JsonNode expected = EXACT.readTree(legacy.generateJsonFromGenericResultsetData(grs));
        JsonNode actual = EXACT.readTree(viaJackson(GenericResultsetMapper.toRows(grs)).toString());
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void backslashAndNewlineSurviveInTheEntryReadMaps() throws Exception {
        String text = "a\\b\nc\"d";
        GenericResultsetData grs = new GenericResultsetData(List.of(column("name", "text")),
                List.of(ResultsetRowData.create(Arrays.<Object>asList(text))));
        assertThat(viaJackson(GenericResultsetMapper.toRows(grs)).get(0).get("name").asText()).isEqualTo(text);
    }

    @Test
    void genericResultSetMapMatchesGson() throws Exception {
        GenericResultsetData grs = sampleResultset();
        assertThat(viaJackson(GenericResultsetMapper.toGenericResultSet(grs))).isEqualTo(viaGson(grs));
    }

    @Test
    void entryReadRowKeepsNullValues() throws Exception {
        GenericResultsetMapper.Row row = new GenericResultsetMapper.Row();
        row.put("a", 1);
        row.put("b", null);
        assertThat(viaJackson(List.of(row)).toString()).isEqualTo("[{\"a\":1,\"b\":null}]");
    }

    @Test
    void pageOfMapsMatchesPageOfJsonObjects() throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", new BigDecimal("1"));
        json.addProperty("name", "a");
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", new BigDecimal("1"));
        map.put("name", "a");
        Pageable pageable = PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "id"));
        org.springframework.data.domain.Page<JsonObject> before = new PageImpl<>(List.of(json), pageable, 1);
        org.springframework.data.domain.Page<Map<String, Object>> after = new PageImpl<>(List.of(map), pageable, 1);
        assertThat(viaJackson(DatatableQueryPageMapper.toResponse(after))).isEqualTo(viaGson(before));
    }

    @Test
    void decimalsKeepTheirScaleInTheEntryReadRows() throws Exception {
        GenericResultsetData grs = sampleResultset();
        GenericDataServiceImpl legacy = Mockito.mock(GenericDataServiceImpl.class, Mockito.CALLS_REAL_METHODS);
        String before = legacy.generateJsonFromGenericResultsetData(grs);
        String after = new JerseyJacksonConverterConfig().objectMapper(List.of(), List.of(), List.of())
                .writeValueAsString(GenericResultsetMapper.toRows(grs));
        assertThat(before).contains("12.50");
        assertThat(after).contains("\"amount\":12.50");
    }

    @Test
    void integerAndJsonColumnsMatchTheHandWrittenJson() throws Exception {
        GenericResultsetData grs = new GenericResultsetData(List.of(column("n", "integer"), column("doc", "json")),
                List.of(ResultsetRowData.create(Arrays.<Object>asList(5, "{\"a\":1}")),
                        ResultsetRowData.create(Arrays.<Object>asList(null, null))));
        GenericDataServiceImpl legacy = Mockito.mock(GenericDataServiceImpl.class, Mockito.CALLS_REAL_METHODS);
        JsonNode expected = EXACT.readTree(legacy.generateJsonFromGenericResultsetData(grs));
        JsonNode actual = EXACT.readTree(viaJackson(GenericResultsetMapper.toRows(grs)).toString());
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void pageResponseMatchesGsonForUnsortedAndMultipleOrders() throws Exception {
        JsonObject json = new JsonObject();
        json.addProperty("id", new BigDecimal("1"));
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", new BigDecimal("1"));
        for (Pageable pageable : List.of(PageRequest.of(0, 5),
                PageRequest.of(0, 3, Sort.by(Sort.Order.asc("id").ignoreCase(), Sort.Order.desc("name").nullsLast())))) {
            org.springframework.data.domain.Page<JsonObject> before = new PageImpl<>(List.of(json), pageable, 1);
            org.springframework.data.domain.Page<Map<String, Object>> after = new PageImpl<>(List.of(map), pageable, 1);
            assertThat(viaJackson(DatatableQueryPageMapper.toResponse(after))).isEqualTo(viaGson(before));
        }
    }

    @Test
    void codeColumnsMatchTheHandWrittenJson() throws Exception {
        ResultsetColumnHeaderData lookup = ResultsetColumnHeaderData.detailed("lookup", "integer", 10L, false, false, List.of(),
                "some_code", false, false, DatabaseType.POSTGRESQL);
        ResultsetColumnHeaderData value = ResultsetColumnHeaderData.detailed("value", "varchar", 10L, false, false, List.of(), "some_code",
                false, false, DatabaseType.POSTGRESQL);
        assertThat(lookup.getColumnDisplayType()).isEqualTo(ResultsetColumnHeaderData.DisplayType.CODELOOKUP);
        assertThat(value.getColumnDisplayType()).isEqualTo(ResultsetColumnHeaderData.DisplayType.CODEVALUE);
        GenericResultsetData grs = new GenericResultsetData(List.of(lookup, value), List
                .of(ResultsetRowData.create(Arrays.<Object>asList(7, "abc")), ResultsetRowData.create(Arrays.<Object>asList(null, null))));
        GenericDataServiceImpl legacy = Mockito.mock(GenericDataServiceImpl.class, Mockito.CALLS_REAL_METHODS);
        JsonNode expected = EXACT.readTree(legacy.generateJsonFromGenericResultsetData(grs));
        JsonNode actual = EXACT.readTree(viaJackson(GenericResultsetMapper.toRows(grs)).toString());
        assertThat(actual).isEqualTo(expected);
    }

    private void assertGenericValueMatchesGson(String columnType, Object value) throws Exception {
        GenericResultsetData grs = new GenericResultsetData(List.of(column("c", columnType)),
                List.of(ResultsetRowData.create(Arrays.<Object>asList(value))));
        assertThat(viaJackson(GenericResultsetMapper.toGenericResultSet(grs))).isEqualTo(viaGson(grs));
    }

    @Test
    void genericResultSetPostgresJsonMatchesGson() throws Exception {
        org.postgresql.util.PGobject json = new org.postgresql.util.PGobject();
        json.setType("json");
        json.setValue("{\"a\":1}");
        assertGenericValueMatchesGson("json", json);
    }

    @Test
    void genericResultSetSqlTimeMatchesGson() throws Exception {
        assertGenericValueMatchesGson("time", java.sql.Time.valueOf("10:15:30"));
    }

    @Test
    void genericResultSetBinaryMatchesGson() throws Exception {
        assertGenericValueMatchesGson("bytea", new byte[] { 1, 2, -3 });
    }

    @Test
    void genericResultSetPostgresIntervalMatchesGson() throws Exception {
        assertGenericValueMatchesGson("interval", new org.postgresql.util.PGInterval(1, 2, 3, 4, 5, 6.5));
    }

    @Test
    void genericResultSetSqlTimestampMatchesGson() throws Exception {
        assertGenericValueMatchesGson("timestamp", java.sql.Timestamp.valueOf("2024-03-05 10:15:30"));
    }

    @Test
    void savingsProductLookupMatchesGson() throws Exception {
        var product = org.apache.fineract.portfolio.savings.data.SavingsProductData.lookup(2L, "Savings");

        assertThat(viaJackson(SavingsProductLookupData.from(product))).isEqualTo(viaGson(product));
    }

    @Test
    void checksTemplateMatchesGson() throws Exception {
        var loan = org.apache.fineract.portfolio.loanproduct.data.LoanProductData.lookup(1L, "Loan", true);
        var savings = org.apache.fineract.portfolio.savings.data.SavingsProductData.lookup(2L, "Savings");
        var template = new EntityDataTableChecksTemplateData(java.util.List.of("m_loan"),
                java.util.List.of(new DatatableCheckStatusData("CLIENT", 1)), java.util.List.of(new DatatableCheckStatusData("GROUP", 2)),
                java.util.List.of(new DatatableCheckStatusData("LOAN_PRODUCT", 3)),
                java.util.List.of(new DatatableCheckStatusData("SAVINGS", 4)), java.util.List.of(new DatatableCheckStatusData("LOAN", 5)),
                java.util.List.of(new DatatableChecksData("m_loan", "extra_loan")), java.util.List.of(loan),
                java.util.List.of(SavingsProductLookupData.from(savings)));

        assertThat(viaJackson(template)).isEqualTo(viaGson(template));
    }
}
