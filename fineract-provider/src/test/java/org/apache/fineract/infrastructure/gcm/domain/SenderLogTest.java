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
package org.apache.fineract.infrastructure.gcm.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class SenderLogTest {

    private static final String TEXT = "text of the message";
    private static final String DEVICE = "device-token";

    private final Logger logger = (Logger) LoggerFactory.getLogger(Sender.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final ByteArrayOutputStream sent = new ByteArrayOutputStream();
    private Level level;

    @BeforeEach
    void setUp() {
        level = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        logger.setLevel(level);
    }

    @Test
    void leavesOutTheMessageToOneDevice() throws IOException {
        sender("{\"multicast_id\":1,\"success\":1,\"failure\":0,\"canonical_ids\":0,\"results\":[{\"message_id\":\"1\"}]}").send(message(),
                DEVICE, 0);

        assertSentButNotLogged();
    }

    @Test
    void leavesOutTheMessageToSeveralDevicesWhenTheAnswerIsIncomplete() throws IOException {
        final Sender sender = sender("{}");

        assertThatThrownBy(() -> sender.send(message(), List.of(DEVICE), 0)).isInstanceOf(IOException.class);

        assertSentButNotLogged();
    }

    private void assertSentButNotLogged() {
        assertThat(sent.toString(StandardCharsets.UTF_8)).contains(TEXT, DEVICE);
        assertThat(appender.list).isNotEmpty().extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(line -> line.contains(TEXT) || line.contains(DEVICE));
    }

    private static Message message() {
        return new Message.Builder().notification(new Notification.Builder("icon").title("title").body(TEXT).build()).build();
    }

    private Sender sender(final String response) throws IOException {
        final HttpURLConnection connection = mock(HttpURLConnection.class);
        when(connection.getOutputStream()).thenReturn(sent);
        when(connection.getResponseCode()).thenReturn(200);
        when(connection.getInputStream()).thenReturn(new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8)));
        return new Sender("key", "https://push.example") {

            @Override
            protected HttpURLConnection getConnection(final String url) {
                return connection;
            }
        };
    }
}
