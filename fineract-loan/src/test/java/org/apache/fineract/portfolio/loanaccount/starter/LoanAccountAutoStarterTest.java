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
package org.apache.fineract.portfolio.loanaccount.starter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.LoanRepaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanproduct.data.TransactionProcessingStrategyData;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class LoanAccountAutoStarterTest {

    private static final String PREFIX = "fineract.loan.transactionprocessor.";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withPropertyValues(PREFIX + "creocore.enabled=true", PREFIX + "early-repayment.enabled=true",
                    PREFIX + "mifos-standard.enabled=true", PREFIX + "heavensfamily.enabled=true",
                    PREFIX + "interest-principal-penalties-fees.enabled=true", PREFIX + "principal-interest-penalties-fees.enabled=true",
                    PREFIX + "rbi-india.enabled=true",
                    PREFIX + "due-penalty-fee-interest-principal-in-advance-principal-penalty-fee-interest.enabled=true",
                    PREFIX + "due-penalty-interest-principal-fee-in-advance-penalty-interest-principal-fee.enabled=true",
                    PREFIX + "error-not-found-fail=true")
            .withBean(ExternalIdFactory.class, () -> mock(ExternalIdFactory.class))
            .withBean(LoanChargeValidator.class, () -> mock(LoanChargeValidator.class))
            .withBean(LoanBalanceService.class, () -> mock(LoanBalanceService.class));

    @Test
    void listsProcessorsOfOtherModulesLastEvenWhenTheyAreRegisteredFirst() {
        contextRunner.withUserConfiguration(OtherModuleConfiguration.class, LoanAccountAutoStarter.class)
                .run(context -> assertThat(context.getBean(LoanRepaymentScheduleTransactionProcessorFactory.class).getStrategies())
                        .extracting(TransactionProcessingStrategyData::getCode).containsExactly("creocore-strategy",
                                "early-repayment-strategy", "mifos-standard-strategy", "heavensfamily-strategy",
                                "interest-principal-penalties-fees-order-strategy", "principal-interest-penalties-fees-order-strategy",
                                "rbi-india-strategy",
                                "due-penalty-fee-interest-principal-in-advance-principal-penalty-fee-interest-strategy",
                                "due-penalty-interest-principal-fee-in-advance-penalty-interest-principal-fee-strategy",
                                "other-module-strategy"));
    }

    @Configuration
    static class OtherModuleConfiguration {

        @Bean
        LoanRepaymentScheduleTransactionProcessor otherModuleProcessor() {
            final LoanRepaymentScheduleTransactionProcessor processor = mock(LoanRepaymentScheduleTransactionProcessor.class);
            when(processor.getCode()).thenReturn("other-module-strategy");
            return processor;
        }
    }
}
