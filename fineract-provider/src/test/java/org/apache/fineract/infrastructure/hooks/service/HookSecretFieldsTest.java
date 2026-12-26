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
package org.apache.fineract.infrastructure.hooks.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.core.service.StringUtil;
import org.apache.fineract.infrastructure.hooks.domain.HookConfiguration;
import org.junit.jupiter.api.Test;

class HookSecretFieldsTest {

    private static final String TOKEN = "sms-provider-token-123"; // NOSONAR

    @Test
    void credentialsAreMaskedWhenAHookIsRead() {
        assertThat(HookReadPlatformServiceImpl.maskSecret("SMS Provider Token", TOKEN)).isEqualTo(StringUtil.maskValue(TOKEN))
                .doesNotContain("provider-token");
        assertThat(HookReadPlatformServiceImpl.maskSecret("api key", "key-abcdef")).isEqualTo(StringUtil.maskValue("key-abcdef"));
    }

    @Test
    void otherFieldsAreReturnedAsStored() {
        assertThat(HookReadPlatformServiceImpl.maskSecret("Payload URL", "https://example.org/hook")).isEqualTo("https://example.org/hook");
        assertThat(HookReadPlatformServiceImpl.maskSecret("SMS Provider Token", null)).isNull();
    }

    @Test
    void sendingBackTheMaskedValueKeepsTheStoredCredential() {
        final Set<HookConfiguration> stored = Set.of(HookConfiguration.createNewWithoutHook("string", "SMS Provider Token", TOKEN));

        final Map<String, String> config = HookWritePlatformServiceImpl
                .keepStoredSecrets(Map.of("SMS Provider Token", StringUtil.maskValue(TOKEN), "Phone Number", "1"), stored);

        assertThat(config).containsEntry("SMS Provider Token", TOKEN).containsEntry("Phone Number", "1");
    }

    @Test
    void aNewCredentialReplacesTheStoredOne() {
        final Set<HookConfiguration> stored = Set.of(HookConfiguration.createNewWithoutHook("string", "SMS Provider Token", TOKEN));

        final Map<String, String> config = HookWritePlatformServiceImpl.keepStoredSecrets(Map.of("SMS Provider Token", "new-token"),
                stored);

        assertThat(config).containsEntry("SMS Provider Token", "new-token");
    }
}
