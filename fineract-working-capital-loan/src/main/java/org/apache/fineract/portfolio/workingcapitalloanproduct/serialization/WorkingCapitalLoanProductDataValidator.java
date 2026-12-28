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
package org.apache.fineract.portfolio.workingcapitalloanproduct.serialization;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.validator.WorkingCapitalNearBreachParseAndValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAccountingRuleType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAdvancedPaymentAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalCreditAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanBreachStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanDelinquencyStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductMinMaxConstraints;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetail;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductDuplicateExternalIdException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductDuplicateNameException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductDuplicateShortNameException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.repository.WorkingCapitalLoanProductRepository;
import org.springframework.stereotype.Component;

/**
 * Validator for Working Capital Loan Product data.
 */
@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanProductDataValidator {

    private final FromJsonHelper fromApiJsonHelper;
    private final WorkingCapitalLoanProductRepository repository;
    private final WorkingCapitalAdvancedPaymentAllocationsJsonParser advancedPaymentAllocationsJsonParser;
    private final WorkingCapitalPaymentAllocationDataValidator paymentAllocationDataValidator;
    private final WorkingCapitalCreditAllocationDataValidator creditAllocationDataValidator;
    private final WorkingCapitalCreditAllocationsJsonParser creditAllocationsJsonParser;
    private final WorkingCapitalNearBreachParseAndValidator workingCapitalNearBreachValidator;

    /**
     * The parameters supported for this command.
     */
    private static final Set<String> SUPPORTED_PARAMETERS = new HashSet<>(
            Arrays.asList("locale", "dateFormat", WorkingCapitalLoanProductConstants.nameParamName, //
                    WorkingCapitalLoanProductConstants.shortNameParamName, //
                    WorkingCapitalLoanProductConstants.descriptionParamName, //
                    WorkingCapitalLoanProductConstants.fundIdParamName, //
                    WorkingCapitalLoanProductConstants.startDateParamName, //
                    WorkingCapitalLoanProductConstants.closeDateParamName, //
                    WorkingCapitalLoanProductConstants.externalIdParamName, //
                    WorkingCapitalLoanProductConstants.currencyCodeParamName, //
                    WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName, //
                    WorkingCapitalLoanProductConstants.inMultiplesOfParamName, //
                    WorkingCapitalLoanProductConstants.amortizationTypeParamName, //
                    WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName, //
                    WorkingCapitalLoanProductConstants.annualEirParamName, //
                    WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, //
                    WorkingCapitalLoanProductConstants.npvDayCountParamName, //
                    WorkingCapitalLoanProductConstants.paymentAllocationParamName, //
                    WorkingCapitalLoanProductConstants.creditAllocationParamName, //
                    WorkingCapitalLoanProductConstants.minPrincipalParamName, //
                    WorkingCapitalLoanProductConstants.principalParamName, //
                    WorkingCapitalLoanProductConstants.maxPrincipalParamName, //
                    WorkingCapitalLoanProductConstants.minPeriodPaymentRateParamName, //
                    WorkingCapitalLoanProductConstants.periodPaymentRateParamName, //
                    WorkingCapitalLoanProductConstants.paymentAmountParamName, //
                    WorkingCapitalLoanProductConstants.minPaymentAmountParamName, //
                    WorkingCapitalLoanProductConstants.maxPaymentAmountParamName, //
                    WorkingCapitalLoanProductConstants.maxPeriodPaymentRateParamName, //
                    WorkingCapitalLoanProductConstants.minAnnualEirParamName, //
                    WorkingCapitalLoanProductConstants.maxAnnualEirParamName, //
                    WorkingCapitalLoanProductConstants.discountParamName, //
                    WorkingCapitalLoanProductConstants.repaymentEveryParamName, //
                    WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, //
                    WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName, //
                    WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, //
                    WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, //
                    WorkingCapitalLoanProductConstants.chargebackRaisesDelinquencyMinimumPaymentParamName, //
                    WorkingCapitalLoanProductConstants.chargebackRaisesBreachMinimumPaymentParamName, //
                    WorkingCapitalLoanProductConstants.breachGraceDaysParamName, //
                    WorkingCapitalLoanProductConstants.breachStartTypeParamName, //
                    WorkingCapitalLoanProductConstants.accountingRuleParamName, //
                    WorkingCapitalLoanProductConstants.fundSourceAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.loanPortfolioAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.transfersInSuspenseAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.deferredIncomeLiabilityAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromDiscountFeeAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.receivableFeeAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.receivablePenaltyAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromFeeAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromPenaltyAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromRecoveryAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.writeOffAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.overpaymentLiabilityAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromChargeOffFeesAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromChargeOffPenaltyAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromGoodwillCreditFeesAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.incomeFromGoodwillCreditPenaltyAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.goodwillCreditAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.chargeOffExpenseAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.chargeOffFraudExpenseAccountIdParamName, //
                    WorkingCapitalLoanProductConstants.breachIdParamName, //
                    WorkingCapitalLoanProductConstants.nearBreachIdParamName, //
                    WorkingCapitalLoanProductConstants.paymentChannelToFundSourceMappingsParamName, //
                    WorkingCapitalLoanProductConstants.feeToIncomeAccountMappingsParamName, //
                    WorkingCapitalLoanProductConstants.penaltyToIncomeAccountMappingsParamName, //
                    WorkingCapitalLoanProductConstants.chargeOffReasonToExpenseAccountMappingsParamName, //
                    WorkingCapitalLoanProductConstants.writeOffReasonsToExpenseMappingsParamName, //
                    WorkingCapitalLoanProductConstants.breachIdParamName //
            ));

    public void validateForCreate(final String json) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, SUPPORTED_PARAMETERS);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(WorkingCapitalLoanProductConstants.WCLP_RESOURCE_NAME);

        final JsonElement element = this.fromApiJsonHelper.parse(json);

        // Validate dates
        validateInputDates(element, baseDataValidator);

        // Validate Details category
        final String name = validateDetailsFields(element, baseDataValidator, true);
        final String shortName = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.shortNameParamName, element);

        // Validate Currency category
        validateCurrencyFields(element, baseDataValidator, true);

        // Validate Settings category
        validateSettingsFields(element, baseDataValidator, true, null);

        // Validate payment allocation (required on create – must be provided and non-empty)
        if (!this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.paymentAllocationParamName, element)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAllocationParamName).value(null).notNull();
        } else {
            this.paymentAllocationDataValidator.validate(element, baseDataValidator);
            final JsonCommand command = JsonCommand.fromJsonElement(null, element, this.fromApiJsonHelper);
            this.advancedPaymentAllocationsJsonParser.assembleWCPaymentAllocationRules(command);
        }

        // Validate credit allocation (optional)
        validateCreditAllocation(element, baseDataValidator, dataValidationErrors);

        // Validate Term category
        final BigDecimal principal = validateTermFields(element, baseDataValidator, true);

        final Integer currencyDigits = requestedCurrencyDigits(element, null);
        validateMinMaxRanges(element, baseDataValidator, principal, null, currencyDigits);

        validatePaymentAmountCalculationStrategy(element, baseDataValidator, true, null, null, currencyDigits);

        // Validate configurable attributes if present
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName, element)) {
            validateConfigurableAttributes(element, baseDataValidator);
        }

        // Validate accounting
        validateAccountingRule(element, baseDataValidator, true);

        // Throw validation errors if any exist
        throwExceptionIfValidationWarningsExist(dataValidationErrors);

        // Check for duplicates
        final String externalIdValue = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.externalIdParamName,
                element);
        if (externalIdValue != null && !externalIdValue.isBlank()) {
            final ExternalId externalId = ExternalIdFactory.produce(externalIdValue);
            if (this.repository.existsByExternalId(externalId)) {
                throw new WorkingCapitalLoanProductDuplicateExternalIdException(externalIdValue);
            }
        }

        if (this.repository.existsByName(name)) {
            throw new WorkingCapitalLoanProductDuplicateNameException(name);
        }

        if (this.repository.existsByShortName(shortName)) {
            throw new WorkingCapitalLoanProductDuplicateShortNameException(shortName);
        }
    }

    /**
     * Validates {@code creditAllocation} when it is sent: first its JSON structure, then (when the structure is valid)
     * its business rules.
     */
    private void validateCreditAllocation(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final List<ApiParameterError> dataValidationErrors) {
        if (!this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.creditAllocationParamName, element)) {
            return;
        }
        final int errorsBefore = dataValidationErrors.size();
        this.creditAllocationDataValidator.validate(element, baseDataValidator);
        if (dataValidationErrors.size() == errorsBefore) {
            this.creditAllocationsJsonParser
                    .assembleCreditAllocationRules(JsonCommand.fromJsonElement(null, element, this.fromApiJsonHelper));
        }
    }

    public void validateForUpdate(final String json, final WorkingCapitalLoanProduct product) {
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, SUPPORTED_PARAMETERS);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(WorkingCapitalLoanProductConstants.WCLP_RESOURCE_NAME);

        final JsonElement element = this.fromApiJsonHelper.parse(json);

        // Validate dates
        validateInputDates(element, baseDataValidator);

        // Validate only fields that are present in the request (partial update support)
        validateDetailsFields(element, baseDataValidator, false);

        validateCurrencyFields(element, baseDataValidator, false);

        validateSettingsFields(element, baseDataValidator, false, product);

        // Validate payment allocation if sent. Null keeps the rules as they are.
        final JsonCommand command = JsonCommand.fromJsonElement(null, element, this.fromApiJsonHelper);
        if (command.hasNonNullParameter(WorkingCapitalLoanProductConstants.paymentAllocationParamName)) {
            this.paymentAllocationDataValidator.validate(element, baseDataValidator);
            this.advancedPaymentAllocationsJsonParser.assembleWCPaymentAllocationRules(command);
        }

        // Validate credit allocation if present
        validateCreditAllocation(element, baseDataValidator, dataValidationErrors);

        // Validate Term fields if present
        final BigDecimal principal = validateTermFields(element, baseDataValidator, false);

        // Validate configurable attributes if present
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName, element)) {
            validateConfigurableAttributes(element, baseDataValidator);
        }

        final Integer existingCurrencyDigits = product != null && product.getCurrency() != null
                ? product.getCurrency().getDigitsAfterDecimal()
                : null;
        final Integer currencyDigits = requestedCurrencyDigits(element, existingCurrencyDigits);
        validateMinMaxRanges(element, baseDataValidator, principal, product, currencyDigits);

        final WorkingCapitalLoanProductRelatedDetail existingDetail = product != null ? product.getRelatedDetail() : null;
        final WorkingCapitalLoanProductMinMaxConstraints existingConstraints = product != null ? product.getMinMaxConstraints() : null;
        validatePaymentAmountCalculationStrategy(element, baseDataValidator, false, existingDetail, existingConstraints, currencyDigits);

        // Validate accounting if present
        validateAccountingRule(element, baseDataValidator, false);

        throwExceptionIfValidationWarningsExist(dataValidationErrors);
    }

    private void validateConfigurableAttributes(final JsonElement element, final DataValidatorBuilder baseDataValidator) {
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName, element)) {
            final JsonObject allowOverrides = element.getAsJsonObject()
                    .getAsJsonObject(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName);
            if (allowOverrides != null && !allowOverrides.isJsonNull()) {
                final Set<String> supportedAttributes = getSupportedConfigurableAttributes();

                // Check for unsupported parameters
                this.fromApiJsonHelper.checkForUnsupportedNestedParameters(
                        WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName, allowOverrides, supportedAttributes);

                // Validate boolean values
                for (final String attribute : supportedAttributes) {
                    if (this.fromApiJsonHelper.parameterExists(attribute, allowOverrides)) {
                        final Boolean attributeValue = this.fromApiJsonHelper.extractBooleanNamed(attribute, allowOverrides);
                        baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName)
                                .value(attributeValue).notNull().validateForBooleanValue();
                    }
                }
            }
        }
    }

    private Set<String> getSupportedConfigurableAttributes() {
        final Set<String> supportedAttributes = new HashSet<>();
        supportedAttributes.add(WorkingCapitalLoanProductConstants.delinquencyBucketClassificationOverridableParamName);
        supportedAttributes.add(WorkingCapitalLoanProductConstants.breachOverridableParamName);
        supportedAttributes.add(WorkingCapitalLoanProductConstants.discountDefaultOverridableParamName);
        supportedAttributes.add(WorkingCapitalLoanProductConstants.periodPaymentFrequencyOverridableParamName);
        supportedAttributes.add(WorkingCapitalLoanProductConstants.periodPaymentFrequencyTypeOverridableParamName);
        return supportedAttributes;
    }

    private String validateDetailsFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final boolean required) {
        final String name;
        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.nameParamName, element)) {
            name = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.nameParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.nameParamName).value(name).notBlank()
                    .notExceedingLengthOf(100);
        } else {
            name = null;
        }

        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.shortNameParamName, element)) {
            final String shortName = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.shortNameParamName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.shortNameParamName).value(shortName).notBlank()
                    .notExceedingLengthOf(8);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.descriptionParamName, element)) {
            final String description = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.descriptionParamName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.descriptionParamName).value(description)
                    .notExceedingLengthOf(500);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.fundIdParamName, element)) {
            final Long fundId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.fundIdParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.fundIdParamName).value(fundId).ignoreIfNull()
                    .longGreaterThanZero();
        }

        return name;
    }

    private void validateCurrencyFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final boolean required) {
        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.currencyCodeParamName, element)) {
            final String currencyCode = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.currencyCodeParamName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.currencyCodeParamName).value(currencyCode).notBlank()
                    .notExceedingLengthOf(3);
        }

        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName, element)) {
            final Integer decimalPlace = this.fromApiJsonHelper
                    .extractIntegerNamed(WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName, element, Locale.getDefault());
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName).value(decimalPlace)
                    .notNull().inMinMaxRange(0, 6);
        }

        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.inMultiplesOfParamName, element)) {
            final Integer currencyInMultiplesOf = this.fromApiJsonHelper
                    .extractIntegerNamed(WorkingCapitalLoanProductConstants.inMultiplesOfParamName, element, Locale.getDefault());
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.inMultiplesOfParamName).value(currencyInMultiplesOf)
                    .notNull().integerZeroOrGreater();
        }
    }

    private void validateSettingsFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final boolean required,
            final WorkingCapitalLoanProduct product) {
        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.amortizationTypeParamName, element)) {
            final String amortizationTypeValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.amortizationTypeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.amortizationTypeParamName).value(amortizationTypeValue)
                    .notBlank();
            if (amortizationTypeValue != null && !amortizationTypeValue.isBlank()) {
                final WorkingCapitalAmortizationType amortizationType = WorkingCapitalAmortizationType.fromString(amortizationTypeValue);
                if (amortizationType == null) {
                    baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.amortizationTypeParamName)
                            .failWithCode("invalid.amortization.type");
                }
            }
        }

        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.npvDayCountParamName, element)) {
            final Integer npvDayCount = this.fromApiJsonHelper.extractIntegerNamed(WorkingCapitalLoanProductConstants.npvDayCountParamName,
                    element, Locale.getDefault());
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.npvDayCountParamName).value(npvDayCount).notNull()
                    .integerGreaterThanZero();
        }

        final Long productBucketId = product != null && product.getDelinquencyBucket() != null ? product.getDelinquencyBucket().getId()
                : null;
        final Long effectiveDelinquencyBucketId = WorkingCapitalDependentSettingsValidator
                .resolveEffectiveDelinquencyBucketId(this.fromApiJsonHelper, element, productBucketId);
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, element)) {
            baseDataValidator
                    .reset().parameter(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName).value(this.fromApiJsonHelper
                            .extractLongNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, element))
                    .ignoreIfNull().longGreaterThanZero();
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachIdParamName, element)) {
            final Long breachId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.breachIdParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachIdParamName).value(breachId).ignoreIfNull()
                    .longGreaterThanZero();
        }
        final Long productBreachId = product != null && product.getBreach() != null ? product.getBreach().getId() : null;
        // Explicit breachId null clears; omitted keeps existing product breach.
        final Long effectiveBreachId = WorkingCapitalDependentSettingsValidator.resolveEffectiveBreachId(this.fromApiJsonHelper, element,
                productBreachId);
        validateNearBreachField(effectiveBreachId, element, baseDataValidator);

        final Locale locale = fromApiJsonHelper.extractLocaleParameter(element.getAsJsonObject());
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element)) {
            final Integer delinquencyGraceDays = this.fromApiJsonHelper
                    .extractIntegerNamed(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element, locale);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName)
                    .value(delinquencyGraceDays).ignoreIfNull().integerZeroOrGreater();
            WorkingCapitalDependentSettingsValidator.rejectIfSetWithoutParent(baseDataValidator,
                    WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
                    WorkingCapitalDependentSettingsValidator.isSet(delinquencyGraceDays), effectiveDelinquencyBucketId,
                    WorkingCapitalLoanProductConstants.cannotEnableDelinquencyGraceDaysWithoutBucket);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element)) {
            final Integer breachGraceDays = this.fromApiJsonHelper
                    .extractIntegerNamed(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element, locale);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachGraceDaysParamName).value(breachGraceDays)
                    .ignoreIfNull().integerZeroOrGreater();
            WorkingCapitalDependentSettingsValidator.rejectIfSetWithoutParent(baseDataValidator,
                    WorkingCapitalLoanProductConstants.breachGraceDaysParamName,
                    WorkingCapitalDependentSettingsValidator.isSet(breachGraceDays), effectiveBreachId,
                    WorkingCapitalLoanProductConstants.cannotEnableBreachGraceDaysWithoutBreach);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element)) {
            final String delinquencyStartTypeValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName)
                    .value(delinquencyStartTypeValue).ignoreIfNull();

            if (delinquencyStartTypeValue != null) {
                final WorkingCapitalLoanDelinquencyStartType delinquencyStartType = WorkingCapitalLoanDelinquencyStartType
                        .fromString(delinquencyStartTypeValue);
                if (delinquencyStartType == null) {
                    baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName)
                            .failWithCode("invalid.delinquency.start.type");
                }
                WorkingCapitalDependentSettingsValidator.rejectIfSetWithoutParent(baseDataValidator,
                        WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName,
                        WorkingCapitalDependentSettingsValidator.isSet(delinquencyStartTypeValue), effectiveDelinquencyBucketId,
                        WorkingCapitalLoanProductConstants.cannotEnableDelinquencyStartTypeWithoutBucket);
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element)) {
            final String breachStartTypeValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachStartTypeParamName).value(breachStartTypeValue)
                    .ignoreIfNull();

            if (breachStartTypeValue != null) {
                final WorkingCapitalLoanBreachStartType breachStartType = WorkingCapitalLoanBreachStartType
                        .fromString(breachStartTypeValue);
                if (breachStartType == null) {
                    baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachStartTypeParamName)
                            .failWithCode("invalid.breach.start.type");
                }
                WorkingCapitalDependentSettingsValidator.rejectIfSetWithoutParent(baseDataValidator,
                        WorkingCapitalLoanProductConstants.breachStartTypeParamName,
                        WorkingCapitalDependentSettingsValidator.isSet(breachStartTypeValue), effectiveBreachId,
                        WorkingCapitalLoanProductConstants.cannotEnableBreachStartTypeWithoutBreach);
            }
        }

        validateBooleanIfPresent(element, baseDataValidator,
                WorkingCapitalLoanProductConstants.chargebackRaisesDelinquencyMinimumPaymentParamName);
        validateBooleanIfPresent(element, baseDataValidator,
                WorkingCapitalLoanProductConstants.chargebackRaisesBreachMinimumPaymentParamName);
    }

    private void validateBooleanIfPresent(final JsonElement element, final DataValidatorBuilder baseDataValidator, final String paramName) {
        if (this.fromApiJsonHelper.parameterExists(paramName, element)) {
            // Read as text: the boolean parser turns any other text into false.
            baseDataValidator.reset().parameter(paramName).value(this.fromApiJsonHelper.extractStringNamed(paramName, element)).notBlank()
                    .validateForBooleanValue();
        }
    }

    private BigDecimal validateTermFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final boolean required) {
        final BigDecimal principal;
        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.principalParamName, element)) {
            principal = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.principalParamName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.principalParamName).value(principal).notNull()
                    .positiveAmount();
        } else {
            principal = null;
        }

        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element)) {
            final BigDecimal periodPaymentRateParamName = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                    .value(periodPaymentRateParamName).ignoreIfNull().zeroOrPositiveAmount();
        }

        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element)) {
            final Integer periodPaymentFrequency = this.fromApiJsonHelper
                    .extractIntegerNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element, Locale.getDefault());
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentEveryParamName).value(periodPaymentFrequency)
                    .notNull().integerGreaterThanZero();
        }

        if (required
                || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element)) {
            final String repaymentFrequencyTypeValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName)
                    .value(repaymentFrequencyTypeValue).notBlank();
            if (repaymentFrequencyTypeValue != null && !repaymentFrequencyTypeValue.isBlank()) {
                final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType = WorkingCapitalLoanPeriodFrequencyType
                        .fromString(repaymentFrequencyTypeValue);
                if (repaymentFrequencyType == null || !repaymentFrequencyType.isRepaymentFrequency()) {
                    baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName)
                            .failWithCode(WorkingCapitalLoanProductConstants.INVALID_PERIOD_FREQUENCY_TYPE_CODE);
                }
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.discountParamName, element)) {
            final BigDecimal discount = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.discountParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName).value(discount).ignoreIfNull()
                    .zeroOrPositiveAmount();
        }

        return principal;
    }

    private void validateNearBreachField(final Long breachId, final JsonElement element, final DataValidatorBuilder baseDataValidator) {
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.nearBreachIdParamName, element)) {
            final Long nearBreachId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName,
                    element);

            if (breachId == null && nearBreachId != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.nearBreachIdParamName)
                        .failWithCode("cannot.enable.near.breach.without.breach");
                return;
            }

            workingCapitalNearBreachValidator.validateNearBreachAgainstBreach(baseDataValidator, breachId, nearBreachId);
        }
    }

    private void validateMinMaxRanges(final JsonElement element, final DataValidatorBuilder baseDataValidator, final BigDecimal principal,
            final WorkingCapitalLoanProduct product, final Integer currencyDigits) {
        final WorkingCapitalLoanProductRelatedDetail detail = product != null ? product.getRelatedDetail() : null;
        final WorkingCapitalLoanProductMinMaxConstraints constraints = product != null ? product.getMinMaxConstraints() : null;
        validateBoundedValue(element, baseDataValidator, WorkingCapitalLoanProductConstants.principalParamName,
                WorkingCapitalLoanProductConstants.minPrincipalParamName, WorkingCapitalLoanProductConstants.maxPrincipalParamName,
                principal != null || detail == null ? principal : detail.getPrincipal(),
                constraints != null ? constraints.getMinPrincipal() : null, constraints != null ? constraints.getMaxPrincipal() : null,
                true, null);
        validateBoundedValue(element, baseDataValidator, WorkingCapitalLoanProductConstants.periodPaymentRateParamName,
                WorkingCapitalLoanProductConstants.minPeriodPaymentRateParamName,
                WorkingCapitalLoanProductConstants.maxPeriodPaymentRateParamName,
                effectiveBigDecimal(element, WorkingCapitalLoanProductConstants.periodPaymentRateParamName,
                        detail != null ? detail.getPeriodPaymentRate() : null),
                constraints != null ? constraints.getMinPeriodPaymentRate() : null,
                constraints != null ? constraints.getMaxPeriodPaymentRate() : null, false, null);
        validateBoundedValue(element, baseDataValidator, WorkingCapitalLoanProductConstants.annualEirParamName,
                WorkingCapitalLoanProductConstants.minAnnualEirParamName, WorkingCapitalLoanProductConstants.maxAnnualEirParamName,
                effectiveBigDecimal(element, WorkingCapitalLoanProductConstants.annualEirParamName,
                        detail != null ? detail.getAnnualEir() : null),
                constraints != null ? constraints.getMinAnnualEir() : null, constraints != null ? constraints.getMaxAnnualEir() : null,
                false, null);
        validateAnnualEirWithinCap(element, baseDataValidator, WorkingCapitalLoanProductConstants.annualEirParamName);
        validateAnnualEirWithinCap(element, baseDataValidator, WorkingCapitalLoanProductConstants.minAnnualEirParamName);
        validateAnnualEirWithinCap(element, baseDataValidator, WorkingCapitalLoanProductConstants.maxAnnualEirParamName);
        validateBoundedValue(element, baseDataValidator, WorkingCapitalLoanProductConstants.paymentAmountParamName,
                WorkingCapitalLoanProductConstants.minPaymentAmountParamName, WorkingCapitalLoanProductConstants.maxPaymentAmountParamName,
                effectiveBigDecimal(element, WorkingCapitalLoanProductConstants.paymentAmountParamName,
                        detail != null ? detail.getPaymentAmount() : null),
                constraints != null ? constraints.getMinPaymentAmount() : null,
                constraints != null ? constraints.getMaxPaymentAmount() : null, true, currencyDigits);
    }

    /**
     * Checks a value against its min/max using the post-update (request-or-persisted) values, but only when the request
     * touches one of the three, so an unrelated update is not rejected because of what is already stored.
     */
    private void validateBoundedValue(final JsonElement element, final DataValidatorBuilder baseDataValidator, final String valueParamName,
            final String minParamName, final String maxParamName, final BigDecimal effectiveValue, final BigDecimal persistedMin,
            final BigDecimal persistedMax, final boolean boundsMustBePositive, final Integer currencyDigits) {
        if (!this.fromApiJsonHelper.parameterExists(valueParamName, element)
                && !this.fromApiJsonHelper.parameterExists(minParamName, element)
                && !this.fromApiJsonHelper.parameterExists(maxParamName, element)) {
            return;
        }
        final BigDecimal minInRequest = extractBigDecimalIfPresent(element, minParamName);
        final BigDecimal maxInRequest = extractBigDecimalIfPresent(element, maxParamName);
        validateBound(baseDataValidator, minParamName, minInRequest, boundsMustBePositive, currencyDigits);
        validateBound(baseDataValidator, maxParamName, maxInRequest, boundsMustBePositive, currencyDigits);
        if (isOutOfDomain(minInRequest, boundsMustBePositive) || isOutOfDomain(maxInRequest, boundsMustBePositive)) {
            return;
        }
        final BigDecimal min = effectiveBigDecimal(element, minParamName, persistedMin);
        final BigDecimal max = effectiveBigDecimal(element, maxParamName, persistedMax);
        if (min != null && max != null && MathUtil.isGreaterThan(min, max)) {
            baseDataValidator.reset().parameter(minParamName).failWithCode("must.be.less.than.or.equal.to.max");
        }
        if (effectiveValue != null && min != null && MathUtil.isLessThan(effectiveValue, min)) {
            baseDataValidator.reset().parameter(valueParamName).failWithCode("must.be.greater.than.or.equal.to.min");
        }
        if (effectiveValue != null && max != null && MathUtil.isGreaterThan(effectiveValue, max)) {
            baseDataValidator.reset().parameter(valueParamName).failWithCode("must.be.less.than.or.equal.to.max");
        }
    }

    /**
     * An annual EIR above {@link ProjectedAmortizationScheduleModel#MAX_CALCULABLE_ANNUAL_EIR} can never produce a
     * schedule, so it is refused where it is entered rather than on every loan that later inherits it. Only values in
     * the request are checked, so an unrelated update is not rejected because of what is already stored.
     */
    private void validateAnnualEirWithinCap(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final String paramName) {
        final BigDecimal value = extractBigDecimalIfPresent(element, paramName);
        baseDataValidator.reset().parameter(paramName).value(value)
                .notGreaterThanMax(ProjectedAmortizationScheduleModel.MAX_CALCULABLE_ANNUAL_EIR);
    }

    private static boolean isOutOfDomain(final BigDecimal bound, final boolean mustBePositive) {
        return bound != null && (mustBePositive ? bound.signum() <= 0 : bound.signum() < 0);
    }

    private void validateBound(final DataValidatorBuilder baseDataValidator, final String paramName, final BigDecimal bound,
            final boolean mustBePositive, final Integer currencyDigits) {
        if (bound == null) {
            return;
        }
        final DataValidatorBuilder boundValidator = baseDataValidator.reset().parameter(paramName).value(bound);
        if (mustBePositive) {
            boundValidator.positiveAmount();
        } else {
            boundValidator.zeroOrPositiveAmount();
        }
        WorkingCapitalAmountScaleValidator.validateNotFinerThanCurrency(baseDataValidator, paramName, bound, currencyDigits);
    }

    private void validateInputDates(final JsonElement element, final DataValidatorBuilder baseDataValidator) {
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.startDateParamName, element)
                && this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.closeDateParamName, element)) {
            final LocalDate startDate = this.fromApiJsonHelper.extractLocalDateNamed(WorkingCapitalLoanProductConstants.startDateParamName,
                    element);
            final LocalDate closeDate = this.fromApiJsonHelper.extractLocalDateNamed(WorkingCapitalLoanProductConstants.closeDateParamName,
                    element);
            if (closeDate != null && DateUtils.isBefore(closeDate, startDate)) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.closeDateParamName)
                        .failWithCode("must.be.after.startDate", closeDate.toString(), startDate.toString());
            }
        }
    }

    private void validateAccountingRule(final JsonElement element, final DataValidatorBuilder baseDataValidator, final boolean required) {
        if (required || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.accountingRuleParamName, element)) {
            final String accountingRuleValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.accountingRuleParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.accountingRuleParamName).value(accountingRuleValue)
                    .notBlank().isOneOfTheseStringValues(
                            List.of(WorkingCapitalAccountingRuleType.NONE.name(), WorkingCapitalAccountingRuleType.ACC_DEF_REV_AM.name()));

            if (WorkingCapitalAccountingRuleType.ACC_DEF_REV_AM.name().equals(accountingRuleValue)) {
                // Required GL accounts for accrual with deferred revenue amortization
                final Long fundSourceAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.fundSourceAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.fundSourceAccountIdParamName)
                        .value(fundSourceAccountId).notNull().longGreaterThanZero();

                final Long loanPortfolioAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.loanPortfolioAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.loanPortfolioAccountIdParamName)
                        .value(loanPortfolioAccountId).notNull().longGreaterThanZero();

                final Long transfersInSuspenseAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.transfersInSuspenseAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.transfersInSuspenseAccountIdParamName)
                        .value(transfersInSuspenseAccountId).notNull().longGreaterThanZero();

                final Long deferredIncomeLiabilityAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.deferredIncomeLiabilityAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.deferredIncomeLiabilityAccountIdParamName)
                        .value(deferredIncomeLiabilityAccountId).notNull().longGreaterThanZero();

                final Long incomeFromDiscountFeeAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.incomeFromDiscountFeeAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.incomeFromDiscountFeeAccountIdParamName)
                        .value(incomeFromDiscountFeeAccountId).notNull().longGreaterThanZero();

                final Long receivableFeeAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.receivableFeeAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.receivableFeeAccountIdParamName)
                        .value(receivableFeeAccountId).notNull().longGreaterThanZero();

                final Long receivablePenaltyAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.receivablePenaltyAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.receivablePenaltyAccountIdParamName)
                        .value(receivablePenaltyAccountId).notNull().longGreaterThanZero();

                final Long incomeFromFeeAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.incomeFromFeeAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.incomeFromFeeAccountIdParamName)
                        .value(incomeFromFeeAccountId).notNull().longGreaterThanZero();

                final Long incomeFromPenaltyAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.incomeFromPenaltyAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.incomeFromPenaltyAccountIdParamName)
                        .value(incomeFromPenaltyAccountId).notNull().longGreaterThanZero();

                final Long incomeFromRecoveryAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.incomeFromRecoveryAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.incomeFromRecoveryAccountIdParamName)
                        .value(incomeFromRecoveryAccountId).notNull().longGreaterThanZero();

                final Long writeOffAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.writeOffAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.writeOffAccountIdParamName).value(writeOffAccountId)
                        .notNull().longGreaterThanZero();

                final Long overpaymentLiabilityAccountId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.overpaymentLiabilityAccountIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.overpaymentLiabilityAccountIdParamName)
                        .value(overpaymentLiabilityAccountId).notNull().longGreaterThanZero();
            }
        }
    }

    private Integer requestedCurrencyDigits(final JsonElement element, final Integer existingCurrencyDigits) {
        return this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName, element)
                ? this.fromApiJsonHelper.extractIntegerNamed(WorkingCapitalLoanProductConstants.digitsAfterDecimalParamName, element,
                        Locale.getDefault())
                : existingCurrencyDigits;
    }

    private void validatePaymentAmountCalculationStrategy(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final boolean isCreate, final WorkingCapitalLoanProductRelatedDetail existingDetail,
            final WorkingCapitalLoanProductMinMaxConstraints existingConstraints, final Integer currencyDigits) {
        final WorkingCapitalPaymentAmountCalculationStrategy existingStrategy = existingDetail != null
                ? existingDetail.getPaymentAmountCalculationStrategy()
                : null;
        final boolean strategyInRequest = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName, element);
        // Partial updates often omit strategy (accounting-only, annualEir-only, …). Use the persisted strategy for
        // conflict / invariant checks against effective (request-or-persisted) field values.
        if (!isCreate && !strategyInRequest) {
            if (existingStrategy != null) {
                validatePaymentAmountCalculationStrategyFields(element, baseDataValidator, existingStrategy, existingDetail,
                        existingConstraints, currencyDigits);
            }
            return;
        }
        final String strategyValue = strategyInRequest
                ? this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName,
                        element)
                : WorkingCapitalPaymentAmountCalculationStrategy.TPV.name();
        if (strategyValue == null || strategyValue.isBlank()) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName)
                    .value(strategyValue).notBlank();
            return;
        }
        final WorkingCapitalPaymentAmountCalculationStrategy strategy = WorkingCapitalPaymentAmountCalculationStrategy
                .fromString(strategyValue);
        if (strategy == null) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountCalculationStrategyParamName)
                    .failWithCode("invalid.payment.amount.calculation.strategy");
            return;
        }
        validatePaymentAmountCalculationStrategyFields(element, baseDataValidator, strategy, existingDetail, existingConstraints,
                currencyDigits);
    }

    private void validatePaymentAmountCalculationStrategyFields(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final WorkingCapitalPaymentAmountCalculationStrategy strategy, final WorkingCapitalLoanProductRelatedDetail existingDetail,
            final WorkingCapitalLoanProductMinMaxConstraints existingConstraints, final Integer currencyDigits) {
        // "Not allowed" checks look at the request only: persisted values of other strategies are cleared by the
        // update.
        final BigDecimal effectiveAnnualEir = effectiveBigDecimal(element, WorkingCapitalLoanProductConstants.annualEirParamName,
                existingDetail != null ? existingDetail.getAnnualEir() : null);
        final BigDecimal effectivePeriodPaymentRate = effectiveBigDecimal(element,
                WorkingCapitalLoanProductConstants.periodPaymentRateParamName,
                existingDetail != null ? existingDetail.getPeriodPaymentRate() : null);
        final BigDecimal effectivePaymentAmount = effectiveBigDecimal(element, WorkingCapitalLoanProductConstants.paymentAmountParamName,
                existingDetail != null ? existingDetail.getPaymentAmount() : null);
        final BigDecimal effectiveDiscount = effectiveBigDecimal(element, WorkingCapitalLoanProductConstants.discountParamName,
                existingDetail != null ? existingDetail.getDiscount() : null);

        if (strategy.isTpv()) {
            final String notAllowed = "not.allowed.for.tpv.strategy";
            rejectAnnualEirFields(element, baseDataValidator, notAllowed);
            rejectPaymentAmountFields(element, baseDataValidator, notAllowed);
            if (effectivePeriodPaymentRate == null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName).value(null).notNull();
            }
        } else if (strategy.isAnnualEir()) {
            final String notAllowed = "not.allowed.for.annual.eir.strategy";
            rejectPeriodPaymentRateFields(element, baseDataValidator, notAllowed);
            rejectPaymentAmountFields(element, baseDataValidator, notAllowed);
            if (effectiveAnnualEir == null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.annualEirParamName).value(null).notNull();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.annualEirParamName).value(effectiveAnnualEir)
                        .notNull().positiveAmount();
            }
            if (effectiveDiscount == null || effectiveDiscount.signum() <= 0) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName)
                        .failWithCode("must.be.greater.than.zero.for.annual.eir.strategy");
            }
        } else if (strategy.isPaymentAmount()) {
            final String notAllowed = "not.allowed.for.payment.amount.strategy";
            rejectPeriodPaymentRateFields(element, baseDataValidator, notAllowed);
            rejectAnnualEirFields(element, baseDataValidator, notAllowed);
            if (effectivePaymentAmount == null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName).value(null).notNull();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName).value(effectivePaymentAmount)
                        .notNull().positiveAmount();
                WorkingCapitalAmountScaleValidator.validateNotFinerThanCurrency(baseDataValidator,
                        WorkingCapitalLoanProductConstants.paymentAmountParamName, effectivePaymentAmount, currencyDigits);
            }
            validatePersistedBoundScale(element, baseDataValidator, WorkingCapitalLoanProductConstants.minPaymentAmountParamName,
                    existingConstraints != null ? existingConstraints.getMinPaymentAmount() : null, currencyDigits);
            validatePersistedBoundScale(element, baseDataValidator, WorkingCapitalLoanProductConstants.maxPaymentAmountParamName,
                    existingConstraints != null ? existingConstraints.getMaxPaymentAmount() : null, currencyDigits);
            if (effectiveDiscount == null || effectiveDiscount.signum() <= 0) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName)
                        .failWithCode("must.be.greater.than.zero.for.payment.amount.strategy");
            }
        }
    }

    /**
     * A stored bound the request leaves alone is re-checked against the currency, so lowering digitsAfterDecimal cannot
     * keep a bound no valid payment amount can equal. A bound in the request is already checked by
     * {@link #validateMinMaxRanges}.
     */
    private void validatePersistedBoundScale(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final String paramName, final BigDecimal persistedBound, final Integer currencyDigits) {
        if (!this.fromApiJsonHelper.parameterExists(paramName, element)) {
            WorkingCapitalAmountScaleValidator.validateNotFinerThanCurrency(baseDataValidator, paramName, persistedBound, currencyDigits);
        }
    }

    private void rejectPeriodPaymentRateFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final String code) {
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.periodPaymentRateParamName, code);
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.minPeriodPaymentRateParamName, code);
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.maxPeriodPaymentRateParamName, code);
    }

    private void rejectAnnualEirFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final String code) {
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.annualEirParamName, code);
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.minAnnualEirParamName, code);
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.maxAnnualEirParamName, code);
    }

    private void rejectPaymentAmountFields(final JsonElement element, final DataValidatorBuilder baseDataValidator, final String code) {
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.paymentAmountParamName, code);
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.minPaymentAmountParamName, code);
        rejectIfPresent(element, baseDataValidator, WorkingCapitalLoanProductConstants.maxPaymentAmountParamName, code);
    }

    private void rejectIfPresent(final JsonElement element, final DataValidatorBuilder baseDataValidator, final String paramName,
            final String code) {
        if (extractBigDecimalIfPresent(element, paramName) != null) {
            baseDataValidator.reset().parameter(paramName).failWithCode(code);
        }
    }

    private BigDecimal extractBigDecimalIfPresent(final JsonElement element, final String paramName) {
        return this.fromApiJsonHelper.parameterExists(paramName, element)
                ? this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(paramName, element)
                : null;
    }

    /**
     * Post-update value: if the parameter is in the request (including explicit JSON null), use that; otherwise keep
     * the persisted value.
     */
    private BigDecimal effectiveBigDecimal(final JsonElement element, final String paramName, final BigDecimal persisted) {
        if (this.fromApiJsonHelper.parameterExists(paramName, element)) {
            return this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(paramName, element);
        }
        return persisted;
    }

    private void throwExceptionIfValidationWarningsExist(final List<ApiParameterError> dataValidationErrors) {
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }

}
