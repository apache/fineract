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

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Stops the scheduler of the server before each test class. Registered for every test through {@code META-INF/services}
 * and {@code junit-platform.properties}.
 * <p>
 * The seeded cron jobs follow the real clock, not the business date of the test. The scheduler is active when the
 * server starts. Thus, immediately after midnight in the time zone of the tenant, a job such as "Add Accrual
 * Transactions" can add a transaction to the loan that a test examines.
 * <p>
 * A test can run a job manually while the scheduler is stopped. A test that needs a cron trigger must start the
 * scheduler with {@link SchedulerJobHelper#startSchedulerWithoutMissedJobs()}, and must stop it again with
 * {@link SchedulerJobHelper#stopSchedulerAndAwaitRunningJobs()}.
 */
public final class SchedulerStopExtension implements BeforeAllCallback {

    @Override
    public void beforeAll(ExtensionContext context) {
        SchedulerJobHelper.stopSchedulerAndAwaitRunningJobs();
    }
}
