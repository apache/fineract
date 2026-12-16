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
import static org.apache.fineract.test.factory.LoanProductsRequestFactory.LOCALE_EN;

import io.cucumber.java.en.When;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostLoansLoanIdRequest;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.client.models.StaffCreateRequest;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanOfficerStepDef extends AbstractStepDef {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final long HEAD_OFFICE_ID = 1L;
    private static final String JOINING_DATE = "01 January 2020";

    private final FineractFeignClient fineractClient;

    @When("Admin assigns a new loan officer to the loan on {string}")
    public void assignNewLoanOfficer(final String assignmentDate) {
        final long loanId = createdLoanId();
        final PostLoansLoanIdRequest request = new PostLoansLoanIdRequest()//
                .toLoanOfficerId(createLoanOfficer())//
                .assignmentDate(assignmentDate)//
                .dateFormat(DATE_FORMAT)//
                .locale(LOCALE_EN);
        ok(() -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", "assignLoanOfficer")));
    }

    @When("Admin unassigns the loan officer from the loan on {string}")
    public void unassignLoanOfficer(final String unassignedDate) {
        final long loanId = createdLoanId();
        final PostLoansLoanIdRequest request = new PostLoansLoanIdRequest()//
                .unassignedDate(unassignedDate)//
                .dateFormat(DATE_FORMAT)//
                .locale(LOCALE_EN);
        ok(() -> fineractClient.loans().handleCommandsLoan(loanId, request, Map.of("command", "unassignLoanOfficer")));
    }

    private Long createLoanOfficer() {
        final StaffCreateRequest request = new StaffCreateRequest()//
                .officeId(HEAD_OFFICE_ID)//
                .firstname(Utils.randomFirstNameGenerator())//
                .lastname(Utils.randomLastNameGenerator())//
                .isLoanOfficer(true)//
                .joiningDate(JOINING_DATE)//
                .dateFormat(DATE_FORMAT)//
                .locale(LOCALE_EN);
        return ok(() -> fineractClient.staff().createStaff(request)).getResourceId();
    }

    private long createdLoanId() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return loanResponse.getLoanId();
    }
}
