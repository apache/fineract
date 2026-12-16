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
package org.apache.fineract.infrastructure.jobs.service.executealldirtyjobs;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetail;
import org.apache.fineract.infrastructure.jobs.domain.ScheduledJobDetailRepository;
import org.apache.fineract.infrastructure.jobs.service.JobRegisterService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExecuteAllDirtyJobsTaskletTest {

    @Mock
    private JobRegisterService jobRegisterService;

    @Mock
    private ScheduledJobDetailRepository scheduledJobDetailsRepository;

    private final FineractProperties properties = new FineractProperties();

    @Test
    void skipsDirtyJobThatIsAlreadyRunning() throws Exception {
        properties.setNodeId("1");
        final ScheduledJobDetail runningJob = new ScheduledJobDetail();
        runningJob.setId(1L);
        runningJob.setNodeId(1);
        runningJob.setCurrentlyRunning(true);

        final ScheduledJobDetail idleJob = new ScheduledJobDetail();
        idleJob.setId(2L);
        idleJob.setNodeId(1);
        idleJob.setCurrentlyRunning(false);

        when(scheduledJobDetailsRepository.findAllMismatchedJobs(true)).thenReturn(List.of(runningJob, idleJob));

        final ExecuteAllDirtyJobsTasklet tasklet = new ExecuteAllDirtyJobsTasklet(jobRegisterService, scheduledJobDetailsRepository,
                properties);
        tasklet.execute(null, null);

        verify(jobRegisterService).executeJobWithParameters(2L, Set.of());
        verify(jobRegisterService, never()).executeJobWithParameters(1L, Set.of());
    }
}
