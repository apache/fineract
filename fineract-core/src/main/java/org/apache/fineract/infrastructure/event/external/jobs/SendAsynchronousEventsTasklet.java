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
package org.apache.fineract.infrastructure.event.external.jobs;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;
import static org.apache.fineract.infrastructure.core.diagnostics.performance.MeasuringUtil.measure;

import com.google.common.collect.Lists;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.avro.MessageV1;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractContext;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.external.config.TaskExecutorConstant;
import org.apache.fineract.infrastructure.event.external.exception.ExternalEventMarkAsSentException;
import org.apache.fineract.infrastructure.event.external.exception.ExternalEventSendException;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventMessage;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventProducer;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventSendResult;
import org.apache.fineract.infrastructure.event.external.repository.ExternalEventRepository;
import org.apache.fineract.infrastructure.event.external.repository.domain.ExternalEventStatus;
import org.apache.fineract.infrastructure.event.external.repository.domain.ExternalEventView;
import org.apache.fineract.infrastructure.event.external.service.message.MessageFactory;
import org.apache.fineract.infrastructure.event.external.service.support.ByteBufferConverter;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@RequiredArgsConstructor
@Component
public class SendAsynchronousEventsTasklet implements Tasklet {

    private static final int MAX_ERROR_MESSAGE_LENGTH = 1000;

    private final FineractProperties fineractProperties;
    private final ExternalEventRepository repository;
    private final ExternalEventProducer eventProducer;
    private final MessageFactory messageFactory;
    private final ByteBufferConverter byteBufferConverter;
    private final ConfigurationDomainService configurationDomainService;
    private final TransactionTemplate transactionTemplate;
    @Qualifier(TaskExecutorConstant.EVENT_MARKS_AS_SENT_EXECUTOR_BEAN_NAME)
    private final ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        if (isDownstreamChannelEnabled()) {
            List<ExternalEventView> events = getQueuedEventsBatch();
            log.debug("Queued events size: {}", events.size());
            sendEvents(events);
        }
        return RepeatStatus.FINISHED;
    }

    protected boolean isDownstreamChannelEnabled() {
        return fineractProperties.getEvents().getExternal().getProducer().getJms().isEnabled()
                || fineractProperties.getEvents().getExternal().getProducer().getKafka().isEnabled();
    }

    private List<ExternalEventView> getQueuedEventsBatch() {
        int readBatchSize = getBatchSize();
        Pageable batchSize = PageRequest.ofSize(readBatchSize);
        return measure(() -> repository.findByStatusOrderByBusinessDateAscIdAsc(ExternalEventStatus.TO_BE_SENT, batchSize),
                (events, timeTaken) -> log.debug("Loaded {} events in {}ms", events.size(), timeTaken.toMillis()));
    }

    private void sendEvents(List<ExternalEventView> queuedEvents) {
        Map<Long, ExternalEventSendResult> results = new HashMap<>();
        Map<Long, List<ExternalEventMessage>> partitions = generatePartitions(queuedEvents, results);
        results.putAll(eventProducer.sendEvents(partitions));

        List<Long> sentEventIds = new ArrayList<>();
        Map<Long, String> failedEvents = new LinkedHashMap<>();
        Set<Long> aggregatesToRetry = new HashSet<>();
        int retryCount = 0;
        Throwable retryCause = null;
        for (ExternalEventView event : queuedEvents) {
            ExternalEventSendResult result = results.getOrDefault(event.getId(), ExternalEventSendResult.retry(null));
            switch (result.status()) {
                case SENT -> {
                    // Sent again after the earlier event of the same aggregate, so that the last deliveries are in
                    // order
                    if (!aggregatesToRetry.contains(getPartitionKey(event))) {
                        sentEventIds.add(event.getId());
                    }
                }
                case REJECTED -> {
                    log.error("External event cannot be sent and is marked as failed, id: [{}], type: [{}], aggregate root id: [{}]",
                            event.getId(), event.getType(), event.getAggregateRootId(), result.error());
                    failedEvents.put(event.getId(),
                            StringUtils.left(ExceptionUtils.getRootCauseMessage(result.error()), MAX_ERROR_MESSAGE_LENGTH));
                }
                case RETRY -> {
                    aggregatesToRetry.add(getPartitionKey(event));
                    retryCount++;
                    if (retryCause == null) {
                        retryCause = result.error();
                    }
                }
            }
        }
        updateEventStatuses(sentEventIds, failedEvents);
        if (retryCount > 0) {
            throw new ExternalEventSendException("Could not send " + retryCount + " external events, they will be sent again", retryCause);
        }
    }

    private void updateEventStatuses(final List<Long> sentEventIds, final Map<Long, String> failedEvents) {
        OffsetDateTime sentAt = DateUtils.getAuditOffsetDateTime();

        // Partitioning dataset to avoid exception: PreparedStatement can have at most 65,535 parameters
        final int partitionSize = fineractProperties.getEvents().getExternal().getPartitionSize();
        List<Future<?>> tasks = new ArrayList<>();
        Lists.partition(sentEventIds, partitionSize).forEach(partitionedEventIds -> tasks.add(submitInTransaction(() -> {
            measure(() -> {
                repository.markEventsSent(partitionedEventIds, sentAt);
            }, timeTaken -> {
                log.debug("Took {}ms to update {} events", timeTaken.toMillis(), partitionedEventIds.size());
            });
        })));
        if (!failedEvents.isEmpty()) {
            tasks.add(submitInTransaction(() -> failedEvents.forEach(repository::markEventFailed)));
        }
        waitForStatusUpdates(tasks);
    }

    /**
     * Runs the update on another thread, outside of the transaction of the step. The update has to be kept even if the
     * step fails afterwards because of the events that have to be sent again.
     */
    private Future<?> submitInTransaction(final Runnable update) {
        final FineractContext context = ThreadLocalContextUtil.getContext();
        return threadPoolTaskExecutor.submit(() -> {
            try {
                ThreadLocalContextUtil.init(context);
                transactionTemplate.execute((status) -> {
                    update.run();
                    return null;
                });
            } finally {
                ThreadLocalContextUtil.reset();
            }
        });
    }

    private void waitForStatusUpdates(final List<Future<?>> tasks) {
        ExternalEventMarkAsSentException first = null;
        for (Future<?> task : tasks) {
            try {
                task.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                tasks.forEach(f -> f.cancel(true));
                throw new ExternalEventMarkAsSentException("Interrupted while updating the status of events", e);
            } catch (ExecutionException e) {
                if (first == null) {
                    first = new ExternalEventMarkAsSentException("Exception while updating the status of events", e);
                } else {
                    first.addSuppressed(e);
                }
            }
        }
        if (first != null) {
            throw first;
        }
    }

    private Map<Long, List<ExternalEventMessage>> generatePartitions(List<ExternalEventView> queuedEvents,
            Map<Long, ExternalEventSendResult> results) {
        Map<Long, List<ExternalEventView>> initialPartitions = queuedEvents.stream().collect(groupingBy(this::getPartitionKey));
        return measure(
                () -> initialPartitions.entrySet().stream().collect(toMap(Map.Entry::getKey, e -> createMessages(e.getValue(), results))),
                timeTaken -> {
                    log.debug("Took {}ms to create message partitions", timeTaken.toMillis());
                });
    }

    private Long getPartitionKey(ExternalEventView event) {
        return event.getAggregateRootId() == null ? Long.valueOf(-1L) : event.getAggregateRootId();
    }

    private List<ExternalEventMessage> createMessages(List<ExternalEventView> events, Map<Long, ExternalEventSendResult> results) {
        List<ExternalEventMessage> messages = new ArrayList<>();
        for (ExternalEventView event : events) {
            // Not part of the try block: this can read from the database, and such an error does not mean a bad event
            MessageV1 message = messageFactory.createMessage(event);
            try {
                messages.add(new ExternalEventMessage(event.getId(), byteBufferConverter.convert(message.toByteBuffer())));
                log.trace("Created message to send with id: [{}], type: [{}], idempotency key: [{}]", message.getId(), message.getType(),
                        message.getIdempotencyKey());
            } catch (IOException | RuntimeException e) {
                results.put(event.getId(), ExternalEventSendResult.rejected(e));
            }
        }
        return messages;
    }

    private int getBatchSize() {
        Long externalEventBatchSize = configurationDomainService.retrieveExternalEventBatchSize();
        return externalEventBatchSize.intValue();
    }

}
