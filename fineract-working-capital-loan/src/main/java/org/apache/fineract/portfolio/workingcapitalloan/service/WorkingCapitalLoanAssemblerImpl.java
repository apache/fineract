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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import com.google.gson.JsonElement;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormat;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatLookup;
import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberGeneratorService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepository;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.portfolio.fund.domain.Fund;
import org.apache.fineract.portfolio.fund.domain.FundRepository;
import org.apache.fineract.portfolio.fund.exception.FundNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanproduct.data.CreditAllocationData;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDisbursementDetails;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPaymentAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanCreditAllocationMapper;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanPaymentAllocationMapper;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloanbreach.repository.WorkingCapitalBreachRepository;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.domain.WorkingCapitalNearBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.repository.WorkingCapitalNearBreachRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.data.WorkingCapitalPaymentAllocationData;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalCreditAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanBreachStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanDelinquencyStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductPaymentAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetail;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.repository.WorkingCapitalLoanProductRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanAssemblerImpl implements WorkingCapitalLoanAssembler {

    private final FromJsonHelper fromApiJsonHelper;
    private final WorkingCapitalLoanProductRepository loanProductRepository;
    private final ClientRepository clientRepository;
    private final FundRepository fundRepository;
    private final WorkingCapitalDelinquencyBucketResolver workingCapitalDelinquencyBucketResolver;
    private final ExternalIdFactory externalIdFactory;
    private final WorkingCapitalAdvancedPaymentAllocationsJsonParser paymentAllocationParser;
    private final AccountNumberFormatLookup accountNumberFormatLookup;
    private final AccountNumberGeneratorService accountNumberGeneratorService;
    private final WorkingCapitalLoanRepository workingCapitalLoanRepository;
    private final WorkingCapitalBreachRepository breachRepository;
    private final WorkingCapitalNearBreachRepository nearBreachRepository;
    private final WorkingCapitalLoanPaymentAllocationMapper workingCapitalLoanPaymentAllocationMapper;
    private final WorkingCapitalCreditAllocationsJsonParser creditAllocationParser;
    private final WorkingCapitalLoanCreditAllocationMapper workingCapitalLoanCreditAllocationMapper;

    @Override
    public WorkingCapitalLoan assembleFrom(final JsonCommand command) {
        final JsonElement element = command.parsedJson();

        final Long clientId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.clientIdParameterName, element);
        final Client client = clientRepository.findById(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));

        final Long productId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.productIdParameterName, element);
        final WorkingCapitalLoanProduct product = loanProductRepository.findById(productId)
                .orElseThrow(() -> new WorkingCapitalLoanProductNotFoundException(productId));

        final Long fundId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.fundIdParameterName, element);
        final Fund fund = fundId != null ? fundRepository.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId)) : null;

        final String accountNo = fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.accountNoParameterName, element);
        final String externalIdStr = fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.externalIdParameterName, element);
        final ExternalId externalId = externalIdFactory.create(externalIdStr);

        final BigDecimal principal = fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.principalAmountParamName, element);
        final BigDecimal totalPaymentVolume = fromApiJsonHelper
                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, element);

        final LocalDate submittedOnDate = fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnDateParameterName,
                element) ? fromApiJsonHelper.extractLocalDateNamed(WorkingCapitalLoanConstants.submittedOnDateParameterName, element)
                        : DateUtils.getBusinessLocalDate();
        final LocalDate expectedDisbursementDate = fromApiJsonHelper
                .extractLocalDateNamed(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, element);

        final WorkingCapitalLoanProductRelatedDetails loanProductRelatedDetails = buildLoanProductRelatedDetails(element, product);

        final WorkingCapitalLoan loan = new WorkingCapitalLoan();
        loan.setAccountNumber(StringUtils.defaultIfBlank(accountNo, null));
        loan.setExternalId(externalId);
        loan.setClient(client);
        loan.setFund(fund);
        loan.setLoanProduct(product);
        loan.setLoanStatus(LoanStatus.SUBMITTED_AND_PENDING_APPROVAL);
        final Integer currentMaxLoanProductCounter = workingCapitalLoanRepository
                .findMaxLoanProductCounterByClientAndProduct(client.getId(), product.getId());
        final int newLoanProductCounter = currentMaxLoanProductCounter == null ? 1 : currentMaxLoanProductCounter + 1;
        loan.setLoanProductCounter(newLoanProductCounter);
        loan.setLoanCounter(newLoanProductCounter);
        loan.setSubmittedOnDate(submittedOnDate);
        if (expectedDisbursementDate != null) {
            final WorkingCapitalLoanDisbursementDetails detail = new WorkingCapitalLoanDisbursementDetails();
            detail.setWcLoan(loan);
            detail.setExpectedDisbursementDate(expectedDisbursementDate);
            detail.setExpectedAmount(principal);
            loan.getDisbursementDetails().add(detail);
        }

        loan.setProposedPrincipal(principal);
        loan.setApprovedPrincipal(BigDecimal.ZERO);
        final WorkingCapitalLoanBalance balance = WorkingCapitalLoanBalance.createFor(loan);
        loan.setTotalPaymentVolume(totalPaymentVolume);
        loan.setBalance(balance);
        loan.setLoanProductRelatedDetails(loanProductRelatedDetails);

        copyPaymentAllocationRules(loan, command, product);
        copyCreditAllocationRules(loan, command, product);

        return loan;
    }

    private WorkingCapitalLoanProductRelatedDetails buildLoanProductRelatedDetails(final JsonElement element,
            final WorkingCapitalLoanProduct product) {
        final WorkingCapitalLoanProductRelatedDetail productDetail = product.getRelatedDetail();
        final MonetaryCurrency currency = product.getCurrency();

        final WorkingCapitalLoanProductRelatedDetails detail = new WorkingCapitalLoanProductRelatedDetails();
        detail.setCurrency(currency);
        detail.setPrincipal(fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.principalAmountParamName, element)
                ? fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.principalAmountParamName, element)
                : productDetail.getPrincipal());
        detail.setPaymentAmountCalculationStrategy(productDetail.getPaymentAmountCalculationStrategy());
        if (productDetail.getPaymentAmountCalculationStrategy() != null
                && productDetail.getPaymentAmountCalculationStrategy().isPaymentAmount()) {
            detail.setPaymentAmount(requestedOrProductDefault(WorkingCapitalLoanProductConstants.paymentAmountParamName, element,
                    productDetail.getPaymentAmount()));
            detail.setPeriodPaymentRate(null);
            detail.setAnnualEir(null);
        } else if (productDetail.getPaymentAmountCalculationStrategy() != null
                && productDetail.getPaymentAmountCalculationStrategy().isAnnualEir()) {
            detail.setAnnualEir(
                    requestedOrProductDefault(WorkingCapitalLoanConstants.annualEirParamName, element, productDetail.getAnnualEir()));
            detail.setPeriodPaymentRate(null);
            detail.setPaymentAmount(null);
        } else {
            detail.setPeriodPaymentRate(fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.periodPaymentRateParamName, element)
                    ? fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.periodPaymentRateParamName, element)
                    : productDetail.getPeriodPaymentRate());
            detail.setAnnualEir(null);
            detail.setPaymentAmount(null);
        }
        detail.setRepaymentEvery(fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element)
                ? fromApiJsonHelper.extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element)
                : productDetail.getRepaymentEvery());
        detail.setRepaymentFrequencyType(
                fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element)
                        ? WorkingCapitalLoanPeriodFrequencyType.valueOf(fromApiJsonHelper
                                .extractStringNamed(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element))
                        : productDetail.getRepaymentFrequencyType());
        detail.setAmortizationType(productDetail.getAmortizationType());
        detail.setNpvDayCount(productDetail.getNpvDayCount());
        detail.setChargebackRaisesDelinquencyMinimumPayment(productDetail.isChargebackRaisesDelinquencyMinimumPayment());
        detail.setChargebackRaisesBreachMinimumPayment(productDetail.isChargebackRaisesBreachMinimumPayment());
        detail.setDiscountProposed(fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.discountParamName, element)
                ? fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.discountParamName, element)
                : null);
        if (detail.getDiscountProposed() == null && productDetail.getDiscount() != null
                && productDetail.getDiscount().compareTo(BigDecimal.ZERO) > 0
                && !product.getConfigurableAttributes().isDiscountDefaultOverridable()) {
            detail.setDiscountProposed(productDetail.getDiscount());
        }
        // Present (even as null) overrides product; omitted inherits. Matches delinquency bucket and loan update.
        if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachIdParamName, element)) {
            final Long breachId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.breachIdParamName, element);
            detail.setBreach(breachId != null ? findBreachById(breachId) : null);
        } else {
            detail.setBreach(product.getBreach());
        }
        if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.nearBreachIdParamName, element)) {
            final Long nearBreachId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName, element);
            detail.setNearBreach(nearBreachId != null ? findNearBreachById(nearBreachId) : null);
        } else {
            detail.setNearBreach(product.getNearBreach());
        }
        detail.setDelinquencyGraceDays(
                fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element)
                        ? fromApiJsonHelper.extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
                                element)
                        : productDetail.getDelinquencyGraceDays());
        detail.setBreachGraceDays(fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element)
                ? fromApiJsonHelper.extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element)
                : productDetail.getBreachGraceDays());
        // Present (including null) overrides product; omitted inherits — same contract as parents/grace days.
        if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element)) {
            final String delinquencyStartTypeValue = fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element);
            detail.setDelinquencyStartType(
                    delinquencyStartTypeValue != null ? WorkingCapitalLoanDelinquencyStartType.fromString(delinquencyStartTypeValue)
                            : null);
        } else {
            detail.setDelinquencyStartType(productDetail.getDelinquencyStartType());
        }
        if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element)) {
            final String breachStartTypeValue = fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element);
            detail.setBreachStartType(
                    breachStartTypeValue != null ? WorkingCapitalLoanBreachStartType.fromString(breachStartTypeValue) : null);
        } else {
            detail.setBreachStartType(productDetail.getBreachStartType());
        }

        if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, element)) {
            final Long bucketId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName,
                    element);
            detail.setDelinquencyBucket(workingCapitalDelinquencyBucketResolver.findWorkingCapitalBucketByIdIfProvided(bucketId));
        } else {
            detail.setDelinquencyBucket(product.getDelinquencyBucket());
        }
        if (detail.getDelinquencyBucket() == null) {
            detail.setDelinquencyGraceDays(null);
            detail.setDelinquencyStartType(null);
        }
        if (detail.getBreach() == null) {
            detail.setBreachGraceDays(null);
            detail.setBreachStartType(null);
            detail.setNearBreach(null);
        }

        return detail;
    }

    /**
     * The strategy input the request sets, else the product default. An explicit null falls back too, as the validator
     * resolved it: storing null would leave the loan without the input every later schedule check reads from it.
     */
    private BigDecimal requestedOrProductDefault(final String paramName, final JsonElement element, final BigDecimal productDefault) {
        final BigDecimal requested = fromApiJsonHelper.extractBigDecimalWithLocaleNamed(paramName, element);
        return requested != null ? requested : productDefault;
    }

    private List<WorkingCapitalPaymentAllocationData> copyPaymentAllocationRules(final WorkingCapitalLoan loan, final JsonCommand command,
            final WorkingCapitalLoanProduct product) {
        final List<WorkingCapitalLoanProductPaymentAllocationRule> rules;
        if (command.hasNonNullParameter(WorkingCapitalLoanProductConstants.paymentAllocationParamName)) {
            rules = paymentAllocationParser.assembleWCPaymentAllocationRules(command);
        } else {
            rules = product.getPaymentAllocationRules().stream().toList();
        }

        final Map<PaymentAllocationTransactionType, WorkingCapitalLoanPaymentAllocationRule> existingRulesByTransactionType = new HashMap<>();
        final HashSet<PaymentAllocationTransactionType> incomingTransactionTypes = new HashSet<>(
                rules.stream().map(WorkingCapitalLoanProductPaymentAllocationRule::getTransactionType).toList());

        loan.getPaymentAllocationRules().removeIf(existingRule -> {
            if (!incomingTransactionTypes.contains(existingRule.getTransactionType())) {
                return true;
            }
            return existingRulesByTransactionType.putIfAbsent(existingRule.getTransactionType(), existingRule) != null;
        });

        for (final WorkingCapitalLoanProductPaymentAllocationRule rule : rules) {
            final WorkingCapitalLoanPaymentAllocationRule existingRule = existingRulesByTransactionType.get(rule.getTransactionType());
            if (existingRule != null) {
                existingRule.setAllocationTypes(rule.getAllocationTypes());
            } else {
                final WorkingCapitalLoanPaymentAllocationRule newRule = new WorkingCapitalLoanPaymentAllocationRule(loan,
                        rule.getTransactionType(), rule.getAllocationTypes());
                loan.getPaymentAllocationRules().add(newRule);
                existingRulesByTransactionType.put(rule.getTransactionType(), newRule);
            }
        }
        return workingCapitalLoanPaymentAllocationMapper.paymentAllocationRulesToData(loan.getPaymentAllocationRules());
    }

    /**
     * Gives a new loan its own credit allocation rules: the rules in {@code creditAllocation} when it is an array (an
     * empty array gives the loan no rules, so chargebacks go to principal). When the parameter is absent or null, the
     * loan gets a copy of the product rules.
     */
    private void copyCreditAllocationRules(final WorkingCapitalLoan loan, final JsonCommand command,
            final WorkingCapitalLoanProduct product) {
        final List<WorkingCapitalLoanProductCreditAllocationRule> requested = requestedCreditAllocationRules(command);
        replaceCreditAllocationRules(loan, requested != null ? requested : product.getCreditAllocationRules().stream().toList());
    }

    /**
     * Returns the rules in {@code creditAllocation}, or null when the parameter is absent or null.
     */
    private List<WorkingCapitalLoanProductCreditAllocationRule> requestedCreditAllocationRules(final JsonCommand command) {
        return command.parameterExists(WorkingCapitalLoanProductConstants.creditAllocationParamName)
                ? creditAllocationParser.assembleCreditAllocationRules(command)
                : null;
    }

    private void replaceCreditAllocationRules(final WorkingCapitalLoan loan,
            final List<WorkingCapitalLoanProductCreditAllocationRule> rules) {
        final Map<CreditAllocationTransactionType, WorkingCapitalLoanProductCreditAllocationRule> rulesByType = new EnumMap<>(
                CreditAllocationTransactionType.class);
        rules.forEach(rule -> rulesByType.put(rule.getTransactionType(), rule));
        loan.getCreditAllocationRules().removeIf(existing -> !rulesByType.containsKey(existing.getTransactionType()));
        for (final WorkingCapitalLoanProductCreditAllocationRule rule : rulesByType.values()) {
            final List<AllocationType> allocationTypes = rule.getAllocationTypes() != null ? List.copyOf(rule.getAllocationTypes())
                    : List.of();
            final WorkingCapitalLoanCreditAllocationRule existing = loan.getCreditAllocationRules().stream()
                    .filter(loanRule -> loanRule.getTransactionType() == rule.getTransactionType()).findFirst().orElse(null);
            if (existing != null) {
                existing.setAllocationStrategy(rule.getAllocationStrategy());
                existing.setAllocationTypes(allocationTypes);
            } else {
                loan.getCreditAllocationRules().add(new WorkingCapitalLoanCreditAllocationRule(loan, rule.getTransactionType(),
                        rule.getAllocationStrategy(), allocationTypes));
            }
        }
    }

    @Override
    public Map<String, Object> updateFrom(final JsonCommand command, final WorkingCapitalLoan loan) {
        final Map<String, Object> changes = new HashMap<>();
        final JsonElement element = command.parsedJson();

        if (command.isChangeInLongParameterNamed(WorkingCapitalLoanConstants.clientIdParameterName,
                loan.getClient() != null ? loan.getClient().getId() : null)) {
            final Long clientId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.clientIdParameterName, element);
            final Client client = clientRepository.findById(clientId).orElseThrow(() -> new ClientNotFoundException(clientId));
            loan.setClient(client);
            changes.put(WorkingCapitalLoanConstants.clientIdParameterName, clientId);
        }
        final boolean productChanged = command.isChangeInLongParameterNamed(WorkingCapitalLoanConstants.productIdParameterName,
                loan.productId());
        if (productChanged) {
            final Long productId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.productIdParameterName, element);
            final WorkingCapitalLoanProduct product = loanProductRepository.findById(productId)
                    .orElseThrow(() -> new WorkingCapitalLoanProductNotFoundException(productId));
            loan.setLoanProduct(product);
            changes.put(WorkingCapitalLoanConstants.productIdParameterName, productId);
        }
        final Long existingFundId = loan.getFund() != null ? loan.getFund().getId() : null;
        if (command.isChangeInLongParameterNamed(WorkingCapitalLoanConstants.fundIdParameterName, existingFundId)) {
            final Long fundId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.fundIdParameterName, element);
            final Fund fund = fundId != null ? fundRepository.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId)) : null;
            loan.setFund(fund);
            changes.put(WorkingCapitalLoanConstants.fundIdParameterName, fundId);
        }
        if (command.isChangeInStringParameterNamed(WorkingCapitalLoanConstants.accountNoParameterName, loan.getAccountNumber())) {
            final String accountNo = fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.accountNoParameterName, element);
            loan.setAccountNumber(accountNo);
            changes.put(WorkingCapitalLoanConstants.accountNoParameterName, loan.getAccountNumber());
        }
        if (command.parameterExists(WorkingCapitalLoanConstants.externalIdParameterName)) {
            final ExternalId existing = loan.getExternalId();
            final boolean changed = existing == null
                    ? command.stringValueOfParameterNamed(WorkingCapitalLoanConstants.externalIdParameterName) != null
                    : command.isChangeInExternalIdParameterNamed(WorkingCapitalLoanConstants.externalIdParameterName, existing);
            if (changed) {
                final String externalIdStr = fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.externalIdParameterName,
                        element);
                loan.setExternalId(externalIdFactory.create(externalIdStr));
                changes.put(WorkingCapitalLoanConstants.externalIdParameterName, externalIdStr);
            }
        }
        final WorkingCapitalLoanProductRelatedDetails detail = loan.getLoanProductRelatedDetails();
        if (productChanged && detail != null && loan.getLoanProduct().getRelatedDetail() != null) {
            final WorkingCapitalLoanProductRelatedDetail productDetail = loan.getLoanProduct().getRelatedDetail();
            detail.setChargebackRaisesDelinquencyMinimumPayment(productDetail.isChargebackRaisesDelinquencyMinimumPayment());
            detail.setChargebackRaisesBreachMinimumPayment(productDetail.isChargebackRaisesBreachMinimumPayment());
        }
        if (command.isChangeInBigDecimalParameterNamed(WorkingCapitalLoanConstants.principalAmountParamName, loan.getProposedPrincipal())) {
            final BigDecimal principal = fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.principalAmountParamName, element);
            loan.setProposedPrincipal(principal);
            loan.setApprovedPrincipal(BigDecimal.ZERO);
            if (detail != null) {
                detail.setPrincipal(principal);
            }
            // The expected disbursement amount follows the proposed principal until approval overrides it.
            if (!loan.getDisbursementDetails().isEmpty()) {
                loan.getDisbursementDetails().getFirst().setExpectedAmount(principal);
            }
            changes.put(WorkingCapitalLoanConstants.principalAmountParamName, principal);
        }
        final BigDecimal currenttotalPaymentVolumeVolume = loan.getTotalPaymentVolume();
        if (command.isChangeInBigDecimalParameterNamed(WorkingCapitalLoanConstants.totalPaymentVolumeParamName,
                currenttotalPaymentVolumeVolume)) {
            final BigDecimal totalPaymentVolume = fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, element);
            loan.setTotalPaymentVolume(totalPaymentVolume);
            changes.put(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, totalPaymentVolume);
        }
        if (command.isChangeInLocalDateParameterNamed(WorkingCapitalLoanConstants.submittedOnDateParameterName,
                loan.getSubmittedOnDate())) {
            final LocalDate submittedOnDate = fromApiJsonHelper
                    .extractLocalDateNamed(WorkingCapitalLoanConstants.submittedOnDateParameterName, element);
            loan.setSubmittedOnDate(submittedOnDate);
            changes.put(WorkingCapitalLoanConstants.submittedOnDateParameterName, submittedOnDate);
        }
        final LocalDate currentExpectedDisbursementDate = loan.getDisbursementDetails().isEmpty() ? null
                : loan.getDisbursementDetails().get(0).getExpectedDisbursementDate();
        if (command.isChangeInLocalDateParameterNamed(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName,
                currentExpectedDisbursementDate)) {
            final LocalDate expectedDisbursementDate = fromApiJsonHelper
                    .extractLocalDateNamed(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, element);
            if (!loan.getDisbursementDetails().isEmpty()) {
                loan.getDisbursementDetails().getFirst().setExpectedDisbursementDate(expectedDisbursementDate);
            } else if (expectedDisbursementDate != null) {
                final WorkingCapitalLoanDisbursementDetails disbursementDetail = new WorkingCapitalLoanDisbursementDetails();
                disbursementDetail.setWcLoan(loan);
                disbursementDetail.setExpectedDisbursementDate(expectedDisbursementDate);
                disbursementDetail.setExpectedAmount(loan.getProposedPrincipal());
                loan.getDisbursementDetails().add(disbursementDetail);
            }
            changes.put(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, expectedDisbursementDate);
        }

        if (detail != null) {
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element)
                    && command.isChangeInBigDecimalParameterNamed(WorkingCapitalLoanProductConstants.periodPaymentRateParamName,
                            detail.getPeriodPaymentRate())) {
                final BigDecimal periodPaymentRate = fromApiJsonHelper
                        .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element);
                detail.setPeriodPaymentRate(periodPaymentRate);
                changes.put(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, periodPaymentRate);
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.annualEirParamName, element)
                    && command.isChangeInBigDecimalParameterNamed(WorkingCapitalLoanConstants.annualEirParamName, detail.getAnnualEir())) {
                final BigDecimal annualEir = fromApiJsonHelper
                        .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.annualEirParamName, element);
                detail.setAnnualEir(annualEir);
                changes.put(WorkingCapitalLoanConstants.annualEirParamName, annualEir);
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.paymentAmountParamName, element)
                    && command.isChangeInBigDecimalParameterNamed(WorkingCapitalLoanProductConstants.paymentAmountParamName,
                            detail.getPaymentAmount())) {
                final BigDecimal paymentAmount = fromApiJsonHelper
                        .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.paymentAmountParamName, element);
                detail.setPaymentAmount(paymentAmount);
                changes.put(WorkingCapitalLoanProductConstants.paymentAmountParamName, paymentAmount);
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element)
                    && command.isChangeInIntegerParameterNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName,
                            detail.getRepaymentEvery())) {
                final Integer repaymentEvery = fromApiJsonHelper
                        .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element);
                detail.setRepaymentEvery(repaymentEvery);
                changes.put(WorkingCapitalLoanProductConstants.repaymentEveryParamName, repaymentEvery);
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element)
                    && command.isChangeInStringParameterNamed(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName,
                            detail.getRepaymentFrequencyType().name())) {
                final WorkingCapitalLoanPeriodFrequencyType type = WorkingCapitalLoanPeriodFrequencyType.valueOf(
                        fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element));
                detail.setRepaymentFrequencyType(type);
                changes.put(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, type.name());
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.discountParamName, element)) {
                final BigDecimal discount = fromApiJsonHelper
                        .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.discountParamName, element);
                // Compare against the proposed discount: the effective one is only set at disbursement.
                if (command.isChangeInBigDecimalParameterNamed(WorkingCapitalLoanProductConstants.discountParamName,
                        detail.getDiscountProposed())) {
                    detail.setDiscountProposed(discount);
                    changes.put(WorkingCapitalLoanProductConstants.discountParamName, discount);
                }
            }
            final Long existingBreachId = detail.getBreach() != null ? detail.getBreach().getId() : null;
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachIdParamName, element)
                    && command.isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.breachIdParamName, existingBreachId)) {
                final Long breachId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.breachIdParamName, element);
                detail.setBreach(breachId != null ? findBreachById(breachId) : null);
                changes.put(WorkingCapitalLoanProductConstants.breachIdParamName, breachId);
                if (breachId == null) {
                    detail.clearBreachSettings(changes);
                    if (detail.getNearBreach() != null) {
                        detail.setNearBreach(null);
                        changes.put(WorkingCapitalLoanProductConstants.nearBreachIdParamName, null);
                    }
                }
            }
            final Long existingNearBreachId = detail.getNearBreach() != null ? detail.getNearBreach().getId() : null;
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.nearBreachIdParamName, element) && command
                    .isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName, existingNearBreachId)) {
                final Long nearBreachId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName,
                        element);
                detail.setNearBreach(nearBreachId != null ? findNearBreachById(nearBreachId) : null);
                changes.put(WorkingCapitalLoanProductConstants.nearBreachIdParamName, nearBreachId);
            }
            final Long existingBucketId = detail.getDelinquencyBucket() != null ? detail.getDelinquencyBucket().getId() : null;
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, element) && command
                    .isChangeInLongParameterNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, existingBucketId)) {
                final Long bucketId = fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName,
                        element);
                detail.setDelinquencyBucket(workingCapitalDelinquencyBucketResolver.findWorkingCapitalBucketByIdIfProvided(bucketId));
                changes.put(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, bucketId);
                if (bucketId == null) {
                    detail.clearDelinquencySettings(changes);
                }
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element)) {
                final Integer delinquencyGraceDays = fromApiJsonHelper
                        .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element);
                if (command.isChangeInIntegerParameterNamed(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
                        detail.getDelinquencyGraceDays())) {
                    detail.setDelinquencyGraceDays(delinquencyGraceDays);
                    changes.put(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, delinquencyGraceDays);
                }
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element)) {
                final Integer breachGraceDays = fromApiJsonHelper
                        .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element);
                if (command.isChangeInIntegerParameterNamed(WorkingCapitalLoanProductConstants.breachGraceDaysParamName,
                        detail.getBreachGraceDays())) {
                    detail.setBreachGraceDays(breachGraceDays);
                    changes.put(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, breachGraceDays);
                }
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element)) {
                final String existingValue = detail.getDelinquencyStartType() != null ? detail.getDelinquencyStartType().name() : null;
                if (command.isChangeInStringParameterNamed(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName,
                        existingValue)) {
                    final String delinquencyStartTypeValue = fromApiJsonHelper
                            .extractStringNamed(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element);
                    if (delinquencyStartTypeValue != null) {
                        final WorkingCapitalLoanDelinquencyStartType type = WorkingCapitalLoanDelinquencyStartType
                                .fromString(delinquencyStartTypeValue);
                        detail.setDelinquencyStartType(type);
                        changes.put(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, type.getCode());
                    } else {
                        detail.setDelinquencyStartType(null);
                        changes.put(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, null);
                    }
                }
            }
            if (fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element)) {
                final String existingValue = detail.getBreachStartType() != null ? detail.getBreachStartType().name() : null;
                if (command.isChangeInStringParameterNamed(WorkingCapitalLoanProductConstants.breachStartTypeParamName, existingValue)) {
                    final String breachStartTypeValue = fromApiJsonHelper
                            .extractStringNamed(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element);
                    if (breachStartTypeValue != null) {
                        final WorkingCapitalLoanBreachStartType type = WorkingCapitalLoanBreachStartType.fromString(breachStartTypeValue);
                        detail.setBreachStartType(type);
                        changes.put(WorkingCapitalLoanProductConstants.breachStartTypeParamName, type.getCode());
                    } else {
                        detail.setBreachStartType(null);
                        changes.put(WorkingCapitalLoanProductConstants.breachStartTypeParamName, null);
                    }
                }
            }
        }

        // A loan copies its allocation rules from its product. When the product changes and the request gives no rules
        // of its own, the loan takes a copy of the new product's rules, as at loan creation.
        if (productChanged || command.hasNonNullParameter(WorkingCapitalLoanProductConstants.paymentAllocationParamName)) {
            List<WorkingCapitalPaymentAllocationData> newPaymentAllocationRules = copyPaymentAllocationRules(loan, command,
                    loan.getLoanProduct());
            changes.put(WorkingCapitalLoanProductConstants.paymentAllocationParamName, newPaymentAllocationRules);
        }

        // Only an array changes the rules: an empty array removes them, null keeps them as they are. A product change
        // without an array copies the rules of the new product.
        final List<WorkingCapitalLoanProductCreditAllocationRule> requestedCreditAllocationRules = productChanged
                ? Objects.requireNonNullElseGet(requestedCreditAllocationRules(command),
                        () -> loan.getLoanProduct().getCreditAllocationRules().stream().toList())
                : requestedCreditAllocationRules(command);
        if (requestedCreditAllocationRules != null) {
            replaceCreditAllocationRules(loan, requestedCreditAllocationRules);
            final List<CreditAllocationData> newCreditAllocationRules = workingCapitalLoanCreditAllocationMapper
                    .creditAllocationRulesToData(loan.getCreditAllocationRules());
            changes.put(WorkingCapitalLoanProductConstants.creditAllocationParamName, newCreditAllocationRules);
        }

        return changes;
    }

    /**
     * If the loan already has an account number, leave it. Otherwise generate via the same infrastructure as Loan
     * (AccountNumberFormat + AccountNumberGeneratorService for EntityAccountType.WORKING_CAPITAL_LOAN).
     */
    @Override
    public void accountNumberGeneration(final WorkingCapitalLoan loan) {
        if (loan.getAccountNumber() != null) {
            return;
        }
        final AccountNumberFormat format = accountNumberFormatLookup.findByAccountType(EntityAccountType.WORKING_CAPITAL_LOAN);
        loan.setAccountNumber(accountNumberGeneratorService.generate(EntityAccountType.WORKING_CAPITAL_LOAN, loan, format));
    }

    private WorkingCapitalBreach findBreachById(final Long breachId) {
        return breachRepository.findById(breachId)
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wclp.breach.not.found",
                        "Working Capital Breach with id " + breachId + " was not found.", breachId));
    }

    private WorkingCapitalNearBreach findNearBreachById(final Long nearBreachId) {
        return nearBreachRepository.findById(nearBreachId)
                .orElseThrow(() -> new GeneralPlatformDomainRuleException("error.msg.wclp.nearbreach.not.found",
                        "Working Capital Near Breach with id " + nearBreachId + " was not found.", nearBreachId));
    }
}
