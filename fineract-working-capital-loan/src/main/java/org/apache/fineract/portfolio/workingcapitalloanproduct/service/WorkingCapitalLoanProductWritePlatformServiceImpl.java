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
package org.apache.fineract.portfolio.workingcapitalloanproduct.service;

import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.fund.domain.Fund;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.exception.FundNotFoundException;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.service.WorkingCapitalDelinquencyBucketResolver;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloanbreach.repository.WorkingCapitalBreachRepository;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.domain.WorkingCapitalNearBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.repository.WorkingCapitalNearBreachRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAccountingRuleType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalCreditAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanBreachStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanDelinquencyStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductConfigurableAttributes;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductMinMaxConstraints;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductPaymentAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetail;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductCannotBeDeletedException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductDuplicateExternalIdException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductDuplicateNameException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductDuplicateShortNameException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.repository.WorkingCapitalLoanProductRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.serialization.WorkingCapitalLoanProductDataValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WorkingCapitalLoanProductWritePlatformServiceImpl implements WorkingCapitalLoanProductWritePlatformService {

    private final WorkingCapitalLoanProductDataValidator validator;
    private final WorkingCapitalLoanProductRepository repository;
    private final WorkingCapitalLoanRepository workingCapitalLoanRepository;
    private final WorkingCapitalLoanProductUpdateUtil updateUtil;
    private final FundRepository fundRepository;
    private final WorkingCapitalDelinquencyBucketResolver workingCapitalDelinquencyBucketResolver;
    private final WorkingCapitalAdvancedPaymentAllocationsJsonParser advancedPaymentAllocationsJsonParser;
    private final WorkingCapitalCreditAllocationsJsonParser creditAllocationsJsonParser;
    private final WorkingCapitalBreachRepository breachRepository;
    private final WorkingCapitalProductAccountingMappingService wcAccountingMappingService;
    private final WorkingCapitalNearBreachRepository nearBreachRepository;

    @Transactional
    @Override
    public CommandProcessingResult createWorkingCapitalLoanProduct(final JsonCommand command) {
        this.validator.validateForCreate(command.json());

        final Fund fund = findFundByIdIfProvided(command.parameterExists(WorkingCapitalLoanProductConstants.fundIdParamName)
                ? command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.fundIdParamName)
                : null);
        final DelinquencyBucket delinquencyBucket = this.workingCapitalDelinquencyBucketResolver.findWorkingCapitalBucketByIdIfProvided(
                command.parameterExists(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName)
                        ? command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName)
                        : null);
        final WorkingCapitalBreach breach = findBreachByIdIfProvided(
                command.parameterExists(WorkingCapitalLoanProductConstants.breachIdParamName)
                        ? command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.breachIdParamName)
                        : null);
        final WorkingCapitalNearBreach nearBreach = (breach == null) ? null
                : findNearBreachByIdIfProvided(command.parameterExists(WorkingCapitalLoanProductConstants.nearBreachIdParamName)
                        ? command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName)
                        : null);
        final List<WorkingCapitalLoanProductPaymentAllocationRule> paymentAllocationRules = this.advancedPaymentAllocationsJsonParser
                .assembleWCPaymentAllocationRules(command);
        final WorkingCapitalLoanProduct product = createProductFromCommand(fund, delinquencyBucket, breach, nearBreach, command,
                paymentAllocationRules);
        final List<WorkingCapitalLoanProductCreditAllocationRule> creditAllocationRules = this.creditAllocationsJsonParser
                .assembleCreditAllocationRules(command);
        if (creditAllocationRules != null) {
            product.replaceCreditAllocationRules(creditAllocationRules);
        }

        this.repository.saveAndFlush(product);

        // Create GL account mappings if accounting is enabled
        this.wcAccountingMappingService.createAccountMapping(product.getId(), command);

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(product.getId()) //
                .withEntityExternalId(product.getExternalId()) //
                .build();
    }

    @Transactional
    @Override
    public CommandProcessingResult updateWorkingCapitalLoanProduct(final Long productId, final JsonCommand command) {
        final WorkingCapitalLoanProduct product = this.repository.findById(productId)
                .orElseThrow(() -> new WorkingCapitalLoanProductNotFoundException(productId));

        this.validator.validateForUpdate(command.json(), product);

        // Check for duplicates before updating (only if values are being changed)
        if (command.parameterExists(WorkingCapitalLoanProductConstants.externalIdParamName)) {
            final String externalIdValue = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.externalIdParamName);
            if (externalIdValue != null && !externalIdValue.isBlank()) {
                final ExternalId externalId = ExternalIdFactory.produce(externalIdValue);
                if (this.repository.existsByExternalId(externalId) && !externalId.equals(product.getExternalId())) {
                    throw new WorkingCapitalLoanProductDuplicateExternalIdException(externalIdValue);
                }
            }
        }

        if (command.parameterExists(WorkingCapitalLoanProductConstants.nameParamName)) {
            final String name = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.nameParamName);
            if (name != null && !name.isBlank() && this.repository.existsByName(name) && !name.equals(product.getName())) {
                throw new WorkingCapitalLoanProductDuplicateNameException(name);
            }
        }

        if (command.parameterExists(WorkingCapitalLoanProductConstants.shortNameParamName)) {
            final String shortName = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.shortNameParamName);
            if (shortName != null && !shortName.isBlank() && this.repository.existsByShortName(shortName)
                    && !shortName.equals(product.getShortName())) {
                throw new WorkingCapitalLoanProductDuplicateShortNameException(shortName);
            }
        }

        final Map<String, Object> changes = updateProductFields(product, command);

        // Handle accounting rule update
        if (command.parameterExists(WorkingCapitalLoanProductConstants.accountingRuleParamName)) {
            final String newAccountingRuleValue = command
                    .stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.accountingRuleParamName);
            if (newAccountingRuleValue == null || newAccountingRuleValue.isBlank()) {
                throw new PlatformApiDataValidationException(List.of(ApiParameterError.parameterError(
                        "validation.msg.WORKINGCAPITALLOANPRODUCT.accountingRule.cannot.be.blank",
                        "The parameter `accountingRule` is mandatory.", WorkingCapitalLoanProductConstants.accountingRuleParamName)));
            }
            final WorkingCapitalAccountingRuleType newAccountingRule = WorkingCapitalAccountingRuleType.valueOf(newAccountingRuleValue);
            final boolean accountingRuleChanged = newAccountingRule != product.getAccountingRule();

            if (accountingRuleChanged) {
                product.setAccountingRule(newAccountingRule);
                changes.put(WorkingCapitalLoanProductConstants.accountingRuleParamName, newAccountingRuleValue);
            }

            final Map<String, Object> accountingMappingChanges = this.wcAccountingMappingService.updateAccountMapping(productId, command,
                    accountingRuleChanged, newAccountingRule);
            changes.putAll(accountingMappingChanges);
        }

        if (!changes.isEmpty()) {
            this.repository.saveAndFlush(product);
        }

        return new CommandProcessingResultBuilder() //
                .withCommandId(command.commandId()) //
                .withEntityId(productId) //
                .withEntityExternalId(product.getExternalId()) //
                .with(changes) //
                .build();
    }

    @Transactional
    @Override
    public CommandProcessingResult deleteWorkingCapitalLoanProduct(final Long productId) {
        final WorkingCapitalLoanProduct product = this.repository.findById(productId)
                .orElseThrow(() -> new WorkingCapitalLoanProductNotFoundException(productId));

        if (this.workingCapitalLoanRepository.existsByLoanProduct_Id(productId)) {
            throw new WorkingCapitalLoanProductCannotBeDeletedException(productId);
        }

        this.wcAccountingMappingService.deleteAccountMapping(productId);
        this.repository.delete(product);

        return new CommandProcessingResultBuilder() //
                .withEntityId(productId) //
                .withEntityExternalId(product.getExternalId()) //
                .build();
    }

    private Map<String, Object> updateProductFields(final WorkingCapitalLoanProduct product, final JsonCommand command) {
        final Map<String, Object> changes = new HashMap<>();

        // Update Details category
        if (command.isChangeInStringParameterNamed(WorkingCapitalLoanProductConstants.nameParamName, product.getName())) {
            final String newValue = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.nameParamName);
            changes.put(WorkingCapitalLoanProductConstants.nameParamName, newValue);
            product.setName(newValue);
        }

        if (command.isChangeInStringParameterNamed(WorkingCapitalLoanProductConstants.shortNameParamName, product.getShortName())) {
            final String newValue = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.shortNameParamName);
            changes.put(WorkingCapitalLoanProductConstants.shortNameParamName, newValue);
            product.setShortName(newValue);
        }

        if (command.isChangeInStringParameterNamed(WorkingCapitalLoanProductConstants.descriptionParamName, product.getDescription())) {
            final String newValue = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.descriptionParamName);
            changes.put(WorkingCapitalLoanProductConstants.descriptionParamName, newValue);
            product.setDescription(newValue);
        }

        if (command.isChangeInLocalDateParameterNamed(WorkingCapitalLoanProductConstants.startDateParamName, product.getStartDate())) {
            final LocalDate newValue = command.localDateValueOfParameterNamed(WorkingCapitalLoanProductConstants.startDateParamName);
            changes.put(WorkingCapitalLoanProductConstants.startDateParamName, newValue);
            product.setStartDate(newValue);
        }

        if (command.isChangeInLocalDateParameterNamed(WorkingCapitalLoanProductConstants.closeDateParamName, product.getCloseDate())) {
            final LocalDate newValue = command.localDateValueOfParameterNamed(WorkingCapitalLoanProductConstants.closeDateParamName);
            changes.put(WorkingCapitalLoanProductConstants.closeDateParamName, newValue);
            product.setCloseDate(newValue);
        }

        if (command.isChangeInExternalIdParameterNamed(WorkingCapitalLoanProductConstants.externalIdParamName, product.getExternalId())) {
            final String externalIdValue = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.externalIdParamName);
            final ExternalId newValue = ExternalIdFactory.produce(externalIdValue);
            changes.put(WorkingCapitalLoanProductConstants.externalIdParamName, newValue != null ? newValue.getValue() : null);
            product.setExternalId(newValue);
        }

        // Update embedded details (via UpdateUtil; JsonCommand does not belong in entities)
        if (product.getCurrency() != null) {
            changes.putAll(updateUtil.updateCurrency(product, command));
        }
        if (product.getRelatedDetail() != null) {
            changes.putAll(updateUtil.updateRelatedDetail(product.getRelatedDetail(), command));
            if (changes.containsKey(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName)
                    && product.getMinMaxConstraints() != null) {
                changes.putAll(updateUtil.clearMinMaxIncompatibleWithPaymentStrategy(product.getMinMaxConstraints(),
                        product.getRelatedDetail().getPaymentAmountCalculationStrategy()));
            }
        }
        if (product.getMinMaxConstraints() != null) {
            changes.putAll(updateUtil.updateMinMaxConstraints(product.getMinMaxConstraints(), command));
        }

        // Update fund if changed
        final Long existingFundId = product.getFund() != null ? product.getFund().getId() : null;
        if (command.isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.fundIdParamName, existingFundId)) {
            final Long fundId = command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.fundIdParamName);
            final Fund fund = findFundByIdIfProvided(fundId);
            product.setFund(fund);
            changes.put(WorkingCapitalLoanProductConstants.fundIdParamName, fundId);
        }

        // Update delinquency bucket if changed
        final Long existingDelinquencyBucketId = product.getDelinquencyBucket() != null ? product.getDelinquencyBucket().getId() : null;
        if (command.isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName,
                existingDelinquencyBucketId)) {
            final Long delinquencyBucketId = command
                    .longValueOfParameterNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName);
            final DelinquencyBucket delinquencyBucket = this.workingCapitalDelinquencyBucketResolver
                    .findWorkingCapitalBucketByIdIfProvided(delinquencyBucketId);
            product.setDelinquencyBucket(delinquencyBucket);
            changes.put(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, delinquencyBucketId);
            if (delinquencyBucket == null && product.getRelatedDetail() != null) {
                product.getRelatedDetail().clearDelinquencySettings(changes);
            }
        }

        final Long existingBreachId = product.getBreach() != null ? product.getBreach().getId() : null;
        if (command.isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.breachIdParamName, existingBreachId)) {
            final Long breachId = command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.breachIdParamName);
            final WorkingCapitalBreach breach = findBreachByIdIfProvided(breachId);
            product.setBreach(breach);
            changes.put(WorkingCapitalLoanProductConstants.breachIdParamName, breachId);
            if (breach == null) {
                if (product.getRelatedDetail() != null) {
                    product.getRelatedDetail().clearBreachSettings(changes);
                }
                if (product.getNearBreach() != null) {
                    product.setNearBreach(null);
                    changes.put(WorkingCapitalLoanProductConstants.nearBreachIdParamName, null);
                }
            }
        }

        final Long existingNearBreachId = product.getNearBreach() != null ? product.getNearBreach().getId() : null;
        if (command.isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName, existingNearBreachId)) {
            final Long nearBreachId = command.longValueOfParameterNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName);
            final WorkingCapitalNearBreach nearBreach = findNearBreachByIdIfProvided(nearBreachId);
            product.setNearBreach(nearBreach);
            changes.put(WorkingCapitalLoanProductConstants.nearBreachIdParamName, nearBreachId);
        }

        // Update payment allocation rules if sent. Null keeps them as they are.
        if (command.hasNonNullParameter(WorkingCapitalLoanProductConstants.paymentAllocationParamName)) {
            final List<WorkingCapitalLoanProductPaymentAllocationRule> newRules = this.advancedPaymentAllocationsJsonParser
                    .assembleWCPaymentAllocationRules(command);
            if (newRules != null) {
                updatePaymentAllocationRules(product, newRules);
                changes.put(WorkingCapitalLoanProductConstants.paymentAllocationParamName,
                        command.jsonFragment(WorkingCapitalLoanProductConstants.paymentAllocationParamName));
            }
        }

        // Only an array changes the rules: an empty array removes them, null keeps them as they are.
        // Existing loans keep their own copy.
        final List<WorkingCapitalLoanProductCreditAllocationRule> newCreditAllocationRules = this.creditAllocationsJsonParser
                .assembleCreditAllocationRules(command);
        if (newCreditAllocationRules != null) {
            product.replaceCreditAllocationRules(newCreditAllocationRules);
            changes.put(WorkingCapitalLoanProductConstants.creditAllocationParamName,
                    command.jsonFragment(WorkingCapitalLoanProductConstants.creditAllocationParamName));
        }

        // Update configurable attributes if changed
        if (command.parameterExists(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName)) {
            if (product.getConfigurableAttributes() == null) {
                // Create new configurable attributes if they don't exist
                final WorkingCapitalLoanProductConfigurableAttributes configurableAttributes = createConfigurableAttributesFromCommand(
                        command);
                configurableAttributes.setWcProduct(product);
                product.setConfigurableAttributes(configurableAttributes);
                changes.put(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName,
                        command.jsonFragment(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName));
            } else {
                // Update existing configurable attributes
                final Map<String, Object> configChanges = updateUtil.updateConfigurableAttributes(product.getConfigurableAttributes(),
                        command);
                if (!configChanges.isEmpty()) {
                    changes.put(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName,
                            command.jsonFragment(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName));
                }
            }
        }

        return changes;
    }

    private void updatePaymentAllocationRules(final WorkingCapitalLoanProduct product,
            final List<WorkingCapitalLoanProductPaymentAllocationRule> newRules) {
        final Map<PaymentAllocationTransactionType, WorkingCapitalLoanProductPaymentAllocationRule> existingRulesByTransactionType = new HashMap<>();
        final Set<PaymentAllocationTransactionType> incomingTransactionTypes = new HashSet<>(
                newRules.stream().map(WorkingCapitalLoanProductPaymentAllocationRule::getTransactionType).toList());

        product.getPaymentAllocationRules().removeIf(existingRule -> {
            if (!incomingTransactionTypes.contains(existingRule.getTransactionType())) {
                return true;
            }
            return existingRulesByTransactionType.putIfAbsent(existingRule.getTransactionType(), existingRule) != null;
        });

        for (final WorkingCapitalLoanProductPaymentAllocationRule newRule : newRules) {
            final WorkingCapitalLoanProductPaymentAllocationRule existingRule = existingRulesByTransactionType
                    .get(newRule.getTransactionType());
            if (existingRule != null) {
                existingRule.setAllocationTypes(newRule.getAllocationTypes());
            } else {
                newRule.setWcProduct(product);
                product.getPaymentAllocationRules().add(newRule);
                existingRulesByTransactionType.put(newRule.getTransactionType(), newRule);
            }
        }
    }

    private WorkingCapitalLoanProduct createProductFromCommand(final Fund fund, final DelinquencyBucket delinquencyBucket,
            final WorkingCapitalBreach breach, final WorkingCapitalNearBreach nearBreach, final JsonCommand command,
            final List<WorkingCapitalLoanProductPaymentAllocationRule> paymentAllocationRules) {
        // Details category
        final String name = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.nameParamName);
        final String shortName = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.shortNameParamName);
        final String description = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.descriptionParamName);
        final LocalDate startDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanProductConstants.startDateParamName);
        final LocalDate closeDate = command.localDateValueOfParameterNamed(WorkingCapitalLoanProductConstants.closeDateParamName);
        final ExternalId externalId = command.parameterExists(WorkingCapitalLoanProductConstants.externalIdParamName)
                ? ExternalIdFactory.produce(command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.externalIdParamName))
                : null;

        // Currency category
        final String currencyCode = command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.currencyCodeParamName);
        final Integer decimalPlace = command.integerValueOfParameterNamed(WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName);
        final Integer currencyInMultiplesOf = command
                .integerValueOfParameterNamed(WorkingCapitalLoanProductConstants.inMultiplesOfParamName);
        final MonetaryCurrency currency = new MonetaryCurrency(currencyCode, decimalPlace, currencyInMultiplesOf);

        // Related detail (core product parameters)
        final String amortizationTypeValue = command
                .stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.amortizationTypeParamName);
        final WorkingCapitalAmortizationType amortizationType = WorkingCapitalAmortizationType.fromString(amortizationTypeValue);
        final String paymentAmountCalculationStrategyValue = command
                .parameterExists(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName)
                        ? command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName)
                        : WorkingCapitalPaymentAmountCalculationStrategy.TPV.name();
        final WorkingCapitalPaymentAmountCalculationStrategy paymentAmountCalculationStrategy = WorkingCapitalPaymentAmountCalculationStrategy
                .fromString(paymentAmountCalculationStrategyValue);
        final BigDecimal annualEir = command.parameterExists(WorkingCapitalLoanProductConstants.annualEirParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.annualEirParamName)
                : null;
        final BigDecimal paymentAmount = command.parameterExists(WorkingCapitalLoanProductConstants.paymentAmountParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.paymentAmountParamName)
                : null;
        final Integer npvDayCount = command.integerValueOfParameterNamed(WorkingCapitalLoanProductConstants.npvDayCountParamName);
        final BigDecimal principal = command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.principalParamName);
        final BigDecimal periodPaymentRate = command.parameterExists(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                : null;
        final Integer repaymentEvery = command.integerValueOfParameterNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName);
        final String repaymentFrequencyTypeValue = command
                .stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName);
        final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType = WorkingCapitalLoanPeriodFrequencyType
                .fromString(repaymentFrequencyTypeValue);
        final BigDecimal discount = command.parameterExists(WorkingCapitalLoanProductConstants.discountParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.discountParamName)
                : null;
        // Without parent these fields stay null. With parent, omitted breach defaults remain 0 / DISBURSEMENT.
        final Integer delinquencyGraceDaysValue = command
                .integerValueOfParameterNamed(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName);
        final Integer delinquencyGraceDays = delinquencyBucket != null ? delinquencyGraceDaysValue : null;
        final String delinquencyStartTypeValue = command
                .stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName);
        final WorkingCapitalLoanDelinquencyStartType parsedDelinquencyStartType = WorkingCapitalLoanDelinquencyStartType
                .fromString(delinquencyStartTypeValue);
        final WorkingCapitalLoanDelinquencyStartType delinquencyStartType = delinquencyBucket != null ? parsedDelinquencyStartType : null;
        final Integer breachGraceDaysValue = command
                .integerValueOfParameterNamed(WorkingCapitalLoanProductConstants.breachGraceDaysParamName);
        final Integer breachGraceDays = breach != null ? (breachGraceDaysValue != null ? breachGraceDaysValue : Integer.valueOf(0)) : null;
        final String breachStartTypeValue = command
                .stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.breachStartTypeParamName);
        final WorkingCapitalLoanBreachStartType parsedBreachStartType = WorkingCapitalLoanBreachStartType.fromString(breachStartTypeValue);
        final WorkingCapitalLoanBreachStartType breachStartType = breach != null
                ? (parsedBreachStartType != null ? parsedBreachStartType : WorkingCapitalLoanBreachStartType.DISBURSEMENT)
                : null;
        final boolean chargebackRaisesDelinquencyMinimumPayment = booleanOrTrue(command,
                WorkingCapitalLoanProductConstants.chargebackRaisesDelinquencyMinimumPaymentParamName);
        final boolean chargebackRaisesBreachMinimumPayment = booleanOrTrue(command,
                WorkingCapitalLoanProductConstants.chargebackRaisesBreachMinimumPaymentParamName);

        final WorkingCapitalLoanProductRelatedDetail relatedDetail = new WorkingCapitalLoanProductRelatedDetail(amortizationType,
                paymentAmountCalculationStrategy, annualEir, paymentAmount, npvDayCount, principal, periodPaymentRate, repaymentEvery,
                repaymentFrequencyType, discount, delinquencyGraceDays, delinquencyStartType, breachGraceDays, breachStartType,
                chargebackRaisesDelinquencyMinimumPayment, chargebackRaisesBreachMinimumPayment);

        // Min/max constraints
        final BigDecimal minPrincipal = command.parameterExists(WorkingCapitalLoanProductConstants.minPrincipalParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.minPrincipalParamName)
                : null;
        final BigDecimal maxPrincipal = command.parameterExists(WorkingCapitalLoanProductConstants.maxPrincipalParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.maxPrincipalParamName)
                : null;
        final BigDecimal minPeriodPaymentRate = command.parameterExists(WorkingCapitalLoanProductConstants.minPeriodPaymentRateParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.minPeriodPaymentRateParamName)
                : null;
        final BigDecimal maxPeriodPaymentRate = command.parameterExists(WorkingCapitalLoanProductConstants.maxPeriodPaymentRateParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.maxPeriodPaymentRateParamName)
                : null;
        final BigDecimal minAnnualEir = command.parameterExists(WorkingCapitalLoanProductConstants.minAnnualEirParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.minAnnualEirParamName)
                : null;
        final BigDecimal maxAnnualEir = command.parameterExists(WorkingCapitalLoanProductConstants.maxAnnualEirParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.maxAnnualEirParamName)
                : null;
        final BigDecimal minPaymentAmount = command.parameterExists(WorkingCapitalLoanProductConstants.minPaymentAmountParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.minPaymentAmountParamName)
                : null;
        final BigDecimal maxPaymentAmount = command.parameterExists(WorkingCapitalLoanProductConstants.maxPaymentAmountParamName)
                ? command.bigDecimalValueOfParameterNamed(WorkingCapitalLoanProductConstants.maxPaymentAmountParamName)
                : null;
        final WorkingCapitalLoanProductMinMaxConstraints minMaxConstraints = new WorkingCapitalLoanProductMinMaxConstraints(minPrincipal,
                maxPrincipal, minPeriodPaymentRate, maxPeriodPaymentRate, minAnnualEir, maxAnnualEir, minPaymentAmount, maxPaymentAmount);

        // Accounting
        final String accountingRuleValue = command.parameterExists(WorkingCapitalLoanProductConstants.accountingRuleParamName)
                ? command.stringValueOfParameterNamed(WorkingCapitalLoanProductConstants.accountingRuleParamName)
                : WorkingCapitalAccountingRuleType.NONE.name();
        final WorkingCapitalAccountingRuleType accountingRule = WorkingCapitalAccountingRuleType.valueOf(accountingRuleValue);

        // Configurable attributes
        final WorkingCapitalLoanProductConfigurableAttributes configurableAttributes = createConfigurableAttributesFromCommand(command);

        return new WorkingCapitalLoanProduct(name, shortName, externalId, fund, delinquencyBucket, startDate, closeDate, description,
                accountingRule, currency, relatedDetail, minMaxConstraints, paymentAllocationRules, configurableAttributes, breach,
                nearBreach);
    }

    private WorkingCapitalBreach findBreachByIdIfProvided(final Long breachId) {
        if (breachId == null) {
            return null;
        }
        return this.breachRepository.findById(breachId)
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wclp.breach.not.found",
                        "Working Capital Breach with id " + breachId + " was not found.", breachId));
    }

    private WorkingCapitalNearBreach findNearBreachByIdIfProvided(final Long nearBreachId) {
        return (nearBreachId == null) ? null
                : this.nearBreachRepository.findById(nearBreachId)
                        .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wclp.near.breach.not.found",
                                "Working Capital Near Breach with id " + nearBreachId + " was not found.", nearBreachId));
    }

    private WorkingCapitalLoanProductConfigurableAttributes createConfigurableAttributesFromCommand(final JsonCommand command) {
        boolean delinquencyBucketClassification = false;
        boolean breach = false;
        boolean discountDefault = false;
        boolean periodPaymentFrequency = false;
        boolean periodPaymentFrequencyType = false;

        if (command.parameterExists(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName)) {
            final JsonObject allowOverrides = command.parsedJson().getAsJsonObject()
                    .getAsJsonObject(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName);
            if (allowOverrides != null && !allowOverrides.isJsonNull()) {
                if (allowOverrides.has(WorkingCapitalLoanProductConstants.delinquencyBucketClassificationOverridableParamName)
                        && !allowOverrides.get(WorkingCapitalLoanProductConstants.delinquencyBucketClassificationOverridableParamName)
                                .isJsonNull()) {
                    delinquencyBucketClassification = allowOverrides
                            .get(WorkingCapitalLoanProductConstants.delinquencyBucketClassificationOverridableParamName).getAsBoolean();
                }
                if (allowOverrides.has(WorkingCapitalLoanProductConstants.breachOverridableParamName)
                        && !allowOverrides.get(WorkingCapitalLoanProductConstants.breachOverridableParamName).isJsonNull()) {
                    breach = allowOverrides.get(WorkingCapitalLoanProductConstants.breachOverridableParamName).getAsBoolean();
                }
                if (allowOverrides.has(WorkingCapitalLoanProductConstants.discountDefaultOverridableParamName)
                        && !allowOverrides.get(WorkingCapitalLoanProductConstants.discountDefaultOverridableParamName).isJsonNull()) {
                    discountDefault = allowOverrides.get(WorkingCapitalLoanProductConstants.discountDefaultOverridableParamName)
                            .getAsBoolean();
                }
                if (allowOverrides.has(WorkingCapitalLoanProductConstants.periodPaymentFrequencyOverridableParamName) && !allowOverrides
                        .get(WorkingCapitalLoanProductConstants.periodPaymentFrequencyOverridableParamName).isJsonNull()) {
                    periodPaymentFrequency = allowOverrides
                            .get(WorkingCapitalLoanProductConstants.periodPaymentFrequencyOverridableParamName).getAsBoolean();
                }
                if (allowOverrides.has(WorkingCapitalLoanProductConstants.periodPaymentFrequencyTypeOverridableParamName) && !allowOverrides
                        .get(WorkingCapitalLoanProductConstants.periodPaymentFrequencyTypeOverridableParamName).isJsonNull()) {
                    periodPaymentFrequencyType = allowOverrides
                            .get(WorkingCapitalLoanProductConstants.periodPaymentFrequencyTypeOverridableParamName).getAsBoolean();
                }
            }
        }

        final WorkingCapitalLoanProductConfigurableAttributes configurableAttributes = new WorkingCapitalLoanProductConfigurableAttributes();
        configurableAttributes.setDelinquencyBucketClassification(delinquencyBucketClassification);
        configurableAttributes.setBreach(breach);
        configurableAttributes.setDiscountDefaultOverridable(discountDefault);
        configurableAttributes.setPeriodPaymentFrequency(periodPaymentFrequency);
        configurableAttributes.setPeriodPaymentFrequencyType(periodPaymentFrequencyType);
        return configurableAttributes;
    }

    private Fund findFundByIdIfProvided(final Long fundId) {
        if (fundId == null) {
            return null;
        }
        return this.fundRepository.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId));
    }

    private static boolean booleanOrTrue(final JsonCommand command, final String paramName) {
        final Boolean value = command.booleanObjectValueOfParameterNamed(paramName);
        return value == null || value;
    }
}
