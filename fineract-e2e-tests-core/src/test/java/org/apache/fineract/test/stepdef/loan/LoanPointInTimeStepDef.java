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
package org.apache.fineract.test.stepdef.loan;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.apache.fineract.test.factory.LoanRequestFactory.DATE_FORMAT;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import java.math.BigDecimal;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.LoanPointInTimeData;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanPointInTimeStepDef extends AbstractStepDef {

    private final FineractFeignClient fineractClient;

    @Then("Loan data as of {string} has the following values:")
    public void verifyLoanDataAsOf(final String date, final DataTable table) {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final LoanPointInTimeData actual = ok(
                () -> fineractClient.loansPointInTime().retrieveLoanPointInTime(loanResponse.getLoanId(), date, DATE_FORMAT, "en"));
        final Map<String, String> expected = table.asMaps().getFirst();

        assertAmount(expected, "Principal disbursed", actual.getPrincipal().getPrincipalDisbursed());
        assertAmount(expected, "Principal outstanding", actual.getPrincipal().getPrincipalOutstanding());
        assertAmount(expected, "Fees charged", actual.getFee().getFeeChargesCharged());
        assertAmount(expected, "Fees paid", actual.getFee().getFeeChargesPaid());
        assertAmount(expected, "Fees outstanding", actual.getFee().getFeeChargesOutstanding());
        assertAmount(expected, "Total outstanding", actual.getTotal().getTotalOutstanding());
    }

    private static void assertAmount(final Map<String, String> expected, final String column, final BigDecimal actual) {
        assertThat(actual).as(column).isEqualByComparingTo(expected.get(column));
    }
}
