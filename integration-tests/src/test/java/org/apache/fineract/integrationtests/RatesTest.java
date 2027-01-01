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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import java.math.BigDecimal;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.RateData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRateHelper;
import org.apache.fineract.integrationtests.client.feign.modules.RateRequestBuilders;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class RatesTest extends FeignIntegrationTest {

    private static final String PERCENTAGE_CHANGE = "percentage";
    private static final String APPROVE_USER_ID_CHANGE = "approveUserId";
    private static final Long APPROVE_USER_ID = 1L;
    private static final Long MISSING_USER_ID = 99999999L;

    private FeignRateHelper rateHelper;

    @BeforeAll
    public void setup() {
        rateHelper = new FeignRateHelper(fineractClient());
    }

    @Test
    public void testRatesForLoans() {

        final CommandProcessingResult createResponse = rateHelper.createRate(RateRequestBuilders.loanRate());
        final Long loanRateId = createResponse.getResourceId();
        Assertions.assertNotNull(loanRateId);

        final List<RateData> allRates = rateHelper.retrieveAllRates();
        Assertions.assertTrue(allRates.stream().anyMatch(rate -> loanRateId.equals(rate.getId())),
                "Rate " + loanRateId + " is missing from the rate listing");

        final CommandProcessingResult updateResponse = rateHelper.updateRate(loanRateId, RateRequestBuilders.modifyRatePercentage());
        Assertions.assertEquals(loanRateId, updateResponse.getResourceId());

        final BigDecimal changedPercentage = new BigDecimal(updateResponse.getChanges().get(PERCENTAGE_CHANGE).toString());
        Assertions.assertEquals(0, changedPercentage.compareTo(RateRequestBuilders.MODIFIED_PERCENTAGE),
                "Verifying the percentage the update command reported as changed");

        final RateData rateAfterUpdate = rateHelper.retrieveRate(loanRateId);
        Assertions.assertEquals(0, rateAfterUpdate.getPercentage().compareTo(changedPercentage), "Verifying Rate after modification");

    }

    @Test
    public void testUpdateRateApproveUser() {
        final Long rateId = rateHelper.createRate(RateRequestBuilders.loanRate()).getResourceId();

        final CommandProcessingResult updateResponse = rateHelper.updateRate(rateId, RateRequestBuilders.approveUser(APPROVE_USER_ID));

        Assertions.assertNotNull(updateResponse.getChanges(), "approveUserId should be reported as changed");
        final Object changedApproveUserId = updateResponse.getChanges().get(APPROVE_USER_ID_CHANGE);
        Assertions.assertNotNull(changedApproveUserId, "approveUserId should be reported as changed");
        Assertions.assertEquals(APPROVE_USER_ID, new BigDecimal(changedApproveUserId.toString()).longValue());
    }

    @Test
    public void testCreateRateWithUnknownApproveUser() {
        final CallFailedRuntimeException exception = fail(
                () -> fineractClient().rate().createRate(RateRequestBuilders.loanRate().approveUserId(MISSING_USER_ID)));

        Assertions.assertEquals(404, exception.getStatus());
    }

}
