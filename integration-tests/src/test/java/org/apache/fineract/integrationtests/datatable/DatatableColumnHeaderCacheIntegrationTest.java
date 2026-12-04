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
package org.apache.fineract.integrationtests.datatable;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.CacheSwitchRequest;
import org.apache.fineract.client.models.GetDataTablesResponse;
import org.apache.fineract.client.models.PostColumnHeaderData;
import org.apache.fineract.client.models.PostDataTablesRequest;
import org.apache.fineract.client.models.PutDataTablesRequest;
import org.apache.fineract.client.models.PutDataTablesRequestAddColumns;
import org.apache.fineract.client.models.ResultsetColumnHeaderData;
import org.apache.fineract.client.models.ResultsetColumnValueData;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCodeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignDatatableHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.organisation.EntityDatatableChecksHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * With the single-node platform cache on, the datatable listing and the entity templates serve cached column headers. A
 * datatable or code value change must show on the next call.
 */
public class DatatableColumnHeaderCacheIntegrationTest {

    private static final int NO_CACHE = 1;
    private static final int SINGLE_NODE_CACHE = 2;
    private static final String CLIENT_APP_TABLE = "m_client";
    private static final long STATUS_CREATE = 100L;

    private FineractFeignClient fineractClient;
    private FeignDatatableHelper datatableHelper;
    private FeignCodeHelper codeHelper;

    @BeforeEach
    void setUp() {
        fineractClient = FineractFeignClientHelper.getFineractFeignClient();
        datatableHelper = new FeignDatatableHelper(fineractClient);
        codeHelper = new FeignCodeHelper(fineractClient);
        switchCache(SINGLE_NODE_CACHE);
    }

    @AfterEach
    void tearDown() {
        // never leave the single-node cache on for other tests
        switchCache(NO_CACHE);
    }

    @Test
    void listingShowsANewColumnAndANewCodeValueStraightAway() {
        final String codeName = Utils.uniqueRandomStringGenerator("HeaderCache", 6);
        final Long codeId = codeHelper.createCode(codeName);
        codeHelper.createCodeValue(codeId, "First", 1);
        final String datatableName = datatableHelper
                .createDatatable(new PostDataTablesRequest().datatableName(uniqueDatatableName()).apptableName(CLIENT_APP_TABLE)
                        .entitySubType("ENTITY").multiRow(false)
                        .columns(List.of(new PostColumnHeaderData().name("note").type("String").length(50L).mandatory(false),
                                new PostColumnHeaderData().name("kind").type("Dropdown").code(codeName).mandatory(false))))
                .getResourceIdentifier();
        try {
            // the first listing caches the headers
            assertThat(listedColumnNames(datatableName)).contains("note").doesNotContain("extra");
            assertThat(listedCodeValues(datatableName)).containsExactly("First");

            datatableHelper.updateDatatable(datatableName, new PutDataTablesRequest()
                    .addColumns(List.of(new PutDataTablesRequestAddColumns().name("extra").type("Text").mandatory(false))));
            assertThat(listedColumnNames(datatableName)).contains("note", "extra");

            codeHelper.createCodeValue(codeId, "Second", 2);
            assertThat(listedCodeValues(datatableName)).containsExactlyInAnyOrder("First", "Second");
        } finally {
            datatableHelper.deleteDatatable(datatableName);
            ok(() -> fineractClient.codes().deleteCode(codeId));
        }
    }

    @Test
    void clientTemplateShowsANewColumnStraightAway() {
        final String datatableName = datatableHelper
                .createDatatable(new PostDataTablesRequest().datatableName(uniqueDatatableName()).apptableName(CLIENT_APP_TABLE)
                        .entitySubType("ENTITY").multiRow(false)
                        .columns(List.of(new PostColumnHeaderData().name("note").type("String").length(50L).mandatory(false))))
                .getResourceIdentifier();
        final Long checkId = EntityDatatableChecksHelper.createEntityDatatableCheck(CLIENT_APP_TABLE, datatableName, STATUS_CREATE, null)
                .getResourceId();
        try {
            // the first template caches the headers
            assertThat(templateColumnNames(datatableName)).contains("note").doesNotContain("extra");

            datatableHelper.updateDatatable(datatableName, new PutDataTablesRequest()
                    .addColumns(List.of(new PutDataTablesRequestAddColumns().name("extra").type("Text").mandatory(false))));
            assertThat(templateColumnNames(datatableName)).contains("note", "extra");
        } finally {
            EntityDatatableChecksHelper.deleteEntityDatatableCheck(checkId);
            datatableHelper.deleteDatatable(datatableName);
        }
    }

    private List<String> listedColumnNames(final String datatableName) {
        return listedHeaders(datatableName).stream().map(ResultsetColumnHeaderData::getColumnName).toList();
    }

    private List<String> listedCodeValues(final String datatableName) {
        final ResultsetColumnHeaderData codeColumn = listedHeaders(datatableName).stream()
                .filter(header -> Objects.requireNonNull(header.getColumnName()).endsWith("_cd_kind")).findFirst().orElseThrow();
        return Objects.requireNonNull(codeColumn.getColumnValues()).stream().map(ResultsetColumnValueData::getValue).toList();
    }

    private List<ResultsetColumnHeaderData> listedHeaders(final String datatableName) {
        final List<GetDataTablesResponse> datatables = ok(() -> fineractClient.dataTables().getDatatables(CLIENT_APP_TABLE));
        final GetDataTablesResponse datatable = datatables.stream().filter(dt -> datatableName.equals(dt.getRegisteredTableName()))
                .findFirst().orElseThrow();
        return Objects.requireNonNull(datatable.getColumnHeaderData());
    }

    private List<String> templateColumnNames(final String datatableName) {
        final var template = ok(() -> fineractClient.clients().retrieveTemplateClientUniversal(Map.of()));
        final var datatable = Objects.requireNonNull(template.getDatatables()).stream()
                .filter(dt -> datatableName.equals(dt.getRegisteredTableName())).findFirst().orElseThrow();
        return Objects.requireNonNull(datatable.getColumnHeaderData()).stream().map(header -> header.getColumnName()).toList();
    }

    private static String uniqueDatatableName() {
        return Utils.uniqueRandomStringGenerator("dt_hdr_cache_", 5).toLowerCase(Locale.ROOT);
    }

    private void switchCache(final int cacheType) {
        ok(() -> fineractClient.cache().switchCache(new CacheSwitchRequest().cacheType(cacheType)));
    }
}
