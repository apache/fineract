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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * A paged list gives at most 100 rows in one page. The caller must be able to get all the rows with the offset and the
 * limit. A list that is not paged gives no total, thus it keeps the limit of the request.
 */
public class ListPageLimitIntegrationTest {

    private static final int DEFAULT_PAGE_LIMIT = 10;
    private static final int MAX_PAGE_LIMIT = 100;
    private static final LocalDate OFFICE_OPENING_DATE = LocalDate.of(2010, 1, 1);

    @Headers({ "Accept: application/json", "Content-Type: application/json" })
    interface ListApi {

        @RequestLine("POST /v1/email")
        JsonNode createEmail(String body);

        @RequestLine("GET /v1/email/pendingEmail?offset={offset}&limit={limit}")
        List<JsonNode> pendingEmails(@Param("offset") int offset, @Param("limit") int limit);

        @RequestLine("GET /v1/groups?officeId={officeId}")
        List<JsonNode> groups(@Param("officeId") Long officeId);

        @RequestLine("GET /v1/groups?officeId={officeId}&limit={limit}")
        List<JsonNode> groups(@Param("officeId") Long officeId, @Param("limit") int limit);

        @RequestLine("GET /v1/groups?officeId={officeId}&paged=true")
        JsonNode pagedGroups(@Param("officeId") Long officeId);
    }

    private final FineractFeignClient fineractClient = FineractFeignClientHelper.getFineractFeignClient();
    private final ListApi listApi = fineractClient.create(ListApi.class);
    private final FeignClientHelper clientHelper = new FeignClientHelper(fineractClient);
    private final FeignGroupHelper groupHelper = new FeignGroupHelper(fineractClient);
    private final FeignOfficeHelper officeHelper = new FeignOfficeHelper(fineractClient);

    @Test
    public void testEveryPendingEmailIsInAPage() {
        final Long clientId = clientHelper.createClient(new PostClientsRequest().officeId(1L).legalFormId(1L)
                .firstname(Utils.randomFirstNameGenerator()).lastname(Utils.randomLastNameGenerator()).emailAddress("probe@example.com")
                .active(true).activationDate(ClientTestData.DEFAULT_ACTIVATION_DATE).dateFormat(LoanTestData.DATETIME_PATTERN)
                .locale(LoanTestData.LOCALE)).getClientId();
        final Set<Long> created = new HashSet<>();
        for (int i = 0; i < MAX_PAGE_LIMIT + 5; i++) {
            final String body = "{\"clientId\":" + clientId + ",\"emailSubject\":\"Subject\",\"emailMessage\":\"Message " + i + "\"}";
            created.add(ok(() -> listApi.createEmail(body)).get("resourceId").asLong());
        }

        final List<Long> reachable = new ArrayList<>();
        List<JsonNode> page;
        do {
            final int offset = reachable.size();
            page = ok(() -> listApi.pendingEmails(offset, MAX_PAGE_LIMIT));
            page.forEach(row -> reachable.add(row.get("id").asLong()));
        } while (page.size() == MAX_PAGE_LIMIT);

        // The pages do not overlap, and together they contain all the pending emails.
        assertThat(reachable).doesNotHaveDuplicates().containsAll(created);
    }

    @Test
    public void testGroupListThatIsNotPagedKeepsTheLimitOfTheRequest() {
        final Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        final int groupCount = DEFAULT_PAGE_LIMIT + 1;
        for (int i = 0; i < groupCount; i++) {
            groupHelper.createGroup(officeId);
        }

        // Without a limit, the list that is not paged gives all the groups.
        assertThat(ok(() -> listApi.groups(officeId))).hasSize(groupCount);
        assertThat(ok(() -> listApi.groups(officeId, 5))).hasSize(5);

        // The paged list gives the default page and the total.
        final JsonNode pagedGroups = ok(() -> listApi.pagedGroups(officeId));
        assertThat(pagedGroups.get("totalFilteredRecords").asInt()).isEqualTo(groupCount);
        assertThat(pagedGroups.get("pageItems")).hasSize(DEFAULT_PAGE_LIMIT);
    }
}
