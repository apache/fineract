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
import org.apache.fineract.cob.service.LoanAccountLockService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.TransactionBoundApplicationEventPublisher;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferLoanMappingRepository;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferRepository;
import org.apache.fineract.organisation.holiday.domain.HolidayRepository;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.ApplicationCurrencyRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.organisation.teller.data.CashierTransactionDataValidator;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.account.domain.AccountTransferDetailRepository;
import org.apache.fineract.portfolio.account.domain.StandingInstructionRepository;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.accountdetails.service.AccountDetailsReadPlatformService;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarRepository;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.service.ChargeDropdownReadPlatformService;
import org.apache.fineract.portfolio.charge.service.ChargeReadService;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.collateralmanagement.service.LoanCollateralAssembler;
import org.apache.fineract.portfolio.common.service.DropdownReadPlatformService;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.floatingrates.service.FloatingRatesReadService;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.service.FundReadPlatformService;
import org.apache.fineract.portfolio.group.domain.GroupRepositoryWrapper;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseReadPlatformService;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseReadPlatformServiceImpl;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseWritePlatformService;
import org.apache.fineract.portfolio.interestpauses.service.InterestPauseWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.domain.GLIMAccountInfoRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountDomainService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallmentRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.guarantor.service.GuarantorDomainService;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleGeneratorFactory;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleAssembler;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleHistoryWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanChargeMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanCollateralManagementMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanTransactionMapper;
import org.apache.fineract.portfolio.loanaccount.repository.LoanBuyDownFeeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeWindowHistoryRepository;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanTermVariationsRepository;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationTransitionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeApiJsonValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDisbursementValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDownPaymentTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanForeclosureValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanOfficerValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanRefundValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanUpdateCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.loanaccount.service.BulkLoansReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.BulkLoansReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeAmortizationStrategyService;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.BuyDownFeeWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.CapitalizedIncomeAmortizationStrategyService;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.ILoanUtilService;
import org.apache.fineract.portfolio.loanaccount.service.InterestRefundServiceDelegate;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountDataReadServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualActivityProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualTransactionBusinessEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualTransactionBusinessEventServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualsProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAmortizationAllocationService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAmortizationAllocationServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanApplicationWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanApplicationWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssemblerImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanBuyDownFeeAmortizationProcessingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanCalculateRepaymentPastDueService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCapitalizedIncomeAmortizationProcessingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeAddUpdateWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeCalculationService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargePaidByReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargePaymentService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargePaymentWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeStateService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWaiverWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWriteHelper;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanClosureWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanClosureWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanCounterService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCounterServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeEffectiveRateEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeEffectiveRateService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDataReadServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDetailsAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentFeeEventNotifier;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentHandlerService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentHandlerServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanFeeRefundService;
import org.apache.fineract.portfolio.loanaccount.service.LoanForeclosureDetailService;
import org.apache.fineract.portfolio.loanaccount.service.LoanIdentifierResolverService;
import org.apache.fineract.portfolio.loanaccount.service.LoanIdentifierResolverServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanInstallmentChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanJournalEntryPoster;
import org.apache.fineract.portfolio.loanaccount.service.LoanMaximumAmountCalculator;
import org.apache.fineract.portfolio.loanaccount.service.LoanOfficerService;
import org.apache.fineract.portfolio.loanaccount.service.LoanOriginatorLinkingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanOverdueChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanRefundService;
import org.apache.fineract.portfolio.loanaccount.service.LoanRepaymentScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleGeneratorService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleMaintenanceWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleMaintenanceWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleService;
import org.apache.fineract.portfolio.loanaccount.service.LoanStatusChangePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanStatusChangePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanTemplateReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTemplateReadPlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionDataReadServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionRelationReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransactionWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransferWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanTransferWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanUtilService;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanWriteServiceHelper;
import org.apache.fineract.portfolio.loanaccount.service.ProgressiveLoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.service.ReplayedTransactionBusinessEventService;
import org.apache.fineract.portfolio.loanaccount.service.ReplayedTransactionBusinessEventServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.ReprocessLoanTransactionsService;
import org.apache.fineract.portfolio.loanaccount.service.adjustment.LoanAdjustmentService;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.loanproduct.service.LoanDropdownReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReadService;
import org.apache.fineract.portfolio.rate.service.RateAssembler;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecksRepository;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.service.RepaymentWithPostDatedChecksAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.service.GSIMReadPlatformService;
import org.apache.fineract.portfolio.tax.service.ChargeTaxApplicationService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class LoanAccountConfiguration {

    @Bean
    @ConditionalOnMissingBean(BulkLoansReadPlatformService.class)
    public BulkLoansReadPlatformService bulkLoansReadPlatformServicev(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            AccountDetailsReadPlatformService accountDetailsReadPlatformService) {
        return new BulkLoansReadPlatformServiceImpl(jdbcTemplate, context, accountDetailsReadPlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(GLIMAccountInfoReadPlatformService.class)
    public GLIMAccountInfoReadPlatformService glimAccountInfoReadPlatformService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            AccountDetailsReadPlatformService accountDetailsReadPlatforService) {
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
            LoanRepositoryWrapper loanRepositoryWrapper, NoteRepository noteRepository, LoanAssembler loanAssembler,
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
                loanApplicationValidator, loanRepositoryWrapper, noteRepository, loanAssembler, calendarRepository,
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
    @ConditionalOnMissingBean(LoanAssembler.class)
    public LoanAssembler loanAssembler(FromJsonHelper fromApiJsonHelper, LoanRepositoryWrapper loanRepository,
            LoanProductRepository loanProductRepository, ClientRepositoryWrapper clientRepository, GroupRepositoryWrapper groupRepository,
            FundRepository fundRepository, StaffRepository staffRepository, CodeValueRepositoryWrapper codeValueRepository,
            LoanScheduleAssembler loanScheduleAssembler, LoanChargeAssembler loanChargeAssembler,
            LoanCollateralAssembler collateralAssembler,
            LoanRepaymentScheduleTransactionProcessorFactory loanRepaymentScheduleTransactionProcessorFactory,
            HolidayRepository holidayRepository, ConfigurationDomainService configurationDomainService,
            WorkingDaysRepositoryWrapper workingDaysRepository, RateAssembler rateAssembler, ExternalIdFactory externalIdFactory,
            AccountNumberFormatRepositoryWrapper accountNumberFormatRepository, GLIMAccountInfoRepository glimRepository,
            AccountNumberGeneratorService accountNumberGenerator, GLIMAccountInfoWritePlatformService glimAccountInfoWritePlatformService,
            LoanCollateralAssembler loanCollateralAssembler, LoanDisbursementDetailsAssembler loanDisbursementDetailsAssembler,
            LoanChargeMapper loanChargeMapper, LoanCollateralManagementMapper loanCollateralManagementMapper,
            LoanAccrualsProcessingService loanAccrualsProcessingService, LoanDisbursementService loanDisbursementService,
            LoanChargeService loanChargeService, LoanOfficerService loanOfficerService, LoanScheduleComponent loanSchedule,
            LoanScheduleService loanScheduleService, LoanUtilService loanUtilService) {
        return new LoanAssemblerImpl(fromApiJsonHelper, loanRepository, loanProductRepository, clientRepository, groupRepository,
                fundRepository, staffRepository, codeValueRepository, loanScheduleAssembler, loanChargeAssembler, collateralAssembler,
                loanRepaymentScheduleTransactionProcessorFactory, holidayRepository, configurationDomainService, workingDaysRepository,
                rateAssembler, externalIdFactory, accountNumberFormatRepository, glimRepository, accountNumberGenerator,
                glimAccountInfoWritePlatformService, loanCollateralAssembler, loanDisbursementDetailsAssembler, loanChargeMapper,
                loanCollateralManagementMapper, loanAccrualsProcessingService, loanDisbursementService, loanChargeService,
                loanOfficerService, loanSchedule, loanScheduleService, loanUtilService);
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
            LoanChargeWriteHelper loanChargeWriteHelper, LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository,
            LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService,
            LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService) {
        return new LoanChargeWaiverWritePlatformService(loanChargeApiJsonValidator, loanAssembler, businessEventNotifierService,
                loanTransactionRepository, loanRepositoryWrapper, loanAccountDomainService, loanUtilService, loanChargeReadPlatformService,
                loanLifecycleStateMachine, externalIdFactory, loanAccrualsProcessingService, loanChargeValidator, loanScheduleService,
                reprocessLoanTransactionsService, loanJournalEntryPoster, loanChargeWriteHelper, loanDeferredChargeBalanceRepository,
                loanDeferredChargeWritePlatformService, loanDeferredChargeAmortizationProcessingService);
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
            ExternalIdFactory externalIdFactory, AccountTransferDetailRepository accountTransferDetailRepository,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, NoteRepository noteRepository,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator, LoanChargeValidator loanChargeValidator,
            LoanScheduleService loanScheduleService, ReprocessLoanTransactionsService reprocessLoanTransactionsService,
            LoanAccountService loanAccountService, LoanJournalEntryPoster loanJournalEntryPoster,
            LoanChargeWriteHelper loanChargeWriteHelper, LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanChargePaymentWritePlatformService(loanChargeApiJsonValidator, loanAssembler, businessEventNotifierService,
                accountTransfersWritePlatformService, loanAccountDomainService, loanTransactionWritePlatformService, loanUtilService,
                loanLifecycleStateMachine, accountAssociationsReadPlatformService, fromApiJsonHelper, externalIdFactory,
                accountTransferDetailRepository, paymentDetailWritePlatformService, noteRepository, loanDownPaymentTransactionValidator,
                loanChargeValidator, loanScheduleService, reprocessLoanTransactionsService, loanAccountService, loanJournalEntryPoster,
                loanChargeWriteHelper, loanDeferredChargeWritePlatformService);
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
    @ConditionalOnMissingBean(LoanIdentifierResolverService.class)
    public LoanIdentifierResolverService loanIdentifierResolverService(LoanRepositoryWrapper loanRepositoryWrapper,
            LoanTransactionRepository loanTransactionRepository, JdbcTemplate jdbcTemplate) {
        return new LoanIdentifierResolverServiceImpl(loanRepositoryWrapper, loanTransactionRepository, jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDisbursementDataReadService.class)
    public LoanDisbursementDataReadService loanDisbursementDataReadService(JdbcTemplate jdbcTemplate,
            DatabaseSpecificSQLGenerator sqlGenerator) {
        return new LoanDisbursementDataReadServiceImpl(jdbcTemplate, sqlGenerator);
    }

    @Bean
    @ConditionalOnMissingBean(LoanTransactionDataReadService.class)
    public LoanTransactionDataReadService loanTransactionDataReadService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            DatabaseSpecificSQLGenerator sqlGenerator, LoanTransactionRepository loanTransactionRepository,
            LoanChargePaidByReadService loanChargePaidByReadService, LoanTransactionRelationReadService loanTransactionRelationReadService,
            LoanTransactionMapper loanTransactionMapper) {
        return new LoanTransactionDataReadServiceImpl(jdbcTemplate, context, sqlGenerator, loanTransactionRepository,
                loanChargePaidByReadService, loanTransactionRelationReadService, loanTransactionMapper);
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
            LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository,
            LoanRepaymentScheduleService loanRepaymentScheduleService, LoanAccountDataReadService loanAccountDataReadService,
            LoanTemplateReadPlatformService loanTemplateReadPlatformService, LoanIdentifierResolverService loanIdentifierResolverService,
            LoanDisbursementDataReadService loanDisbursementDataReadService,
            LoanTransactionDataReadService loanTransactionDataReadService) {
        return new LoanReadPlatformServiceImpl(jdbcTemplate, context, loanRepositoryWrapper, loanProductReadPlatformService,
                clientReadPlatformService, groupReadPlatformService, calendarReadPlatformService, staffReadPlatformService,
                paginationHelper, floatingRatesReadPlatformService, configurationDomainService, columnValidator, sqlGenerator,
                delinquencyReadPlatformService, loanTransactionRepository, loanChargePaidByReadService, loanTransactionRelationReadService,
                loanTransactionMapper, loanCapitalizedIncomeBalanceRepository, loanRepaymentScheduleService, loanAccountDataReadService,
                loanTemplateReadPlatformService, loanIdentifierResolverService, loanDisbursementDataReadService,
                loanTransactionDataReadService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanAccountDataReadService.class)
    public LoanAccountDataReadService loanAccountDataReadService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            DatabaseSpecificSQLGenerator sqlGenerator, DelinquencyReadPlatformService delinquencyReadPlatformService) {
        return new LoanAccountDataReadServiceImpl(jdbcTemplate, context, sqlGenerator, delinquencyReadPlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanTemplateReadPlatformService.class)
    public LoanTemplateReadPlatformService loanTemplateReadPlatformService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            LoanRepositoryWrapper loanRepositoryWrapper, ApplicationCurrencyRepositoryWrapper applicationCurrencyRepository,
            LoanProductReadPlatformService loanProductReadPlatformService, LoanDropdownReadPlatformService loanDropdownReadPlatformService,
            FundReadPlatformService fundReadPlatformService, ChargeReadService chargeReadService,
            CodeValueReadPlatformService codeValueReadPlatformService, PaymentTypeReadService paymentTypeReadPlatformService,
            LoanUtilService loanUtilService, AccountDetailsReadPlatformService accountDetailsReadPlatformService,
            DatabaseSpecificSQLGenerator sqlGenerator, DelinquencyReadPlatformService delinquencyReadPlatformService,
            LoanForeclosureValidator loanForeclosureValidator, LoanTransactionProcessingService loadTransactionProcessingService,
            LoanForeclosureDetailService loanForeclosureDetailService,
            LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository,
            LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository,
            @Lazy InterestRefundServiceDelegate interestRefundServiceDelegate, LoanMaximumAmountCalculator loanMaximumAmountCalculator,
            LoanAccountDataReadService loanAccountDataReadService) {
        return new LoanTemplateReadPlatformServiceImpl(jdbcTemplate, context, loanRepositoryWrapper, applicationCurrencyRepository,
                loanProductReadPlatformService, loanDropdownReadPlatformService, fundReadPlatformService, chargeReadService,
                codeValueReadPlatformService, paymentTypeReadPlatformService, loanUtilService, accountDetailsReadPlatformService,
                sqlGenerator, delinquencyReadPlatformService, loanForeclosureValidator, loadTransactionProcessingService,
                loanForeclosureDetailService, loanCapitalizedIncomeBalanceRepository, loanBuyDownFeeBalanceRepository,
                interestRefundServiceDelegate, loanMaximumAmountCalculator, loanAccountDataReadService);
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
            CalendarReadPlatformService calendarReadPlatformService, NoteRepository noteRepository) {
        return new LoanUtilService(applicationCurrencyRepository, calendarInstanceRepository, configurationDomainService, holidayRepository,
                workingDaysRepository, loanScheduleFactory, floatingRatesReadPlatformService, calendarReadPlatformService, noteRepository);
    }

    @Bean
    @ConditionalOnMissingBean(BuyDownFeePlatformService.class)
    public BuyDownFeePlatformService buyDownFeePlatformService(ProgressiveLoanTransactionValidator loanTransactionValidator,
            LoanAssembler loanAssembler, LoanTransactionRepository loanTransactionRepository,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, LoanJournalEntryPoster loanJournalEntryPoster,
            ExternalIdFactory externalIdFactory, LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository,
            BusinessEventNotifierService businessEventNotifierService, CodeValueRepository codeValueRepository,
            TransactionBoundApplicationEventPublisher eventPublisher, ILoanUtilService loanUtilService) {
        return new BuyDownFeeWritePlatformServiceImpl(loanTransactionValidator, loanAssembler, loanTransactionRepository,
                paymentDetailWritePlatformService, loanJournalEntryPoster, externalIdFactory, loanBuyDownFeeBalanceRepository,
                businessEventNotifierService, codeValueRepository, eventPublisher, loanUtilService);
    }

    @Bean
    @ConditionalOnMissingBean(BuyDownFeeReadPlatformService.class)
    public BuyDownFeeReadPlatformService buyDownFeeReadPlatformService(
            final LoanBuyDownFeeBalanceRepository loanBuyDownFeeBalanceRepository, final LoanRepository loanRepository) {
        return new BuyDownFeeReadPlatformServiceImpl(loanBuyDownFeeBalanceRepository, loanRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanTransactionWritePlatformService.class)
    public LoanTransactionWritePlatformService loanTransactionWritePlatformService(LoanTransactionValidator loanTransactionValidator,
            LoanAccountDomainService loanAccountDomainService, LoanTransactionRepository loanTransactionRepository,
            LoanAssembler loanAssembler, PaymentDetailWritePlatformService paymentDetailWritePlatformService,
            AccountTransfersReadPlatformService accountTransfersReadPlatformService,
            BusinessEventNotifierService businessEventNotifierService, LoanUtilService loanUtilService,
            LoanLifecycleStateMachine loanLifecycleStateMachine, ExternalIdFactory externalIdFactory,
            LoanAccrualsProcessingService loanAccrualsProcessingService, LoanScheduleService loanScheduleService,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanAccountService loanAccountService,
            LoanJournalEntryPoster journalEntryPoster, LoanTransactionProcessingService loanTransactionProcessingService,
            final LoanBalanceService loanBalanceService, LoanReadPlatformService loanReadPlatformService,
            GLIMAccountInfoRepository glimRepository, LoanAdjustmentService loanAdjustmentService,
            GuarantorDomainService guarantorDomainService, LoanTransactionAssembler loanTransactionAssembler,
            LoanTransactionRelationRepository loanTransactionRelationRepository, LoanTransactionService loanTransactionService,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator,
            LoanDownPaymentHandlerService loanDownPaymentHandlerService, LoanFeeRefundService loanFeeRefundService) {
        return new LoanTransactionWritePlatformServiceImpl(loanTransactionValidator, loanAccountDomainService, loanTransactionRepository,
                loanAssembler, paymentDetailWritePlatformService, accountTransfersReadPlatformService, businessEventNotifierService,
                loanUtilService, loanLifecycleStateMachine, externalIdFactory, loanAccrualsProcessingService, loanScheduleService,
                reprocessLoanTransactionsService, loanAccountService, journalEntryPoster, loanTransactionProcessingService,
                loanBalanceService, loanReadPlatformService, glimRepository, loanAdjustmentService, guarantorDomainService,
                loanTransactionAssembler, loanTransactionRelationRepository, loanTransactionService, loanDownPaymentTransactionValidator,
                loanDownPaymentHandlerService, loanFeeRefundService);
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
    @ConditionalOnMissingBean(LoanClosureWritePlatformService.class)
    public LoanClosureWritePlatformService loanClosureWritePlatformService(LoanTransactionValidator loanTransactionValidator,
            LoanAccountDomainService loanAccountDomainService, NoteRepository noteRepository,
            LoanTransactionRepository loanTransactionRepository, LoanAssembler loanAssembler, FromJsonHelper fromApiJsonHelper,
            LoanScheduleHistoryWritePlatformService loanScheduleHistoryWritePlatformService,
            BusinessEventNotifierService businessEventNotifierService, LoanUtilService loanUtilService,
            EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService,
            CodeValueRepositoryWrapper codeValueRepository, LoanRepository loanRepository, LoanAccountService loanAccountService,
            LoanLifecycleStateMachine loanLifecycleStateMachine, ExternalIdFactory externalIdFactory,
            LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator, LoanDisbursementService loanDisbursementService,
            LoanScheduleService loanScheduleService, LoanChargeValidator loanChargeValidator,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanJournalEntryPoster journalEntryPoster,
            LoanTransactionProcessingService loanTransactionProcessingService, final LoanBalanceService loanBalanceService,
            LoanDownPaymentFeeEventNotifier loanDownPaymentFeeEventNotifier, LoanWriteServiceHelper loanWriteServiceHelper,
            LoanCounterService loanCounterService) {
        return new LoanClosureWritePlatformServiceImpl(loanTransactionValidator, loanAccountDomainService, noteRepository,
                loanTransactionRepository, loanAssembler, fromApiJsonHelper, loanScheduleHistoryWritePlatformService,
                businessEventNotifierService, loanUtilService, entityDatatableChecksWritePlatformService, codeValueRepository,
                loanRepository, loanAccountService, loanLifecycleStateMachine, externalIdFactory, loanAccrualsProcessingService,
                loanDownPaymentTransactionValidator, loanDisbursementService, loanScheduleService, loanChargeValidator,
                reprocessLoanTransactionsService, journalEntryPoster, loanTransactionProcessingService, loanBalanceService,
                loanDownPaymentFeeEventNotifier, loanWriteServiceHelper, loanCounterService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanTransferWritePlatformService.class)
    public LoanTransferWritePlatformService loanTransferWritePlatformService(LoanTransactionValidator loanTransactionValidator,
            LoanUpdateCommandFromApiJsonDeserializer loanUpdateCommandFromApiJsonDeserializer,
            LoanTransactionRepository loanTransactionRepository, LoanAssembler loanAssembler,
            BusinessEventNotifierService businessEventNotifierService, LoanUtilService loanUtilService,
            LoanLifecycleStateMachine loanLifecycleStateMachine, LoanAccountLockService loanAccountLockService,
            ExternalIdFactory externalIdFactory, LoanOfficerValidator loanOfficerValidator, LoanOfficerService loanOfficerService,
            LoanJournalEntryPoster journalEntryPoster, LoanWriteServiceHelper loanWriteServiceHelper) {
        return new LoanTransferWritePlatformServiceImpl(loanTransactionValidator, loanUpdateCommandFromApiJsonDeserializer,
                loanTransactionRepository, loanAssembler, businessEventNotifierService, loanUtilService, loanLifecycleStateMachine,
                loanAccountLockService, externalIdFactory, loanOfficerValidator, loanOfficerService, journalEntryPoster,
                loanWriteServiceHelper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanScheduleMaintenanceWritePlatformService.class)
    public LoanScheduleMaintenanceWritePlatformService loanScheduleMaintenanceWritePlatformService(
            LoanRepositoryWrapper loanRepositoryWrapper, LoanAssembler loanAssembler, HolidayRepositoryWrapper holidayRepository,
            ConfigurationDomainService configurationDomainService, WorkingDaysRepositoryWrapper workingDaysRepository,
            BusinessEventNotifierService businessEventNotifierService, LoanUtilService loanUtilService,
            LoanAccountService loanAccountService, LoanAccrualTransactionBusinessEventService loanAccrualTransactionBusinessEventService,
            LoanAccrualsProcessingService loanAccrualsProcessingService, LoanScheduleService loanScheduleService,
            final LoanBalanceService loanBalanceService, LoanWriteServiceHelper loanWriteServiceHelper) {
        return new LoanScheduleMaintenanceWritePlatformServiceImpl(loanRepositoryWrapper, loanAssembler, holidayRepository,
                configurationDomainService, workingDaysRepository, businessEventNotifierService, loanUtilService, loanAccountService,
                loanAccrualTransactionBusinessEventService, loanAccrualsProcessingService, loanScheduleService, loanBalanceService,
                loanWriteServiceHelper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDisbursementWritePlatformService.class)
    public LoanDisbursementWritePlatformService loanDisbursementWritePlatformService(LoanTransactionValidator loanTransactionValidator,
            LoanAccountDomainService loanAccountDomainService, LoanTransactionRepository loanTransactionRepository,
            LoanAssembler loanAssembler, CalendarInstanceRepository calendarInstanceRepository,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, ConfigurationDomainService configurationDomainService,
            AccountTransfersWritePlatformService accountTransfersWritePlatformService,
            AccountAssociationsReadPlatformService accountAssociationsReadPlatformService, LoanReadPlatformService loanReadPlatformService,
            FromJsonHelper fromApiJsonHelper, CalendarRepository calendarRepository, LoanApplicationValidator loanApplicationValidator,
            AccountAssociationsRepository accountAssociationRepository, AccountTransferDetailRepository accountTransferDetailRepository,
            BusinessEventNotifierService businessEventNotifierService, LoanUtilService loanUtilService,
            CashierTransactionDataValidator cashierTransactionDataValidator, GLIMAccountInfoRepository glimRepository,
            LoanRepository loanRepository, RepaymentWithPostDatedChecksAssembler repaymentWithPostDatedChecksAssembler,
            PostDatedChecksRepository postDatedChecksRepository, LoanLifecycleStateMachine loanLifecycleStateMachine,
            ExternalIdFactory externalIdFactory, LoanDownPaymentHandlerService loanDownPaymentHandlerService,
            LoanAccrualsProcessingService loanAccrualsProcessingService,
            LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator, LoanDisbursementService loanDisbursementService,
            LoanScheduleService loanScheduleService, LoanChargeValidator loanChargeValidator,
            ReprocessLoanTransactionsService reprocessLoanTransactionsService, LoanJournalEntryPoster journalEntryPoster,
            LoanBalanceService loanBalanceService, LoanOriginatorLinkingService loanOriginatorLinkingService,
            LoanChargeService loanChargeService, LoanDownPaymentFeeEventNotifier loanDownPaymentFeeEventNotifier,
            LoanAccountService loanAccountService, LoanWriteServiceHelper loanWriteServiceHelper, LoanCounterService loanCounterService,
            LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService,
            StandingInstructionRepository standingInstructionRepository,
            LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService) {
        return new LoanDisbursementWritePlatformServiceImpl(loanTransactionValidator, loanAccountDomainService, loanTransactionRepository,
                loanAssembler, calendarInstanceRepository, paymentDetailWritePlatformService, configurationDomainService,
                accountTransfersWritePlatformService, accountAssociationsReadPlatformService, loanReadPlatformService, fromApiJsonHelper,
                calendarRepository, loanApplicationValidator, accountAssociationRepository, accountTransferDetailRepository,
                businessEventNotifierService, loanUtilService, cashierTransactionDataValidator, glimRepository, loanRepository,
                repaymentWithPostDatedChecksAssembler, postDatedChecksRepository, loanLifecycleStateMachine, externalIdFactory,
                loanDownPaymentHandlerService, loanAccrualsProcessingService, loanDownPaymentTransactionValidator, loanDisbursementService,
                loanScheduleService, loanChargeValidator, reprocessLoanTransactionsService, journalEntryPoster, loanBalanceService,
                loanOriginatorLinkingService, loanChargeService, loanDownPaymentFeeEventNotifier, loanAccountService,
                loanWriteServiceHelper, loanCounterService, loanDeferredChargeWritePlatformService, standingInstructionRepository,
                loanDeferredChargeAmortizationProcessingService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanCounterService.class)
    public LoanCounterService loanCounterService(LoanRepositoryWrapper loanRepositoryWrapper) {
        return new LoanCounterServiceImpl(loanRepositoryWrapper);
    }

    @Bean
    @ConditionalOnMissingBean(LoanWriteServiceHelper.class)
    public LoanWriteServiceHelper loanWriteServiceHelper(PlatformSecurityContext context, LoanRepositoryWrapper loanRepositoryWrapper,
            LoanScheduleHistoryWritePlatformService loanScheduleHistoryWritePlatformService, LoanMapper loanMapper) {
        return new LoanWriteServiceHelper(context, loanRepositoryWrapper, loanScheduleHistoryWritePlatformService, loanMapper);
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
    public LoanChargeService loanChargeService(final LoanChargeCalculationService loanChargeCalculationService,
            final LoanInstallmentChargeService loanInstallmentChargeService, final LoanChargePaymentService loanChargePaymentService,
            final LoanChargeStateService loanChargeStateService) {
        return new LoanChargeService(loanChargeCalculationService, loanInstallmentChargeService, loanChargePaymentService,
                loanChargeStateService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeCalculationService.class)
    public LoanChargeCalculationService loanChargeCalculationService(final LoanScheduleGeneratorService loanScheduleGeneratorService) {
        return new LoanChargeCalculationService(loanScheduleGeneratorService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargePaymentService.class)
    public LoanChargePaymentService loanChargePaymentService(final LoanChargeValidator loanChargeValidator,
            final LoanTransactionProcessingService loanTransactionProcessingService,
            final LoanLifecycleStateMachine loanLifecycleStateMachine) {
        return new LoanChargePaymentService(loanChargeValidator, loanTransactionProcessingService, loanLifecycleStateMachine);
    }

    @Bean
    @ConditionalOnMissingBean(LoanChargeStateService.class)
    public LoanChargeStateService loanChargeStateService(final LoanChargeValidator loanChargeValidator,
            final ChargeTaxApplicationService chargeTaxApplicationService, final LoanBalanceService loanBalanceService,
            final LoanLifecycleStateMachine loanLifecycleStateMachine, final LoanChargeCalculationService loanChargeCalculationService,
            final LoanInstallmentChargeService loanInstallmentChargeService) {
        return new LoanChargeStateService(loanChargeValidator, chargeTaxApplicationService, loanBalanceService, loanLifecycleStateMachine,
                loanChargeCalculationService, loanInstallmentChargeService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanInstallmentChargeService.class)
    public LoanInstallmentChargeService loanInstallmentChargeService() {
        return new LoanInstallmentChargeService();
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
    @ConditionalOnMissingBean(LoanOfficerService.class)
    public LoanOfficerService loanOfficerService(LoanOfficerValidator loanOfficerValidator) {
        return new LoanOfficerService(loanOfficerValidator);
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
    @ConditionalOnMissingBean(LoanAccountService.class)
    public LoanAccountService loanAccountService(LoanRepositoryWrapper loanRepositoryWrapper,
            LoanTransactionRepository loanTransactionRepository,
            LoanRepaymentScheduleInstallmentRepository loanRepaymentScheduleInstallmentRepository) {
        return new LoanAccountServiceImpl(loanRepositoryWrapper, loanTransactionRepository, loanRepaymentScheduleInstallmentRepository);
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
    @ConditionalOnMissingBean(LoanDeferredChargeAmortizationProcessingService.class)
    public LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService(
            final LoanTransactionRepository loanTransactionRepository,
            final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository,
            final BusinessEventNotifierService businessEventNotifierService, final LoanJournalEntryPoster journalEntryPoster,
            final ExternalIdFactory externalIdFactory, final LoanAmortizationAllocationService loanAmortizationAllocationService,
            final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService,
            final ExternalAssetOwnerTransferRepository externalAssetOwnerTransferRepository,
            final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository,
            final LoanDeferredChargeWindowHistoryRepository loanDeferredChargeWindowHistoryRepository,
            final LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService) {
        return new LoanDeferredChargeAmortizationProcessingServiceImpl(loanTransactionRepository, loanDeferredChargeBalanceRepository,
                businessEventNotifierService, journalEntryPoster, externalIdFactory, loanAmortizationAllocationService,
                loanDeferredChargeWritePlatformService, externalAssetOwnerTransferRepository, loanAmortizationAllocationMappingRepository,
                loanDeferredChargeWindowHistoryRepository, loanDeferredChargeEffectiveRateService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDeferredChargeEffectiveRateService.class)
    public LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService(
            final org.apache.fineract.portfolio.loanaccount.repository.LoanEffectiveRateCalculationRepository calculationRepository,
            final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository,
            final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository,
            final LoanAmortizationAllocationService loanAmortizationAllocationService,
            final org.apache.fineract.portfolio.loanaccount.service.LoanPlannedCashFlowReader plannedCashFlowReader) {
        return new LoanDeferredChargeEffectiveRateService(calculationRepository, loanDeferredChargeBalanceRepository,
                loanAmortizationAllocationMappingRepository, loanAmortizationAllocationService, plannedCashFlowReader);
    }

    // Listeners run in registration order: the fee refund has to be split before the effective rate is solved again.
    @Bean
    @DependsOn("loanDeferredChargeAmortizationEventService")
    @ConditionalOnMissingBean(LoanDeferredChargeEffectiveRateEventService.class)
    public LoanDeferredChargeEffectiveRateEventService loanDeferredChargeEffectiveRateEventService(
            final BusinessEventNotifierService businessEventNotifierService,
            final LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService) {
        return new LoanDeferredChargeEffectiveRateEventService(businessEventNotifierService, loanDeferredChargeEffectiveRateService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDeferredChargeReadPlatformService.class)
    public LoanDeferredChargeReadPlatformService loanDeferredChargeReadPlatformService(final LoanRepositoryWrapper loanRepository,
            final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository, final LoanChargeRepository loanChargeRepository,
            final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository,
            final LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService) {
        return new LoanDeferredChargeReadPlatformServiceImpl(loanRepository, loanDeferredChargeBalanceRepository, loanChargeRepository,
                loanAmortizationAllocationMappingRepository, loanDeferredChargeEffectiveRateService);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDeferredChargeAmortizationEventService.class)
    public LoanDeferredChargeAmortizationEventService loanDeferredChargeAmortizationEventService(
            final BusinessEventNotifierService businessEventNotifierService,
            final LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService,
            final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository,
            final ExternalAssetOwnerTransferLoanMappingRepository externalAssetOwnerTransferLoanMappingRepository,
            final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanDeferredChargeAmortizationEventService(businessEventNotifierService, loanDeferredChargeAmortizationProcessingService,
                loanDeferredChargeBalanceRepository, externalAssetOwnerTransferLoanMappingRepository,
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
}
