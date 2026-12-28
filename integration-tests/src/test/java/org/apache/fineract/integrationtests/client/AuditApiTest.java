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
package org.apache.fineract.integrationtests.client;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.fineract.client.feign.services.AuditsApi.RetrieveAuditEntriesQueryParams;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.junit.jupiter.api.Test;

/**
 * Tests for the audits API.
 */
public class AuditApiTest extends FeignIntegrationTest {

    @Test
    void retrieveAuditEntriesWithInvalidDateFormatReturnsValidationError() {
        // FINERACT-1243: lowercase mm denotes minutes, leaving the date without a month.
        RetrieveAuditEntriesQueryParams filters = new RetrieveAuditEntriesQueryParams().makerDateTimeFrom("2020-10-25")
                .dateFormat("yyyy-mm-dd").locale("en").paged(true);

        CallFailedRuntimeException error = fail(() -> fineractClient().audits().retrieveAuditEntries(filters));

        assertEquals(400, error.getStatus(), error::getResponseBody);
        assertThat(error.getResponseBody()).contains("validation.msg.invalid.date.pattern");
    }

    @Test
    public void retrieveAuditEntryReturns404WhenNotExisting() {
        CallFailedRuntimeException e = fail(() -> fineractClient().audits().retrieveAuditEntry(999999L));

        assertEquals(404, e.getStatus());
        assertTrue(e.getMessage().contains("error.msg.command.id.invalid"));
    }
}
