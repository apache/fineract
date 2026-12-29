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
package org.apache.fineract.infrastructure.event.external.producer.kafka;

import static org.apache.fineract.infrastructure.core.diagnostics.performance.MeasuringUtil.measure;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.event.external.exception.AcknowledgementTimeoutException;
import org.apache.fineract.infrastructure.event.external.exception.ExternalEventSendException;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventMessage;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventProducer;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventSendResult;
import org.apache.kafka.common.InvalidRecordException;
import org.apache.kafka.common.errors.RecordTooLargeException;
import org.apache.kafka.common.errors.SerializationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@ConditionalOnProperty(value = "fineract.events.external.producer.kafka.enabled", havingValue = "true")
@AllArgsConstructor
public class KafkaExternalEventProducer implements ExternalEventProducer {

    @Autowired
    private KafkaTemplate<Long, byte[]> externalEventsKafkaTemplate;

    @Autowired
    private FineractProperties fineractProperties;

    @Override
    public Map<Long, ExternalEventSendResult> sendEvents(Map<Long, List<ExternalEventMessage>> partitions)
            throws AcknowledgementTimeoutException {
        Map<Long, ExternalEventSendResult> results = new HashMap<>();
        measure(() -> {
            Map<Long, CompletableFuture<SendResult<Long, byte[]>>> pendingResults = send(partitions, results);
            waitForAcknowledgements(pendingResults.values());
            pendingResults.forEach((eventId, pendingResult) -> results.put(eventId, toResult(pendingResult)));
        }, timeTaken -> {
            if (log.isDebugEnabled()) {
                int eventCount = partitions.values().stream().map(Collection::size).reduce(0, Integer::sum);
                int msgPerSec = (int) (((double) eventCount / timeTaken.toMillis()) * 1000);
                log.debug("Sent messages with {} msg/s", msgPerSec);
            }
        });
        return results;
    }

    private Map<Long, CompletableFuture<SendResult<Long, byte[]>>> send(Map<Long, List<ExternalEventMessage>> partitions,
            Map<Long, ExternalEventSendResult> results) {
        String topicName = getKafkaProperties().getTopic().getName();
        Map<Long, CompletableFuture<SendResult<Long, byte[]>>> pendingResults = new HashMap<>();
        for (Map.Entry<Long, List<ExternalEventMessage>> entry : partitions.entrySet()) {
            for (ExternalEventMessage message : entry.getValue()) {
                try {
                    pendingResults.put(message.getEventId(),
                            externalEventsKafkaTemplate.send(topicName, entry.getKey(), message.getPayload()));
                } catch (RuntimeException e) {
                    ExternalEventSendResult result = toFailedResult(e);
                    results.put(message.getEventId(), result);
                    if (result.status() == ExternalEventSendResult.Status.RETRY) {
                        // During an outage every further send could block for max.block.ms. The events left out have no
                        // result, so they are sent again
                        return pendingResults;
                    }
                }
            }
        }
        return pendingResults;
    }

    private void waitForAcknowledgements(Collection<CompletableFuture<SendResult<Long, byte[]>>> pendingResults) {
        try {
            CompletableFuture.allOf(pendingResults.toArray(new CompletableFuture[0])).get(getKafkaProperties().getTimeoutInSeconds(),
                    TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExternalEventSendException("Interrupted while waiting for the acknowledgement of the events", e);
        } catch (ExecutionException | TimeoutException e) {
            log.debug("Not all events were acknowledged, the result of each event is evaluated separately", e);
        }
    }

    private ExternalEventSendResult toResult(CompletableFuture<SendResult<Long, byte[]>> pendingResult) {
        return pendingResult.handle((ack, error) -> error == null ? ExternalEventSendResult.sent() : toFailedResult(error))
                .getNow(ExternalEventSendResult.retry(new TimeoutException("The event was not acknowledged in time")));
    }

    /**
     * Only errors caused by the record itself are a rejection. RetriableException is not usable for this decision, as
     * for example authentication and authorization errors are not retriable either, but they affect every record.
     */
    private ExternalEventSendResult toFailedResult(Throwable error) {
        boolean rejected = ExceptionUtils.getThrowableList(error).stream().anyMatch(
                e -> e instanceof RecordTooLargeException || e instanceof SerializationException || e instanceof InvalidRecordException);
        return rejected ? ExternalEventSendResult.rejected(error) : ExternalEventSendResult.retry(error);
    }

    private FineractProperties.FineractExternalEventsProducerKafkaProperties getKafkaProperties() {
        return fineractProperties.getEvents().getExternal().getProducer().getKafka();
    }
}
