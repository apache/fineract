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

import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.event.external.exception.AcknowledgementTimeoutException;

public interface ExternalEventProducer {

    /**
     * Sends the created ExternalEvents and reports the result of each of them.
     *
     * An event must only be reported as {@link ExternalEventSendResult.Status#REJECTED} if the event itself is the
     * problem, because it is not sent again. An outage or any other error that can affect healthy events is a
     * {@link ExternalEventSendResult.Status#RETRY}. A producer that cannot tell the events apart can throw an exception
     * instead, in which case all of them are sent again.
     *
     * @param partitions
     *            The value is list of external events belong to the same key, serialized into byte array
     * @return the results by event id. An event without a result is sent again.
     */
    Map<Long, ExternalEventSendResult> sendEvents(Map<Long, List<ExternalEventMessage>> partitions) throws AcknowledgementTimeoutException;
}
