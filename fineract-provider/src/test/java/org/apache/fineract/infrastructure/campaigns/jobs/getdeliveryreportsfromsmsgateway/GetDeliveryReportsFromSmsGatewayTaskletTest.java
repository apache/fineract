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
package org.apache.fineract.infrastructure.campaigns.jobs.getdeliveryreportsfromsmsgateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.LongStream;
import org.apache.fineract.infrastructure.campaigns.helper.SmsConfigUtils;
import org.apache.fineract.infrastructure.sms.domain.SmsMessage;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageRepository;
import org.apache.fineract.infrastructure.sms.domain.SmsMessageStatusType;
import org.apache.fineract.infrastructure.sms.service.SmsReadPlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class GetDeliveryReportsFromSmsGatewayTaskletTest {

    private final SmsReadPlatformService smsReadPlatformService = mock(SmsReadPlatformService.class);
    private final SmsConfigUtils smsConfigUtils = mock(SmsConfigUtils.class);
    private final SmsMessageRepository smsMessageRepository = mock(SmsMessageRepository.class);
    private final AtomicReference<String> responseBody = new AtomicReference<>("[]");
    private final AtomicReference<Integer> responseStatus = new AtomicReference<>(200);
    private HttpServer server;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/sms/report", exchange -> {
            final byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        final URI uri = URI.create("http://localhost:" + server.getAddress().getPort() + "/sms/report");
        final HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        when(smsConfigUtils.getMessageGateWayRequestURI(eq("sms/report"), anyString()))
                .thenReturn(Map.of("uri", uri, "entity", new HttpEntity<>("[]", headers)));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void paginatesWithKeysetCursorAndTerminatesEvenWhenStatusesStayPending() throws Exception {
        final List<Long> firstPageIds = LongStream.rangeClosed(1L, 200L).boxed().toList();
        final List<Long> secondPageIds = List.of(201L);
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(200, null)).thenReturn(firstPageIds);
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(200, 200L)).thenReturn(secondPageIds);
        responseBody.set("[]");

        final GetDeliveryReportsFromSmsGatewayTasklet tasklet = new GetDeliveryReportsFromSmsGatewayTasklet(smsReadPlatformService,
                smsConfigUtils, smsMessageRepository);
        final RepeatStatus status = tasklet.execute(null, null);

        assertEquals(RepeatStatus.FINISHED, status);
        verify(smsReadPlatformService, times(1)).retrieveAllWaitingForDeliveryReport(200, null);
        verify(smsReadPlatformService, times(1)).retrieveAllWaitingForDeliveryReport(200, 200L);
        verify(smsConfigUtils, times(2)).getMessageGateWayRequestURI(eq("sms/report"), anyString());
    }

    @Test
    void skipsUnknownSmsIdAndContinuesProcessingValidReports() throws Exception {
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(200, null)).thenReturn(List.of(999L, 42L));
        responseBody.set(
                "[{\"id\":999,\"externalId\":\"ext-999\",\"deliveryStatus\":300,\"hasError\":false},{\"id\":42,\"externalId\":\"ext-42\",\"deliveryStatus\":300,\"hasError\":false}]");

        final SmsMessage existing = mock(SmsMessage.class);
        when(existing.getId()).thenReturn(42L);
        when(existing.getStatusType()).thenReturn(SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue());
        when(smsMessageRepository.findById(999L)).thenReturn(Optional.empty());
        when(smsMessageRepository.findById(42L)).thenReturn(Optional.of(existing));

        final GetDeliveryReportsFromSmsGatewayTasklet tasklet = new GetDeliveryReportsFromSmsGatewayTasklet(smsReadPlatformService,
                smsConfigUtils, smsMessageRepository);
        final RepeatStatus status = tasklet.execute(null, null);

        assertEquals(RepeatStatus.FINISHED, status);
        verify(existing).setStatusType(SmsMessageStatusType.DELIVERED.getValue());
        verify(existing).setExternalId("ext-42");
        verify(smsMessageRepository).save(existing);
    }

    @Test
    void stopsLoopWhenGatewayCallFailsOnFullPage() throws Exception {
        final List<Long> fullPageIds = LongStream.rangeClosed(1L, 200L).boxed().toList();
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(200, null)).thenReturn(fullPageIds);
        responseStatus.set(500);
        responseBody.set("error");

        final GetDeliveryReportsFromSmsGatewayTasklet tasklet = new GetDeliveryReportsFromSmsGatewayTasklet(smsReadPlatformService,
                smsConfigUtils, smsMessageRepository);
        final RepeatStatus status = tasklet.execute(null, null);

        assertEquals(RepeatStatus.FINISHED, status);
        verify(smsReadPlatformService, times(1)).retrieveAllWaitingForDeliveryReport(200, null);
        verify(smsReadPlatformService, never()).retrieveAllWaitingForDeliveryReport(200, 200L);
    }

    @Test
    void continuesProcessingRemainingReportsAndPagesWhenSingleReportIsMalformed() throws Exception {
        final List<Long> firstPageIds = LongStream.rangeClosed(1L, 200L).boxed().toList();
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(200, null)).thenReturn(firstPageIds);
        when(smsReadPlatformService.retrieveAllWaitingForDeliveryReport(200, 200L)).thenReturn(List.of());
        responseBody
                .set("[{\"id\":1,\"externalId\":\"ext-1\"},{\"id\":2,\"externalId\":\"ext-2\",\"deliveryStatus\":300,\"hasError\":false}]");

        final SmsMessage validMessage = mock(SmsMessage.class);
        when(validMessage.getId()).thenReturn(2L);
        when(validMessage.getStatusType()).thenReturn(SmsMessageStatusType.WAITING_FOR_DELIVERY_REPORT.getValue());
        when(smsMessageRepository.findById(2L)).thenReturn(Optional.of(validMessage));

        final GetDeliveryReportsFromSmsGatewayTasklet tasklet = new GetDeliveryReportsFromSmsGatewayTasklet(smsReadPlatformService,
                smsConfigUtils, smsMessageRepository);
        final RepeatStatus status = tasklet.execute(null, null);

        assertEquals(RepeatStatus.FINISHED, status);
        verify(validMessage).setStatusType(SmsMessageStatusType.DELIVERED.getValue());
        verify(validMessage).setExternalId("ext-2");
        verify(smsMessageRepository).save(validMessage);
        verify(smsReadPlatformService, times(1)).retrieveAllWaitingForDeliveryReport(200, null);
        verify(smsReadPlatformService, times(1)).retrieveAllWaitingForDeliveryReport(200, 200L);
    }
}
