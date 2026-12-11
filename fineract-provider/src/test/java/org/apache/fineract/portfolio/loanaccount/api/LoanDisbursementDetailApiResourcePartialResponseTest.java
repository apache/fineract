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
package org.apache.fineract.portfolio.loanaccount.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.junit.jupiter.api.Test;

/**
 * The disbursement detail read takes the {@code fields} parameters its Gson serialization supported before it returned
 * {@link org.apache.fineract.portfolio.loanaccount.data.DisbursementData}.
 */
class LoanDisbursementDetailApiResourcePartialResponseTest {

    @Test
    void onlyTheDetailReadTakesTheLegacyResponseDataParameters() {
        final List<Method> annotated = Arrays.stream(LoanDisbursementDetailApiResource.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PartialResponseParameters.class)).toList();

        assertThat(annotated).extracting(Method::getName).containsExactly("retriveDetail");
        assertThat(annotated.get(0).getAnnotation(PartialResponseParameters.class).value()).doesNotHaveDuplicates()
                .containsExactlyInAnyOrder("id", "expectedDisbursementDate", "actualDisbursementDate", "principal", "approvedPrincipal");
    }
}
