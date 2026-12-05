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
package org.apache.fineract.infrastructure.campaigns.jobs.sendmessagetosmsgateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.campaigns.helper.SmsConfigUtils;
import org.apache.fineract.infrastructure.campaigns.sms.domain.SmsCampaign;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.gcm.service.NotificationSenderService;
import org.apache.fineract.infrastructure.sms.domain.SmsMessage;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * The gateway call runs on the application-wide default thread pool, which other jobs share, so the task has to carry
 * the whole context across and clear it again when it is done.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SendMessageToSmsGatewayTaskletTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 2, 2);

    @Mock
    private SmsMessageRepository smsMessageRepository;
    @Mock
    private NotificationSenderService notificationSenderService;
    @Mock
    private SmsConfigUtils smsConfigUtils;
    @Mock
    private ThreadPoolTaskExecutor taskExecutor;

    private SendMessageToSmsGatewayTasklet tasklet;
    private FineractPlatformTenant tenant;

    @BeforeEach
    void setUp() {
        tasklet = new SendMessageToSmsGatewayTasklet(smsMessageRepository, notificationSenderService, smsConfigUtils, taskExecutor);
        tenant = new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null);
        ThreadLocalContextUtil.setTenant(tenant);
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));

        final SmsCampaign campaign = mock(SmsCampaign.class);
        when(campaign.getProviderId()).thenReturn(1L);
        final SmsMessage pending = mock(SmsMessage.class);
        when(pending.isNotification()).thenReturn(false);
        when(pending.getId()).thenReturn(7L);
        when(pending.getMobileNo()).thenReturn("+10000000000");
        when(pending.getMessage()).thenReturn("hello");
        when(pending.getSmsCampaign()).thenReturn(campaign);
        when(smsMessageRepository.findByStatusType(anyInt(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(pending), PageRequest.of(0, 200), 1));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    /**
     * The whole context has to reach the pool thread, not only the tenant: the gateway call reads the tenant for the
     * request header, and anything it touches may read the business date.
     */
    @Test
    void theGatewayTaskRunsWithTheSubmittingContext() throws Exception {
        final AtomicReference<FineractPlatformTenant> tenantSeen = new AtomicReference<>();
        final AtomicReference<HashMap<BusinessDateType, LocalDate>> datesSeen = new AtomicReference<>();
        when(smsConfigUtils.getMessageGateWayRequestURI(anyString(), anyString())).thenAnswer(invocation -> {
            tenantSeen.set(ThreadLocalContextUtil.getTenant());
            datesSeen.set(ThreadLocalContextUtil.getBusinessDates());
            throw new IllegalStateException("gateway unreachable");
        });

        runSubmittedTaskOnACleanThread();

        assertThat(tenantSeen.get()).isSameAs(tenant);
        assertThat(datesSeen.get()).containsEntry(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE);
    }

    /**
     * And it has to be cleared again, including when the gateway call fails, or the next task to use the thread
     * inherits this tenant.
     */
    @Test
    void theGatewayTaskLeavesNoContextOnTheThread() throws Exception {
        when(smsConfigUtils.getMessageGateWayRequestURI(anyString(), anyString()))
                .thenThrow(new IllegalStateException("gateway unreachable"));

        runSubmittedTaskOnACleanThread();

        assertThat(ThreadLocalContextUtil.getTenant()).isNull();
        assertThatThrownBy(ThreadLocalContextUtil::getBusinessDates).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Runs the step, takes the task it handed to the executor and runs it on a thread holding no context, which is what
     * a pool thread looks like before the task starts.
     */
    private void runSubmittedTaskOnACleanThread() throws Exception {
        tasklet.execute(null, null);

        final ArgumentCaptor<Runnable> submitted = ArgumentCaptor.forClass(Runnable.class);
        verify(taskExecutor).execute(submitted.capture());

        ThreadLocalContextUtil.reset();
        assertThatThrownBy(() -> submitted.getValue().run()).isInstanceOf(IllegalStateException.class).hasMessage("gateway unreachable");
    }
}
