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

import jakarta.ws.rs.Path;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.apache.fineract.infrastructure.core.annotation.PartialResponseParameters;
import org.junit.jupiter.api.Test;

/**
 * The loan charge reads declare their {@code fields} parameters in an annotation, which cannot refer to a set, and the
 * batch strategies serialize the same reads with {@link LoanChargesApiConstants#LOAN_CHARGE_RESPONSE_DATA_PARAMETERS}.
 * This keeps the two lists the same.
 */
class LoanChargesApiResourcePartialResponseTest {

    @Test
    void partialResponseParametersMatchLoanChargeResponseDataParameters() {
        final List<Method> annotated = Arrays.stream(LoanChargesApiResource.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PartialResponseParameters.class)).toList();

        assertThat(annotated).extracting(method -> method.getName() + " " + method.getAnnotation(Path.class).value())
                .containsExactlyInAnyOrder("retrieveAllLoanCharges {loanId}/charges",
                        "retrieveAllLoanCharges external-id/{loanExternalId}/charges", "retrieveTemplate {loanId}/charges/template",
                        "retrieveTemplate external-id/{loanExternalId}/charges/template",
                        "retrieveLoanCharge {loanId}/charges/{loanChargeId}",
                        "retrieveLoanCharge {loanId}/charges/external-id/{loanChargeExternalId}",
                        "retrieveLoanCharge external-id/{loanExternalId}/charges/{loanChargeId}",
                        "retrieveLoanCharge external-id/{loanExternalId}/charges/external-id/{loanChargeExternalId}");
        for (final Method method : annotated) {
            final String[] parameters = method.getAnnotation(PartialResponseParameters.class).value();
            assertThat(parameters).as(method.toGenericString()).doesNotHaveDuplicates()
                    .containsExactlyInAnyOrderElementsOf(LoanChargesApiConstants.LOAN_CHARGE_RESPONSE_DATA_PARAMETERS);
        }
    }
}
