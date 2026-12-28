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

import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.TransactionBoundApplicationEventPublisher;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.transactionprocessor.impl.AdvancedPaymentScheduleTransactionProcessor;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.ScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.repository.LoanBuyDownFeeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeBalanceServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeBalanceReadService;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeBalanceReadServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeBalanceServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.InterestScheduleModelRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.service.LoanAmortizationAllocationService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAmortizationAllocationServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationProcessingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationProcessingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanJournalEntryPoster;
import org.apache.fineract.portfolio.loanaccount.service.LoanMaximumAmountCalculator;
import org.apache.fineract.portfolio.loanaccount.service.LoanMeetingCalendarService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionCtxService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionCtxServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.ProgressiveLoanInterestRefundServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.ProgressiveLoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.service.ProgressiveLoanTransactionValidatorImpl;
import org.apache.fineract.portfolio.loanaccount.service.ReprocessLoanTransactionsService;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculator;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

@Configuration
public class ProgressiveLoanAccountConfiguration {

    @Bean
    @ConditionalOnMissingBean(CapitalizedIncomePlatformService.class)
    public CapitalizedIncomePlatformService capitalizedIncomePlatformService(ProgressiveLoanTransactionValidator loanTransactionValidator,
            LoanAssembler loanAssembler, LoanTransactionRepository loanTransactionRepository,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, LoanJournalEntryPoster journalEntryPoster,
            ExternalIdFactory externalIdFactory, LoanCapitalizedIncomeBalanceRepository capitalizedIncomeBalanceRepository,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanBalanceService loanBalanceService,
            LoanLifecycleStateMachine loanLifecycleStateMachine, BusinessEventNotifierService businessEventNotifierService,
            CodeValueRepository codeValueRepository, LoanScheduleService loanScheduleService,
            TransactionBoundApplicationEventPublisher eventPublisher) {
        return new CapitalizedIncomeWritePlatformServiceImpl(loanTransactionValidator, loanAssembler, loanTransactionRepository,
                paymentDetailWritePlatformService, journalEntryPoster, externalIdFactory, capitalizedIncomeBalanceRepository,
                reprocessLoanTransactionsService, loanBalanceService, loanLifecycleStateMachine, businessEventNotifierService,
                codeValueRepository, loanScheduleService, eventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean(ProgressiveLoanTransactionValidator.class)
    public ProgressiveLoanTransactionValidator progressiveLoanTransactionValidator(FromJsonHelper fromApiJsonHelper,
            LoanTransactionValidator loanTransactionValidator, LoanRepositoryWrapper loanRepositoryWrapper,
            LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository,
            LoanBuyDownFeeBalanceRepository loanBuydownFeeBalanceRepository, LoanTransactionRepository loanTransactionRepository,
            LoanMaximumAmountCalculator loanMaximumAmountCalculator) {
        return new ProgressiveLoanTransactionValidatorImpl(fromApiJsonHelper, loanTransactionValidator, loanRepositoryWrapper,
                loanCapitalizedIncomeBalanceRepository, loanBuydownFeeBalanceRepository, loanTransactionRepository,
                loanMaximumAmountCalculator);
    }

    @Bean
    @ConditionalOnMissingBean(CapitalizedIncomeBalanceService.class)
    public CapitalizedIncomeBalanceService capitalizedIncomeBalanceService(
            LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository) {
        return new CapitalizedIncomeBalanceServiceImpl(loanCapitalizedIncomeBalanceRepository);
    }

    @Bean
    @ConditionalOnMissingBean(BuyDownFeeBalanceService.class)
    public BuyDownFeeBalanceService buyDownFeeBalanceService(LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository) {
        return new BuyDownFeeBalanceServiceImpl(loanBuyDownFeeBalanceRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanTransactionCtxService.class)
    public LoanTransactionCtxService loanTransactionCtxService(
            InterestScheduleModelRepositoryWrapper interestScheduleModelRepositoryWrapper) {
        return new LoanTransactionCtxServiceImpl(interestScheduleModelRepositoryWrapper);
    }

    @Bean
    @ConditionalOnMissingBean(CapitalizedIncomeBalanceReadService.class)
    public CapitalizedIncomeBalanceReadService capitalizedIncomeBalanceReadService(LoanRepositoryWrapper loanRepository,
            LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository) {
        return new CapitalizedIncomeBalanceReadServiceImpl(loanRepository, loanCapitalizedIncomeBalanceRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDeferredChargeWritePlatformService.class)
    public LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService(
            LoanTransactionRepository loanTransactionRepository, LoanDeferredChargeBalanceRepository deferredChargeBalanceRepository,
            BusinessEventNotifierService businessEventNotifierService, ExternalIdFactory externalIdFactory,
            LoanJournalEntryPoster journalEntryPoster) {
        return new LoanDeferredChargeWritePlatformServiceImpl(loanTransactionRepository, deferredChargeBalanceRepository,
                businessEventNotifierService, externalIdFactory, journalEntryPoster);
    }

    @Bean
    @ConditionalOnMissingBean(BuyDownFeePlatformService.class)
    public BuyDownFeePlatformService buyDownFeePlatformService(ProgressiveLoanTransactionValidator loanTransactionValidator,
            LoanAssembler loanAssembler, LoanTransactionRepository loanTransactionRepository,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, LoanJournalEntryPoster loanJournalEntryPoster,
            ExternalIdFactory externalIdFactory, LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository,
            BusinessEventNotifierService businessEventNotifierService, CodeValueRepository codeValueRepository,
            TransactionBoundApplicationEventPublisher eventPublisher) {
        return new BuyDownFeeWritePlatformServiceImpl(loanTransactionValidator, loanAssembler, loanTransactionRepository,
                paymentDetailWritePlatformService, loanJournalEntryPoster, externalIdFactory, loanBuyDownFeeBalanceRepository,
                businessEventNotifierService, codeValueRepository, eventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean(BuyDownFeeReadPlatformService.class)
    public BuyDownFeeReadPlatformService buyDownFeeReadPlatformService(
            final LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository, final LoanRepository loanRepository) {
        return new BuyDownFeeReadPlatformServiceImpl(loanBuyDownFeeBalanceRepository, loanRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanCapitalizedIncomeAmortizationProcessingService.class)
    public LoanCapitalizedIncomeAmortizationProcessingService loanCapitalizedIncomeAmortizationProcessingService(
            final LoanTransactionRepository loanTransactionRepository,
            final LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository,
            final BusinessEventNotifierService businessEventNotifierService, final LoanJournalEntryPoster journalEntryPoster,
            final ExternalIdFactory externalIdFactory, final LoanAmortizationAllocationService loanAmortizationAllocationService) {
        return new LoanCapitalizedIncomeAmortizationProcessingServiceImpl(loanTransactionRepository, loanCapitalizedIncomeBalanceRepository,
                businessEventNotifierService, journalEntryPoster, externalIdFactory, loanAmortizationAllocationService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanBuyDownFeeAmortizationProcessingService.class)
    public LoanBuyDownFeeAmortizationProcessingService loanBuyDownFeeAmortizationProcessingService(
            final LoanTransactionRepository loanTransactionRepository,
            final LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository,
            final BusinessEventNotifierService businessEventNotifierService, final LoanJournalEntryPoster journalEntryPoster,
            final ExternalIdFactory externalIdFactory, final LoanAmortizationAllocationService loanAmortizationAllocationService) {
        return new LoanBuyDownFeeAmortizationProcessingServiceImpl(loanTransactionRepository, loanBuyDownFeeBalanceRepository,
                businessEventNotifierService, journalEntryPoster, externalIdFactory, loanAmortizationAllocationService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanAmortizationAllocationService.class)
    public LoanAmortizationAllocationService loanAmortizationAllocationService(
            final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository,
            final LoanTransactionRepository loanTransactionRepository,
            final LoanCapitalizedIncomeBalanceRepository capitalizedIncomeBalanceRepository,
            final LoanBuyDownFeeBalanceRepository buyDownFeeBalanceRepository) {
        return new LoanAmortizationAllocationServiceImpl(loanAmortizationAllocationMappingRepository, loanTransactionRepository,
                capitalizedIncomeBalanceRepository, buyDownFeeBalanceRepository);
    }

    @Bean
    @Conditional(AdvancedPaymentScheduleTransactionProcessorCondition.class)
    public AdvancedPaymentScheduleTransactionProcessor advancedPaymentScheduleTransactionProcessor(final EMICalculator emiCalculator,
            final @Lazy ProgressiveLoanInterestRefundServiceImpl progressiveLoanInterestRefundService,
            final ExternalIdFactory externalIdFactory, final LoanScheduleComponent loanSchedule,
            final LoanChargeValidator loanChargeValidator, final LoanBalanceService loanBalanceService,
            @Lazy final LoanChargeService loanChargeService, final ScheduledDateGenerator scheduledDateGenerator,
            final ConfigurationDomainService configurationDomainService, final LoanMeetingCalendarService loanMeetingCalendarService) {
        return new AdvancedPaymentScheduleTransactionProcessor(emiCalculator, progressiveLoanInterestRefundService, externalIdFactory,
                loanSchedule, loanChargeValidator, loanBalanceService, loanChargeService, scheduledDateGenerator,
                configurationDomainService, loanMeetingCalendarService);
    }
}
