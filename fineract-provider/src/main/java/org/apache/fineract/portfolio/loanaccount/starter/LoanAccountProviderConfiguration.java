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

import org.apache.fineract.cob.service.LoanAccountLockService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.holiday.domain.HolidayRepository;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.monetary.domain.ApplicationCurrencyRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.StaffRepository;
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
import org.apache.fineract.portfolio.charge.service.ChargeReadService;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.collateralmanagement.service.LoanCollateralAssembler;
import org.apache.fineract.portfolio.delinquency.service.DelinquencyReadPlatformService;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.service.FundReadPlatformService;
import org.apache.fineract.portfolio.group.domain.GroupRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.contract.LoanNoteWriteService;
import org.apache.fineract.portfolio.loanaccount.domain.GLIMAccountInfoRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountDomainService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAccountService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallmentRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.guarantor.service.GuarantorDomainService;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleAssembler;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleHistoryWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanChargeMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanCollateralManagementMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanMapper;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanTransactionMapper;
import org.apache.fineract.portfolio.loanaccount.repository.LoanBuyDownFeeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanChargeValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDownPaymentTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanForeclosureValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanOfficerValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanUpdateCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.loanaccount.service.GLIMAccountInfoWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.InterestRefundServiceDelegate;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountDataReadServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccountServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualTransactionBusinessEventService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAccrualsProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAmortizationAllocationService;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanAssemblerImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanBalanceService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargePaidByReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanChargeService;
import org.apache.fineract.portfolio.loanaccount.service.LoanClosureWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanClosureWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanCounterService;
import org.apache.fineract.portfolio.loanaccount.service.LoanCounterServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDataReadService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDataReadServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementDetailsAssembler;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDisbursementWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentFeeEventNotifier;
import org.apache.fineract.portfolio.loanaccount.service.LoanDownPaymentHandlerService;
import org.apache.fineract.portfolio.loanaccount.service.LoanFeeRefundService;
import org.apache.fineract.portfolio.loanaccount.service.LoanForeclosureDetailService;
import org.apache.fineract.portfolio.loanaccount.service.LoanIdentifierResolverService;
import org.apache.fineract.portfolio.loanaccount.service.LoanIdentifierResolverServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanJournalEntryPoster;
import org.apache.fineract.portfolio.loanaccount.service.LoanMaximumAmountCalculator;
import org.apache.fineract.portfolio.loanaccount.service.LoanOfficerService;
import org.apache.fineract.portfolio.loanaccount.service.LoanOriginatorLinkingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleMaintenanceWritePlatformService;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleMaintenanceWritePlatformServiceImpl;
import org.apache.fineract.portfolio.loanaccount.service.LoanScheduleService;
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
import org.apache.fineract.portfolio.loanaccount.service.LoanWriteServiceHelper;
import org.apache.fineract.portfolio.loanaccount.service.ReprocessLoanTransactionsService;
import org.apache.fineract.portfolio.loanaccount.service.adjustment.LoanAdjustmentService;
import org.apache.fineract.portfolio.loanaccount.service.schedule.LoanScheduleComponent;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.loanproduct.service.LoanDropdownReadPlatformService;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReadService;
import org.apache.fineract.portfolio.rate.service.RateAssembler;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.domain.PostDatedChecksRepository;
import org.apache.fineract.portfolio.repaymentwithpostdatedchecks.service.RepaymentWithPostDatedChecksAssembler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class LoanAccountProviderConfiguration {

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
    @ConditionalOnMissingBean(LoanClosureWritePlatformService.class)
    public LoanClosureWritePlatformService loanClosureWritePlatformService(LoanTransactionValidator loanTransactionValidator,
            LoanAccountDomainService loanAccountDomainService, LoanNoteWriteService loanNoteWriteService,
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
        return new LoanClosureWritePlatformServiceImpl(loanTransactionValidator, loanAccountDomainService, loanNoteWriteService,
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
    @ConditionalOnMissingBean(LoanOfficerService.class)
    public LoanOfficerService loanOfficerService(LoanOfficerValidator loanOfficerValidator) {
        return new LoanOfficerService(loanOfficerValidator);
    }

    @Bean
    @ConditionalOnMissingBean(LoanAccountService.class)
    public LoanAccountService loanAccountService(LoanRepositoryWrapper loanRepositoryWrapper,
            LoanTransactionRepository loanTransactionRepository,
            LoanRepaymentScheduleInstallmentRepository loanRepaymentScheduleInstallmentRepository) {
        return new LoanAccountServiceImpl(loanRepositoryWrapper, loanTransactionRepository, loanRepaymentScheduleInstallmentRepository);
    }

    @Bean
    @ConditionalOnMissingBean(LoanDeferredChargeAmortizationProcessingService.class)
    public LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService(
            final LoanTransactionRepository loanTransactionRepository,
            final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository,
            final BusinessEventNotifierService businessEventNotifierService, final LoanJournalEntryPoster journalEntryPoster,
            final ExternalIdFactory externalIdFactory, final LoanAmortizationAllocationService loanAmortizationAllocationService,
            final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService) {
        return new LoanDeferredChargeAmortizationProcessingServiceImpl(loanTransactionRepository, loanDeferredChargeBalanceRepository,
                businessEventNotifierService, journalEntryPoster, externalIdFactory, loanAmortizationAllocationService,
                loanDeferredChargeWritePlatformService);
    }
}
