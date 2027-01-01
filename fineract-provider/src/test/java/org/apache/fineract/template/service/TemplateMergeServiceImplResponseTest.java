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
package org.apache.fineract.template.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.template.data.TemplateData;
import org.apache.fineract.template.data.TemplateMapperData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TemplateMergeServiceImplResponseTest {

    private final TemplateMergeServiceImpl underTest = new TemplateMergeServiceImpl(new FineractProperties());
    private final AtomicInteger targetCalls = new AtomicInteger();
    private HttpServer server;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/target", exchange -> {
            targetCalls.incrementAndGet();
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @ParameterizedTest
    @ValueSource(ints = { 301, 302, 303, 307, 308 })
    void refusesARedirectWithAnHtmlBody(final int status) {
        answer(status, "text/html", "<html>moved</html>");

        assertRedirectIsRefused();
    }

    @Test
    void refusesARedirectWithoutContentType() {
        answer(302, null, "");

        assertRedirectIsRefused();
    }

    @Test
    void readsJsonWithoutContentType() {
        answer(200, null, "{\"name\":\"Jane\"}");

        assertThat(merge("{{client.name}}")).isEqualTo("Jane");
    }

    @Test
    void readsPlainText() {
        answer(200, "text/plain", "Jane");

        assertThat(merge("{{client.src}}")).isEqualTo("Jane");
    }

    private void assertRedirectIsRefused() {
        assertThatThrownBy(() -> merge("{{client.name}}")).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                e -> assertThat(e.getErrors()).singleElement().satisfies(error -> assertThat(error.getUserMessageGlobalisationCode())
                        .isEqualTo("validation.msg.template.mappers.redirect.not.supported")));
        assertThat(targetCalls).hasValue(0);
    }

    private void answer(final int status, final String contentType, final String body) {
        server.createContext("/mapper", exchange -> {
            if (contentType != null) {
                exchange.getResponseHeaders().set("Content-Type", contentType);
            }
            if (status >= 300) {
                exchange.getResponseHeaders().set("Location", url("/target"));
            }
            final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private String merge(final String text) {
        final TemplateMapperData mapper = new TemplateMapperData();
        mapper.setMapperkey("client");
        mapper.setMappervalue(url("/mapper"));
        final TemplateData template = new TemplateData();
        template.setName("letter");
        template.setText(text);
        template.setMappers(List.of(mapper));
        return underTest.compile(template, new HashMap<>());
    }

    private String url(final String path) {
        return "http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort() + path;
    }
}
