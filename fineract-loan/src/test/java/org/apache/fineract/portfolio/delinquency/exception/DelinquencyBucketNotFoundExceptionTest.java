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
package org.apache.fineract.portfolio.delinquency.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.Gson;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.junit.jupiter.api.Test;

class DelinquencyBucketNotFoundExceptionTest {

    private final Gson gson = GoogleGsonSerializerHelper.createGsonBuilder().create();

    @Test
    void notFoundCarriesOnlyTheBucketIdAsMessageArgument() {
        DelinquencyBucketNotFoundException exception = DelinquencyBucketNotFoundException.notFound(100L);

        assertThat(exception.getDefaultUserMessageArgs()).containsExactly(100L);
        assertThat(exception.getCause()).isNull();
    }

    @Test
    void notExistCarriesOnlyTheBucketIdAsMessageArgument() {
        DelinquencyBucketNotFoundException exception = DelinquencyBucketNotFoundException.notExist(100L);

        assertThat(exception.getDefaultUserMessageArgs()).containsExactly(100L);
        assertThat(exception.getCause()).isNull();
    }

    @Test
    void notFoundErrorResponseCanBeSerializedForTheCommandSource() {
        // CommandSourceService stores the mapped error response as JSON through ErrorHandler's Gson
        DelinquencyBucketNotFoundException exception = DelinquencyBucketNotFoundException.notFound(100L);
        ApiGlobalErrorResponse response = ApiGlobalErrorResponse.notFound(exception.getGlobalisationMessageCode(),
                exception.getDefaultUserMessage(), exception.getDefaultUserMessageArgs());

        String json = gson.toJson(response);

        assertThat(json).contains("error.msg.delinquency.bucket.not.found").contains("\"value\":100");
    }
}
