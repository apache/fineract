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
package org.apache.fineract.integrationtests.common;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import java.time.LocalDate;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PutGlobalConfigurationsRequest;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;

/**
 * Keeps the server's business date and the tests' "today" on one stored date, so that neither side reads the wall clock
 * while a test runs.
 * <p>
 * Without it, a test works out today from its own clock and the server from the tenant's clock a moment later; around
 * midnight in the tenant's time zone the two fall on different days. {@link BusinessDatePinExtension} moves the pin to
 * the tenant's current date before each test class, and tests read it back through
 * {@link Utils#getLocalDateOfTenant()}.
 * <p>
 * Business date stays enabled for the whole run. A test that switches it off through
 * {@code FeignGlobalConfigurationHelper} puts the server back on the pinned date instead, with the business and COB
 * dates both on it, which is how the server resolves them while business date is disabled.
 */
@Slf4j
public final class BusinessDatePin {

    private static volatile LocalDate pinnedDate;

    private BusinessDatePin() {}

    /** The date tests treat as today. */
    public static LocalDate today() {
        LocalDate date = pinnedDate;
        if (date == null) {
            synchronized (BusinessDatePin.class) {
                if (pinnedDate == null) {
                    pinnedDate = LocalDate.now(Utils.getZoneIdOfTenant());
                }
                date = pinnedDate;
            }
        }
        return date;
    }

    /** Moves the pin to the tenant's current date and applies it on the server. */
    public static synchronized void repin() {
        pinnedDate = LocalDate.now(Utils.getZoneIdOfTenant());
        log.info("Pinning the business date to {}", pinnedDate);
        restore();
    }

    /** Puts the server back on the pinned date: business date enabled, business and COB dates on the pin. */
    public static synchronized void restore() {
        final LocalDate date = today();
        final FineractFeignClient client = FineractFeignClientHelper.getFineractFeignClient();
        ok(() -> client.globalConfiguration().updateConfigurationByName(GlobalConfigurationConstants.ENABLE_BUSINESS_DATE,
                new PutGlobalConfigurationsRequest().enabled(true)));
        BusinessDateHelper.updateBusinessDate(BusinessDateType.BUSINESS_DATE, date);
        BusinessDateHelper.updateBusinessDate(BusinessDateType.COB_DATE, date);
    }
}
