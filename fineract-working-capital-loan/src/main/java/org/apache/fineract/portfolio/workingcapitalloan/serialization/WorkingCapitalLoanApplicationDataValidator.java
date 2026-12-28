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
package org.apache.fineract.portfolio.workingcapitalloan.serialization;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepository;
import org.apache.fineract.portfolio.client.exception.ClientNotActiveException;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.ExpectedDisbursementDateValidator;
import org.apache.fineract.portfolio.loanaccount.exception.InvalidLoanStateTransitionException;
import org.apache.fineract.portfolio.loanaccount.exception.LoanApplicationDateException;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanApplicationDateException;
import org.apache.fineract.portfolio.workingcapitalloan.exception.WorkingCapitalLoanApplicationNotInSubmittedStateCannotBeModifiedException;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.domain.WorkingCapitalNearBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.validator.WorkingCapitalNearBreachParseAndValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalAmortizationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanBreachStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanDelinquencyStartType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductConfigurableAttributes;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;
import org.apache.fineract.portfolio.workingcapitalloanproduct.exception.WorkingCapitalLoanProductNotFoundException;
import org.apache.fineract.portfolio.workingcapitalloanproduct.repository.WorkingCapitalLoanProductRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.serialization.WorkingCapitalAmountScaleValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.serialization.WorkingCapitalCreditAllocationDataValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.serialization.WorkingCapitalDependentSettingsValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.serialization.WorkingCapitalPaymentAllocationDataValidator;
import org.springframework.stereotype.Component;

/**
 * Validator for Working Capital Loan Application. Validations align with Design: Term (Disbursement Amount, Period
 * Payment Rate, Total Payment Value, Discount, Submitted Date, Expected Disbursement Date) and LP overridables when
 * enabled.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanApplicationDataValidator {

    private static final Set<String> SUPPORTED_PARAMETERS = new HashSet<>(Set.of(WorkingCapitalLoanConstants.localeParameterName,
            WorkingCapitalLoanConstants.dateFormatParameterName, WorkingCapitalLoanConstants.idParameterName,
            WorkingCapitalLoanConstants.clientIdParameterName, WorkingCapitalLoanConstants.productIdParameterName,
            WorkingCapitalLoanConstants.fundIdParameterName, WorkingCapitalLoanConstants.accountNoParameterName,
            WorkingCapitalLoanConstants.externalIdParameterName, WorkingCapitalLoanConstants.principalAmountParamName,
            WorkingCapitalLoanConstants.originatorsParameterName, WorkingCapitalLoanConstants.datatablesParameterName,
            WorkingCapitalLoanProductConstants.periodPaymentRateParamName, WorkingCapitalLoanConstants.totalPaymentVolumeParamName,
            WorkingCapitalLoanConstants.annualEirParamName, WorkingCapitalLoanProductConstants.paymentAmountParamName,
            WorkingCapitalLoanProductConstants.discountParamName, WorkingCapitalLoanConstants.submittedOnDateParameterName,
            WorkingCapitalLoanConstants.expectedDisbursementDateParameterName,
            WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, WorkingCapitalLoanProductConstants.repaymentEveryParamName,
            WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, WorkingCapitalLoanConstants.submittedOnNoteParameterName,
            WorkingCapitalLoanProductConstants.breachIdParamName, WorkingCapitalLoanProductConstants.allowAttributeOverridesParamName,
            WorkingCapitalLoanProductConstants.paymentAllocationParamName, WorkingCapitalLoanProductConstants.creditAllocationParamName,
            WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
            WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, WorkingCapitalLoanProductConstants.nearBreachIdParamName,
            WorkingCapitalLoanProductConstants.breachGraceDaysParamName, WorkingCapitalLoanProductConstants.breachStartTypeParamName));

    private static final String EIR_NOT_CALCULABLE_CODE = "unable.to.calculate.valid.eir";
    private static final String SCHEDULE_NOT_CALCULABLE_CODE = "unable.to.calculate.valid.schedule";
    private static final String PAYMENT_AMOUNT_NOT_CALCULABLE_CODE = "unable.to.build.schedule.from.payment.amount";
    private static final String MUST_BE_PROVIDED_WITH_CODE_PREFIX = "must.be.provided.with.";

    private final FromJsonHelper fromApiJsonHelper;
    private final WorkingCapitalPaymentAllocationDataValidator paymentAllocationDataValidator;
    private final WorkingCapitalCreditAllocationDataValidator creditAllocationDataValidator;
    private final WorkingCapitalLoanProductRepository productRepository;
    private final ClientRepository clientRepository;
    private final WorkingCapitalLoanRepository workingCapitalLoanRepository;
    private final ExpectedDisbursementDateValidator expectedDisbursementDateValidator;
    private final WorkingCapitalNearBreachParseAndValidator workingCapitalNearBreachValidator;

    /**
     * Validates the create loan application request. Mandatory: clientId, productId, principal (disbursement amount),
     * periodPaymentRate, totalPaymentVolume, expectedDisbursementDate. Optional: discount, submittedOnDate. Principal
     * and periodPaymentRate must be within product min/max when defined. LP overrides validated when product allows.
     */
    public void validateForCreate(final JsonCommand command) {
        final String json = command.json();
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, SUPPORTED_PARAMETERS);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME);

        final JsonElement element = this.fromApiJsonHelper.parse(json);

        final Long clientId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.clientIdParameterName, element);
        baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.clientIdParameterName).value(clientId).notNull()
                .longGreaterThanZero();
        final Client client = clientId != null
                ? this.clientRepository.findById(clientId).orElseThrow(() -> new ClientNotFoundException(clientId))
                : null;

        // Mandatory: productId
        final Long productId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.productIdParameterName, element);
        baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.productIdParameterName).value(productId).notNull()
                .longGreaterThanZero();

        if (client == null) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.clientIdParameterName).value(null).notNull();
        } else {
            if (client.isNotActive()) {
                throw new ClientNotActiveException(client.getId());
            }
        }

        WorkingCapitalLoanProduct product = null;
        if (productId != null) {
            product = this.productRepository.findById(productId)
                    .orElseThrow(() -> new WorkingCapitalLoanProductNotFoundException(productId));
        }

        // Mandatory: principal
        final BigDecimal principal = this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.principalAmountParamName, element)
                ? this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.principalAmountParamName, element)
                : null;
        baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.principalAmountParamName).value(principal).notNull()
                .positiveAmount();

        final WorkingCapitalPaymentAmountCalculationStrategy paymentStrategy = resolvePaymentAmountCalculationStrategy(null, product);

        final BigDecimal periodPaymentRate = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element)
                        ? this.fromApiJsonHelper
                                .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element)
                        : null;

        final BigDecimal totalPaymentVolume = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, element)
                        ? this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.totalPaymentVolumeParamName,
                                element)
                        : null;

        final BigDecimal annualEir = this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.annualEirParamName, element)
                ? this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.annualEirParamName, element)
                : null;

        final BigDecimal paymentAmount = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanProductConstants.paymentAmountParamName, element)
                        ? this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.paymentAmountParamName,
                                element)
                        : null;
        final BigDecimal resolvedPaymentAmount = resolvePaymentAmount(paymentAmount, product);

        if (!paymentStrategy.isPaymentAmount() && paymentAmount != null) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName)
                    .failWithCode(notAllowedForStrategyCode(paymentStrategy));
        }

        if (paymentStrategy.isTpv()) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName).value(periodPaymentRate)
                    .notNull().zeroOrPositiveAmount();
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.totalPaymentVolumeParamName).value(totalPaymentVolume).notNull()
                    .zeroOrPositiveAmount();
            if (annualEir != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName)
                        .failWithCode("not.allowed.for.tpv.strategy");
            }
        } else if (paymentStrategy.isAnnualEir()) {
            final BigDecimal resolvedAnnualEir = annualEir != null ? annualEir
                    : (product != null && product.getRelatedDetail() != null ? product.getRelatedDetail().getAnnualEir() : null);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName).value(resolvedAnnualEir).notNull()
                    .positiveAmount().notGreaterThanMax(ProjectedAmortizationScheduleModel.MAX_CALCULABLE_ANNUAL_EIR);
            if (periodPaymentRate != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                        .failWithCode("not.allowed.for.annual.eir.strategy");
            }
            if (totalPaymentVolume != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.totalPaymentVolumeParamName)
                        .failWithCode("not.allowed.for.annual.eir.strategy");
            }
            validateAnnualEirMinMax(resolvedAnnualEir, product, baseDataValidator);
        } else if (paymentStrategy.isPaymentAmount()) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName).value(resolvedPaymentAmount)
                    .notNull().positiveAmount();
            WorkingCapitalAmountScaleValidator.validateNotFinerThanCurrency(baseDataValidator,
                    WorkingCapitalLoanProductConstants.paymentAmountParamName, paymentAmount, currencyDigitsOf(product));
            if (periodPaymentRate != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                        .failWithCode("not.allowed.for.payment.amount.strategy");
            }
            if (totalPaymentVolume != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.totalPaymentVolumeParamName)
                        .failWithCode("not.allowed.for.payment.amount.strategy");
            }
            if (annualEir != null) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName)
                        .failWithCode("not.allowed.for.payment.amount.strategy");
            }
            validatePaymentAmountMinMax(resolvedPaymentAmount, product, baseDataValidator);
        }

        // Optional: discount
        BigDecimal discount = null;
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.discountParamName, element)) {
            discount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.discountParamName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName).value(discount).ignoreIfNull()
                    .zeroOrPositiveAmount();
        }

        // Optional: submittedOnDate (if not provided use current date)
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnDateParameterName, element)) {
            final Object submittedOnDate = this.fromApiJsonHelper
                    .extractLocalDateNamed(WorkingCapitalLoanConstants.submittedOnDateParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.submittedOnDateParameterName).value(submittedOnDate).notNull();
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnNoteParameterName, element)) {
            final String submittedOnNote = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanConstants.submittedOnNoteParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.submittedOnNoteParameterName).value(submittedOnNote)
                    .ignoreIfNull().notExceedingLengthOf(500);
        }

        // Mandatory: expectedDisbursementDate
        final LocalDate expectedDisbursementDate = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, element)
                        ? this.fromApiJsonHelper.extractLocalDateNamed(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName,
                                element)
                        : null;
        baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName)
                .value(expectedDisbursementDate).notNull();

        // Payment allocation (optional override at loan level; validate structure when present)
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.paymentAllocationParamName, element)) {
            this.paymentAllocationDataValidator.validate(element, baseDataValidator);
        }

        // Credit allocation (optional override at loan level; the business rules are checked when the loan is
        // assembled)
        this.creditAllocationDataValidator.validate(element, baseDataValidator);

        validateDelinquencyGraceAndStartTypeFields(element, baseDataValidator, resolveEffectiveDelinquencyBucketId(element, product, null));
        validateBreachGraceAndStartTypeFields(element, baseDataValidator, resolveEffectiveBreachId(element, product, null));

        // Submitted-on date rules (product range, client activation, not future, not after expected disbursement)
        validateSubmittedOnDate(element, product, client, expectedDisbursementDate, null);

        // Disbursement date business rules (non-working day, holiday)
        if (expectedDisbursementDate != null && client != null && client.getOffice() != null) {
            this.expectedDisbursementDateValidator.validate(expectedDisbursementDate, client.getOffice().getId());
        }

        // Optional: accountNo, externalId, fundId (same rules as LoanApplicationValidator)
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.accountNoParameterName, element)) {
            final String accountNo = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.accountNoParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.accountNoParameterName).value(accountNo).ignoreIfNull()
                    .notExceedingLengthOf(20);
        }
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.externalIdParameterName, element)) {
            final String externalIdStr = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.externalIdParameterName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.externalIdParameterName).value(externalIdStr).ignoreIfNull()
                    .notExceedingLengthOf(100);
            validateExternalIdUniqueness(element, null);
        }

        validateAccountNumberUniqueness(element);
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.fundIdParameterName, element)) {
            final Long fundId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.fundIdParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.fundIdParameterName).value(fundId).ignoreIfNull()
                    .longGreaterThanZero();
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.datatablesParameterName, element)) {
            final JsonArray datatables = this.fromApiJsonHelper.extractJsonArrayNamed(WorkingCapitalLoanConstants.datatablesParameterName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.datatablesParameterName).value(datatables).notNull()
                    .jsonArrayNotEmpty();
        }

        // Min/max checks against product (correct value checks)
        validatePrincipalMinMax(principal, product, baseDataValidator);
        if (paymentStrategy.isTpv()) {
            validatePeriodPaymentRateMinMax(periodPaymentRate, product, baseDataValidator);
        }

        // LP overridables (if product allows and user sent them)
        if (product != null && product.getConfigurableAttributes() != null) {
            validateOverridables(element, baseDataValidator, product.getConfigurableAttributes(), null, null);
        }

        final BigDecimal effectiveDiscount = resolveEffectiveDiscount(discount, product);
        if (paymentStrategy.isAnnualEir() && (effectiveDiscount == null || effectiveDiscount.signum() <= 0)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName)
                    .failWithCode("must.be.greater.than.zero.for.annual.eir.strategy");
        }
        if (paymentStrategy.isPaymentAmount() && (effectiveDiscount == null || effectiveDiscount.signum() <= 0)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName)
                    .failWithCode("must.be.greater.than.zero.for.payment.amount.strategy");
        }

        WorkingCapitalLoanDiscountValidation.validateDiscountDoesNotExceedPrincipal(effectiveDiscount, principal,
                WorkingCapitalLoanProductConstants.discountParamName, baseDataValidator);

        validatePaymentCalculable(dataValidationErrors, element, product, paymentStrategy, principal, periodPaymentRate, totalPaymentVolume,
                annualEir, resolvedPaymentAmount, effectiveDiscount);

        throwExceptionIfValidationWarningsExist(dataValidationErrors);
    }

    /**
     * Validates for modify using the existing loan. Ensures loan is in submitted state, then runs parameter validation.
     */
    public void validateForUpdate(final JsonCommand command, final WorkingCapitalLoan loan) {
        if (loan.isNotSubmittedAndPendingApproval()) {
            throw new WorkingCapitalLoanApplicationNotInSubmittedStateCannotBeModifiedException(loan.getId());
        }
        final LocalDate expectedDisbursementDate = loan.getDisbursementDetails().isEmpty() ? null
                : loan.getDisbursementDetails().getFirst().getExpectedDisbursementDate();
        validateForUpdate(command, loan.productId(), loan.getClient() != null ? loan.getClient().getId() : null,
                loan.getExternalId() != null ? loan.getExternalId().getValue() : null, loan.getAccountNumber(), loan.getSubmittedOnDate(),
                expectedDisbursementDate, loan);
    }

    /**
     * Validates the update (modify) loan application request. At least one parameter must be present; productId and
     * clientId must be in the request when principal or periodPaymentRate are updated (for min/max validation).
     */
    public void validateForUpdate(final JsonCommand command) {
        validateForUpdate(command, null, null, null, null, null, null, null);
    }

    /**
     * Validations after assembling. Validates date rules on the updated entity.
     */
    public void validateForModify(final WorkingCapitalLoan loan) {
        final LocalDate submittedOnDate = loan.getSubmittedOnDate();
        final LocalDate expectedDisbursementDate = loan.getDisbursementDetails().isEmpty() ? null
                : loan.getDisbursementDetails().getFirst().getExpectedDisbursementDate();
        if (expectedDisbursementDate != null && DateUtils.isAfter(submittedOnDate, expectedDisbursementDate)) {
            throw new WorkingCapitalLoanApplicationDateException("submitted.on.date.cannot.be.after.expected.disbursement.date",
                    "submittedOnDate cannot be after expectedDisbursementDate.", submittedOnDate, expectedDisbursementDate);
        }
        validateDiscountDoesNotExceedPrincipalForLoan(loan);
        validateScheduleCalculableForLoan(loan);
    }

    /**
     * Runs on the assembled loan, so it sees the principal and the discount the modification actually leaves behind.
     */
    private void validateDiscountDoesNotExceedPrincipalForLoan(final WorkingCapitalLoan loan) {
        final var details = loan.getLoanProductRelatedDetails();
        final BigDecimal discount = details != null ? details.getDiscountProposed() : null;
        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME);
        WorkingCapitalLoanDiscountValidation.validateDiscountDoesNotExceedPrincipal(discount, loan.getProposedPrincipal(),
                WorkingCapitalLoanProductConstants.discountParamName, baseDataValidator);
        throwExceptionIfValidationWarningsExist(dataValidationErrors);
    }

    /** Runs only when no prior errors exist so the produced message is a single, unambiguous validation error. */
    private void validatePaymentCalculable(final List<ApiParameterError> dataValidationErrors, final JsonElement element,
            final WorkingCapitalLoanProduct product, final WorkingCapitalPaymentAmountCalculationStrategy strategy,
            final BigDecimal principal, final BigDecimal periodPaymentRate, final BigDecimal totalPaymentVolume, final BigDecimal annualEir,
            final BigDecimal resolvedPaymentAmount, final BigDecimal effectiveDiscount) {
        if (!dataValidationErrors.isEmpty() || product == null || product.getRelatedDetail() == null
                || product.getRelatedDetail().getNpvDayCount() == null || principal == null) {
            return;
        }
        final MathContext mc = MoneyHelper.getMathContext();
        final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType = requestedOrProductRepaymentFrequencyType(element, product);
        if (!isSchedulable(repaymentFrequencyType)) {
            dataValidationErrors.add(invalidRepaymentFrequencyTypeError());
            return;
        }
        final Integer repaymentEvery = requestedOrProductRepaymentEvery(element, product);
        final boolean calculable;
        if (strategy.isPaymentAmount()) {
            calculable = resolvedPaymentAmount != null && ProjectedAmortizationScheduleModel.isPaymentAmountCalculable(
                    product.getRelatedDetail().getAmortizationType(), effectiveDiscount, principal, resolvedPaymentAmount,
                    product.getRelatedDetail().getNpvDayCount(), repaymentFrequencyType, repaymentEvery, product.getCurrency(), mc);
        } else if (strategy.isAnnualEir()) {
            final BigDecimal resolvedAnnualEir = annualEir != null ? annualEir : product.getRelatedDetail().getAnnualEir();
            calculable = resolvedAnnualEir != null && ProjectedAmortizationScheduleModel.isAnnualEirCalculable(
                    product.getRelatedDetail().getAmortizationType(), effectiveDiscount, principal, resolvedAnnualEir,
                    product.getRelatedDetail().getNpvDayCount(), repaymentFrequencyType, repaymentEvery, product.getCurrency(), mc);
        } else {
            calculable = periodPaymentRate != null && totalPaymentVolume != null
                    && ProjectedAmortizationScheduleModel.isScheduleCalculable(product.getRelatedDetail().getAmortizationType(),
                            effectiveDiscount, principal, totalPaymentVolume, periodPaymentRate,
                            product.getRelatedDetail().getNpvDayCount(), repaymentFrequencyType, repaymentEvery, product.getCurrency(), mc);
        }
        if (!calculable) {
            dataValidationErrors.add(notCalculableError(strategy, product.getRelatedDetail().getAmortizationType()));
        }
    }

    /** The loan-level override when one was sent (only reached once it has validated), else the product's. */
    private WorkingCapitalLoanPeriodFrequencyType requestedOrProductRepaymentFrequencyType(final JsonElement element,
            final WorkingCapitalLoanProduct product) {
        final String requested = this.fromApiJsonHelper
                .extractStringNamed(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element);
        return requested != null ? WorkingCapitalLoanPeriodFrequencyType.fromString(requested)
                : product.getRelatedDetail().getRepaymentFrequencyType();
    }

    private Integer requestedOrProductRepaymentEvery(final JsonElement element, final WorkingCapitalLoanProduct product) {
        final Integer requested = this.fromApiJsonHelper
                .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element);
        return requested != null ? requested : product.getRelatedDetail().getRepaymentEvery();
    }

    /**
     * Loan-first (copied detail on modify), then product, then TPV.
     */
    private WorkingCapitalPaymentAmountCalculationStrategy resolvePaymentAmountCalculationStrategy(final WorkingCapitalLoan loan,
            final WorkingCapitalLoanProduct product) {
        if (loan != null && loan.getLoanProductRelatedDetails() != null
                && loan.getLoanProductRelatedDetails().getPaymentAmountCalculationStrategy() != null) {
            return loan.getLoanProductRelatedDetails().getPaymentAmountCalculationStrategy();
        }
        if (product != null && product.getRelatedDetail() != null
                && product.getRelatedDetail().getPaymentAmountCalculationStrategy() != null) {
            return product.getRelatedDetail().getPaymentAmountCalculationStrategy();
        }
        return WorkingCapitalPaymentAmountCalculationStrategy.TPV;
    }

    /**
     * The discount the created loan will actually carry — must mirror
     * {@link org.apache.fineract.portfolio.workingcapitalloan.service.WorkingCapitalLoanAssemblerImpl}: requested
     * discount, else the product's non-overridable positive default, else zero.
     */
    private BigDecimal resolveEffectiveDiscount(final BigDecimal requestedDiscount, final WorkingCapitalLoanProduct product) {
        if (requestedDiscount != null) {
            return requestedDiscount;
        }
        if (product == null || product.getRelatedDetail() == null) {
            return BigDecimal.ZERO;
        }
        final BigDecimal productDiscount = product.getRelatedDetail().getDiscount();
        if (productDiscount != null && productDiscount.compareTo(BigDecimal.ZERO) > 0 && product.getConfigurableAttributes() != null
                && !product.getConfigurableAttributes().isDiscountDefaultOverridable()) {
            return productDiscount;
        }
        return BigDecimal.ZERO;
    }

    /** Runs on the assembled loan, before persist, so a rejection leaves the stored loan unchanged. */
    private void validateScheduleCalculableForLoan(final WorkingCapitalLoan loan) {
        final var details = loan.getLoanProductRelatedDetails();
        if (details == null || details.getNpvDayCount() == null) {
            return;
        }
        if (!isSchedulable(details.getRepaymentFrequencyType())) {
            throw new PlatformApiDataValidationException(List.of(invalidRepaymentFrequencyTypeError()));
        }
        final MathContext mc = MoneyHelper.getMathContext();
        final BigDecimal discount = details.getDiscountProposed() != null ? details.getDiscountProposed() : BigDecimal.ZERO;
        final WorkingCapitalPaymentAmountCalculationStrategy strategy = details.getPaymentAmountCalculationStrategy() != null
                ? details.getPaymentAmountCalculationStrategy()
                : WorkingCapitalPaymentAmountCalculationStrategy.TPV;
        final boolean calculable;
        if (strategy.isPaymentAmount()) {
            final BigDecimal resolvedPaymentAmount = details.getPaymentAmount();
            calculable = resolvedPaymentAmount != null && ProjectedAmortizationScheduleModel.isPaymentAmountCalculable(
                    details.getAmortizationType(), discount, loan.getProposedPrincipal(), resolvedPaymentAmount, details.getNpvDayCount(),
                    details.getRepaymentFrequencyType(), details.getRepaymentEvery(), loan.getLoanProduct().getCurrency(), mc);
        } else if (strategy.isAnnualEir()) {
            final BigDecimal resolvedAnnualEir = details.getAnnualEir();
            calculable = resolvedAnnualEir != null && ProjectedAmortizationScheduleModel.isAnnualEirCalculable(
                    details.getAmortizationType(), discount, loan.getProposedPrincipal(), resolvedAnnualEir, details.getNpvDayCount(),
                    details.getRepaymentFrequencyType(), details.getRepaymentEvery(), loan.getLoanProduct().getCurrency(), mc);
        } else {
            calculable = ProjectedAmortizationScheduleModel.isScheduleCalculable(details.getAmortizationType(), discount,
                    loan.getProposedPrincipal(), loan.getTotalPaymentVolume(), details.getPeriodPaymentRate(), details.getNpvDayCount(),
                    details.getRepaymentFrequencyType(), details.getRepaymentEvery(), loan.getLoanProduct().getCurrency(), mc);
        }
        if (!calculable) {
            final List<ApiParameterError> errors = new ArrayList<>();
            errors.add(notCalculableError(strategy, details.getAmortizationType()));
            throw new PlatformApiDataValidationException(errors);
        }
    }

    /** A stored YEARS (accepted before) must fail on the frequency, not as an uncalculable rate or amount. */
    private static boolean isSchedulable(final WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType) {
        return repaymentFrequencyType == null || repaymentFrequencyType.isRepaymentFrequency();
    }

    private ApiParameterError invalidRepaymentFrequencyTypeError() {
        final List<ApiParameterError> assembled = new ArrayList<>();
        new DataValidatorBuilder(assembled).resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME).reset()
                .parameter(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName)
                .failWithCode(WorkingCapitalLoanProductConstants.INVALID_PERIOD_FREQUENCY_TYPE_CODE);
        return assembled.getFirst();
    }

    private ApiParameterError notCalculableError(final WorkingCapitalPaymentAmountCalculationStrategy strategy,
            final WorkingCapitalAmortizationType amortizationType) {
        return strategy.isPaymentAmount() ? paymentAmountNotCalculableError() : scheduleNotCalculableError(amortizationType);
    }

    private ApiParameterError paymentAmountNotCalculableError() {
        final List<ApiParameterError> assembled = new ArrayList<>();
        new DataValidatorBuilder(assembled).resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME).reset()
                .parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName).failWithCode(PAYMENT_AMOUNT_NOT_CALCULABLE_CODE);
        final String code = assembled.getFirst().getUserMessageGlobalisationCode();
        return ApiParameterError.parameterError(code, WorkingCapitalLoanConstants.PAYMENT_AMOUNT_NOT_CALCULABLE_USER_MESSAGE,
                WorkingCapitalLoanProductConstants.paymentAmountParamName);
    }

    /**
     * The code is assembled via {@link DataValidatorBuilder#failWithCode} so it tracks the framework's canonical
     * {@code validation.msg.<resource>.<parameter>.<code>} format instead of a hand-concatenated string.
     */
    private ApiParameterError scheduleNotCalculableError(final WorkingCapitalAmortizationType amortizationType) {
        final boolean flat = amortizationType != null && amortizationType.isFlat();
        final List<ApiParameterError> assembled = new ArrayList<>();
        new DataValidatorBuilder(assembled).resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME).reset()
                .parameter(WorkingCapitalLoanConstants.principalAmountParamName)
                .failWithCode(flat ? SCHEDULE_NOT_CALCULABLE_CODE : EIR_NOT_CALCULABLE_CODE);
        final String code = assembled.getFirst().getUserMessageGlobalisationCode();
        return ApiParameterError.parameterError(code,
                flat ? WorkingCapitalLoanConstants.SCHEDULE_NOT_CALCULABLE_USER_MESSAGE
                        : WorkingCapitalLoanConstants.EIR_NOT_CALCULABLE_USER_MESSAGE,
                WorkingCapitalLoanConstants.principalAmountParamName);
    }

    private void validateForUpdate(final JsonCommand command, final Long existingProductId, final Long existingClientId,
            final String existingExternalId, final String existingAccountNo, final LocalDate existingSubmittedOnDate,
            final LocalDate existingExpectedDisbursementDate, final WorkingCapitalLoan existingLoan) {
        final String json = command.json();
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, SUPPORTED_PARAMETERS);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource(WorkingCapitalLoanConstants.WCL_RESOURCE_NAME);

        final JsonElement element = this.fromApiJsonHelper.parse(json);

        boolean atLeastOneParameterPassedForUpdate = false;

        // Resolve product: from request or existing
        final Long productIdFromRequest = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.productIdParameterName,
                element);
        final Long resolvedProductId = productIdFromRequest != null ? productIdFromRequest : existingProductId;
        if (productIdFromRequest != null) {
            atLeastOneParameterPassedForUpdate = true;
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.productIdParameterName).value(productIdFromRequest).notNull()
                    .longGreaterThanZero();
        }
        WorkingCapitalLoanProduct product = null;
        if (resolvedProductId != null) {
            product = this.productRepository.findById(resolvedProductId)
                    .orElseThrow(() -> new WorkingCapitalLoanProductNotFoundException(resolvedProductId));
        }

        final Long clientIdFromRequest = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.clientIdParameterName,
                element);
        final Long resolvedClientId = clientIdFromRequest != null ? clientIdFromRequest : existingClientId;
        if (clientIdFromRequest != null) {
            atLeastOneParameterPassedForUpdate = true;
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.clientIdParameterName).value(clientIdFromRequest).notNull()
                    .longGreaterThanZero();
        }
        Client client = null;
        if (resolvedClientId != null) {
            client = this.clientRepository.findById(resolvedClientId).orElse(null);
            if (client != null) {
                if (client.isNotActive()) {
                    throw new ClientNotActiveException(client.getId());
                }
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.principalAmountParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final BigDecimal principal = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.principalAmountParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.principalAmountParamName).value(principal).notNull()
                    .positiveAmount();
            validatePrincipalMinMax(principal, product, baseDataValidator);
        }

        // Prefer the loan's copied strategy (same as schedule write / rate-change validators) so a later product
        // strategy switch does not make modify validation disagree with the engine that will run for this loan.
        final WorkingCapitalPaymentAmountCalculationStrategy paymentStrategy = resolvePaymentAmountCalculationStrategy(existingLoan,
                product);

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final BigDecimal periodPaymentRate = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName).value(periodPaymentRate)
                    .notNull().zeroOrPositiveAmount();
            if (paymentStrategy != null && paymentStrategy.isAnnualEir()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                        .failWithCode("not.allowed.for.annual.eir.strategy");
            } else if (paymentStrategy != null && paymentStrategy.isPaymentAmount()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                        .failWithCode("not.allowed.for.payment.amount.strategy");
            } else {
                validatePeriodPaymentRateMinMax(periodPaymentRate, product, baseDataValidator);
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final BigDecimal totalPaymentVolume = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.totalPaymentVolumeParamName).value(totalPaymentVolume).notNull()
                    .zeroOrPositiveAmount();
            if (paymentStrategy != null && paymentStrategy.isAnnualEir()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.totalPaymentVolumeParamName)
                        .failWithCode("not.allowed.for.annual.eir.strategy");
            } else if (paymentStrategy != null && paymentStrategy.isPaymentAmount()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.totalPaymentVolumeParamName)
                        .failWithCode("not.allowed.for.payment.amount.strategy");
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.annualEirParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final BigDecimal annualEir = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanConstants.annualEirParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName).value(annualEir).notNull().positiveAmount()
                    .notGreaterThanMax(ProjectedAmortizationScheduleModel.MAX_CALCULABLE_ANNUAL_EIR);
            if (paymentStrategy != null && paymentStrategy.isTpv()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName)
                        .failWithCode("not.allowed.for.tpv.strategy");
            } else if (paymentStrategy != null && paymentStrategy.isPaymentAmount()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName)
                        .failWithCode("not.allowed.for.payment.amount.strategy");
            } else {
                validateAnnualEirMinMax(annualEir, product, baseDataValidator);
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.paymentAmountParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final BigDecimal paymentAmount = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.paymentAmountParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName).value(paymentAmount).notNull()
                    .positiveAmount();
            WorkingCapitalAmountScaleValidator.validateNotFinerThanCurrency(baseDataValidator,
                    WorkingCapitalLoanProductConstants.paymentAmountParamName, paymentAmount, currencyDigitsOf(product));
            if (paymentStrategy != null && !paymentStrategy.isPaymentAmount()) {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName)
                        .failWithCode(notAllowedForStrategyCode(paymentStrategy));
            } else {
                validatePaymentAmountMinMax(paymentAmount, product, baseDataValidator);
            }
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.discountParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final BigDecimal discount = this.fromApiJsonHelper
                    .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.discountParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName).value(discount).ignoreIfNull()
                    .zeroOrPositiveAmount();
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnDateParameterName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final LocalDate submittedOnDate = this.fromApiJsonHelper
                    .extractLocalDateNamed(WorkingCapitalLoanConstants.submittedOnDateParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.submittedOnDateParameterName).value(submittedOnDate).notNull();
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnNoteParameterName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final String submittedOnNote = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanConstants.submittedOnNoteParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.submittedOnNoteParameterName).value(submittedOnNote)
                    .ignoreIfNull().notExceedingLengthOf(500);
        }

        LocalDate expectedDisbursementDateFromRequest = null;
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            expectedDisbursementDateFromRequest = this.fromApiJsonHelper
                    .extractLocalDateNamed(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName)
                    .value(expectedDisbursementDateFromRequest).notNull();
        }
        final LocalDate resolvedExpectedDisbursementDate = expectedDisbursementDateFromRequest != null ? expectedDisbursementDateFromRequest
                : existingExpectedDisbursementDate;

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.accountNoParameterName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final String accountNo = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.accountNoParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.accountNoParameterName).value(accountNo).notBlank()
                    .notExceedingLengthOf(20);
            validateAccountNoUniquenessForUpdate(element, existingAccountNo);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.externalIdParameterName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final String externalIdStr = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.externalIdParameterName,
                    element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.externalIdParameterName).value(externalIdStr).ignoreIfNull()
                    .notExceedingLengthOf(100);
            validateExternalIdUniqueness(element, existingExternalId);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.fundIdParameterName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            final Long fundId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanConstants.fundIdParameterName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.fundIdParameterName).value(fundId).ignoreIfNull()
                    .longGreaterThanZero();
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.paymentAllocationParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            this.paymentAllocationDataValidator.validate(element, baseDataValidator);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.creditAllocationParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            this.creditAllocationDataValidator.validate(element, baseDataValidator);
        }

        if (product != null && product.getConfigurableAttributes() != null && existsAnyOverridableParameter(element)) {
            atLeastOneParameterPassedForUpdate = true;
            validateOverridables(element, baseDataValidator, product.getConfigurableAttributes(), product.getBreach(),
                    product.getNearBreach());
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element)
                || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            validateDelinquencyGraceAndStartTypeFields(element, baseDataValidator,
                    resolveEffectiveDelinquencyBucketId(element, product, existingLoan));
        }
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element)
                || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element)) {
            atLeastOneParameterPassedForUpdate = true;
            validateBreachGraceAndStartTypeFields(element, baseDataValidator, resolveEffectiveBreachId(element, product, existingLoan));
        }

        if (!atLeastOneParameterPassedForUpdate) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.idParameterName).value(null).anyOfNotNull();
        }

        if (resolvedExpectedDisbursementDate != null && client != null && client.getOffice() != null) {
            this.expectedDisbursementDateValidator.validate(resolvedExpectedDisbursementDate, client.getOffice().getId());
        }
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnDateParameterName, element)
                || this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, element)) {
            if (resolvedExpectedDisbursementDate != null || existingSubmittedOnDate != null) {
                validateSubmittedOnDate(element, product, client, resolvedExpectedDisbursementDate, existingSubmittedOnDate);
            }
        }

        throwExceptionIfValidationWarningsExist(dataValidationErrors);
    }

    /**
     * Validates submittedOnDate: within product start/close, not future, not before client activation/transfer, not
     * after expected disbursement date. For update, pass existingSubmittedOnDate so resolved value is request or
     * existing (same as basic Loan).
     */
    private void validateSubmittedOnDate(final JsonElement element, final WorkingCapitalLoanProduct product, final Client client,
            final LocalDate expectedDisbursementDate, final LocalDate existingSubmittedOnDate) {
        final LocalDate submittedOnDate = this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.submittedOnDateParameterName,
                element) ? this.fromApiJsonHelper.extractLocalDateNamed(WorkingCapitalLoanConstants.submittedOnDateParameterName, element)
                        : (existingSubmittedOnDate != null ? existingSubmittedOnDate : DateUtils.getBusinessLocalDate());
        if (submittedOnDate == null) {
            return;
        }
        if (product != null) {
            final LocalDate startDate = product.getStartDate();
            if (DateUtils.isBefore(submittedOnDate, startDate)) {
                throw new LoanApplicationDateException("submitted.on.date.cannot.be.before.the.loan.product.start.date",
                        "submittedOnDate cannot be before the loan product startDate.", submittedOnDate.toString(), startDate.toString());
            }
            final LocalDate closeDate = product.getCloseDate();
            if (closeDate != null && DateUtils.isAfter(submittedOnDate, closeDate)) {
                throw new LoanApplicationDateException("submitted.on.date.cannot.be.after.the.loan.product.close.date",
                        "submittedOnDate cannot be after the loan product closeDate.", submittedOnDate.toString(), closeDate.toString());
            }
        }
        if (DateUtils.isDateInTheFuture(submittedOnDate)) {
            throw new InvalidLoanStateTransitionException("submittal", "cannot.be.a.future.date",
                    "The date on which a loan is submitted cannot be in the future.", submittedOnDate, DateUtils.getBusinessLocalDate());
        }
        if (client != null) {
            if (client.isActivatedAfter(submittedOnDate)) {
                throw new InvalidLoanStateTransitionException("submittal", "cannot.be.before.client.activation.date",
                        "The date on which a loan is submitted cannot be earlier than client's activation date.", submittedOnDate,
                        client.getActivationDate());
            }
            if (client.getOfficeJoiningDate() != null && DateUtils.isBefore(submittedOnDate, client.getOfficeJoiningDate())) {
                throw new InvalidLoanStateTransitionException("submittal", "cannot.be.before.client.transfer.date",
                        "The date on which a loan is submitted cannot be earlier than client's transfer date to this office",
                        client.getOfficeJoiningDate());
            }
        }
        if (expectedDisbursementDate != null && DateUtils.isAfter(submittedOnDate, expectedDisbursementDate)) {
            throw new InvalidLoanStateTransitionException("submittal", "cannot.be.after.expected.disbursement.date",
                    "The date on which a loan is submitted cannot be after its expected disbursement date: " + expectedDisbursementDate,
                    submittedOnDate, expectedDisbursementDate);
        }
    }

    private boolean existsAnyOverridableParameter(final JsonElement element) {
        return Stream.of(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName,
                WorkingCapitalLoanProductConstants.repaymentEveryParamName,
                WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, WorkingCapitalLoanProductConstants.discountParamName,
                WorkingCapitalLoanProductConstants.breachIdParamName, WorkingCapitalLoanProductConstants.nearBreachIdParamName,
                WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
                WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName,
                WorkingCapitalLoanProductConstants.breachGraceDaysParamName, WorkingCapitalLoanProductConstants.breachStartTypeParamName)
                .anyMatch(param -> this.fromApiJsonHelper.parameterExists(param, element));
    }

    /**
     * Half an override would be paired with the other half of the product's frequency, so a MONTHS override on a
     * DAYS/30 product would schedule 30-month periods.
     */
    private void validateRepaymentFrequencyOverriddenTogether(final JsonElement element, final DataValidatorBuilder baseDataValidator) {
        final boolean repaymentEverySent = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element);
        final boolean repaymentFrequencyTypeSent = this.fromApiJsonHelper
                .parameterExists(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element);
        if (repaymentEverySent && !repaymentFrequencyTypeSent) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName)
                    .failWithCode(MUST_BE_PROVIDED_WITH_CODE_PREFIX + WorkingCapitalLoanProductConstants.repaymentEveryParamName);
        } else if (repaymentFrequencyTypeSent && !repaymentEverySent) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentEveryParamName)
                    .failWithCode(MUST_BE_PROVIDED_WITH_CODE_PREFIX + WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName);
        }
    }

    private void validateDelinquencyGraceAndStartTypeFields(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final Long effectiveDelinquencyBucketId) {
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element)) {
            final Integer delinquencyGraceDays = this.fromApiJsonHelper
                    .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName)
                    .value(delinquencyGraceDays).ignoreIfNull().integerZeroOrGreater();
            WorkingCapitalDependentSettingsValidator.rejectIfSetWithoutParent(baseDataValidator,
                    WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
                    WorkingCapitalDependentSettingsValidator.isSet(delinquencyGraceDays), effectiveDelinquencyBucketId,
                    WorkingCapitalLoanProductConstants.cannotEnableDelinquencyGraceDaysWithoutBucket);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element)) {
            final String delinquencyStartTypeValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName)
                    .value(delinquencyStartTypeValue).ignoreIfNull().notBlank();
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
    }

    private void validateBreachGraceAndStartTypeFields(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final Long effectiveBreachId) {
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element)) {
            final Integer breachGraceDays = this.fromApiJsonHelper
                    .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachGraceDaysParamName).value(breachGraceDays)
                    .ignoreIfNull().integerZeroOrGreater();
            WorkingCapitalDependentSettingsValidator.rejectIfSetWithoutParent(baseDataValidator,
                    WorkingCapitalLoanProductConstants.breachGraceDaysParamName,
                    WorkingCapitalDependentSettingsValidator.isSet(breachGraceDays), effectiveBreachId,
                    WorkingCapitalLoanProductConstants.cannotEnableBreachGraceDaysWithoutBreach);
        }

        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element)) {
            final String breachStartTypeValue = this.fromApiJsonHelper
                    .extractStringNamed(WorkingCapitalLoanProductConstants.breachStartTypeParamName, element);
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachStartTypeParamName).value(breachStartTypeValue)
                    .ignoreIfNull().notBlank();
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
    }

    // On create the loan inherits the product's bucket; on update only the loan's own bucket counts (it is copied at
    // creation and never re-inherited, so a cleared loan bucket must not fall back to the product's).
    private Long resolveEffectiveDelinquencyBucketId(final JsonElement element, final WorkingCapitalLoanProduct product,
            final WorkingCapitalLoan existingLoan) {
        final Long currentBucketId;
        if (existingLoan != null) {
            final WorkingCapitalLoanProductRelatedDetails loanDetails = existingLoan.getLoanProductRelatedDetails();
            currentBucketId = loanDetails != null && loanDetails.getDelinquencyBucket() != null ? loanDetails.getDelinquencyBucket().getId()
                    : null;
        } else {
            currentBucketId = product != null && product.getDelinquencyBucket() != null ? product.getDelinquencyBucket().getId() : null;
        }
        return WorkingCapitalDependentSettingsValidator.resolveEffectiveDelinquencyBucketId(this.fromApiJsonHelper, element,
                currentBucketId);
    }

    // Same inheritance rule as resolveEffectiveDelinquencyBucketId.
    private Long resolveEffectiveBreachId(final JsonElement element, final WorkingCapitalLoanProduct product,
            final WorkingCapitalLoan existingLoan) {
        final Long currentBreachId;
        if (existingLoan != null) {
            final WorkingCapitalLoanProductRelatedDetails loanDetails = existingLoan.getLoanProductRelatedDetails();
            currentBreachId = loanDetails != null && loanDetails.getBreach() != null ? loanDetails.getBreach().getId() : null;
        } else {
            currentBreachId = product != null && product.getBreach() != null ? product.getBreach().getId() : null;
        }
        return WorkingCapitalDependentSettingsValidator.resolveEffectiveBreachId(this.fromApiJsonHelper, element, currentBreachId);
    }

    private void validateOverridables(final JsonElement element, final DataValidatorBuilder baseDataValidator,
            final WorkingCapitalLoanProductConfigurableAttributes config, final WorkingCapitalBreach currentBreach,
            final WorkingCapitalNearBreach currentNearBreach) {
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, element)) {
            if (config.isDelinquencyBucketClassification()) {
                final Long bucketId = this.fromApiJsonHelper
                        .extractLongNamed(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName).value(bucketId)
                        .ignoreIfNull().longGreaterThanZero();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName)
                        .failWithCode("override.not.allowed.by.product");
            }
        }
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element)) {
            if (config.isPeriodPaymentFrequency()) {
                final Integer repaymentEvery = this.fromApiJsonHelper
                        .extractIntegerWithLocaleNamed(WorkingCapitalLoanProductConstants.repaymentEveryParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentEveryParamName).value(repaymentEvery)
                        .notNull().integerGreaterThanZero();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentEveryParamName)
                        .failWithCode("override.not.allowed.by.product");
            }
        }
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, element)) {
            if (config.isPeriodPaymentFrequencyType()) {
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
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName)
                        .failWithCode("override.not.allowed.by.product");
            }
        }
        validateRepaymentFrequencyOverriddenTogether(element, baseDataValidator);
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.discountParamName, element)) {
            if (config.isDiscountDefaultOverridable()) {
                final BigDecimal discount = this.fromApiJsonHelper
                        .extractBigDecimalWithLocaleNamed(WorkingCapitalLoanProductConstants.discountParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName).value(discount).ignoreIfNull()
                        .zeroOrPositiveAmount();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.discountParamName)
                        .failWithCode("override.not.allowed.by.product");
            }
        }
        Long breachId = (currentBreach == null) ? null : currentBreach.getId();
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.breachIdParamName, element)) {
            if (config.isBreach()) {
                breachId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.breachIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachIdParamName).value(breachId).ignoreIfNull()
                        .longGreaterThanZero();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.breachIdParamName)
                        .failWithCode("override.not.allowed.by.product");
            }
        }
        Long nearBreachId = (currentNearBreach == null) ? null : currentNearBreach.getId();
        if (this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanProductConstants.nearBreachIdParamName, element)) {
            if (config.isBreach()) {
                nearBreachId = this.fromApiJsonHelper.extractLongNamed(WorkingCapitalLoanProductConstants.nearBreachIdParamName, element);
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.nearBreachIdParamName).value(nearBreachId)
                        .ignoreIfNull().longGreaterThanZero();
            } else {
                baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.nearBreachIdParamName)
                        .failWithCode("override.not.allowed.by.product");
            }
        }
        if (breachId == null && nearBreachId != null) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.nearBreachIdParamName)
                    .failWithCode("cannot.enable.near.breach.without.breach");
        }
        if (breachId != null && nearBreachId != null) {
            workingCapitalNearBreachValidator.validateNearBreachAgainstBreach(baseDataValidator, breachId, nearBreachId);
        }
        // Grace days and start type follow the same override switch as their bucket / breach
        rejectIfNotOverridable(element, baseDataValidator, config.isDelinquencyBucketClassification(),
                WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName,
                WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName);
        rejectIfNotOverridable(element, baseDataValidator, config.isBreach(), WorkingCapitalLoanProductConstants.breachGraceDaysParamName,
                WorkingCapitalLoanProductConstants.breachStartTypeParamName);
    }

    private void rejectIfNotOverridable(final JsonElement element, final DataValidatorBuilder baseDataValidator, final boolean overridable,
            final String... paramNames) {
        if (overridable) {
            return;
        }
        for (final String paramName : paramNames) {
            if (this.fromApiJsonHelper.parameterExists(paramName, element)) {
                baseDataValidator.reset().parameter(paramName).failWithCode("override.not.allowed.by.product");
            }
        }
    }

    private void validatePrincipalMinMax(final BigDecimal principal, final WorkingCapitalLoanProduct product,
            final DataValidatorBuilder baseDataValidator) {
        if (product == null || product.getMinMaxConstraints() == null || principal == null) {
            return;
        }
        final BigDecimal minPrincipal = product.getMinMaxConstraints().getMinPrincipal();
        final BigDecimal maxPrincipal = product.getMinMaxConstraints().getMaxPrincipal();
        if (minPrincipal != null && MathUtil.isLessThan(principal, minPrincipal)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.principalAmountParamName)
                    .failWithCode("must.be.greater.than.or.equal.to.min");
        }
        if (maxPrincipal != null && MathUtil.isGreaterThan(principal, maxPrincipal)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.principalAmountParamName)
                    .failWithCode("must.be.less.than.or.equal.to.max");
        }
    }

    private void validatePeriodPaymentRateMinMax(final BigDecimal periodPaymentRate, final WorkingCapitalLoanProduct product,
            final DataValidatorBuilder baseDataValidator) {
        if (product == null || product.getMinMaxConstraints() == null || periodPaymentRate == null) {
            return;
        }
        final BigDecimal minRate = product.getMinMaxConstraints().getMinPeriodPaymentRate();
        final BigDecimal maxRate = product.getMinMaxConstraints().getMaxPeriodPaymentRate();
        if (minRate != null && MathUtil.isLessThan(periodPaymentRate, minRate)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                    .failWithCode("must.be.greater.than.or.equal.to.min");
        }
        if (maxRate != null && MathUtil.isGreaterThan(periodPaymentRate, maxRate)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.periodPaymentRateParamName)
                    .failWithCode("must.be.less.than.or.equal.to.max");
        }
    }

    private static String notAllowedForStrategyCode(final WorkingCapitalPaymentAmountCalculationStrategy strategy) {
        return switch (strategy) {
            case TPV -> "not.allowed.for.tpv.strategy";
            case ANNUAL_EIR -> "not.allowed.for.annual.eir.strategy";
            case PAYMENT_AMOUNT -> "not.allowed.for.payment.amount.strategy";
        };
    }

    private static Integer currencyDigitsOf(final WorkingCapitalLoanProduct product) {
        return product != null && product.getCurrency() != null ? product.getCurrency().getDigitsAfterDecimal() : null;
    }

    private BigDecimal resolvePaymentAmount(final BigDecimal requestedPaymentAmount, final WorkingCapitalLoanProduct product) {
        if (requestedPaymentAmount != null) {
            return requestedPaymentAmount;
        }
        return product != null && product.getRelatedDetail() != null ? product.getRelatedDetail().getPaymentAmount() : null;
    }

    private void validatePaymentAmountMinMax(final BigDecimal paymentAmount, final WorkingCapitalLoanProduct product,
            final DataValidatorBuilder baseDataValidator) {
        if (product == null || product.getMinMaxConstraints() == null || paymentAmount == null) {
            return;
        }
        final BigDecimal minPaymentAmount = product.getMinMaxConstraints().getMinPaymentAmount();
        final BigDecimal maxPaymentAmount = product.getMinMaxConstraints().getMaxPaymentAmount();
        if (minPaymentAmount != null && MathUtil.isLessThan(paymentAmount, minPaymentAmount)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName)
                    .failWithCode("must.be.greater.than.or.equal.to.min");
        }
        if (maxPaymentAmount != null && MathUtil.isGreaterThan(paymentAmount, maxPaymentAmount)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanProductConstants.paymentAmountParamName)
                    .failWithCode("must.be.less.than.or.equal.to.max");
        }
    }

    private void validateAnnualEirMinMax(final BigDecimal annualEir, final WorkingCapitalLoanProduct product,
            final DataValidatorBuilder baseDataValidator) {
        if (product == null || product.getMinMaxConstraints() == null || annualEir == null) {
            return;
        }
        final BigDecimal minAnnualEir = product.getMinMaxConstraints().getMinAnnualEir();
        final BigDecimal maxAnnualEir = product.getMinMaxConstraints().getMaxAnnualEir();
        if (minAnnualEir != null && MathUtil.isLessThan(annualEir, minAnnualEir)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName)
                    .failWithCode("must.be.greater.than.or.equal.to.min");
        }
        if (maxAnnualEir != null && MathUtil.isGreaterThan(annualEir, maxAnnualEir)) {
            baseDataValidator.reset().parameter(WorkingCapitalLoanConstants.annualEirParamName)
                    .failWithCode("must.be.less.than.or.equal.to.max");
        }
    }

    /**
     * Validates that externalId is unique. For create pass existingExternalId=null; for update pass current value so we
     * skip the check when the value is unchanged.
     */
    private void validateExternalIdUniqueness(final JsonElement element, final String existingExternalId) {
        if (!this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.externalIdParameterName, element)) {
            return;
        }
        final String externalIdStr = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.externalIdParameterName,
                element);
        if (externalIdStr == null || externalIdStr.isBlank()) {
            return;
        }
        final ExternalId externalId = ExternalIdFactory.produce(externalIdStr);
        if (externalId.isEmpty()) {
            return;
        }
        if (externalIdStr.equals(existingExternalId)) {
            return;
        }
        if (this.workingCapitalLoanRepository.existsByExternalId(externalId)) {
            throw new GeneralPlatformDomainRuleException("error.msg.loan.with.externalId.already.used",
                    "Loan with externalId is already registered.");
        }
    }

    private void validateAccountNumberUniqueness(final JsonElement element) {
        if (!this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.accountNoParameterName, element)) {
            return;
        }
        final String accountNo = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.accountNoParameterName, element);
        if (StringUtils.isNotBlank(accountNo) && this.workingCapitalLoanRepository.existsByAccountNumber(accountNo)) {
            throw new GeneralPlatformDomainRuleException("error.msg.loan.with.accountNo.already.used",
                    "Loan with account number is already registered.");
        }
    }

    /**
     * Validates that accountNo is unique when updating. Skips check when new value equals existing (same as Loan
     * externalId).
     */
    private void validateAccountNoUniquenessForUpdate(final JsonElement element, final String existingAccountNo) {
        if (!this.fromApiJsonHelper.parameterExists(WorkingCapitalLoanConstants.accountNoParameterName, element)) {
            return;
        }
        final String accountNo = this.fromApiJsonHelper.extractStringNamed(WorkingCapitalLoanConstants.accountNoParameterName, element);
        if (StringUtils.isBlank(accountNo)) {
            return;
        }
        if (accountNo.equals(existingAccountNo)) {
            return;
        }
        if (this.workingCapitalLoanRepository.existsByAccountNumber(accountNo)) {
            throw new GeneralPlatformDomainRuleException("error.msg.loan.with.accountNo.already.used",
                    "Loan with account number is already registered.");
        }
    }

    private void throwExceptionIfValidationWarningsExist(final List<ApiParameterError> dataValidationErrors) {
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }

    public void handleDataIntegrityIssues(final JsonCommand command, final Throwable realCause, final Exception dve) {
        handleDataIntegrityIssues(command, command.stringValueOfParameterNamed("accountNo"), realCause, dve);
    }

    public void handleDataIntegrityIssues(final JsonCommand command, final String accountNo, final Throwable realCause,
            final Exception dve) {
        if (realCause != null) {
            final String message = realCause.getMessage();
            final Throwable cause = realCause.getCause();
            final String causeMessage = cause != null ? cause.getMessage() : null;
            if ((message != null && message.contains("wc_loan_account_no_UNIQUE"))
                    || (causeMessage != null && causeMessage.contains("wc_loan_account_no_UNIQUE"))) {
                throw new PlatformDataIntegrityException("error.msg.wc.loan.duplicate.accountNo",
                        "Working Capital Loan with accountNo `" + accountNo + "` already exists", "accountNo", accountNo);
            }
            if ((message != null
                    && (message.contains("wc_loan_externalid_UNIQUE") || message.toLowerCase(Locale.ROOT).contains("external_id_unique")))
                    || (causeMessage != null && (causeMessage.contains("wc_loan_externalid_UNIQUE")
                            || causeMessage.toLowerCase(Locale.ROOT).contains("external_id_unique")))) {
                final String externalId = command.stringValueOfParameterNamed("externalId");
                throw new PlatformDataIntegrityException("error.msg.wc.loan.duplicate.externalId",
                        "Working Capital Loan with externalId `" + externalId + "` already exists", "externalId", externalId);
            }
        }
        log.error("Error occurred.", dve);
        throw ErrorHandler.getMappable(dve, "error.msg.unknown.data.integrity.issue", "Unknown data integrity issue with resource.");
    }
}
