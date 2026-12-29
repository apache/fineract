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
package org.apache.fineract.infrastructure.event.external.producer;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The outcome of sending one external event.
 *
 * @param status
 *            what happened to the event
 * @param error
 *            why the event was not sent, <code>null</code> if it was
 */
public record ExternalEventSendResult(Status status, Throwable error) {

    public enum Status {
        /** The channel acknowledged the event. */
        SENT,
        /** The channel can never accept this event, so sending it again is pointless. */
        REJECTED,
        /** The event was not sent, or its outcome is unknown. It has to be sent again. */
        RETRY
    }

    public static ExternalEventSendResult sent() {
        return new ExternalEventSendResult(Status.SENT, null);
    }

    public static ExternalEventSendResult rejected(Throwable error) {
        return new ExternalEventSendResult(Status.REJECTED, error);
    }

    public static ExternalEventSendResult retry(Throwable error) {
        return new ExternalEventSendResult(Status.RETRY, error);
    }

    public static Map<Long, ExternalEventSendResult> allSent(Map<Long, List<ExternalEventMessage>> partitions) {
        return partitions.values().stream().flatMap(Collection::stream)
                .collect(Collectors.toMap(ExternalEventMessage::getEventId, message -> sent()));
    }
}
