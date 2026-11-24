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
package org.apache.fineract.infrastructure.businessdate.exception;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.Gson;
import org.apache.fineract.infrastructure.core.data.ApiGlobalErrorResponse;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.junit.jupiter.api.Test;

class BusinessDateNotFoundExceptionTest {

    private final Gson gson = GoogleGsonSerializerHelper.createGsonBuilder().create();

    @Test
    void notFoundCarriesOnlyTheTypeAsMessageArgument() {
        BusinessDateNotFoundException exception = BusinessDateNotFoundException.notFound("COB_DATE");

        assertThat(exception.getDefaultUserMessageArgs()).containsExactly("COB_DATE");
        assertThat(exception.getCause()).isNull();
    }

    @Test
    void notExistKeepsTheCauseOutOfTheMessageArguments() {
        IllegalArgumentException cause = new IllegalArgumentException("No enum constant");

        BusinessDateNotFoundException exception = BusinessDateNotFoundException.notExist("UNKNOWN", cause);

        assertThat(exception.getDefaultUserMessageArgs()).containsExactly("UNKNOWN");
        assertThat(exception.getCause()).isSameAs(cause);
    }

    @Test
    void notFoundErrorResponseCanBeSerializedForTheCommandSource() {
        BusinessDateNotFoundException exception = BusinessDateNotFoundException.notFound("COB_DATE");
        ApiGlobalErrorResponse response = ApiGlobalErrorResponse.notFound(exception.getGlobalisationMessageCode(),
                exception.getDefaultUserMessage(), exception.getDefaultUserMessageArgs());

        assertThat(gson.toJson(response)).contains("error.msg.businessdate.not.found");
    }
}
