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
package org.apache.fineract.portfolio.savings.starter;

import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.accounting.producttoaccountmapping.service.ProductToGLAccountMappingWritePlatformService;
import org.apache.fineract.commands.service.CommandProcessingService;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.data.PaginationParametersDataValidator;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.DataTableValidator;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableReadService;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksReadService;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.dataqueries.service.GenericDataService;
import org.apache.fineract.infrastructure.entityaccess.service.FineractEntityAccessUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.holiday.domain.HolidayRepositoryWrapper;
import org.apache.fineract.organisation.staff.domain.StaffRepositoryWrapper;
import org.apache.fineract.organisation.staff.service.StaffReadService;
import org.apache.fineract.organisation.workingdays.domain.WorkingDaysRepositoryWrapper;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.account.domain.StandingInstructionRepository;
import org.apache.fineract.portfolio.account.service.AccountAssociationsReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersReadPlatformService;
import org.apache.fineract.portfolio.account.service.AccountTransfersWritePlatformService;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.service.ChargeDropdownReadPlatformService;
import org.apache.fineract.portfolio.charge.service.ChargeReadService;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.common.service.DropdownReadPlatformService;
import org.apache.fineract.portfolio.group.domain.GroupRepository;
import org.apache.fineract.portfolio.group.domain.GroupRepositoryWrapper;
import org.apache.fineract.portfolio.group.service.GroupReadPlatformService;
import org.apache.fineract.portfolio.interestratechart.service.InterestIncentiveDropdownReadService;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartAssembler;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartDropdownReadService;
import org.apache.fineract.portfolio.interestratechart.service.InterestRateChartReadService;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReadService;
import org.apache.fineract.portfolio.savings.data.DepositAccountDataValidator;
import org.apache.fineract.portfolio.savings.data.DepositAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.data.DepositProductDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsAccountChargeDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsAccountDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionDataValidator;
import org.apache.fineract.portfolio.savings.data.SavingsProductDataValidator;
import org.apache.fineract.portfolio.savings.domain.DepositAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.DepositAccountDomainService;
import org.apache.fineract.portfolio.savings.domain.DepositAccountOnHoldTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.DepositProductAssembler;
import org.apache.fineract.portfolio.savings.domain.FixedDepositAccountRepository;
import org.apache.fineract.portfolio.savings.domain.FixedDepositProductRepository;
import org.apache.fineract.portfolio.savings.domain.GSIMRepositoy;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositAccountRepository;
import org.apache.fineract.portfolio.savings.domain.RecurringDepositProductRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChargeAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountChargeRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsHelper;
import org.apache.fineract.portfolio.savings.domain.SavingsProductAssembler;
import org.apache.fineract.portfolio.savings.domain.SavingsProductRepository;
import org.apache.fineract.portfolio.savings.service.DepositAccountClosureWritePlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.DepositAccountInterestCalculationServiceImpl;
import org.apache.fineract.portfolio.savings.service.DepositAccountInterestRateChartReadPlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountInterestRateChartReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.DepositAccountOnHoldTransactionReadPlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountOnHoldTransactionReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.DepositAccountPreMatureCalculationPlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountPreMatureCalculationPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.DepositAccountReadPlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.DepositAccountTransactionWritePlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountWriteHelper;
import org.apache.fineract.portfolio.savings.service.DepositAccountWritePlatformService;
import org.apache.fineract.portfolio.savings.service.DepositAccountWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.DepositApplicationProcessWritePlatformService;
import org.apache.fineract.portfolio.savings.service.DepositApplicationProcessWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.DepositProductReadPlatformService;
import org.apache.fineract.portfolio.savings.service.DepositProductReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.DepositsDropdownReadPlatformService;
import org.apache.fineract.portfolio.savings.service.DepositsDropdownReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.FixedDepositAccountWritePlatformService;
import org.apache.fineract.portfolio.savings.service.FixedDepositProductWritePlatformService;
import org.apache.fineract.portfolio.savings.service.FixedDepositProductWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.GSIMReadPlatformService;
import org.apache.fineract.portfolio.savings.service.GSIMReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.GroupSavingsIndividualMonitoringWritePlatformService;
import org.apache.fineract.portfolio.savings.service.GroupSavingsIndividualMonitoringWritePlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.RecurringDepositAccountWritePlatformService;
import org.apache.fineract.portfolio.savings.service.RecurringDepositProductWritePlatformService;
import org.apache.fineract.portfolio.savings.service.RecurringDepositProductWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountActivationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountActivationServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountApplicationTransitionApiJsonValidator;
import org.apache.fineract.portfolio.savings.service.SavingsAccountApplicationTransitionValidator;
import org.apache.fineract.portfolio.savings.service.SavingsAccountChargeReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountChargeReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountChargeWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountHoldBlockWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestCalculationServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingReadService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingReadServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestPostingServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountInterestWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountLifecycleWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountPostInterestServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTemplateReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTemplateReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTransactionReadService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTransactionReadServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsAccountTransactionWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWriteHelper;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.SavingsApplicationProcessWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsApplicationProcessWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.SavingsDropdownReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsDropdownReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformServiceImpl;
import org.apache.fineract.portfolio.savings.service.SavingsProductWritePlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductWritePlatformServiceJpaRepositoryImpl;
import org.apache.fineract.portfolio.savings.service.SavingsSchedularInterestPoster;
import org.apache.fineract.portfolio.savings.service.SavingsSchedularInterestPosterTask;
import org.apache.fineract.portfolio.savings.service.search.SavingsAccountTransactionSearchService;
import org.apache.fineract.portfolio.savings.service.search.SavingsAccountTransactionsSearchServiceImpl;
import org.apache.fineract.portfolio.search.service.SearchUtil;
import org.apache.fineract.useradministration.domain.AppUserRepositoryWrapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class SavingsConfiguration {

    @Bean
    @ConditionalOnMissingBean(SavingsAccountTransactionSearchService.class)
    public SavingsAccountTransactionSearchService savingsAccountTransactionSearchService(PlatformSecurityContext context,
            GenericDataService genericDataService, DatabaseSpecificSQLGenerator sqlGenerator, DatatableReadService datatableService,
            DataTableValidator dataTableValidator, JdbcTemplate jdbcTemplate, SearchUtil searchUtil) {
        return new SavingsAccountTransactionsSearchServiceImpl(context, genericDataService, sqlGenerator, datatableService,
                dataTableValidator, jdbcTemplate, searchUtil);
    }

    @Bean
    public DepositAccountInterestRateChartReadPlatformServiceImpl.DepositAccountInterestRateChartExtractor depositAccountInterestRateChartExtractor(
            DatabaseSpecificSQLGenerator sqlGenerator) {
        return new DepositAccountInterestRateChartReadPlatformServiceImpl.DepositAccountInterestRateChartExtractor(sqlGenerator);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountInterestRateChartReadPlatformService.class)
    public DepositAccountInterestRateChartReadPlatformService depositAccountInterestRateChartReadService(PlatformSecurityContext context,
            JdbcTemplate jdbcTemplate,
            DepositAccountInterestRateChartReadPlatformServiceImpl.DepositAccountInterestRateChartExtractor chartExtractor,
            InterestRateChartDropdownReadService chartDropdownReadPlatformService,
            InterestIncentiveDropdownReadService interestIncentiveDropdownReadPlatformService,
            CodeValueReadPlatformService codeValueReadPlatformService) {
        return new DepositAccountInterestRateChartReadPlatformServiceImpl(context, jdbcTemplate, chartExtractor,
                chartDropdownReadPlatformService, interestIncentiveDropdownReadPlatformService, codeValueReadPlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountOnHoldTransactionReadPlatformService.class)
    public DepositAccountOnHoldTransactionReadPlatformService depositAccountOnHoldTransactionReadPlatformService(JdbcTemplate jdbcTemplate,
            ColumnValidator columnValidator, DatabaseSpecificSQLGenerator sqlGenerator, PaginationHelper paginationHelper) {
        return new DepositAccountOnHoldTransactionReadPlatformServiceImpl(jdbcTemplate, sqlGenerator, columnValidator, paginationHelper);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountPreMatureCalculationPlatformService.class)
    public DepositAccountPreMatureCalculationPlatformService depositAccountPreMatureCalculationPlatformService(
            FromJsonHelper fromJsonHelper, DepositAccountInterestCalculationService depositAccountInterestCalculationService,
            DepositAccountTransactionDataValidator depositAccountTransactionDataValidator, DepositAccountAssembler depositAccountAssembler,
            SavingsAccountReadPlatformService savingsAccountReadPlatformService, ConfigurationDomainService configurationDomainService,
            PaymentTypeReadService paymentTypeReadPlatformService) {
        return new DepositAccountPreMatureCalculationPlatformServiceImpl(fromJsonHelper, depositAccountInterestCalculationService,
                depositAccountTransactionDataValidator, depositAccountAssembler, savingsAccountReadPlatformService,
                configurationDomainService, paymentTypeReadPlatformService);

    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountReadPlatformService.class)
    public DepositAccountReadPlatformService depositAccountReadPlatformService(PlatformSecurityContext context, JdbcTemplate jdbcTemplate,
            DepositAccountInterestRateChartReadPlatformService chartReadPlatformService,
            InterestRateChartReadService productChartReadPlatformService,
            PaginationParametersDataValidator paginationParametersDataValidator, DatabaseSpecificSQLGenerator sqlGenerator,
            PaginationHelper paginationHelper, ClientReadPlatformService clientReadPlatformService,
            GroupReadPlatformService groupReadPlatformService, DepositProductReadPlatformService depositProductReadPlatformService,
            SavingsDropdownReadPlatformService savingsDropdownReadPlatformService, ChargeReadService chargeReadService,
            StaffReadService staffReadPlatformService, DepositsDropdownReadPlatformService depositsDropdownReadPlatformService,
            SavingsAccountReadPlatformService savingsAccountReadPlatformService, DropdownReadPlatformService dropdownReadPlatformService,
            CalendarReadPlatformService calendarReadPlatformService, PaymentTypeReadService paymentTypeReadPlatformService) {
        return new DepositAccountReadPlatformServiceImpl(context, jdbcTemplate, chartReadPlatformService, productChartReadPlatformService,
                paginationParametersDataValidator, sqlGenerator, paginationHelper, clientReadPlatformService, groupReadPlatformService,
                depositProductReadPlatformService, savingsDropdownReadPlatformService, chargeReadService, staffReadPlatformService,
                depositsDropdownReadPlatformService, savingsAccountReadPlatformService, dropdownReadPlatformService,
                calendarReadPlatformService, paymentTypeReadPlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountWriteHelper.class)
    public DepositAccountWriteHelper depositAccountWriteHelper(SavingsAccountTransactionRepository savingsAccountTransactionRepository,
            JournalEntryWritePlatformService journalEntryWritePlatformService, NoteRepository noteRepository) {
        return new DepositAccountWriteHelper(savingsAccountTransactionRepository, journalEntryWritePlatformService, noteRepository);
    }

    @Bean
    @ConditionalOnMissingBean(FixedDepositAccountWritePlatformService.class)
    public FixedDepositAccountWritePlatformService fixedDepositAccountWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository, DepositAccountAssembler depositAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            DepositAccountInterestCalculationService depositAccountInterestCalculationService,
            SavingsAccountPostInterestService savingsAccountPostInterestService,
            DepositAccountTransactionDataValidator depositAccountTransactionDataValidator,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, DepositAccountDomainService depositAccountDomainService,
            AccountTransfersReadPlatformService accountTransfersReadPlatformService,
            AccountAssociationsReadPlatformService accountAssociationsReadPlatformService,
            AccountTransfersWritePlatformService accountTransfersWritePlatformService,
            ConfigurationDomainService configurationDomainService,
            DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository,
            DepositAccountWriteHelper depositAccountWriteHelper) {
        return new FixedDepositAccountWritePlatformService(context, savingAccountRepositoryWrapper, savingsAccountTransactionRepository,
                depositAccountAssembler, savingsAccountInterestCalculationService, depositAccountInterestCalculationService,
                savingsAccountPostInterestService, depositAccountTransactionDataValidator, paymentDetailWritePlatformService,
                depositAccountDomainService, accountTransfersReadPlatformService, accountAssociationsReadPlatformService,
                accountTransfersWritePlatformService, configurationDomainService, depositAccountOnHoldTransactionRepository,
                depositAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(RecurringDepositAccountWritePlatformService.class)
    public RecurringDepositAccountWritePlatformService recurringDepositAccountWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository, DepositAccountAssembler depositAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            DepositAccountInterestCalculationService depositAccountInterestCalculationService,
            SavingsAccountPostInterestService savingsAccountPostInterestService,
            DepositAccountTransactionDataValidator depositAccountTransactionDataValidator,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, DepositAccountDomainService depositAccountDomainService,
            AccountTransfersReadPlatformService accountTransfersReadPlatformService,
            AccountAssociationsReadPlatformService accountAssociationsReadPlatformService,
            AccountTransfersWritePlatformService accountTransfersWritePlatformService,
            CalendarInstanceRepository calendarInstanceRepository, ConfigurationDomainService configurationDomainService,
            DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository,
            DepositAccountWriteHelper depositAccountWriteHelper) {
        return new RecurringDepositAccountWritePlatformService(context, savingAccountRepositoryWrapper, savingsAccountTransactionRepository,
                depositAccountAssembler, savingsAccountInterestCalculationService, depositAccountInterestCalculationService,
                savingsAccountPostInterestService, depositAccountTransactionDataValidator, paymentDetailWritePlatformService,
                depositAccountDomainService, accountTransfersReadPlatformService, accountAssociationsReadPlatformService,
                accountTransfersWritePlatformService, calendarInstanceRepository, configurationDomainService,
                depositAccountOnHoldTransactionRepository, depositAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountClosureWritePlatformService.class)
    public DepositAccountClosureWritePlatformService depositAccountClosureWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper, DepositAccountAssembler depositAccountAssembler,
            DepositAccountInterestCalculationService depositAccountInterestCalculationService,
            DepositAccountTransactionDataValidator depositAccountTransactionDataValidator,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, DepositAccountDomainService depositAccountDomainService,
            NoteRepository noteRepository, ConfigurationDomainService configurationDomainService,
            DepositAccountWriteHelper depositAccountWriteHelper) {
        return new DepositAccountClosureWritePlatformService(context, savingAccountRepositoryWrapper, depositAccountAssembler,
                depositAccountInterestCalculationService, depositAccountTransactionDataValidator, paymentDetailWritePlatformService,
                depositAccountDomainService, noteRepository, configurationDomainService, depositAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountTransactionWritePlatformService.class)
    public DepositAccountTransactionWritePlatformService depositAccountTransactionWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper, DepositAccountAssembler depositAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            SavingsAccountPostInterestService savingsAccountPostInterestService,
            DepositAccountTransactionDataValidator depositAccountTransactionDataValidator,
            SavingsAccountChargeDataValidator savingsAccountChargeDataValidator,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, DepositAccountDomainService depositAccountDomainService,
            SavingsAccountChargeRepositoryWrapper savingsAccountChargeRepository, ConfigurationDomainService configurationDomainService,
            HolidayRepositoryWrapper holidayRepository, WorkingDaysRepositoryWrapper workingDaysRepository,
            DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository,
            DepositAccountWriteHelper depositAccountWriteHelper) {
        return new DepositAccountTransactionWritePlatformService(context, savingAccountRepositoryWrapper, depositAccountAssembler,
                savingsAccountInterestCalculationService, savingsAccountPostInterestService, depositAccountTransactionDataValidator,
                savingsAccountChargeDataValidator, paymentDetailWritePlatformService, depositAccountDomainService,
                savingsAccountChargeRepository, configurationDomainService, holidayRepository, workingDaysRepository,
                depositAccountOnHoldTransactionRepository, depositAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountWritePlatformService.class)
    public DepositAccountWritePlatformService depositAccountWritePlatformService(
            FixedDepositAccountWritePlatformService fixedDepositAccountWritePlatformService,
            RecurringDepositAccountWritePlatformService recurringDepositAccountWritePlatformService,
            DepositAccountClosureWritePlatformService depositAccountClosureWritePlatformService,
            DepositAccountTransactionWritePlatformService depositAccountTransactionWritePlatformService) {
        return new DepositAccountWritePlatformServiceJpaRepositoryImpl(fixedDepositAccountWritePlatformService,
                recurringDepositAccountWritePlatformService, depositAccountClosureWritePlatformService,
                depositAccountTransactionWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(DepositApplicationProcessWritePlatformService.class)
    public DepositApplicationProcessWritePlatformService depositApplicationProcessWritePlatformService(PlatformSecurityContext context,
            DepositAccountInterestCalculationService depositAccountInterestCalculationService,
            SavingsAccountRepositoryWrapper savingAccountRepository, FixedDepositAccountRepository fixedDepositAccountRepository,
            RecurringDepositAccountRepository recurringDepositAccountRepository, DepositAccountAssembler depositAccountAssembler,
            DepositAccountDataValidator depositAccountDataValidator, AccountNumberGeneratorService accountNumberGenerator,
            ClientRepositoryWrapper clientRepository, GroupRepository groupRepository, SavingsProductRepository savingsProductRepository,
            NoteRepository noteRepository, StaffRepositoryWrapper staffRepository,
            SavingsAccountApplicationTransitionApiJsonValidator savingsAccountApplicationTransitionApiJsonValidator,
            SavingsAccountApplicationTransitionValidator savingsAccountApplicationTransitionValidator,
            SavingsAccountChargeAssembler savingsAccountChargeAssembler, AccountAssociationsRepository accountAssociationsRepository,
            FromJsonHelper fromJsonHelper, CalendarInstanceRepository calendarInstanceRepository,
            ConfigurationDomainService configurationDomainService, AccountNumberFormatRepositoryWrapper accountNumberFormatRepository,
            BusinessEventNotifierService businessEventNotifierService) {
        return new DepositApplicationProcessWritePlatformServiceJpaRepositoryImpl(context, depositAccountInterestCalculationService,
                savingAccountRepository, fixedDepositAccountRepository, recurringDepositAccountRepository, depositAccountAssembler,
                depositAccountDataValidator, accountNumberGenerator, clientRepository, groupRepository, savingsProductRepository,
                noteRepository, staffRepository, savingsAccountApplicationTransitionApiJsonValidator,
                savingsAccountApplicationTransitionValidator, savingsAccountChargeAssembler, accountAssociationsRepository, fromJsonHelper,
                calendarInstanceRepository, configurationDomainService, accountNumberFormatRepository, businessEventNotifierService);
    }

    @Bean
    @ConditionalOnMissingBean(DepositProductReadPlatformService.class)
    public DepositProductReadPlatformService depositProductReadPlatformService(PlatformSecurityContext context, JdbcTemplate jdbcTemplate,
            InterestRateChartReadService interestRateChartReadPlatformService) {
        return new DepositProductReadPlatformServiceImpl(context, jdbcTemplate, interestRateChartReadPlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(DepositsDropdownReadPlatformService.class)
    public DepositsDropdownReadPlatformService depositsDropdownReadPlatformService() {
        return new DepositsDropdownReadPlatformServiceImpl();
    }

    @Bean
    @ConditionalOnMissingBean(FixedDepositProductWritePlatformService.class)
    public FixedDepositProductWritePlatformService fixedDepositProductWritePlatformService(PlatformSecurityContext context,
            FixedDepositProductRepository fixedDepositProductRepository, DepositProductDataValidator fromApiJsonDataValidator,
            DepositProductAssembler depositProductAssembler,
            ProductToGLAccountMappingWritePlatformService accountMappingWritePlatformService, InterestRateChartAssembler chartAssembler) {
        return new FixedDepositProductWritePlatformServiceJpaRepositoryImpl(context, fixedDepositProductRepository,
                fromApiJsonDataValidator, depositProductAssembler, accountMappingWritePlatformService, chartAssembler);
    }

    @Bean
    @ConditionalOnMissingBean(GroupSavingsIndividualMonitoringWritePlatformService.class)
    public GroupSavingsIndividualMonitoringWritePlatformService groupSavingsIndividualMonitoringWritePlatformService(
            PlatformSecurityContext context, GSIMRepositoy gsimAccountRepository, LoanRepository loanRepository) {
        return new GroupSavingsIndividualMonitoringWritePlatformServiceImpl(context, gsimAccountRepository, loanRepository);
    }

    @Bean
    @ConditionalOnMissingBean(GSIMReadPlatformService.class)
    public GSIMReadPlatformService gsimReadPlatformService(JdbcTemplate jdbcTemplate, PlatformSecurityContext context,
            ColumnValidator columnValidator) {
        return new GSIMReadPlatformServiceImpl(jdbcTemplate, context, columnValidator);
    }

    @Bean
    @ConditionalOnMissingBean(RecurringDepositProductWritePlatformService.class)
    public RecurringDepositProductWritePlatformService recurringDepositProductWritePlatformService(PlatformSecurityContext context,
            RecurringDepositProductRepository recurringDepositProductRepository, DepositProductDataValidator fromApiJsonDataValidator,
            DepositProductAssembler depositProductAssembler,
            ProductToGLAccountMappingWritePlatformService accountMappingWritePlatformService, InterestRateChartAssembler chartAssembler) {
        return new RecurringDepositProductWritePlatformServiceJpaRepositoryImpl(context, recurringDepositProductRepository,
                fromApiJsonDataValidator, depositProductAssembler, accountMappingWritePlatformService, chartAssembler);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountApplicationTransitionApiJsonValidator.class)
    public SavingsAccountApplicationTransitionApiJsonValidator savingsAccountApplicationTransitionApiJsonValidator(
            FromJsonHelper fromApiJsonHelper) {
        return new SavingsAccountApplicationTransitionApiJsonValidator(fromApiJsonHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountApplicationTransitionValidator.class)
    public SavingsAccountApplicationTransitionValidator savingsAccountApplicationTransitionValidator() {
        return new SavingsAccountApplicationTransitionValidator();
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountChargeReadPlatformService.class)
    public SavingsAccountChargeReadPlatformService savingsAccountChargeReadPlatformService(PlatformSecurityContext context,
            ChargeDropdownReadPlatformService chargeDropdownReadPlatformService, JdbcTemplate jdbcTemplate,
            DropdownReadPlatformService dropdownReadPlatformService, DatabaseSpecificSQLGenerator sqlGenerator) {
        return new SavingsAccountChargeReadPlatformServiceImpl(context, chargeDropdownReadPlatformService, jdbcTemplate,
                dropdownReadPlatformService, sqlGenerator);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountInterestPostingService.class)
    public SavingsAccountInterestPostingService savingsAccountInterestPostingService(SavingsHelper savingsHelper) {
        return new SavingsAccountInterestPostingServiceImpl(savingsHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountPostInterestService.class)
    public SavingsAccountPostInterestService savingsAccountPostInterestService(
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService) {
        return new SavingsAccountPostInterestServiceImpl(savingsAccountInterestCalculationService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountInterestCalculationService.class)
    public SavingsAccountInterestCalculationService savingsAccountInterestCalculationService(SavingsHelper savingsHelper) {
        return new SavingsAccountInterestCalculationServiceImpl(savingsHelper);
    }

    @Bean
    @ConditionalOnMissingBean(DepositAccountInterestCalculationService.class)
    public DepositAccountInterestCalculationService depositAccountInterestCalculationService(SavingsHelper savingsHelper,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService) {
        return new DepositAccountInterestCalculationServiceImpl(savingsHelper, savingsAccountInterestCalculationService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountActivationService.class)
    public SavingsAccountActivationService savingsAccountActivationService(
            SavingsAccountPostInterestService savingsAccountPostInterestService,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService) {
        return new SavingsAccountActivationServiceImpl(savingsAccountPostInterestService, savingsAccountInterestCalculationService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountReadPlatformService.class)
    public SavingsAccountReadPlatformService savingsAccountReadPlatformService(PlatformSecurityContext context, JdbcTemplate jdbcTemplate,
            PaginationHelper paginationHelper, DatabaseSpecificSQLGenerator sqlGenerator,
            SavingsAccountRepositoryWrapper savingsAccountRepositoryWrapper, ColumnValidator columnValidator,
            SavingsAccountTransactionReadService savingsAccountTransactionReadService,
            SavingsAccountInterestPostingReadService savingsAccountInterestPostingReadService) {
        return new SavingsAccountReadPlatformServiceImpl(context, jdbcTemplate, paginationHelper, columnValidator, sqlGenerator,
                savingsAccountRepositoryWrapper, savingsAccountTransactionReadService, savingsAccountInterestPostingReadService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountTransactionReadService.class)
    public SavingsAccountTransactionReadService savingsAccountTransactionReadService(JdbcTemplate jdbcTemplate,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository) {
        return new SavingsAccountTransactionReadServiceImpl(jdbcTemplate, savingsAccountTransactionRepository);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountInterestPostingReadService.class)
    public SavingsAccountInterestPostingReadService savingsAccountInterestPostingReadService(JdbcTemplate jdbcTemplate,
            SavingsAccountAssembler savingAccountAssembler) {
        return new SavingsAccountInterestPostingReadServiceImpl(jdbcTemplate, savingAccountAssembler);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountTemplateReadPlatformService.class)
    public SavingsAccountTemplateReadPlatformService savingsAccountTemplateReadPlatformService(PlatformSecurityContext context,
            JdbcTemplate jdbcTemplate, ClientReadPlatformService clientReadPlatformService,
            GroupReadPlatformService groupReadPlatformService, SavingsProductReadPlatformService savingProductReadPlatformService,
            StaffReadService staffReadPlatformService, SavingsDropdownReadPlatformService dropdownReadPlatformService,
            ChargeReadService chargeReadService, EntityDatatableChecksReadService entityDatatableChecksReadService,
            ColumnValidator columnValidator) {
        return new SavingsAccountTemplateReadPlatformServiceImpl(context, jdbcTemplate, clientReadPlatformService, groupReadPlatformService,
                savingProductReadPlatformService, staffReadPlatformService, dropdownReadPlatformService, chargeReadService,
                entityDatatableChecksReadService, columnValidator);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountWriteHelper.class)
    public SavingsAccountWriteHelper savingsAccountWriteHelper(PlatformSecurityContext context,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository,
            SavingsAccountDomainService savingsAccountDomainService) {
        return new SavingsAccountWriteHelper(context, savingsAccountTransactionRepository, savingsAccountDomainService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountTransactionWritePlatformService.class)
    public SavingsAccountTransactionWritePlatformService savingsAccountTransactionWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository, SavingsAccountAssembler savingAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            SavingsAccountTransactionDataValidator savingsAccountTransactionDataValidator,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, SavingsAccountDomainService savingsAccountDomainService,
            NoteRepository noteRepository, AccountTransfersReadPlatformService accountTransfersReadPlatformService,
            org.apache.fineract.portfolio.client.domain.ClientTransactionRepository clientTransactionRepository,
            ConfigurationDomainService configurationDomainService,
            DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository, GSIMRepositoy gsimRepository,
            SavingsAccountPostInterestService savingsAccountPostInterestService, ExternalIdFactory externalIdFactory,
            SavingsAccountWriteHelper savingsAccountWriteHelper) {
        return new SavingsAccountTransactionWritePlatformService(context, savingAccountRepositoryWrapper,
                savingsAccountTransactionRepository, savingAccountAssembler, savingsAccountInterestCalculationService,
                savingsAccountTransactionDataValidator, paymentDetailWritePlatformService, savingsAccountDomainService, noteRepository,
                accountTransfersReadPlatformService, clientTransactionRepository, configurationDomainService,
                depositAccountOnHoldTransactionRepository, gsimRepository, savingsAccountPostInterestService, externalIdFactory,
                savingsAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountInterestWritePlatformService.class)
    public SavingsAccountInterestWritePlatformService savingsAccountInterestWritePlatformService(
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository, SavingsAccountAssembler savingAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            SavingsAccountTransactionDataValidator savingsAccountTransactionDataValidator,
            ConfigurationDomainService configurationDomainService, BusinessEventNotifierService businessEventNotifierService,
            SavingsAccountInterestPostingService savingsAccountInterestPostingService,
            SavingsAccountPostInterestService savingsAccountPostInterestService, ExternalIdFactory externalIdFactory,
            SavingsAccountWriteHelper savingsAccountWriteHelper) {
        return new SavingsAccountInterestWritePlatformService(savingAccountRepositoryWrapper, savingsAccountTransactionRepository,
                savingAccountAssembler, savingsAccountInterestCalculationService, savingsAccountTransactionDataValidator,
                configurationDomainService, businessEventNotifierService, savingsAccountInterestPostingService,
                savingsAccountPostInterestService, externalIdFactory, savingsAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountChargeWritePlatformService.class)
    public SavingsAccountChargeWritePlatformService savingsAccountChargeWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository, SavingsAccountAssembler savingAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            SavingsAccountChargeDataValidator savingsAccountChargeDataValidator, NoteRepository noteRepository,
            ChargeRepositoryWrapper chargeRepository, SavingsAccountChargeRepositoryWrapper savingsAccountChargeRepository,
            HolidayRepositoryWrapper holidayRepository, WorkingDaysRepositoryWrapper workingDaysRepository,
            ConfigurationDomainService configurationDomainService,
            DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository,
            SavingsAccountPostInterestService savingsAccountPostInterestService,
            SavingsAccountTransactionWritePlatformService savingsAccountTransactionWritePlatformService,
            SavingsAccountWriteHelper savingsAccountWriteHelper) {
        return new SavingsAccountChargeWritePlatformService(context, savingAccountRepositoryWrapper, savingsAccountTransactionRepository,
                savingAccountAssembler, savingsAccountInterestCalculationService, savingsAccountChargeDataValidator, noteRepository,
                chargeRepository, savingsAccountChargeRepository, holidayRepository, workingDaysRepository, configurationDomainService,
                depositAccountOnHoldTransactionRepository, savingsAccountPostInterestService, savingsAccountTransactionWritePlatformService,
                savingsAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountHoldBlockWritePlatformService.class)
    public SavingsAccountHoldBlockWritePlatformService savingsAccountHoldBlockWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            SavingsAccountTransactionRepository savingsAccountTransactionRepository, SavingsAccountAssembler savingAccountAssembler,
            SavingsAccountTransactionDataValidator savingsAccountTransactionDataValidator,
            SavingsAccountDomainService savingsAccountDomainService, ExternalIdFactory externalIdFactory,
            SavingsAccountWriteHelper savingsAccountWriteHelper) {
        return new SavingsAccountHoldBlockWritePlatformService(context, savingAccountRepositoryWrapper, savingsAccountTransactionRepository,
                savingAccountAssembler, savingsAccountTransactionDataValidator, savingsAccountDomainService, externalIdFactory,
                savingsAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountLifecycleWritePlatformService.class)
    public SavingsAccountLifecycleWritePlatformService savingsAccountLifecycleWritePlatformService(PlatformSecurityContext context,
            SavingsAccountDataValidator fromApiJsonDeserializer, SavingsAccountRepositoryWrapper savingAccountRepositoryWrapper,
            StaffRepositoryWrapper staffRepository, SavingsAccountTransactionRepository savingsAccountTransactionRepository,
            SavingsAccountAssembler savingAccountAssembler,
            SavingsAccountInterestCalculationService savingsAccountInterestCalculationService,
            SavingsAccountTransactionDataValidator savingsAccountTransactionDataValidator,
            PaymentDetailWritePlatformService paymentDetailWritePlatformService, SavingsAccountDomainService savingsAccountDomainService,
            NoteRepository noteRepository, AccountAssociationsReadPlatformService accountAssociationsReadPlatformService,
            ConfigurationDomainService configurationDomainService,
            DepositAccountOnHoldTransactionRepository depositAccountOnHoldTransactionRepository,
            EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService, AppUserRepositoryWrapper appuserRepository,
            StandingInstructionRepository standingInstructionRepository, BusinessEventNotifierService businessEventNotifierService,
            GSIMRepositoy gsimRepository, SavingsAccountActivationService savingsAccountActivationService,
            SavingsAccountWriteHelper savingsAccountWriteHelper) {
        return new SavingsAccountLifecycleWritePlatformService(context, fromApiJsonDeserializer, savingAccountRepositoryWrapper,
                staffRepository, savingsAccountTransactionRepository, savingAccountAssembler, savingsAccountInterestCalculationService,
                savingsAccountTransactionDataValidator, paymentDetailWritePlatformService, savingsAccountDomainService, noteRepository,
                accountAssociationsReadPlatformService, configurationDomainService, depositAccountOnHoldTransactionRepository,
                entityDatatableChecksWritePlatformService, appuserRepository, standingInstructionRepository, businessEventNotifierService,
                gsimRepository, savingsAccountActivationService, savingsAccountWriteHelper);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsAccountWritePlatformService.class)
    public SavingsAccountWritePlatformService savingsAccountWritePlatformService(
            SavingsAccountTransactionWritePlatformService savingsAccountTransactionWritePlatformService,
            SavingsAccountInterestWritePlatformService savingsAccountInterestWritePlatformService,
            SavingsAccountChargeWritePlatformService savingsAccountChargeWritePlatformService,
            SavingsAccountHoldBlockWritePlatformService savingsAccountHoldBlockWritePlatformService,
            SavingsAccountLifecycleWritePlatformService savingsAccountLifecycleWritePlatformService) {
        return new SavingsAccountWritePlatformServiceJpaRepositoryImpl(savingsAccountTransactionWritePlatformService,
                savingsAccountInterestWritePlatformService, savingsAccountChargeWritePlatformService,
                savingsAccountHoldBlockWritePlatformService, savingsAccountLifecycleWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsApplicationProcessWritePlatformService.class)
    public SavingsApplicationProcessWritePlatformService savingsApplicationProcessWritePlatformService(PlatformSecurityContext context,
            SavingsAccountRepositoryWrapper savingAccountRepository, SavingsAccountAssembler savingAccountAssembler,
            SavingsAccountDataValidator savingsAccountDataValidator, AccountNumberGeneratorService accountNumberGenerator,
            ClientRepositoryWrapper clientRepository, GroupRepository groupRepository, SavingsProductRepository savingsProductRepository,
            NoteRepository noteRepository, StaffRepositoryWrapper staffRepository,
            SavingsAccountApplicationTransitionApiJsonValidator savingsAccountApplicationTransitionApiJsonValidator,
            SavingsAccountApplicationTransitionValidator savingsAccountApplicationTransitionValidator,
            SavingsAccountChargeAssembler savingsAccountChargeAssembler, CommandProcessingService commandProcessingService,
            SavingsAccountDomainService savingsAccountDomainService, SavingsAccountWritePlatformService savingsAccountWritePlatformService,
            AccountNumberFormatRepositoryWrapper accountNumberFormatRepository, BusinessEventNotifierService businessEventNotifierService,
            EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService, GSIMRepositoy gsimRepository,
            GroupRepositoryWrapper groupRepositoryWrapper, GroupSavingsIndividualMonitoringWritePlatformService gsimWritePlatformService) {
        return new SavingsApplicationProcessWritePlatformServiceJpaRepositoryImpl(context, savingAccountRepository, savingAccountAssembler,
                savingsAccountDataValidator, accountNumberGenerator, clientRepository, groupRepository, savingsProductRepository,
                noteRepository, staffRepository, savingsAccountApplicationTransitionApiJsonValidator,
                savingsAccountApplicationTransitionValidator, savingsAccountChargeAssembler, commandProcessingService,
                savingsAccountDomainService, savingsAccountWritePlatformService, accountNumberFormatRepository,
                businessEventNotifierService, entityDatatableChecksWritePlatformService, gsimRepository, groupRepositoryWrapper,
                gsimWritePlatformService);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsDropdownReadPlatformService.class)
    public SavingsDropdownReadPlatformService savingsDropdownReadPlatformService() {
        return new SavingsDropdownReadPlatformServiceImpl();
    }

    @Bean
    @ConditionalOnMissingBean(SavingsProductReadPlatformService.class)
    public SavingsProductReadPlatformService savingsProductReadPlatformService(PlatformSecurityContext context, JdbcTemplate jdbcTemplate,
            FineractEntityAccessUtil fineractEntityAccessUtil) {
        return new SavingsProductReadPlatformServiceImpl(context, jdbcTemplate, fineractEntityAccessUtil);
    }

    @Bean
    @ConditionalOnMissingBean(SavingsProductWritePlatformService.class)
    public SavingsProductWritePlatformService savingsProductWritePlatformService(PlatformSecurityContext context,
            SavingsProductRepository savingProductRepository, SavingsProductDataValidator fromApiJsonDataValidator,
            SavingsProductAssembler savingsProductAssembler,
            ProductToGLAccountMappingWritePlatformService accountMappingWritePlatformService,
            FineractEntityAccessUtil fineractEntityAccessUtil) {
        return new SavingsProductWritePlatformServiceJpaRepositoryImpl(context, savingProductRepository, fromApiJsonDataValidator,
                savingsProductAssembler, accountMappingWritePlatformService, fineractEntityAccessUtil);
    }

    @Bean
    @Scope("prototype")
    @ConditionalOnMissingBean(SavingsSchedularInterestPoster.class)
    public SavingsSchedularInterestPoster savingsSchedularInterestPoster(
            SavingsAccountWritePlatformService savingsAccountWritePlatformService, JdbcTemplate jdbcTemplate,
            SavingsAccountReadPlatformService savingsAccountReadPlatformService, PlatformSecurityContext platformSecurityContext

    ) {
        return new SavingsSchedularInterestPoster(savingsAccountWritePlatformService, jdbcTemplate, savingsAccountReadPlatformService,
                platformSecurityContext);
    }

    @Bean
    @Scope("prototype")
    @ConditionalOnMissingBean(SavingsSchedularInterestPosterTask.class)
    public SavingsSchedularInterestPosterTask savingsSchedularInterestPosterTask(SavingsSchedularInterestPoster interestPoster) {
        return new SavingsSchedularInterestPosterTask(interestPoster);
    }
}
