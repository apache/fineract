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
package org.apache.fineract.command.idempotency.starter;

import static org.apache.fineract.command.idempotency.IdempotencyCommandConstants.COMMAND_IDEMPOTENCY_HOOK_BASE_PACKAGE;
import static org.apache.fineract.command.idempotency.IdempotencyCommandConstants.COMMAND_IDEMPOTENCY_PROPERTY_ENABLED;
import static org.apache.fineract.command.idempotency.IdempotencyCommandConstants.COMMAND_IDEMPOTENCY_PROPERTY_HOOK_CHECK_PRE;
import static org.apache.fineract.command.idempotency.IdempotencyCommandConstants.COMMAND_IDEMPOTENCY_WEB_BASE_PACKAGE;

import org.apache.fineract.command.core.CommandStore;
import org.apache.fineract.command.core.RecoverableCommandErrorClassifier;
import org.apache.fineract.command.idempotency.IdempotencyCommandProperties;
import org.apache.fineract.command.idempotency.distinctor.CustomIdempotencyDistinctor;
import org.apache.fineract.command.idempotency.web.IdempotencyResponseCaptureFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.core.env.Environment;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration
@EnableConfigurationProperties({ IdempotencyCommandProperties.class })
@ComponentScan({ COMMAND_IDEMPOTENCY_HOOK_BASE_PACKAGE, COMMAND_IDEMPOTENCY_WEB_BASE_PACKAGE })
@ConditionalOnProperty(value = COMMAND_IDEMPOTENCY_PROPERTY_ENABLED, havingValue = "true", matchIfMissing = true)
public class IdempotencyCommandAutoConfiguration {

    /**
     * The property Spring Boot registers the Spring Security filter at; this module does not depend on Spring Security.
     */
    static final String SECURITY_FILTER_ORDER_PROPERTY = "spring.security.filter.order";

    /** Spring Boot's default for {@value #SECURITY_FILTER_ORDER_PROPERTY}. */
    static final int DEFAULT_SECURITY_FILTER_ORDER = -100;

    /**
     * Fills in what a command could not record about its own answer: the status it was sent with, always, and the body
     * itself only when the command stored no result of its own - a failure, or an answer that is not JSON. It steps
     * aside entirely for requests that carry no key.
     *
     * <p>
     * Ordered right after the Spring Security filter, never before it. The filter records the answer after the rest of
     * the chain has returned, and the command store it writes to is reached through whatever the request's security
     * filters set up: in Fineract the tenant filters pick the tenant database and clear it again in a {@code finally}.
     * Registered ahead of the security filter, the capture ran after that clean-up, wrote to the tenant store database
     * instead - where there is no command table - and every repeat of a failed command was answered {@code 500} with no
     * body. Behind it, the filter is invoked from inside the security chain, so the tenant is still set when it
     * records.
     */
    @Bean
    @ConditionalOnProperty(value = COMMAND_IDEMPOTENCY_PROPERTY_HOOK_CHECK_PRE, havingValue = "true", matchIfMissing = true)
    FilterRegistrationBean<IdempotencyResponseCaptureFilter> idempotencyResponseCaptureFilter(CommandStore store,
            IdempotencyCommandProperties properties, ObjectProvider<ObjectMapper> objectMapper, Environment environment) {
        // any mapper judges whether a body is JSON at all; the application's is preferred because it is the one the
        // command store reads the body back with
        var registration = new FilterRegistrationBean<>(
                new IdempotencyResponseCaptureFilter(store, properties, objectMapper.getIfAvailable(() -> JsonMapper.builder().build())));

        registration.setOrder(responseCaptureFilterOrder(environment));

        return registration;
    }

    /**
     * One after the Spring Security filter, read from the same property Spring Boot registers that filter with, so that
     * moving the security filter moves this one along with it.
     */
    static int responseCaptureFilterOrder(Environment environment) {
        return environment.getProperty(SECURITY_FILTER_ORDER_PROPERTY, Integer.class, DEFAULT_SECURITY_FILTER_ORDER) + 1;
    }

    /**
     * What an idempotency key is unique together with, as {@code fineract.command.idempotency.custom-distinctor}
     * selects. Backs off for a distinctor the application defines itself.
     */
    @Bean
    @ConditionalOnMissingBean
    CustomIdempotencyDistinctor customIdempotencyDistinctor(IdempotencyCommandProperties properties) {
        return properties.getCustomDistinctor().create();
    }

    /**
     * Treats no failure as recoverable, so every failure keeps its key, until the application says otherwise by
     * defining its own classifier - Fineract does, with the rules of the legacy command processing.
     */
    @Bean
    @ConditionalOnMissingBean
    RecoverableCommandErrorClassifier recoverableCommandErrorClassifier() {
        return error -> false;
    }
}
