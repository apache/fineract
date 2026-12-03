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

import static org.apache.fineract.command.idempotency.starter.IdempotencyCommandAutoConfiguration.DEFAULT_SECURITY_FILTER_ORDER;
import static org.apache.fineract.command.idempotency.starter.IdempotencyCommandAutoConfiguration.SECURITY_FILTER_ORDER_PROPERTY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.apache.fineract.command.core.CommandStore;
import org.apache.fineract.command.idempotency.IdempotencyCommandProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.ObjectMapper;

/**
 * The response capture filter records the answer after the rest of the chain has returned, through whatever the
 * security filters set up for the request - in Fineract, the tenant database. It therefore has to be registered behind
 * the Spring Security filter, so that it runs inside it; ahead of it, the tenant has already been cleared when it
 * records, and every repeat of a failed command is answered 500 with no body.
 */
class IdempotencyCommandAutoConfigurationTest {

    @Test
    void theCaptureFilterIsRegisteredBehindTheDefaultSecurityFilter() {
        // an application without a mapper of its own: the filter falls back to the module's own JsonMapper
        var noApplicationMapper = new DefaultListableBeanFactory().getBeanProvider(ObjectMapper.class);

        var registration = new IdempotencyCommandAutoConfiguration().idempotencyResponseCaptureFilter(mock(CommandStore.class),
                IdempotencyCommandProperties.builder().build(), noApplicationMapper, new MockEnvironment());

        assertThat(registration.getOrder()).as("It must run inside the security filter, so its order has to be greater.")
                .isGreaterThan(DEFAULT_SECURITY_FILTER_ORDER);
    }

    @Test
    void theCaptureFilterFollowsAMovedSecurityFilter() {
        var environment = new MockEnvironment().withProperty(SECURITY_FILTER_ORDER_PROPERTY, "-5000");

        assertThat(IdempotencyCommandAutoConfiguration.responseCaptureFilterOrder(environment)).isEqualTo(-4999);
    }
}
