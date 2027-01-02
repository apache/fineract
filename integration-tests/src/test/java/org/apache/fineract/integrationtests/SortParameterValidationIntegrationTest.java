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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The orderBy, sortOrder and order values of a list request end up in an ORDER BY clause. Only the columns that the
 * list knows and the ASCII words ASC and DESC are accepted; everything else is a validation error.
 */
public class SortParameterValidationIntegrationTest {

    private static final String LONG_S_ASC = "a\u017fc"; // non-ASCII look-alike
    private static final String DOTLESS_ID = "\u0131d"; // non-ASCII look-alike

    private static final List<String> REJECTED_ORDER_BY = List.of("unknown_column", "id null", "(select sleep(3))",
            "1/(repeat(1,length(version()))-1)", "(select 1 from pg_sleep(3))", "(select 1/(('a'~'x')::int))",
            "(select count(*) from pg_namespace)", "(select count(*) from information_schema.tables)",
            "id;do $$begin perform pg_sleep(3); end$$", DOTLESS_ID);

    private static final List<String> REJECTED_SORT_ORDER = List.of(LONG_S_ASC, "ASC,(select 1)", "ASC null",
            "ASC;do $$begin perform pg_sleep(3); end$$");

    private static HttpClient httpClient;
    private static long clientId;
    private static long savingsId;
    private static String datatable;

    @BeforeAll
    public static void setup() throws GeneralSecurityException, IOException, InterruptedException {
        // The test server uses a self-signed certificate.
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new TrustManager[] { new RejectedRequestHeadersIntegrationTest.TrustAllCertificates() }, new SecureRandom());
        httpClient = HttpClient.newBuilder().sslContext(sslContext).connectTimeout(Duration.ofSeconds(30)).build();

        final String dates = "\"locale\":\"en\",\"dateFormat\":\"dd MMMM yyyy\"";
        clientId = create("/v1/clients",
                "{" + dates + ",\"officeId\":1,\"legalFormId\":1,\"firstname\":\"Sort\",\"lastname\":\""
                        + Utils.uniqueRandomStringGenerator("Check", 8) + "\",\"active\":true,\"activationDate\":\"01 January 2020\"}",
                "clientId");

        datatable = Utils.uniqueRandomStringGenerator("dt_sort_", 8).toLowerCase(java.util.Locale.ROOT);
        post("/v1/datatables", "{\"datatableName\":\"" + datatable + "\",\"apptableName\":\"m_client\",\"entitySubType\":\"PERSON\","
                + "\"multiRow\":true,\"columns\":[{\"name\":\"note\",\"type\":\"String\",\"length\":40}]}");
        post("/v1/datatables/" + datatable + "/" + clientId, "{\"note\":\"a\",\"locale\":\"en\"}");

        final long productId = create("/v1/savingsproducts",
                "{\"name\":\"" + Utils.uniqueRandomStringGenerator("Sort", 8) + "\",\"shortName\":\""
                        + Utils.uniqueRandomStringGenerator("", 4)
                        + "\",\"currencyCode\":\"USD\",\"digitsAfterDecimal\":2,\"inMultiplesOf\":0,\"nominalAnnualInterestRate\":5,"
                        + "\"interestCompoundingPeriodType\":1,\"interestPostingPeriodType\":4,\"interestCalculationType\":1,"
                        + "\"interestCalculationDaysInYearType\":365,\"accountingRule\":1,\"locale\":\"en\"}",
                "resourceId");
        savingsId = create("/v1/savingsaccounts",
                "{" + dates + ",\"clientId\":" + clientId + ",\"productId\":" + productId + ",\"submittedOnDate\":\"02 January 2020\"}",
                "savingsId");
        post("/v1/savingsaccounts/" + savingsId + "?command=approve", "{" + dates + ",\"approvedOnDate\":\"03 January 2020\"}");
        post("/v1/savingsaccounts/" + savingsId + "?command=activate", "{" + dates + ",\"activatedOnDate\":\"04 January 2020\"}");
        post("/v1/savingsaccounts/" + savingsId + "/transactions?command=deposit",
                "{" + dates + ",\"transactionDate\":\"05 January 2020\",\"transactionAmount\":10,\"paymentTypeId\":1}");
    }

    /** List endpoints with orderBy and sortOrder, with a column each of them sorts by. */
    private static List<String[]> listings() {
        return List.of(new String[] { "/v1/accounttransfers?", "id" }, new String[] { "/v1/standinginstructions?", "id" },
                new String[] { "/v1/standinginstructionrunhistory?", "name" }, new String[] { "/v1/journalentries?", "id" },
                new String[] { "/v1/audits?paged=true&", "id" }, new String[] { "/v2/audits?", "id" },
                new String[] { "/v1/reportmailingjobs?", "name" }, new String[] { "/v1/reportmailingjobrunhistory?", "id" },
                new String[] { "/v1/notifications?", "createdAt" }, new String[] { "/v1/offices?", "id" },
                new String[] { "/v1/clients?", "id" }, new String[] { "/v1/centers?", "id" },
                new String[] { "/v1/centers?paged=true&", "id" }, new String[] { "/v2/centers?", "id" },
                new String[] { "/v1/groups?", "id" }, new String[] { "/v1/groups?paged=true&", "id" }, new String[] { "/v2/groups?", "id" },
                new String[] { "/v1/loans?", "id" }, new String[] { "/v1/fixeddepositaccounts?paged=true&", "id" },
                new String[] { "/v1/recurringdepositaccounts?paged=true&", "id" }, new String[] { "/v1/shareproduct/1/dividend?", "id" },
                new String[] { "/v1/shareproduct/1/dividend/1?", "id" }, new String[] { "/v1/savingsaccounts?", "id" },
                new String[] { "/v1/savingsaccounts/" + savingsId + "/onholdtransactions?", "transactionAmount" },
                new String[] { "/v1/savingsaccounts/" + savingsId + "/transactions/search?", "id" },
                new String[] { "/v1/sms/1/messageByStatus?status=100&", "id" });
    }

    @TestFactory
    List<DynamicTest> rejectsUnsupportedOrderByAndSortOrder() {
        final List<DynamicTest> tests = new ArrayList<>();
        for (String[] listing : listings()) {
            final String path = listing[0];
            final String column = listing[1];
            for (String orderBy : REJECTED_ORDER_BY) {
                tests.add(expect(400, path + "orderBy=" + encode(orderBy)));
            }
            for (String sortOrder : REJECTED_SORT_ORDER) {
                tests.add(expect(400, path + "orderBy=" + column + "&sortOrder=" + encode(sortOrder)));
            }
            tests.add(expect(400, path + "orderBy=" + encode(column + " asc") + "&sortOrder=ASC"));
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> rejectsUnsupportedDatatableOrder() {
        final List<DynamicTest> tests = new ArrayList<>();
        final String path = "/v1/datatables/" + datatable + "/" + clientId;
        final List<String> orders = new ArrayList<>(REJECTED_ORDER_BY);
        REJECTED_SORT_ORDER.forEach(sortOrder -> orders.add("id " + sortOrder));
        for (String order : orders) {
            tests.add(expect(400, path + "?order=" + encode(order)));
            tests.add(expect(400, path + "/1?order=" + encode(order)));
        }
        tests.add(expect(200, path + "?order=" + encode("id desc")));
        return tests;
    }

    @TestFactory
    List<DynamicTest> rejectsUnsupportedSortsInRequestBody() {
        final List<DynamicTest> tests = new ArrayList<>();
        final List<String> paths = List.of("/v1/datatables/" + datatable + "/query",
                "/v1/savingsaccounts/" + savingsId + "/transactions/query", "/v2/clients/search", "/v1/external-asset-owners/search");
        for (String path : paths) {
            tests.add(expectPost(200, path, "id", "desc"));
            tests.add(expectPost(400, path, "id", LONG_S_ASC));
            for (String property : REJECTED_ORDER_BY) {
                tests.add(expectPost(400, path, property, "ASC"));
            }
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> rejectsUnsupportedSortQueryParameter() {
        final List<DynamicTest> tests = new ArrayList<>();
        final String path = "/v1/working-capital-loans?sort=";
        tests.add(expect(200, path + encode("id,desc")));
        for (String sort : List.of("unknownProperty", "approvedBy.password,asc", ",asc", "id," + LONG_S_ASC, "(select 1),asc")) {
            tests.add(expect(400, path + encode(sort)));
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> acceptsSupportedSorting() {
        final List<DynamicTest> tests = new ArrayList<>();
        for (String[] listing : listings()) {
            tests.add(expect(200, listing[0] + "orderBy=" + listing[1] + "&sortOrder=desc"));
        }
        // aliases that a query declares must be sortable
        tests.add(expect(200, "/v1/loans?orderBy=fixedPrincipalPercentagePerInstallment"));
        tests.add(expect(200, "/v1/savingsaccounts?orderBy=fieldOfficerId"));
        return tests;
    }

    private static DynamicTest expect(int status, String pathAndQuery) {
        return DynamicTest.dynamicTest(status + " GET " + pathAndQuery, () -> {
            final HttpResponse<String> response = send(request(pathAndQuery).GET());
            assertEquals(status, response.statusCode(), response.body());
        });
    }

    private static DynamicTest expectPost(int status, String path, String property, String direction) {
        final JsonObject sort = new JsonObject();
        sort.addProperty("property", property);
        sort.addProperty("direction", direction);
        final JsonArray sorts = new JsonArray();
        sorts.add(sort);
        final JsonObject body = new JsonObject();
        body.add("request", new JsonObject());
        body.addProperty("page", 0);
        body.addProperty("size", 5);
        body.add("sorts", sorts);
        return DynamicTest.dynamicTest(status + " POST " + path + " " + property + " " + direction, () -> {
            final HttpResponse<String> response = send(request(path).POST(HttpRequest.BodyPublishers.ofString(body.toString())));
            assertEquals(status, response.statusCode(), response.body());
        });
    }

    private static long create(String path, String body, String idField) throws IOException, InterruptedException {
        return JsonParser.parseString(post(path, body)).getAsJsonObject().get(idField).getAsLong();
    }

    private static String post(String path, String body) throws IOException, InterruptedException {
        final HttpResponse<String> response = send(request(path).POST(HttpRequest.BodyPublishers.ofString(body)));
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private static HttpRequest.Builder request(String pathAndQuery) {
        final String credentials = ConfigProperties.Backend.USERNAME + ":" + ConfigProperties.Backend.PASSWORD;
        return HttpRequest
                .newBuilder(URI.create(ConfigProperties.Backend.PROTOCOL + "://" + ConfigProperties.Backend.HOST + ":"
                        + ConfigProperties.Backend.PORT + "/fineract-provider/api" + pathAndQuery))
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)))
                .header("Fineract-Platform-TenantId", ConfigProperties.Backend.TENANT).header("Content-Type", "application/json");
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
