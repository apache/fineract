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

import static org.apache.fineract.infrastructure.event.external.producer.ExternalEventSendResult.Status.REJECTED;
import static org.apache.fineract.infrastructure.event.external.producer.ExternalEventSendResult.Status.RETRY;
import static org.apache.fineract.infrastructure.event.external.producer.ExternalEventSendResult.sent;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.event.external.exception.ExternalEventSendException;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventMessage;
import org.apache.fineract.infrastructure.event.external.producer.ExternalEventSendResult;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.InvalidRecordException;
import org.apache.kafka.common.errors.RecordTooLargeException;
import org.apache.kafka.common.errors.SaslAuthenticationException;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.errors.TopicAuthorizationException;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaProducerException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class KafkaExternalEventProducerTest {

    public static final String TOPIC_NAME = "unit-test";
    @Mock
    private KafkaTemplate<Long, byte[]> kafkaTemplate;

    @Mock
    private SendResult<Long, byte[]> ack;

    private static final ExternalEventMessage FIRST = message(1L);
    private static final ExternalEventMessage SECOND = message(2L);
    private static final ExternalEventMessage THIRD = message(3L);

    private KafkaExternalEventProducer underTest;

    @BeforeEach
    void setUp() {
        underTest = new KafkaExternalEventProducer(kafkaTemplate, createProperties());
    }

    @Test
    void reportsAcknowledgedEventsAsSent() {
        acknowledge(1L, FIRST);
        acknowledge(1L, SECOND);
        acknowledge(2L, THIRD);

        Map<Long, ExternalEventSendResult> results = underTest.sendEvents(Map.of(1L, List.of(FIRST, SECOND), 2L, List.of(THIRD)));

        assertThat(results).isEqualTo(Map.of(1L, sent(), 2L, sent(), 3L, sent()));
    }

    @Test
    void continuesAfterARecordThatTheClientRejects() {
        acknowledge(1L, FIRST);
        failOnSend(1L, SECOND, new KafkaException("Send failed", new RecordTooLargeException("too large")));
        acknowledge(1L, THIRD);

        Map<Long, ExternalEventSendResult> results = underTest.sendEvents(Map.of(1L, List.of(FIRST, SECOND, THIRD)));

        assertThat(results).containsEntry(1L, sent()).containsEntry(3L, sent());
        assertThat(results.get(2L).status()).isEqualTo(REJECTED);
        assertThat(results.get(2L).error()).hasRootCauseInstanceOf(RecordTooLargeException.class);
    }

    @ParameterizedTest
    @MethodSource("asynchronousErrors")
    void evaluatesErrorsReportedByTheBrokerPerRecord(Exception error, ExternalEventSendResult.Status expected) {
        acknowledge(1L, FIRST);
        when(kafkaTemplate.send(TOPIC_NAME, 1L, SECOND.getPayload())).thenReturn(CompletableFuture.failedFuture(
                new KafkaProducerException(new ProducerRecord<>(TOPIC_NAME, 1L, SECOND.getPayload()), "Failed to send", error)));
        acknowledge(1L, THIRD);

        Map<Long, ExternalEventSendResult> results = underTest.sendEvents(Map.of(1L, List.of(FIRST, SECOND, THIRD)));

        assertThat(results).containsEntry(1L, sent()).containsEntry(3L, sent());
        assertThat(results.get(2L).status()).isEqualTo(expected);
    }

    static Stream<Arguments> asynchronousErrors() {
        return Stream.of(Arguments.of(new RecordTooLargeException("too large"), REJECTED),
                Arguments.of(new SerializationException("not serializable"), REJECTED),
                Arguments.of(new InvalidRecordException("invalid"), REJECTED), Arguments.of(new TimeoutException("expired"), RETRY), //
                Arguments.of(new TopicAuthorizationException("not authorized"), RETRY),
                Arguments.of(new SaslAuthenticationException("wrong password"), RETRY));
    }

    @Test
    void stopsSendingAtTheFirstTemporaryErrorAndRejectsNothing() {
        acknowledge(1L, FIRST);
        failOnSend(1L, SECOND, new KafkaException("Send failed", new TimeoutException("no metadata")));

        Map<Long, ExternalEventSendResult> results = underTest.sendEvents(Map.of(1L, List.of(FIRST, SECOND, THIRD)));

        assertThat(results).containsOnlyKeys(1L, 2L).containsEntry(1L, sent());
        assertThat(results.get(2L).status()).isEqualTo(RETRY);
        verify(kafkaTemplate, never()).send(TOPIC_NAME, 1L, THIRD.getPayload());
    }

    @Test
    void retriesOnlyTheEventsThatWereNotAcknowledgedInTime() {
        acknowledge(1L, FIRST);
        when(kafkaTemplate.send(TOPIC_NAME, 1L, SECOND.getPayload())).thenReturn(new CompletableFuture<>());

        Map<Long, ExternalEventSendResult> results = underTest.sendEvents(Map.of(1L, List.of(FIRST, SECOND)));

        assertThat(results).containsEntry(1L, sent());
        assertThat(results.get(2L).status()).isEqualTo(RETRY);
    }

    @Test
    void keepsTheInterruptFlag() {
        when(kafkaTemplate.send(TOPIC_NAME, 1L, FIRST.getPayload())).thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> underTest.sendEvents(Map.of(1L, List.of(FIRST)))).isInstanceOf(ExternalEventSendException.class);

        assertThat(Thread.interrupted()).isTrue();
    }

    private void acknowledge(Long key, ExternalEventMessage message) {
        when(kafkaTemplate.send(TOPIC_NAME, key, message.getPayload())).thenReturn(CompletableFuture.completedFuture(ack));
    }

    private void failOnSend(Long key, ExternalEventMessage message, RuntimeException error) {
        when(kafkaTemplate.send(TOPIC_NAME, key, message.getPayload())).thenThrow(error);
    }

    private static ExternalEventMessage message(long id) {
        return new ExternalEventMessage(id, ("event " + id).getBytes(StandardCharsets.UTF_8));
    }

    @NonNull
    private static FineractProperties createProperties() {
        FineractProperties props = new FineractProperties();

        FineractProperties.FineractEventsProperties fineractEventsProperties = new FineractProperties.FineractEventsProperties();
        props.setEvents(fineractEventsProperties);

        FineractProperties.FineractExternalEventsProperties externalEventsProperties = new FineractProperties.FineractExternalEventsProperties();
        fineractEventsProperties.setExternal(externalEventsProperties);

        FineractProperties.FineractExternalEventsProducerProperties producer = new FineractProperties.FineractExternalEventsProducerProperties();
        externalEventsProperties.setProducer(producer);

        FineractProperties.FineractExternalEventsProducerKafkaProperties kafkaProperties = new FineractProperties.FineractExternalEventsProducerKafkaProperties();
        producer.setKafka(kafkaProperties);

        FineractProperties.KafkaTopicProperties kafkaTopicProperties = new FineractProperties.KafkaTopicProperties();
        kafkaProperties.setTopic(kafkaTopicProperties);
        kafkaProperties.setTimeoutInSeconds(1);

        kafkaTopicProperties.setName(TOPIC_NAME);
        return props;
    }

}
