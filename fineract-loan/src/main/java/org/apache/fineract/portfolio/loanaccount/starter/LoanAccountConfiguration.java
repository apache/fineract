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

import com.querydsl.sql.SQLQueryFactory;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.holiday.domain.HolidayRepository;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.ApplicationCurrencyRepositoryWrapper;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.accountdetails.service.LoanAccountDetailsReadService;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarRepository;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.service.ChargeDropdownReadPlatformService;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.common.service.DropdownReadPlatformService;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.floatingrates.service.FloatingRatesReadService;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseReadPlatformService;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseReadPlatformServiceImpl;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseWritePlatformService;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseWritePlatformServiceImpl;
import org.apache.fineract.portfolio.interestpauses.service.LoanAccountTransfersService;
import org.apache.fineract.portfolio.loanaccount.contract.LoanNoteWriteService;
import org.apache.fineract.portfolio.loanaccount.domain.GLIMAccountInfoRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountDomainService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleGeneratorFactory;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleAssembler;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanTransactionMapper;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanTermVariationsRepository;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationTransitionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeApiJsonValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDisbursementValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDownPaymentTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanRefundValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.service.BulkLoansReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.BulkLoansReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeAmortizationStrategyService;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeAmortizationStrategyService;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.ILoanUtilService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualActivityProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualTransactionBusinessEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualTransactionBusinessEventServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualsProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanApplicationWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanApplicationWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCalculateRepaymentPastDueService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeAddUpdateWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargePaidByReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargePaymentWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWaiverWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWriteHelper;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanClosureWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDetailsAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentFeeEventNotifier;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentHandlerService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentHandlerServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanIdentifierResolverService;
import org.apache.fineract.portfolio.loanaccount.service.LoanJournalEntryPoster;
import org.apache.fineract.portfolio.loanaccount.service.LoanOriginatorLinkingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanOverdueChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanRefundService;
import org.apache.fineract.portfolio.loanaccount.service.LoanRepaymentScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleGeneratorService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleMaintenanceWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanStatusChangePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanStatusChangePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanTemplateReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionRelationReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransferWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanUtilService;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.loanaccount.service.ReplayedTransactionBusinessEventService;
import org.apache.fineract.portfolio.loanaccount.service.ReplayedTransactionBusinessEventServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.ReprocessLoanTransactionsService;
import org.apache.fineract.portfolio.loanaccount.service.adjustment.LoanAdjustmentService;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.service.GSIMReadPlatformService;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class LoanAccountConfiguration {

    @Bean
    @ConditionalOnMissingBean(BulkLoansReadPlatformService.class)
    public BulkLoansReadPlatformService bulkLoansReadPlatformServicev(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            LoanAccountDetailsReadService accountDetailsReadPlatformService) {
        return new BulkLoansReadPlatformServiceImpl(jdbcTemplate, context, accountDetailsReadPlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(GLIMAccountInfoReadPlatformService.class)
    public GLIMAccountInfoReadPlatformService glimAccountInfoReadPlatformService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            LoanAccountDetailsReadService accountDetailsReadPlatforService) {
        return new GLIMAccountInfoReadPlatformServiceImpl(jdbcTemplate, context, accountDetailsReadPlatforService);
    }

    @Bean
    @ConditionalOnMissingBean(GLIMAccountInfoWritePlatformService.class)
    public GLIMAccountInfoWritePlatformService glimAccountInfoWritePlatformService(GLIMAccountInfoRepository glimAccountRepository) {
        return new GLIMAccountInfoWritePlatformServiceImpl(glimAccountRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanAccrualTransactionBusinessEventService.class)
    public LoanAccrualTransactionBusinessEventService loanAccrualTransactionBusinessEventService(
            final BusinessEventNotifierService businessEventNotifierService, final LoanTransactionRepository loanTransactionRepository) {
        return new LoanAccrualTransactionBusinessEventServiceImpl(businessEventNotifierService, loanTransactionRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanApplicationWritePlatformService.class)
    public LoanApplicationWritePlatformService loanApplicationWritePlatformService(PlatformSecurityContext context,
            LoanApplicationTransitionValidator loanApplicationTransitionValidator, LoanApplicationValidator loanApplicationValidator,
            LoanRepositoryWrapper loanRepositoryWrapper, LoanNoteWriteService loanNoteWriteService, LoanAssembler loanAssembler,
            CalendarRepository calendarRepository, CalendarInstanceRepository calendarInstanceRepository,
            SavingsAccountRepositoryWrapper savingsAccountRepository, AccountAssociationsRepository accountAssociationsRepository,
            BusinessEventNotifierService businessEventNotifierService, LoanScheduleAssembler loanScheduleAssembler,
            LoanUtilService loanUtilService, CalendarReadPlatformService calendarReadPlatformService,
            EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService, GLIMAccountInfoRepository glimRepository,
            LoanRepository loanRepository, GSIMReadPlatformService gsimReadPlatformService,
            LoanLifecycleStateMachine loanLifecycleStateMachine, LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator, LoanScheduleService loanScheduleService,
            LoanOriginatorLinkingService loanOriginatorLinkingService, LoanDownPaymentFeeEventNotifier loanDownPaymentFeeEventNotifier) {
        return new LoanApplicationWritePlatformServiceJpaRepositoryImpl(context, loanApplicationTransitionValidator,
                loanApplicationValidator, loanRepositoryWrapper, loanNoteWriteService, loanAssembler, calendarRepository,
                calendarInstanceRepository, savingsAccountRepository, accountAssociationsRepository, businessEventNotifierService,
                loanScheduleAssembler, loanUtilService, calendarReadPlatformService, entityDatatableChecksWritePlatformService,
                glimRepository, loanRepository, gsimReadPlatformService, loanLifecycleStateMachine, loanAccrualsProcessingService,
                loanDownPaymentTransactionValidator, loanScheduleService, loanOriginatorLinkingService, loanDownPaymentFeeEventNotifier);
    }

    @Bean
    @ConditionalOnMissingBean(LoanArrearsAgingService.class)
    public LoanArrearsAgingService loanArrearsAgingService(JdbcTemplate jdbcTemplate,
            BusinessEventNotifierService businessEventNotifierService, DatabaseSpecificSQLGenerator sqlGenerator,
            SQLQueryFactory queryFactory) {
        return new LoanArrearsAgingServiceImpl(jdbcTemplate, businessEventNotifierService, sqlGenerator, queryFactory);
    }

    @Bean
    @ConditionalOnMissingBean(LoanTransactionAssembler.class)
    public LoanTransactionAssembler loanTransactionAssembler(ExternalIdFactory externalIdFactory,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService) {

        return new LoanTransactionAssembler(externalIdFactory, paymentDetailWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanCalculateRepaymentPastDueService.class)
    public LoanCalculateRepaymentPastDueService loanCalculateRepaymentPastDueService() {
        return new LoanCalculateRepaymentPastDueService();
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeAssembler.class)
    public LoanChargeAssembler loanChargeAssembler(final FromJsonHelper fromApiJsonHelper, final ChargeRepositoryWrapper chargeRepository,
            final LoanChargeRepository loanChargeRepository, final LoanProductRepository loanProductRepository,
            final ExternalIdFactory externalIdFactory, final LoanChargeService loanChargeService) {
        return new LoanChargeAssembler(fromApiJsonHelper, chargeRepository, loanChargeRepository, loanProductRepository, externalIdFactory,
                loanChargeService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeReadPlatformService.class)
    public LoanChargeReadPlatformService loanChargeReadPlatformService(JdbcTemplate jdbcTemplate,
            ChargeDropdownReadPlatformService chargeDropdownReadPlatformService, DropdownReadPlatformService dropdownReadPlatformService,
            LoanChargeRepository loanChargeRepository) {
        return new LoanChargeReadPlatformServiceImpl(jdbcTemplate, chargeDropdownReadPlatformService, dropdownReadPlatformService,
                loanChargeRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeWriteHelper.class)
    public LoanChargeWriteHelper loanChargeWriteHelper(LoanChargeRepository loanChargeRepository, LoanUtilService loanUtilService,
            AccountAssociationsReadPlatformService accountAssociationsReadPlatformService,
            ConfigurationDomainService configurationDomainService, LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanChargeValidator loanChargeValidator, LoanScheduleService loanScheduleService,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanAccountService loanAccountService,
            LoanChargeService loanChargeService, LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanChargeWriteHelper(loanChargeRepository, loanUtilService, accountAssociationsReadPlatformService,
                configurationDomainService, loanAccrualsProcessingService, loanChargeValidator, loanScheduleService,
                reprocessLoanTransactionsService, loanAccountService, loanChargeService, loanDeferredChargeWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeAddUpdateWritePlatformService.class)
    public LoanChargeAddUpdateWritePlatformService loanChargeAddUpdateWritePlatformService(
            LoanChargeApiJsonValidator loanChargeApiJsonValidator, LoanAssembler loanAssembler, ChargeRepositoryWrapper chargeRepository,
            BusinessEventNotifierService businessEventNotifierService, LoanTransactionRepository loanTransactionRepository,
            LoanRepositoryWrapper loanRepositoryWrapper, LoanAccountDomainService loanAccountDomainService,
            LoanWritePlatformService loanWritePlatformService, LoanUtilService loanUtilService,
            LoanLifecycleStateMachine loanLifecycleStateMachine, ExternalIdFactory externalIdFactory,
            LoanChargeAssembler loanChargeAssembler, LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanChargeValidator loanChargeValidator, LoanScheduleService loanScheduleService,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanChargeService loanChargeService,
            LoanChargeWriteHelper loanChargeWriteHelper) {
        return new LoanChargeAddUpdateWritePlatformService(loanChargeApiJsonValidator, loanAssembler, chargeRepository,
                businessEventNotifierService, loanTransactionRepository, loanRepositoryWrapper, loanAccountDomainService,
                loanWritePlatformService, loanUtilService, loanLifecycleStateMachine, externalIdFactory, loanChargeAssembler,
                loanAccrualsProcessingService, loanChargeValidator, loanScheduleService, reprocessLoanTransactionsService,
                loanChargeService, loanChargeWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeWaiverWritePlatformService.class)
    public LoanChargeWaiverWritePlatformService loanChargeWaiverWritePlatformService(LoanChargeApiJsonValidator loanChargeApiJsonValidator,
            LoanAssembler loanAssembler, BusinessEventNotifierService businessEventNotifierService,
            LoanTransactionRepository loanTransactionRepository, LoanRepositoryWrapper loanRepositoryWrapper,
            LoanAccountDomainService loanAccountDomainService, LoanUtilService loanUtilService,
            LoanChargeReadPlatformService loanChargeReadPlatformService, LoanLifecycleStateMachine loanLifecycleStateMachine,
            ExternalIdFactory externalIdFactory, LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanChargeValidator loanChargeValidator, LoanScheduleService loanScheduleService,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanJournalEntryPoster loanJournalEntryPoster,
            LoanChargeWriteHelper loanChargeWriteHelper, LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanChargeWaiverWritePlatformService(loanChargeApiJsonValidator, loanAssembler, businessEventNotifierService,
                loanTransactionRepository, loanRepositoryWrapper, loanAccountDomainService, loanUtilService, loanChargeReadPlatformService,
                loanLifecycleStateMachine, externalIdFactory, loanAccrualsProcessingService, loanChargeValidator, loanScheduleService,
                reprocessLoanTransactionsService, loanJournalEntryPoster, loanChargeWriteHelper, loanDeferredChargeWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargePaymentWritePlatformService.class)
    public LoanChargePaymentWritePlatformService loanChargePaymentWritePlatformService(
            LoanChargeApiJsonValidator loanChargeApiJsonValidator, LoanAssembler loanAssembler,
            BusinessEventNotifierService businessEventNotifierService,
            AccountTransfersWritePlatformService accountTransfersWritePlatformService, LoanAccountDomainService loanAccountDomainService,
            LoanTransactionWritePlatformService loanTransactionWritePlatformService, LoanUtilService loanUtilService,
            LoanLifecycleStateMachine loanLifecycleStateMachine,
            AccountAssociationsReadPlatformService accountAssociationsReadPlatformService, FromJsonHelper fromApiJsonHelper,
            ExternalIdFactory externalIdFactory, LoanAccountTransfersService loanAccountTransfersService,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, LoanNoteWriteService loanNoteWriteService,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator, LoanChargeValidator loanChargeValidator,
            LoanScheduleService loanScheduleService, ReprocessLoanTransactionsService reprocessLoanTransactionsService,
            LoanAccountService loanAccountService, LoanJournalEntryPoster loanJournalEntryPoster,
            LoanChargeWriteHelper loanChargeWriteHelper) {
        return new LoanChargePaymentWritePlatformService(loanChargeApiJsonValidator, loanAssembler, businessEventNotifierService,
                accountTransfersWritePlatformService, loanAccountDomainService, loanTransactionWritePlatformService, loanUtilService,
                loanLifecycleStateMachine, accountAssociationsReadPlatformService, fromApiJsonHelper, externalIdFactory,
                loanAccountTransfersService, paymentDetailWritePlatformService, loanNoteWriteService, loanDownPaymentTransactionValidator,
                loanChargeValidator, loanScheduleService, reprocessLoanTransactionsService, loanAccountService, loanJournalEntryPoster,
                loanChargeWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanOverdueChargeWritePlatformService.class)
    public LoanOverdueChargeWritePlatformService loanOverdueChargeWritePlatformService(LoanAssembler loanAssembler,
            ChargeRepositoryWrapper chargeRepository, BusinessEventNotifierService businessEventNotifierService,
            LoanRepositoryWrapper loanRepositoryWrapper, LoanAccountDomainService loanAccountDomainService,
            LoanChargeRepository loanChargeRepository, LoanWritePlatformService loanWritePlatformService, LoanUtilService loanUtilService,
            LoanChargeReadPlatformService loanChargeReadPlatformService, FromJsonHelper fromApiJsonHelper,
            ConfigurationDomainService configurationDomainService, LoanChargeAssembler loanChargeAssembler,
            LoanAccrualsProcessingService loanAccrualsProcessingService, LoanScheduleService loanScheduleService,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanAccountService loanAccountService,
            LoanAdjustmentService loanAdjustmentService, LoanChargeWriteHelper loanChargeWriteHelper) {
        return new LoanOverdueChargeWritePlatformService(loanAssembler, chargeRepository, businessEventNotifierService,
                loanRepositoryWrapper, loanAccountDomainService, loanChargeRepository, loanWritePlatformService, loanUtilService,
                loanChargeReadPlatformService, fromApiJsonHelper, configurationDomainService, loanChargeAssembler,
                loanAccrualsProcessingService, loanScheduleService, reprocessLoanTransactionsService, loanAccountService,
                loanAdjustmentService, loanChargeWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeWritePlatformService.class)
    public LoanChargeWritePlatformService loanChargeWritePlatformService(
            LoanChargeAddUpdateWritePlatformService loanChargeAddUpdateWritePlatformService,
            LoanChargeWaiverWritePlatformService loanChargeWaiverWritePlatformService,
            LoanChargePaymentWritePlatformService loanChargePaymentWritePlatformService,
            LoanOverdueChargeWritePlatformService loanOverdueChargeWritePlatformService) {
        return new LoanChargeWritePlatformServiceImpl(loanChargeAddUpdateWritePlatformService, loanChargeWaiverWritePlatformService,
                loanChargePaymentWritePlatformService, loanOverdueChargeWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanReadPlatformService.class)
    public LoanReadPlatformServiceImpl loanReadPlatformService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            LoanRepositoryWrapper loanRepositoryWrapper, LoanProductReadPlatformService loanProductReadPlatformService,
            ClientReadPlatformService clientReadPlatformService, GroupReadPlatformService groupReadPlatformService,
            CalendarReadPlatformService calendarReadPlatformService, StaffReadService staffReadPlatformService,
            PaginationHelper paginationHelper, FloatingRatesReadService floatingRatesReadPlatformService,
            ConfigurationDomainService configurationDomainService, ColumnValidator columnValidator,
            DatabaseSpecificSQLGenerator sqlGenerator, DelinquencyReadPlatformService delinquencyReadPlatformService,
            LoanTransactionRepository loanTransactionRepository, LoanChargePaidByReadService loanChargePaidByReadService,
            LoanTransactionRelationReadService loanTransactionRelationReadService, LoanTransactionMapper loanTransactionMapper,
            CapitalizedIncomeBalanceService capitalizedIncomeBalanceService, LoanRepaymentScheduleService loanRepaymentScheduleService,
            LoanAccountDataReadService loanAccountDataReadService, LoanTemplateReadPlatformService loanTemplateReadPlatformService,
            LoanIdentifierResolverService loanIdentifierResolverService, LoanDisbursementDataReadService loanDisbursementDataReadService,
            LoanTransactionDataReadService loanTransactionDataReadService) {
        return new LoanReadPlatformServiceImpl(jdbcTemplate, context, loanRepositoryWrapper, loanProductReadPlatformService,
                clientReadPlatformService, groupReadPlatformService, calendarReadPlatformService, staffReadPlatformService,
                paginationHelper, floatingRatesReadPlatformService, configurationDomainService, columnValidator, sqlGenerator,
                delinquencyReadPlatformService, loanTransactionRepository, loanChargePaidByReadService, loanTransactionRelationReadService,
                loanTransactionMapper, capitalizedIncomeBalanceService, loanRepaymentScheduleService, loanAccountDataReadService,
                loanTemplateReadPlatformService, loanIdentifierResolverService, loanDisbursementDataReadService,
                loanTransactionDataReadService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanStatusChangePlatformService.class)
    public LoanStatusChangePlatformService loanStatusChangePlatformService(BusinessEventNotifierService businessEventNotifierService,
            LoanAccrualActivityProcessingService loanAccrualActivityProcessingService) {
        return new LoanStatusChangePlatformServiceImpl(businessEventNotifierService, loanAccrualActivityProcessingService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanAccrualEventService.class)
    public LoanAccrualEventService loanAccrualEventService(BusinessEventNotifierService businessEventNotifierService,
            LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanAccrualActivityProcessingService loanAccrualActivityProcessingService) {
        return new LoanAccrualEventService(businessEventNotifierService, loanAccrualsProcessingService,
                loanAccrualActivityProcessingService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanUtilService.class)
    public LoanUtilService loanUtilService(ApplicationCurrencyRepositoryWrapper applicationCurrencyRepository,
            CalendarInstanceRepository calendarInstanceRepository, ConfigurationDomainService configurationDomainService,
            HolidayRepository holidayRepository, WorkingDaysRepositoryWrapper workingDaysRepository,
            LoanScheduleGeneratorFactory loanScheduleFactory, FloatingRatesReadService floatingRatesReadPlatformService,
            CalendarReadPlatformService calendarReadPlatformService, LoanNoteWriteService loanNoteWriteService) {
        return new LoanUtilService(applicationCurrencyRepository, calendarInstanceRepository, configurationDomainService, holidayRepository,
                workingDaysRepository, loanScheduleFactory, floatingRatesReadPlatformService, calendarReadPlatformService,
                loanNoteWriteService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanWritePlatformService.class)
    public LoanWritePlatformService loanWritePlatformService(LoanTransactionValidator loanTransactionValidator,
            LoanAccountDomainService loanAccountDomainService, LoanAssembler loanAssembler,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, HolidayRepositoryWrapper holidayRepository,
            ConfigurationDomainService configurationDomainService, WorkingDaysRepositoryWrapper workingDaysRepository,
            LoanDisbursementWritePlatformService loanDisbursementWritePlatformService,
            LoanClosureWritePlatformService loanClosureWritePlatformService,
            LoanTransferWritePlatformService loanTransferWritePlatformService,
            LoanScheduleMaintenanceWritePlatformService loanScheduleMaintenanceWritePlatformService) {
        return new LoanWritePlatformServiceJpaRepositoryImpl(loanTransactionValidator, loanAccountDomainService, loanAssembler,
                paymentDetailWritePlatformService, holidayRepository, configurationDomainService, workingDaysRepository,
                loanDisbursementWritePlatformService, loanClosureWritePlatformService, loanTransferWritePlatformService,
                loanScheduleMaintenanceWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(ReplayedTransactionBusinessEventService.class)
    public ReplayedTransactionBusinessEventService replayedTransactionBusinessEventService(
            BusinessEventNotifierService businessEventNotifierService, LoanTransactionRepository loanTransactionRepository) {
        return new ReplayedTransactionBusinessEventServiceImpl(businessEventNotifierService, loanTransactionRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDownPaymentHandlerService.class)
    public LoanDownPaymentHandlerService loanDownPaymentHandlerService(LoanTransactionRepository loanTransactionRepository,
            BusinessEventNotifierService businessEventNotifierService,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator, LoanScheduleService loanScheduleService,
            LoanRefundService loanRefundService, LoanRefundValidator loanRefundValidator,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService,
            LoanTransactionProcessingService loanTransactionProcessingService, LoanLifecycleStateMachine loanLifecycleStateMachine,
            LoanBalanceService loanBalanceService, LoanTransactionService loanTransactionService, LoanJournalEntryPoster journalEntryPoster,
            LoanChargeService loanChargeService) {
        return new LoanDownPaymentHandlerServiceImpl(loanTransactionRepository, businessEventNotifierService,
                loanDownPaymentTransactionValidator, loanScheduleService, loanRefundService, loanRefundValidator,
                reprocessLoanTransactionsService, loanTransactionProcessingService, loanLifecycleStateMachine, loanBalanceService,
                loanTransactionService, journalEntryPoster, loanChargeService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDisbursementDetailsAssembler.class)
    public LoanDisbursementDetailsAssembler loanDisbursementDetailsAssembler(FromJsonHelper fromApiJsonHelper) {
        return new LoanDisbursementDetailsAssembler(fromApiJsonHelper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDisbursementService.class)
    public LoanDisbursementService loanDisbursementService(LoanChargeValidator loanChargeValidator,
            LoanDisbursementValidator loanDisbursementValidator, LoanChargeService loanChargeService, LoanBalanceService loanBalanceService,
            LoanJournalEntryPoster journalEntryPoster, LoanTransactionRepository loanTransactionRepository,
            ConfigurationDomainService configurationDomainService,
            LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanDisbursementService(loanChargeValidator, loanDisbursementValidator, loanChargeService, loanBalanceService,
                journalEntryPoster, loanTransactionRepository, configurationDomainService, loanDeferredChargeWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDownPaymentFeeEventNotifier.class)
    public LoanDownPaymentFeeEventNotifier loanDownPaymentFeeEventNotifier(BusinessEventNotifierService businessEventNotifierService) {
        return new LoanDownPaymentFeeEventNotifier(businessEventNotifierService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeService.class)
    public LoanChargeService loanChargeService(final LoanChargeValidator loanChargeValidator,
            final LoanTransactionProcessingService loanTransactionProcessingService,
            final LoanLifecycleStateMachine loanLifecycleStateMachine, final LoanBalanceService loanBalanceService,
            final LoanScheduleGeneratorService loanScheduleGeneratorService,
            final ChargeTaxApplicationService chargeTaxApplicationService) {
        return new LoanChargeService(loanChargeValidator, loanTransactionProcessingService, loanLifecycleStateMachine, loanBalanceService,
                loanScheduleGeneratorService, chargeTaxApplicationService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanScheduleService.class)
    public LoanScheduleService loanScheduleService(final LoanChargeService loanChargeService,
            final ReprocessLoanTransactionsService reprocessLoanTransactionsService, final LoanMapper loanMapper,
            final LoanTransactionProcessingService loanTransactionProcessingService, LoanScheduleComponent loanSchedule,
            final LoanTransactionRepository loanTransactionRepository, final ILoanUtilService loanUtilService) {
        return new LoanScheduleService(loanChargeService, reprocessLoanTransactionsService, loanMapper, loanTransactionProcessingService,
                loanSchedule, loanTransactionRepository, loanUtilService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanRefundService.class)
    public LoanRefundService loanRefundService(final LoanRefundValidator loanRefundValidator,
            final LoanTransactionProcessingService loanTransactionProcessingService,
            final LoanLifecycleStateMachine loanLifecycleStateMachine) {
        return new LoanRefundService(loanRefundValidator, loanTransactionProcessingService, loanLifecycleStateMachine);
    }

    @Bean
    @ConditionalOnMissingBean(InterestPauseReadPlatformService.class)
    public InterestPauseReadPlatformService interestPauseReadPlatformService(LoanTermVariationsRepository loanTermVariationsRepository) {
        return new InterestPauseReadPlatformServiceImpl(loanTermVariationsRepository);
    }

    @Bean
    @ConditionalOnMissingBean(InterestPauseWritePlatformService.class)
    public InterestPauseWritePlatformService interestPauseWritePlatformService(LoanTermVariationsRepository loanTermVariationsRepository,
            LoanRepositoryWrapper loanRepositoryWrapper, LoanAssembler loanAssembler,
            BusinessEventNotifierService businessEventNotifierService, LoanScheduleService loanScheduleService,
            PlatformSecurityContext context) {
        return new InterestPauseWritePlatformServiceImpl(loanTermVariationsRepository, loanRepositoryWrapper, loanAssembler,
                businessEventNotifierService, loanScheduleService, context);
    }

    @Bean
    @ConditionalOnMissingBean(LoanCapitalizedIncomeAmortizationEventService.class)
    public LoanCapitalizedIncomeAmortizationEventService loanCapitalizedIncomeAmortizationEventService(
            BusinessEventNotifierService businessEventNotifierService,
            LoanCapitalizedIncomeAmortizationProcessingService loanCapitalizedIncomeAmortizationProcessingService,
            CapitalizedIncomeAmortizationStrategyService capitalizedIncomeAmortizationStrategyService) {
        return new LoanCapitalizedIncomeAmortizationEventService(businessEventNotifierService,
                loanCapitalizedIncomeAmortizationProcessingService, capitalizedIncomeAmortizationStrategyService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDeferredChargeAmortizationEventService.class)
    public LoanDeferredChargeAmortizationEventService loanDeferredChargeAmortizationEventService(
            final BusinessEventNotifierService businessEventNotifierService,
            final LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService,
            final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanDeferredChargeAmortizationEventService(businessEventNotifierService, loanDeferredChargeAmortizationProcessingService,
                loanDeferredChargeWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanBuyDownFeeAmortizationEventService.class)
    public LoanBuyDownFeeAmortizationEventService loanBuyDownFeeAmortizationEventService(
            BusinessEventNotifierService businessEventNotifierService,
            LoanBuyDownFeeAmortizationProcessingService loanBuyDownFeeAmortizationProcessingService,
            BuyDownFeeAmortizationStrategyService buyDownFeeAmortizationStrategyService) {
        return new LoanBuyDownFeeAmortizationEventService(businessEventNotifierService, loanBuyDownFeeAmortizationProcessingService,
                buyDownFeeAmortizationStrategyService);
    }
}
