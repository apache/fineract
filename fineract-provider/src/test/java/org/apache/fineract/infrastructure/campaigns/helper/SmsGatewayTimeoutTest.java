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
package org.apache.fineract.infrastructure.campaigns.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.campaigns.jobs.getdeliveryreportsfromsmsgateway.GetDeliveryReportsFromSmsGatewayTasklet;
import org.apache.fineract.infrastructure.campaigns.jobs.sendmessagetosmsgateway.SendMessageToSmsGatewayTasklet;
import org.apache.fineract.infrastructure.campaigns.sms.domain.SmsCampaign;
import org.apache.fineract.infrastructure.campaigns.sms.service.SmsCampaignDropdownReadPlatformServiceImpl;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.gcm.service.NotificationSenderService;
import org.apache.fineract.infrastructure.sms.domain.SmsMessage;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageRepository;
import org.apache.fineract.infrastructure.sms.scheduler.SmsMessageScheduledJobServiceImpl;
import org.apache.fineract.infrastructure.sms.service.SmsReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpEntity;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.ResourceAccessException;

/**
 * Every SMS gateway client has to give up on a gateway that accepts the connection and never replies.
 */
@ExtendWith(MockitoExtension.class)
class SmsGatewayTimeoutTest {

    @Mock
    private SmsConfigUtils smsConfigUtils;
    @Mock
    private SmsMessageRepository smsMessageRepository;
    @Mock
    private SmsReadPlatformService smsReadPlatformService;
    @Mock
    private NotificationSenderService notificationSenderService;
    @Mock
    private ThreadPoolTaskExecutor taskExecutor;

    private final List<Socket> accepted = Collections.synchronizedList(new ArrayList<>());
    private ServerSocket gateway;

    @BeforeEach
    void setUp() throws IOException {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 2, 2))));

        // Accept connections and never write a response.
        gateway = new ServerSocket(0);
        Thread acceptor = new Thread(() -> {
            try {
                while (!gateway.isClosed()) {
                    accepted.add(gateway.accept());
                }
            } catch (IOException e) {
                // gateway closed at end of test
            }
        });
        acceptor.setDaemon(true);
        acceptor.start();

        URI uri = URI.create("http://localhost:" + gateway.getLocalPort() + "/sms");
        when(smsConfigUtils.getMessageGateWayRequestURI(anyString(), nullable(String.class)))
                .thenReturn(Map.of("uri", uri, "entity", new HttpEntity<>("[]")));
    }

    @AfterEach
    void tearDown() throws IOException {
        gateway.close();
        ThreadLocalContextUtil.reset();
    }

    @Test
    void deliveryReportJobGivesUp() throws Exception {
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(any(), any())).thenReturn(new Page<>(List.of(1L), 1));
        GetDeliveryReportsFromSmsGatewayTasklet tasklet = new GetDeliveryReportsFromSmsGatewayTasklet(smsReadPlatformService,
                smsConfigUtils, smsMessageRepository);

        assertGatewayCallEnds(() -> tasklet.execute(null, null));
    }

    @Test
    void sendMessageJobGivesUp() throws Exception {
        SmsCampaign campaign = mock(SmsCampaign.class);
        SmsMessage pending = mock(SmsMessage.class);
        when(pending.getSmsCampaign()).thenReturn(campaign);
        when(smsMessageRepository.findByStatusType(anyInt(), any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(pending)));
        new SendMessageToSmsGatewayTasklet(smsMessageRepository, notificationSenderService, smsConfigUtils, taskExecutor).execute(null,
                null);
        Runnable sendTask = submittedTask();

        assertGatewayCallEnds(() -> assertThrows(ResourceAccessException.class, sendTask::run));
    }

    @Test
    void triggeredMessageGivesUp() throws Exception {
        new SmsMessageScheduledJobServiceImpl(smsMessageRepository, smsConfigUtils, notificationSenderService, taskExecutor)
                .sendTriggeredMessage(List.of(mock(SmsMessage.class)), 1L);
        Runnable sendTask = submittedTask();

        assertGatewayCallEnds(() -> assertThrows(ResourceAccessException.class, sendTask::run));
    }

    @Test
    void providerListReportsProviderNotAvailable() throws Exception {
        SmsCampaignDropdownReadPlatformServiceImpl service = new SmsCampaignDropdownReadPlatformServiceImpl(smsConfigUtils);

        assertGatewayCallEnds(() -> assertThrows(PlatformDataIntegrityException.class, service::retrieveSmsProviders));
    }

    private Runnable submittedTask() {
        ArgumentCaptor<Runnable> submitted = ArgumentCaptor.forClass(Runnable.class);
        verify(taskExecutor).execute(submitted.capture());
        return submitted.getValue();
    }

    private void assertGatewayCallEnds(Executable call) throws IOException {
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(60), call);
        } finally {
            // Closing the connections releases a call that is still blocked.
            for (Socket socket : accepted) {
                socket.close();
            }
            // Checked even after a timeout, so "no connection reached the gateway" is reported as such.
            assertEquals(1, accepted.size(), "gateway socket must receive exactly one connection");
        }
    }
}
