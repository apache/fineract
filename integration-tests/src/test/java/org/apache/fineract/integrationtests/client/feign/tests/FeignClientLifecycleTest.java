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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetClientsClientIdAccountsResponse;
import org.apache.fineract.client.models.GetClientsClientIdResponse;
import org.apache.fineract.client.models.PageClientSearchData;
import org.apache.fineract.client.models.PostClientsClientIdResponse;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PutClientsClientIdResponse;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class FeignClientLifecycleTest extends FeignIntegrationTest {

    private static final String STATUS_PENDING = "clientStatusType.pending";
    private static final String STATUS_ACTIVE = "clientStatusType.active";

    private static FeignClientHelper clientHelper;
    private static FineractFeignClient fineractClient;

    @BeforeAll
    public static void setup() {
        fineractClient = FineractFeignClientHelper.getFineractFeignClient();
        clientHelper = new FeignClientHelper(fineractClient);
    }

    private void assertClientStatus(Long clientId, String expectedStatusCode) {
        GetClientsClientIdResponse details = clientHelper.getClient(clientId);
        assertNotNull(details.getStatus());
        assertEquals(expectedStatusCode, details.getStatus().getCode());
    }

    @Test
    @Order(1)
    void testCreatePendingAndActivateClient() {
        String today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());

        PostClientsResponse pending = clientHelper.createClientPending(today);
        assertNotNull(pending.getClientId());
        assertClientStatus(pending.getClientId(), STATUS_PENDING);

        PostClientsClientIdResponse activateResp = clientHelper.activateClient(pending.getClientId(),
                ClientRequestBuilders.activateClient(today));
        assertNotNull(activateResp.getClientId());
        assertClientStatus(pending.getClientId(), STATUS_ACTIVE);
    }

    @Test
    @Order(2)
    void testUpdateClient() {
        String today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());

        Long clientId = clientHelper.createClient(today);

        String newFirstName = Utils.randomFirstNameGenerator();
        String newLastName = Utils.randomLastNameGenerator();
        PutClientsClientIdResponse updateResp = clientHelper.updateClient(clientId,
                ClientRequestBuilders.updateClientName(newFirstName, newLastName));
        assertNotNull(updateResp.getClientId());

        GetClientsClientIdResponse details = clientHelper.getClient(clientId);
        assertEquals(newFirstName, details.getFirstname());
        assertEquals(newLastName, details.getLastname());
    }

    @Test
    @Order(3)
    void testDeletePendingClient() {
        String today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());

        PostClientsResponse pending = clientHelper.createClientPending(today);
        assertNotNull(pending.getClientId());

        clientHelper.deleteClient(pending.getClientId());

        CallFailedRuntimeException exception = clientHelper.getClientExpectingError(pending.getClientId());
        assertEquals(404, exception.getStatus());
    }

    @Test
    @Order(4)
    void testSearchClient() {
        String today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());

        Long clientId = clientHelper.createClient(today);

        GetClientsClientIdResponse client = clientHelper.getClient(clientId);
        String searchName = client.getLastname();

        PageClientSearchData results = clientHelper.searchClients(searchName);
        assertNotNull(results);
        assertNotNull(results.getContent());
        assertFalse(results.getContent().isEmpty());
        assertTrue(results.getContent().stream().anyMatch(r -> r.getId().equals(clientId)));
    }

    @Test
    @Order(5)
    void testGetClientAccounts() {
        String today = Utils.dateFormatter.format(Utils.getLocalDateOfTenant());

        Long clientId = clientHelper.createClient(today);

        GetClientsClientIdAccountsResponse accounts = clientHelper.getClientAccounts(clientId);
        assertNotNull(accounts);
    }
}
