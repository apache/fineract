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
package org.apache.fineract.infrastructure.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;

class OkHttp3ConfigTest {

    @Test
    void certificatesAreCheckedUnlessTheSettingIsOn() throws Exception {
        final OkHttpClient standard = new OkHttpClient();

        assertThat(client(null).hostnameVerifier()).isSameAs(standard.hostnameVerifier());
        assertThat(client(false).hostnameVerifier()).isSameAs(standard.hostnameVerifier());
        assertThat(client(false).x509TrustManager().getAcceptedIssuers()).isNotEmpty();
        assertThat(client(true).x509TrustManager().getAcceptedIssuers()).isEmpty();
    }

    private static OkHttpClient client(final Boolean insecure) throws Exception {
        final FineractProperties properties = new FineractProperties();
        properties.setInsecureHttpClient(insecure);
        properties.setClientConnectTimeout(1);
        properties.setClientReadTimeout(1);
        properties.setClientWriteTimeout(1);
        return new OkHttp3Config(properties).okHttpClient();
    }
}
