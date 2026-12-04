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
package org.apache.fineract.client.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.ResponseBody;
import org.apache.fineract.client.services.DefaultApi;
import org.junit.jupiter.api.Test;
import retrofit2.Retrofit;

class GeneratedImageResponseTest {

    @Test
    @SuppressWarnings("deprecation")
    void retrievesBinaryImage() throws IOException {
        byte[] image = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A };
        DefaultApi api = apiReturning(image, "image/png");

        try (ResponseBody body = api.retrieveImage("clients", 123L, null, null, "octet", "application/octet-stream").execute().body()) {
            assertThat(body).isNotNull();
            assertThat(body.bytes()).isEqualTo(image);
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void retrievesDataUrl() throws IOException {
        String dataUrl = "data:image/png;base64,iVBORw0KGgo=";
        DefaultApi api = apiReturning(dataUrl.getBytes(StandardCharsets.UTF_8), "text/plain");

        try (ResponseBody body = api.retrieveImage("clients", 123L, null, null, null, "text/plain").execute().body()) {
            assertThat(body).isNotNull();
            assertThat(body.string()).isEqualTo(dataUrl);
        }
    }

    private DefaultApi apiReturning(byte[] bytes, String contentType) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> new okhttp3.Response.Builder().request(chain.request())
                .protocol(Protocol.HTTP_1_1).code(200).message("OK").body(ResponseBody.create(bytes, MediaType.parse(contentType))).build())
                .build();
        return new Retrofit.Builder().baseUrl("https://example.invalid/").client(client).build().create(DefaultApi.class);
    }
}
