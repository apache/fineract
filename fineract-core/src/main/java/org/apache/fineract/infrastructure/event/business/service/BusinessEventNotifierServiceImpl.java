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
package org.apache.fineract.infrastructure.event.business.service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractContext;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.BulkBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.BusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.DependentExternalEvent;
import org.apache.fineract.infrastructure.event.business.domain.NoExternalEvent;
import org.apache.fineract.infrastructure.event.external.service.ExternalEventService;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionExecution;
import org.springframework.transaction.TransactionExecutionListener;

@Service
@SuppressWarnings({ "unchecked", "rawtypes" })
@RequiredArgsConstructor
@Slf4j
public class BusinessEventNotifierServiceImpl implements BusinessEventNotifierService, InitializingBean, TransactionExecutionListener {

    private final Map<Class, List<BusinessEventListener>> preListeners = new HashMap<>();
    private final Map<Class, List<BusinessEventListener>> postListeners = new HashMap<>();

    private final ThreadLocal<Integer> eventRecordingDepth = ThreadLocal.withInitial(() -> 0);
    private final ThreadLocal<List<BusinessEvent<?>>> recordedEvents = ThreadLocal.withInitial(ArrayList::new);

    private final ExternalEventService externalEventService;
    private final FineractProperties fineractProperties;
    private final ThreadLocal<Deque<List<BusinessEventWithContext>>> transactionBusinessEvents = ThreadLocal.withInitial(ArrayDeque::new);
    private final TransactionHelper transactionHelper;
    private final ExternalBusinessEventConfigurationService externalBusinessEventConfigurationService;

    @Override
    public void afterPropertiesSet() throws Exception {
        if (isExternalEventPostingEnabled()) {
            log.info("External event posting is enabled");
        } else {
            log.info("External event posting is disabled");
        }
    }

    @Override
    public void notifyPreBusinessEvent(BusinessEvent<?> businessEvent) {
        throwExceptionIfBulkEvent(businessEvent);
        List<BusinessEventListener> businessEventListeners = findSuitableListeners(preListeners, businessEvent.getClass());
        for (BusinessEventListener eventListener : businessEventListeners) {
            eventListener.onBusinessEvent(businessEvent);
        }
    }

    @Override
    public <T extends BusinessEvent<?>> void addPreBusinessEventListener(Class<T> eventType, BusinessEventListener<T> listener) {
        List<BusinessEventListener> businessEventListeners = preListeners.get(eventType);
        if (businessEventListeners == null) {
            businessEventListeners = new ArrayList<>();
            preListeners.put(eventType, businessEventListeners);
        }
        businessEventListeners.add(listener);
    }

    @Override
    public void notifyPostBusinessEvent(BusinessEvent<?> businessEvent) {
        throwExceptionIfBulkEvent(businessEvent);
        List<BusinessEventListener> businessEventListeners = findSuitableListeners(postListeners, businessEvent.getClass());
        for (BusinessEventListener eventListener : businessEventListeners) {
            eventListener.onBusinessEvent(businessEvent);
        }
        // we only want to create external events for operations that were successful, hence the post listener
        if (isExternalEventPostingEnabled(businessEvent)) {
            if (isExternalEventRecordingEnabled()) {
                recordedEvents.get().add(businessEvent);
            } else {
                if (transactionHelper.hasTransaction()) {
                    storeTransactionalBusinessEvent(businessEvent);
                } else {
                    externalEventService.postEvent(businessEvent);
                }
            }
        }
    }

    @Override
    public boolean isExternalEventPostingEnabled(final BusinessEvent<?> businessEvent) {
        return !(businessEvent instanceof NoExternalEvent) && isExternalEventPostingEnabled()
                && externalBusinessEventConfigurationService.isExternalEventConfiguredForPosting(businessEvent)
                && isGoverningExternalEventTypeEnabled(businessEvent);
    }

    /**
     * A {@link DependentExternalEvent} is also held back while the event type governing it is disabled, so switching
     * off one transaction type's event silences the adjustments of that transaction type too.
     */
    private boolean isGoverningExternalEventTypeEnabled(final BusinessEvent<?> businessEvent) {
        if (!(businessEvent instanceof DependentExternalEvent dependentEvent)) {
            return true;
        }
        return dependentEvent.getGoverningExternalEventType()
                .map(externalBusinessEventConfigurationService::isExternalEventTypeConfiguredForPosting).orElse(true);
    }

    @Override
    public boolean isExternalEventPostingEnabled(final String eventType) {
        return isExternalEventPostingEnabled()
                && externalBusinessEventConfigurationService.isExternalEventTypeConfiguredForPosting(eventType);
    }

    private List<BusinessEventListener> findSuitableListeners(Map<Class, List<BusinessEventListener>> listeners, Class<?> eventClazz) {
        List<BusinessEventListener> result = new ArrayList<>();
        for (Map.Entry<Class, List<BusinessEventListener>> entry : listeners.entrySet()) {
            Class<?> registeredClazz = entry.getKey();
            if (registeredClazz.isAssignableFrom(eventClazz)) {
                result.addAll(entry.getValue());
            }
        }
        return result;
    }

    @Override
    public <T extends BusinessEvent<?>> void addPostBusinessEventListener(Class<T> eventType, BusinessEventListener<T> listener) {
        List<BusinessEventListener> businessEventListeners = postListeners.get(eventType);
        if (businessEventListeners == null) {
            businessEventListeners = new ArrayList<>();
            postListeners.put(eventType, businessEventListeners);
        }
        businessEventListeners.add(listener);
    }

    private boolean isExternalEventRecordingEnabled() {
        return eventRecordingDepth.get() > 0;
    }

    private boolean isExternalEventPostingEnabled() {
        return fineractProperties.getEvents().getExternal().isEnabled();
    }

    private void throwExceptionIfBulkEvent(BusinessEvent<?> businessEvent) {
        if (businessEvent instanceof BulkBusinessEvent) {
            throw new IllegalArgumentException("BulkBusinessEvent cannot be raised directly");
        }
    }

    @Override
    public void withExternalEventRecording(final Runnable action) {
        withExternalEventRecording(() -> {
            action.run();
            return null;
        });
    }

    @Override
    public <T> T withExternalEventRecording(final Supplier<T> action) {
        int recordedBeforeThisWindow = recordedEvents.get().size();
        startExternalEventRecording();
        boolean completed = false;
        try {
            T result = action.get();
            completed = true;
            return result;
        } finally {
            if (completed) {
                stopExternalEventRecording();
            } else {
                abandonExternalEventRecording(recordedBeforeThisWindow);
            }
        }
    }

    private void startExternalEventRecording() {
        eventRecordingDepth.set(eventRecordingDepth.get() + 1);
    }

    /**
     * Closes one recording window. Only the outermost one posts: a nested window leaves its events in the buffer for
     * the window enclosing it, so the whole nest reaches the consumer as one bulk event.
     */
    private void stopExternalEventRecording() {
        int remainingDepth = eventRecordingDepth.get() - 1;
        eventRecordingDepth.set(remainingDepth);
        if (remainingDepth > 0) {
            log.debug("Keeping {} recorded events for the enclosing recording window", recordedEvents.get().size());
            return;
        }
        eventRecordingDepth.remove();
        try {
            List<BusinessEvent<?>> recordedBusinessEvents = recordedEvents.get();
            if (isExternalEventPostingEnabled()) {
                if (recordedBusinessEvents.isEmpty()) {
                    log.debug("Not posting a BulkBusinessEvent since there were no events recorded");
                } else {
                    if (recordedBusinessEvents.size() == 1) {
                        log.debug("Posting a singular event instead of a BulkBusinessEvent since there was only a single event recorded");
                        externalEventService.postEvent(recordedBusinessEvents.get(0));
                    } else {
                        log.debug("Posting the BulkBusinessEvent for the recorded {} events", recordedBusinessEvents.size());
                        externalEventService.postEvent(new BulkBusinessEvent(recordedBusinessEvents));
                    }
                }
            }
        } finally {
            recordedEvents.remove();
        }
    }

    /**
     * Abandons one recording window whose action did not finish, without posting anything for it. This is the mirror
     * image of {@link #stopExternalEventRecording()} and unwinds exactly one level, so an enclosing window is left
     * intact: whether the exception actually propagates past it is the caller's business, not something this class can
     * know. Only the events this window recorded are discarded - the enclosing window keeps its own.
     */
    private void abandonExternalEventRecording(final int recordedBeforeThisWindow) {
        int remainingDepth = eventRecordingDepth.get() - 1;
        if (remainingDepth > 0) {
            eventRecordingDepth.set(remainingDepth);
            List<BusinessEvent<?>> recordedBusinessEvents = recordedEvents.get();
            recordedBusinessEvents.subList(recordedBeforeThisWindow, recordedBusinessEvents.size()).clear();
            log.debug("Abandoned a nested recording window, leaving {} recorded events for the enclosing one",
                    recordedBusinessEvents.size());
            return;
        }
        // Removed rather than zeroed so nothing is left behind on a pooled thread.
        eventRecordingDepth.remove();
        recordedEvents.remove();
    }

    private void storeTransactionalBusinessEvent(BusinessEvent<?> businessEvent) {
        List<BusinessEventWithContext> businessEvents = transactionBusinessEvents.get().peek();
        FineractContext fineractContext = ThreadLocalContextUtil.getContext();
        businessEvents.add(new BusinessEventWithContext(businessEvent, fineractContext));
    }

    private void cleanup() {
        transactionBusinessEvents.get().pop();
    }

    @Override
    public void afterBegin(TransactionExecution transaction, Throwable beginFailure) {
        if (beginFailure != null) {
            // The transaction never started, so neither afterCommit nor afterRollback follows to take a frame back
            // off the stack. Pushing one here would leave it on the pooled thread for the rest of its life, and a
            // database outage would add one per attempt.
            return;
        }
        transactionBusinessEvents.get().push(new ArrayList<>());
    }

    /**
     * Visible for testing: how many transaction frames this thread is holding. One is pushed when a transaction begins
     * and taken back when it completes, so between transactions this is zero.
     */
    int pendingTransactionFrames() {
        return transactionBusinessEvents.get().size();
    }

    @Override
    public void beforeCommit(@NonNull final TransactionExecution transaction) {
        final List<BusinessEventWithContext> businessEventWithContexts = transactionBusinessEvents.get().peek();
        if (businessEventWithContexts.isEmpty()) {
            return;
        }
        final FineractContext originalContext = ThreadLocalContextUtil.getContext();
        businessEventWithContexts.forEach(businessEventWithContext -> {
            final FineractContext currentContext = businessEventWithContext.getFineractContext();
            boolean swappedContext = false;
            try {
                if (!originalContext.equals(currentContext)) {
                    swappedContext = true;
                    ThreadLocalContextUtil.init(currentContext);
                }
                externalEventService.postEvent(businessEventWithContext.getEvent());
            } finally {
                // Back to original context if we swapped it. We should restore the original context rather than reset
                // it completely
                if (swappedContext) {
                    ThreadLocalContextUtil.init(originalContext);
                }
            }
        });
    }

    @Override
    public void afterCommit(TransactionExecution transaction, Throwable commitFailure) {
        cleanup();
    }

    @Override
    public void afterRollback(TransactionExecution transaction, Throwable rollbackFailure) {
        cleanup();
    }

    @Getter
    @Setter
    private static final class BusinessEventWithContext {

        private BusinessEvent<?> event;
        private FineractContext fineractContext;

        BusinessEventWithContext(BusinessEvent<?> event, FineractContext fineractContext) {
            this.event = event;
            this.fineractContext = fineractContext;
        }
    }
}
