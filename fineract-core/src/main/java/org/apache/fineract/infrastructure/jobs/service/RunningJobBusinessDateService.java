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
package org.apache.fineract.infrastructure.jobs.service;

import java.time.LocalDate;

public interface RunningJobBusinessDateService {

    /**
     * Returns the business date of the running execution of {@code jobName} whose custom parameter
     * {@code parameterKeyName} has {@code parameterValue}, or {@code null} when no such execution is running.
     */
    LocalDate getBusinessDateOfRunningJobByExecutionParameter(String jobName, String jobCustomParamKeyName, String parameterKeyName,
            String parameterValue, String dateParameterName);

    /**
     * Whether a run of {@code jobName} has a live step: one that is active and was updated within the stuck partition
     * timeout. A working step is updated on every chunk commit, so a step left active by a killed instance stops
     * counting once the timeout has passed.
     */
    boolean hasLiveStep(String jobName);
}
