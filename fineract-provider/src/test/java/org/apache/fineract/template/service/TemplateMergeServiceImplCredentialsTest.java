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

import java.net.URI;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TemplateMergeServiceImplCredentialsTest {

    private static final URI BASE = URI.create("https://fineract.example:8443/fineract-provider/api/");

    @ParameterizedTest
    @ValueSource(strings = { "https://fineract.example:8443/fineract-provider/api/v1/clients/1",
            "https://FINERACT.example:8443/fineract-provider/api/v1/loans/2?associations=all" })
    void platformUrls(final String url) {
        assertThat(TemplateMergeServiceImpl.isPlatformUrl(url, BASE)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://collector.example/fineract-provider/api/v1/clients/1",
            "https://fineract.example:8444/fineract-provider/api/v1/clients/1", "http://fineract.example:8443/fineract-provider/api/v1/x",
            "https://fineract.example:8443/other/api/v1/clients/1", "https://fineract.example:8443/fineract-provider/api/../../x",
            "https://user@fineract.example:8443/fineract-provider/api/v1/clients/1",
            "https://fineract.example:8443.collector.example/fineract-provider/api/v1/clients/1", "not a url" })
    void otherUrls(final String url) {
        assertThat(TemplateMergeServiceImpl.isPlatformUrl(url, BASE)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://fineract.example:8443/fineract-provider/api/v1/clients/1" })
    void noBaseUriMeansNoCredentials(final String url) {
        assertThat(TemplateMergeServiceImpl.isPlatformUrl(url, null)).isFalse();
    }
}
