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
package org.apache.fineract.portfolio.loanaccount.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.portfolio.accountdetails.data.LoanAccountSummaryData;
import org.junit.jupiter.api.Test;

/**
 * The bulk loan reassignment template used to be written with GSON. It is now returned typed, so Jersey's Jackson
 * mapper writes it, with the dates as arrays through {@code @JsonLocalDateArrayFormat} on the resource method, which
 * {@link JacksonLocalDateBeanSerializerModifier#withLocalDateArrayFormat} stands in for here.
 */
class BulkTransferLoanOfficerDataJsonFormatTest {

    private static final LocalDate ASSIGNMENT_DATE = LocalDate.of(2026, 12, 4);

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void templateWithoutOfficeMatchesGson() throws Exception {
        final BulkTransferLoanOfficerData template = BulkTransferLoanOfficerData.templateForBulk(null, null, ASSIGNMENT_DATE, offices(),
                null, null);

        final JsonNode written = json(template);

        assertThat(written.get("assignmentDate").toString()).isEqualTo("[2026,12,4]");
        assertThat(written.has("loanOfficerOptions")).isFalse();
        assertThat(written.has("accountSummaryCollection")).isFalse();
        assertSameAsGson(template);
    }

    @Test
    void templateWithLoanOfficerAccountsMatchesGson() throws Exception {
        final StaffAccountSummaryCollectionData.LoanAccountSummary client = new StaffAccountSummaryCollectionData.LoanAccountSummary(5L,
                "Jane Client");
        client.setLoans(List.of(loan()));
        final StaffAccountSummaryCollectionData accounts = new StaffAccountSummaryCollectionData(List.of(client), List.of());
        final BulkTransferLoanOfficerData template = BulkTransferLoanOfficerData.templateForBulk(2L, 3L, ASSIGNMENT_DATE, offices(),
                List.of(loanOfficer()), accounts);

        final String written = write(template);
        final JsonNode loan = jackson.readTree(written).get("accountSummaryCollection").get("clients").get(0).get("loans").get(0);

        assertThat(loan.get("timeline").get("actualDisbursementDate").toString()).isEqualTo("[2026,2,10]");
        assertThat(loan.get("timeline").has("disbursementDate")).isFalse();
        // the tree comparison below cannot tell 10000.000000 from 1E+4, so the amounts are checked as written
        assertThat(written).contains("\"originalLoan\":10000.000000", "\"loanBalance\":10210.000000", "\"amountPaid\":500.000000");
        assertSameAsGson(template);
    }

    private static List<OfficeData> offices() {
        return List.of(OfficeData.dropdown(1L, "Head Office", "Head Office"), OfficeData.dropdown(2L, "Branch", "....Branch"));
    }

    private static StaffData loanOfficer() {
        return StaffData.builder().id(3L).firstname("Jane").lastname("Doe").displayName("Doe, Jane").officeId(2L).officeName("Branch")
                .isLoanOfficer(true).isActive(true).build();
    }

    private static LoanAccountSummaryData loan() {
        final LoanApplicationTimelineData timeline = new LoanApplicationTimelineData().setSubmittedOnDate(LocalDate.of(2026, 2, 1))
                .setExpectedDisbursementDate(LocalDate.of(2026, 2, 9)).setActualDisbursementDate(LocalDate.of(2026, 2, 10));
        final CurrencyData currency = CurrencyData.builder().code("USD").name("US Dollar").decimalPlaces(2).inMultiplesOf(0)
                .displaySymbol("$").nameCode("currency.USD").displayLabel("US Dollar ($)").build();
        return new LoanAccountSummaryData(10L, "000000010", "ext-loan", 4L, "Personal Loan", "PL",
                new LoanStatusEnumData(300L, "loanStatusType.active", "Active"), currency,
                new EnumOptionData(1L, "accountType.individual", "Individual"), 1, timeline, false, new BigDecimal("10000.000000"),
                new BigDecimal("10210.000000"), new BigDecimal("500.000000"));
    }

    /** The response body as Jersey writes it for a method annotated with {@code @JsonLocalDateArrayFormat}. */
    private String write(final Object value) throws Exception {
        return JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> jackson.writeValueAsString(value));
    }

    private JsonNode json(final Object value) throws Exception {
        return jackson.readTree(write(value));
    }

    private void assertSameAsGson(final Object value) throws Exception {
        final JsonNode fromGson = jackson.readTree(gson.toJson(value));
        final JsonNode fromJackson = json(value);
        assertEquals(fromGson, fromJackson, () -> "GSON wrote " + fromGson + ", Jackson writes " + fromJackson);
    }
}
