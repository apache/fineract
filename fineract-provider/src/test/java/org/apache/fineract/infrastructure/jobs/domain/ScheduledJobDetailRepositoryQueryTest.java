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
package org.apache.fineract.infrastructure.jobs.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

class ScheduledJobDetailRepositoryQueryTest {

    @Test
    void findAllJobsReturnsTheHighestPriorityFirstThenById() throws Exception {
        final Query query = ScheduledJobDetailRepository.class.getMethod("findAllJobs", Integer.class).getAnnotation(Query.class);

        assertThat(query.value()).as("jobs are registered in this order, which decides what a single-thread group runs first")
                .endsWith("order by jobDetail.taskPriority desc, jobDetail.id");
    }

    @Test
    void misfireUpdatesNeverWriteCurrentlyRunning() throws Exception {
        final Query misfireQuery = ScheduledJobDetailRepository.class
                .getMethod("updateMisfireState", Long.class, Instant.class, boolean.class, boolean.class).getAnnotation(Query.class);
        final Query replayQuery = ScheduledJobDetailRepository.class
                .getMethod("updateReplayMissedRunsState", Long.class, Instant.class, String.class, boolean.class)
                .getAnnotation(Query.class);

        assertThat(misfireQuery.value()).as("resuming the scheduler must not write back a stale currently_running")
                .doesNotContain("currentlyRunning");
        assertThat(replayQuery.value()).as("resuming the scheduler must not write back a stale currently_running")
                .doesNotContain("currentlyRunning");
    }
}
