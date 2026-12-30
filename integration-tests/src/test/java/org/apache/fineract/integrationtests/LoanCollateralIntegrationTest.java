/*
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

import java.math.BigDecimal;
import org.apache.fineract.client.models.GetLoansLoanIdCollateralsResponse;
import org.apache.fineract.client.models.LoansLoanIdCollateralsRequest;
import org.apache.fineract.client.models.LoansLoandIdCollateralsCollateralIdRequest;
import org.apache.fineract.client.models.PostCodeValuesDataRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.loans.LoanProductTestBuilder;
import org.junit.jupiter.api.Test;

class LoanCollateralIntegrationTest extends FeignLoanTestBase {

    @Test
    void createAndUpdateLoanCollateral() {
        Long clientId = createClient("01 January 2012");
        Long productId = createLoanProduct(new LoanProductTestBuilder().buildRequest());
        Long loanId = applyForLoan(LoanRequestBuilders
                .legacyIndividualApplication(clientId, productId, "8000", 5, BigDecimal.valueOf(2), "20 September 2012")
                .submittedOnDate("02 April 2012"));
        Long originalTypeId = createCollateralType("Vehicle");
        Long newTypeId = createCollateralType("Property");

        Long collateralId = ok(() -> fineractClient().loanCollateral().createCollateral(loanId,
                new LoansLoanIdCollateralsRequest().collateralTypeId(originalTypeId).value(new BigDecimal("1500"))
                        .description("Blue car").locale("en")))
                .getResourceId();
        assertCollateral(loanId, collateralId, originalTypeId, 1500L, "Blue car");

        ok(() -> fineractClient().loanCollateral().updateCollateral(loanId, collateralId,
                new LoansLoandIdCollateralsCollateralIdRequest().collateralTypeId(newTypeId).value(new BigDecimal("2000"))
                        .description("Red house").locale("en")));
        assertCollateral(loanId, collateralId, newTypeId, 2000L, "Red house");

        ok(() -> fineractClient().loanCollateral().updateCollateral(loanId, collateralId,
                new LoansLoandIdCollateralsCollateralIdRequest().description("Updated description")));
        assertCollateral(loanId, collateralId, newTypeId, 2000L, "Updated description");
    }

    private Long createCollateralType(String label) {
        return ok(() -> fineractClient().codeValues().createCodeValueByCodeName("LoanCollateral",
                new PostCodeValuesDataRequest().name(Utils.randomStringGenerator(label, 6)).position(1).isActive(true))).getSubResourceId();
    }

    private void assertCollateral(Long loanId, Long collateralId, Long expectedTypeId, Long expectedValue, String expectedDescription) {
        GetLoansLoanIdCollateralsResponse collateral = ok(() -> fineractClient().loanCollateral().retrieveCollateralDetails1(loanId,
                collateralId));
        assertThat(collateral.getType().getId()).isEqualTo(expectedTypeId);
        assertThat(collateral.getValue()).isEqualTo(expectedValue);
        assertThat(collateral.getDescription()).isEqualTo(expectedDescription);
    }
}
