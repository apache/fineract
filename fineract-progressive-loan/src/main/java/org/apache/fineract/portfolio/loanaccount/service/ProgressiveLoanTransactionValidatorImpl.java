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
package org.apache.fineract.portfolio.loanaccount.service;

import com.google.gson.JsonElement;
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
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.holiday.domain.Holiday;
import org.apache.fineract.organisation.workingdays.domain.WorkingDays;
import org.apache.fineract.portfolio.common.service.Validator;
import org.apache.fineract.portfolio.loanaccount.api.LoanTransactionApiConstants;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanBuyDownFeeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCapitalizedIncomeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEvent;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionDateCalculator;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.exception.LoanTransactionProcessingException;
import org.apache.fineract.portfolio.loanaccount.repository.LoanBuyDownFeeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanCapitalizedIncomeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanTransactionValidator;

@Slf4j
@RequiredArgsConstructor
public class ProgressiveLoanTransactionValidatorImpl implements ProgressiveLoanTransactionValidator {

    protected final FromJsonHelper fromApiJsonHelper;
    protected final LoanTransactionValidator loanTransactionValidator;
    protected final LoanRepositoryWrapper loanRepositoryWrapper;
    protected final LoanCapitalizedIncomeBalanceRepository loanCapitalizedIncomeBalanceRepository;
    protected final LoanBuyDownFeeBalanceRepository loanBuydownFeeBalanceRepository;
    protected final LoanTransactionRepository loanTransactionRepository;
    protected final LoanMaximumAmountCalculator loanMaximumAmountCalculator;

    private static final String TRANSACTION_DATE = "transactionDate";
    private static final String TRANSACTION_AMOUNT = "transactionAmount";
    private static final String NOTE = "note";
    private static final String EXTERNAL_ID = "externalId";
    private static final String DATE_FORMAT = "dateFormat";
    private static final String LOCALE = "locale";
    private static final String PAYMENT_TYPE_ID = "paymentTypeId";

    private static final EarlyTerminationRules CONTRACT_TERMINATION = new EarlyTerminationRules("loan.contract.termination",
            "Contract Termination", Loan::isContractTermination, Loan::findContractTerminationTransaction,
            "error.msg.loan.is.not.contract.terminated", "is not contract terminated",
            "error.msg.loan.contract.termination.transaction.not.found",
            "error.msg.loan.contract.termination.is.not.the.last.user.transaction", false);
    private static final EarlyTerminationRules LOAN_WITHDRAWAL = new EarlyTerminationRules("loan.withdrawal", "Loan Withdrawal",
            Loan::isLoanWithdrawal, Loan::findLoanWithdrawalTransaction, "error.msg.loan.is.not.loan.withdrawal",
            "has no loan withdrawal applied", "error.msg.loan.withdrawal.transaction.not.found",
            "error.msg.loan.withdrawal.is.not.the.last.user.transaction", true);

    private static final String NOT_PROGRESSIVE_LOAN = "not.progressive.loan";
    private static final String NOT_VALID_LOAN_STATUS = "not.valid.loan.status";
    private static final String BEFORE_DISBURSEMENT_DATE = "before.disbursement.date";
    private static final String MSG_BEFORE_DISBURSEMENT_DATE = "Transaction date cannot be before disbursement date";
    private static final String CANNOT_BE_IN_THE_FUTURE = "cannot.be.in.the.future";
    private static final String MSG_CANNOT_BE_IN_THE_FUTURE = "Transaction date cannot be in the future";
    private static final String BUY_DOWN_FEE_TRANSACTION_ID = "buyDownFeeTransactionId";

    @Override
    public void validateCapitalizedIncome(final JsonCommand command, final Long loanId) {
        final String json = command.json();
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, getCapitalizedIncomeParameters());

        Validator.validateOrThrow("loan.capitalized.income", baseDataValidator -> {
            final Loan loan = this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true);
            validateLoanClientIsActive(loan);
            validateLoanGroupIsActive(loan);

            // Validate that loan is disbursed
            if (!loan.isDisbursed()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("capitalized.income.only.after.disbursement",
                        "Capitalized income can be added to the loan only after Disbursement");
            }

            // Validate loan is progressive
            if (!loan.isProgressiveSchedule()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(NOT_PROGRESSIVE_LOAN);
            }

            // Validate income capitalization is enabled
            if (!loan.getLoanProductRelatedDetail().isEnableIncomeCapitalization()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("income.capitalization.not.enabled");
            }

            // Validate loan is active, or closed or overpaid
            final LoanStatus loanStatus = loan.getStatus();
            if (!loanStatus.isActive() && !loanStatus.isClosed() && !loanStatus.isOverpaid()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(NOT_VALID_LOAN_STATUS);
            }

            final LocalDate transactionDate = this.fromApiJsonHelper.extractLocalDateNamed(TRANSACTION_DATE, element);
            baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).notNull();

            // Validate transaction date is not before disbursement date
            if (transactionDate != null && loan.getDisbursementDate() != null && transactionDate.isBefore(loan.getDisbursementDate())) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode(BEFORE_DISBURSEMENT_DATE, MSG_BEFORE_DISBURSEMENT_DATE);
            }

            // Validate transaction date is not in the future
            if (transactionDate != null && transactionDate.isAfter(DateUtils.getBusinessLocalDate())) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode(CANNOT_BE_IN_THE_FUTURE, MSG_CANNOT_BE_IN_THE_FUTURE);
            }

            final BigDecimal transactionAmount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(TRANSACTION_AMOUNT, element);
            baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).value(transactionAmount).notNull().positiveAmount();

            // Validate total disbursement + capitalized income <= applied amount
            if (transactionAmount != null) {
                final BigDecimal totalDisbursed = loan.getDisbursedAmount();
                final BigDecimal capitalizedIncome = loan.getSummary().getTotalCapitalizedIncome();
                final BigDecimal newTotal = totalDisbursed.add(capitalizedIncome).add(transactionAmount);

                if (loan.loanProduct().isAllowApprovedDisbursedAmountsOverApplied()) {
                    final BigDecimal maxAppliedAmount = loanMaximumAmountCalculator.getOverAppliedMax(loan);
                    if (newTotal.compareTo(maxAppliedAmount) > 0) {
                        baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).failWithCode("exceeds.approved.amount",
                                "Sum of disbursed amount and capitalized income can't be greater than maximum applied loan amount calculation.");
                    }
                } else {
                    if (newTotal.compareTo(loan.getApprovedPrincipal()) > 0) {
                        baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).failWithCode("exceeds.approved.amount",
                                "Sum of disbursed amount and capitalized income can't be greater than approved loan principal.");
                    }
                }
            }

            final Long transactionClassificationId = fromApiJsonHelper
                    .extractLongNamed(LoanTransactionApiConstants.TRANSACTION_CLASSIFICATIONID_PARAMNAME, element);
            loanTransactionValidator.validateClassificationCodeValue(LoanTransactionApiConstants.CAPITALIZED_INCOME_CLASSIFICATION_CODE,
                    transactionClassificationId, baseDataValidator);

            validatePaymentDetails(baseDataValidator, element);
            validateNote(baseDataValidator, element);
            validateExternalId(baseDataValidator, element);
        });
    }

    @Override
    public void validateCapitalizedIncomeAdjustment(JsonCommand command, Long loanId, Long capitalizedIncomeTransactionId) {
        final String json = command.json();
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, getCapitalizedIncomeAdjustmentParameters());

        Validator.validateOrThrow("loan.capitalizedIncomeAdjustment", baseDataValidator -> {
            final Loan loan = this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true);
            validateLoanClientIsActive(loan);
            validateLoanGroupIsActive(loan);

            // Validate loan is progressive
            if (!loan.isProgressiveSchedule()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(NOT_PROGRESSIVE_LOAN);
            }

            // Validate income capitalization is enabled
            if (!loan.getLoanProductRelatedDetail().isEnableIncomeCapitalization()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("income.capitalization.not.enabled");
            }

            // Validate loan is active, or closed or overpaid
            final LoanStatus loanStatus = loan.getStatus();
            if (!loanStatus.isActive() && !loanStatus.isClosed() && !loanStatus.isOverpaid()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(NOT_VALID_LOAN_STATUS);
            }

            final LocalDate transactionDate = this.fromApiJsonHelper.extractLocalDateNamed(TRANSACTION_DATE, element);
            baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).notNull();

            // Validate transaction date is not before disbursement date
            if (transactionDate != null && loan.getDisbursementDate() != null && transactionDate.isBefore(loan.getDisbursementDate())) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode(BEFORE_DISBURSEMENT_DATE, MSG_BEFORE_DISBURSEMENT_DATE);
            }

            // Validate transaction date is not in the future
            if (transactionDate != null && transactionDate.isAfter(DateUtils.getBusinessLocalDate())) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode(CANNOT_BE_IN_THE_FUTURE, MSG_CANNOT_BE_IN_THE_FUTURE);
            }

            final BigDecimal transactionAmount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(TRANSACTION_AMOUNT, element);
            baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).value(transactionAmount).notNull().positiveAmount();

            Optional<LoanTransaction> capitalizedIncomeTransactionOpt = loanTransactionRepository.findById(capitalizedIncomeTransactionId);
            if (capitalizedIncomeTransactionOpt.isEmpty()) {
                baseDataValidator.reset().parameter("capitalizedIncomeTransactionId").failWithCode("loan.transaction.not.found",
                        "Capitalized Income transaction not found.");
            } else {
                // Validate not before capitalized income transaction
                if (transactionDate != null && transactionDate.isBefore(capitalizedIncomeTransactionOpt.get().getTransactionDate())) {
                    baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode("before.capitalizedIncome.transaction.date",
                            "Transaction date cannot be before capitalized income transaction date");

                }
                if (transactionAmount != null) {
                    LoanCapitalizedIncomeBalance capitalizedIncomeBalance = loanCapitalizedIncomeBalanceRepository
                            .findByLoanIdAndLoanTransactionIdAndDeletedFalseAndClosedFalse(loanId, capitalizedIncomeTransactionId);
                    if (MathUtil.isLessThan(capitalizedIncomeBalance.getAmount()
                            .subtract(MathUtil.nullToZero(capitalizedIncomeBalance.getAmountAdjustment())), transactionAmount)) {
                        baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).value(transactionAmount).failWithCode(
                                "cannot.be.more.than.remaining.amount",
                                " Capitalized income adjustment amount cannot be more than remaining amount");
                    }
                }
            }

            validatePaymentDetails(baseDataValidator, element);
            validateNote(baseDataValidator, element);
            validateExternalId(baseDataValidator, element);
        });
    }

    @Override
    public void validateContractTermination(final JsonCommand command, final Long loanId) {
        validateEarlyTermination(command, loanId, CONTRACT_TERMINATION);
    }

    @Override
    public void validateContractTerminationUndo(final JsonCommand command, final Long loanId) {
        validateEarlyTerminationUndo(command, loanId, CONTRACT_TERMINATION);
    }

    @Override
    public void validateLoanWithdrawal(final JsonCommand command, final Long loanId) {
        validateEarlyTermination(command, loanId, LOAN_WITHDRAWAL);
    }

    @Override
    public void validateLoanWithdrawalUndo(final JsonCommand command, final Long loanId) {
        validateEarlyTerminationUndo(command, loanId, LOAN_WITHDRAWAL);
    }

    private void validateEarlyTermination(final JsonCommand command, final Long loanId, final EarlyTerminationRules rules) {
        final String json = command.json();
        final JsonElement element = StringUtils.isNotBlank(json) ? this.fromApiJsonHelper.parse(json) : null;
        if (element != null) {
            final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
            this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, getEarlyTerminationParameters());
        }

        final LocalDate transactionDate = command.localDateValueOfParameterNamed(TRANSACTION_DATE);
        final boolean transactionDateSent = element != null && this.fromApiJsonHelper.parameterExists(TRANSACTION_DATE, element);
        if (transactionDate == null && !transactionDateSent) {
            return;
        }

        Validator.validateOrThrow(rules.resource(), baseDataValidator -> {
            if (transactionDate == null) {
                // A sent but unparseable date reads as null too, and must not take the business date default
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode("invalid.date.format",
                        rules.label() + " transaction date could not be read as a date");
            } else if (DateUtils.isBeforeBusinessDate(transactionDate)) {
                if (rules.backdatingAllowed()) {
                    validateBackdatedEarlyTermination(baseDataValidator, transactionDate,
                            this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true), rules);
                } else {
                    baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).failWithCode(
                            "cannot.be.before.business.date", rules.label() + " transaction date cannot be before the business date");
                }
            } else if (DateUtils.isDateInTheFuture(transactionDate)) {
                // Deliberately future dated only: terminating on the business date after maturity stays allowed
                final Loan loan = this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId);
                final LocalDate maturityDate = loan.getMaturityDate();
                if (maturityDate != null && !transactionDate.isBefore(maturityDate)) {
                    baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).failWithCode(
                            "must.be.before.maturity.date", rules.label() + " transaction date must be before the maturity date");
                }
            }
        });
    }

    /**
     * A backdated early termination may not move behind anything already recorded on the loan: its last transaction and
     * the charges submitted on it.
     */
    private void validateBackdatedEarlyTermination(final DataValidatorBuilder baseDataValidator, final LocalDate transactionDate,
            final Loan loan, final EarlyTerminationRules rules) {
        if (DateUtils.isBefore(transactionDate, LoanTransactionDateCalculator
                .calculateLastUserTransactionDateExcludingAmortization(loan.getDisbursementDate(), loan.getLoanTransactions()))) {
            baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).failWithCode(
                    "cannot.be.before.last.transaction.date",
                    rules.label() + " transaction date cannot be before the last transaction date");
            return;
        }
        final boolean beforeChargeSubmission = loan.getActiveCharges().stream().map(LoanCharge::getSubmittedOnDate)
                .anyMatch(submittedOnDate -> DateUtils.isBefore(transactionDate, submittedOnDate));
        if (beforeChargeSubmission) {
            baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).failWithCode(
                    "cannot.be.before.charge.submitted.on.date",
                    rules.label() + " transaction date cannot be before the submitted on date of a charge");
        }
    }

    private void validateEarlyTerminationUndo(final JsonCommand command, final Long loanId, final EarlyTerminationRules rules) {
        final String json = command.json();
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, getEarlyTerminationUndoParameters());

        Validator.validateOrThrow(rules.resource() + ".undo", baseDataValidator -> {
            final Loan loan = this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true);
            validateLoanClientIsActive(loan);
            validateLoanGroupIsActive(loan);

            if (!loan.isOpen()) {
                throw new GeneralPlatformDomainRuleException("error.msg.loan.is.not.active",
                        "Loan: " + loanId + " Undo " + rules.title() + " is not allowed. Loan Account is not Active", loanId);
            }
            if (!rules.appliedOn().test(loan)) {
                throw new GeneralPlatformDomainRuleException(rules.notAppliedCode(), "Loan: " + loanId + " " + rules.notAppliedMessage(),
                        loanId);
            }
            final LoanTransaction transaction = rules.transactionFinder().apply(loan);
            if (transaction == null) {
                throw new GeneralPlatformDomainRuleException(rules.transactionNotFoundCode(),
                        "Loan: " + loanId + " " + rules.lowerCaseLabel() + " transaction was not found", loanId);
            }
            if (!transaction.equals(loan.getLastUserTransaction())) {
                throw new GeneralPlatformDomainRuleException(rules.notLastUserTransactionCode(), "Loan: " + loanId + " "
                        + rules.lowerCaseLabel() + " cannot be undone. User transaction was found after " + rules.lowerCaseLabel() + "!",
                        loanId);
            }

            validateNote(baseDataValidator, element);
            validateReversalExternalId(baseDataValidator, element);
        });
    }

    private static final List<String> BUY_DOWN_FEE_TRANSACTION_SUPPORTED_PARAMETERS = List.of(TRANSACTION_DATE, DATE_FORMAT, LOCALE,
            TRANSACTION_AMOUNT, PAYMENT_TYPE_ID, NOTE, EXTERNAL_ID, LoanTransactionApiConstants.TRANSACTION_CLASSIFICATIONID_PARAMNAME);

    @Override
    public void validateBuyDownFee(JsonCommand command, Long loanId) {
        final String json = command.json();
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, BUY_DOWN_FEE_TRANSACTION_SUPPORTED_PARAMETERS);

        final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
        final DataValidatorBuilder baseDataValidator = new DataValidatorBuilder(dataValidationErrors)
                .resource("loan.transaction.buyDownFee");

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final Loan loan = this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true);

        if (!loan.getLoanProductRelatedDetail().isEnableBuyDownFee()) {
            baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("buy.down.fee.not.enabled",
                    "Buy down fee is not enabled for this loan product");
        }

        // Basic validation
        validateBuyDownFeeEligibility(loan);

        final LocalDate transactionDate = this.fromApiJsonHelper.extractLocalDateNamed(TRANSACTION_DATE, element);
        baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).notNull();

        // Validate transaction date is on or after first disbursement
        if (transactionDate != null) {
            final LocalDate firstDisbursementDate = loan.getDisbursementDate();
            if (firstDisbursementDate != null && transactionDate.isBefore(firstDisbursementDate)) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode("cannot.be.before.first.disbursement.date");
            }
        }

        final BigDecimal transactionAmount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(TRANSACTION_AMOUNT, element);
        baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).value(transactionAmount).notNull().positiveAmount();

        final Long transactionClassificationId = fromApiJsonHelper
                .extractLongNamed(LoanTransactionApiConstants.TRANSACTION_CLASSIFICATIONID_PARAMNAME, element);
        loanTransactionValidator.validateClassificationCodeValue(LoanTransactionApiConstants.BUY_DOWN_FEE_CLASSIFICATION_CODE,
                transactionClassificationId, baseDataValidator);

        throwExceptionIfValidationWarningsExist(dataValidationErrors);
    }

    public void validateBuyDownFeeEligibility(Loan loan) {
        if (!loan.getStatus().isActive()) {
            throw new LoanTransactionProcessingException("Buy Down fees can only be added to active loans");
        }
    }

    @Override
    public void validateBuyDownFeeAdjustment(JsonCommand command, Long loanId, Long buyDownFeeTransactionId) {
        final String json = command.json();
        if (StringUtils.isBlank(json)) {
            throw new InvalidJsonException();
        }

        final JsonElement element = this.fromApiJsonHelper.parse(json);
        final Type typeOfMap = new TypeToken<Map<String, Object>>() {}.getType();
        this.fromApiJsonHelper.checkForUnsupportedParameters(typeOfMap, json, getBuyDownFeeAdjustmentParameters());

        Validator.validateOrThrow("loan.buyDownFeeAdjustment", baseDataValidator -> {
            final Loan loan = this.loanRepositoryWrapper.findOneWithNotFoundDetection(loanId, true);
            validateLoanClientIsActive(loan);
            validateLoanGroupIsActive(loan);

            // Validate loan is progressive
            if (!loan.isProgressiveSchedule()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(NOT_PROGRESSIVE_LOAN);
            }

            // Validate buy down fee is enabled
            if (!loan.getLoanProductRelatedDetail().isEnableBuyDownFee()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode("buy.down.fee.not.enabled");
            }

            // Validate loan is active, or closed or overpaid
            final LoanStatus loanStatus = loan.getStatus();
            if (!loanStatus.isActive() && !loanStatus.isClosed() && !loanStatus.isOverpaid()) {
                baseDataValidator.reset().failWithCodeNoParameterAddedToErrorCode(NOT_VALID_LOAN_STATUS);
            }

            final LocalDate transactionDate = this.fromApiJsonHelper.extractLocalDateNamed(TRANSACTION_DATE, element);
            baseDataValidator.reset().parameter(TRANSACTION_DATE).value(transactionDate).notNull();

            // Validate transaction date is not before disbursement date
            if (transactionDate != null && loan.getDisbursementDate() != null && transactionDate.isBefore(loan.getDisbursementDate())) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode(BEFORE_DISBURSEMENT_DATE, MSG_BEFORE_DISBURSEMENT_DATE);
            }

            // Validate transaction date is not in the future
            if (transactionDate != null && transactionDate.isAfter(DateUtils.getBusinessLocalDate())) {
                baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode(CANNOT_BE_IN_THE_FUTURE, MSG_CANNOT_BE_IN_THE_FUTURE);
            }

            final BigDecimal transactionAmount = this.fromApiJsonHelper.extractBigDecimalWithLocaleNamed(TRANSACTION_AMOUNT, element);
            baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).value(transactionAmount).notNull().positiveAmount();

            Optional<LoanTransaction> buyDownFeeTransactionOpt = loanTransactionRepository.findById(buyDownFeeTransactionId);
            if (buyDownFeeTransactionOpt.isEmpty()) {
                baseDataValidator.reset().parameter(BUY_DOWN_FEE_TRANSACTION_ID).failWithCode("loan.transaction.not.found",
                        "Buy Down Fee transaction not found.");
            } else {
                // Validate that the transaction is actually a buy down fee transaction
                if (!buyDownFeeTransactionOpt.get().isBuyDownFee()) {
                    baseDataValidator.reset().parameter(BUY_DOWN_FEE_TRANSACTION_ID).failWithCode("not.buyDownFee.transaction",
                            "The specified transaction is not a Buy Down Fee transaction.");
                }
                // Validate not before buy down fee transaction
                if (transactionDate != null && transactionDate.isBefore(buyDownFeeTransactionOpt.get().getTransactionDate())) {
                    baseDataValidator.reset().parameter(TRANSACTION_DATE).failWithCode("before.buyDownFee.transaction.date",
                            "Transaction date cannot be before buy down fee transaction date");

                }
                if (transactionAmount != null) {
                    LoanBuyDownFeeBalance buydownFeeBalance = loanBuydownFeeBalanceRepository
                            .findByLoanIdAndLoanTransactionIdAndDeletedFalseAndClosedFalse(loanId, buyDownFeeTransactionId);
                    if (buydownFeeBalance == null) {
                        baseDataValidator.reset().parameter(BUY_DOWN_FEE_TRANSACTION_ID).failWithCode("buydown.fee.balance.not.found",
                                "Buy down fee balance not found for the specified transaction.");
                    } else if (MathUtil.isLessThan(
                            buydownFeeBalance.getAmount().subtract(MathUtil.nullToZero(buydownFeeBalance.getAmountAdjustment())),
                            transactionAmount)) {
                        baseDataValidator.reset().parameter(TRANSACTION_AMOUNT).value(transactionAmount).failWithCode(
                                "cannot.be.more.than.remaining.amount",
                                " Buy down fee adjustment amount cannot be more than remaining amount");
                    }
                }
            }

            validatePaymentDetails(baseDataValidator, element);
            validateNote(baseDataValidator, element);
            validateExternalId(baseDataValidator, element);
        });
    }

    private void throwExceptionIfValidationWarningsExist(final List<ApiParameterError> dataValidationErrors) {
        if (!dataValidationErrors.isEmpty()) {
            throw new PlatformApiDataValidationException("validation.msg.validation.errors.exist", "Validation errors exist.",
                    dataValidationErrors);
        }
    }

    // Delegates
    @Override
    public void validateDisbursement(JsonCommand command, boolean isAccountTransfer, Long loanId) {
        loanTransactionValidator.validateDisbursement(command, isAccountTransfer, loanId);
    }

    @Override
    public void validateUndoChargeOff(String json) {
        loanTransactionValidator.validateUndoChargeOff(json);
    }

    @Override
    public void validateTransaction(String json) {
        loanTransactionValidator.validateTransaction(json);
    }

    @Override
    public void validateChargebackTransaction(String json) {
        loanTransactionValidator.validateChargebackTransaction(json);
    }

    @Override
    public void validateNewRepaymentTransaction(String json) {
        loanTransactionValidator.validateNewRepaymentTransaction(json);
    }

    @Override
    public void validateTransactionWithNoAmount(String json) {
        loanTransactionValidator.validateTransactionWithNoAmount(json);
    }

    @Override
    public void validateChargeOffTransaction(String json) {
        loanTransactionValidator.validateChargeOffTransaction(json);
    }

    @Override
    public void validateUpdateOfLoanOfficer(String json) {
        loanTransactionValidator.validateUpdateOfLoanOfficer(json);
    }

    @Override
    public void validateForBulkLoanReassignment(String json) {
        loanTransactionValidator.validateForBulkLoanReassignment(json);
    }

    @Override
    public void validateMarkAsFraudLoan(String json) {
        loanTransactionValidator.validateMarkAsFraudLoan(json);
    }

    @Override
    public void validateUpdateDisbursementDateAndAmount(String json, LoanDisbursementDetails loanDisbursementDetails) {
        loanTransactionValidator.validateUpdateDisbursementDateAndAmount(json, loanDisbursementDetails);
    }

    @Override
    public void validateNewRefundTransaction(String json) {
        loanTransactionValidator.validateNewRefundTransaction(json);

    }

    @Override
    public void validateLoanForeclosure(String json) {
        loanTransactionValidator.validateLoanForeclosure(json);
    }

    @Override
    public void validateLoanClientIsActive(Loan loan) {
        loanTransactionValidator.validateLoanClientIsActive(loan);
    }

    @Override
    public void validateLoanGroupIsActive(Loan loan) {
        loanTransactionValidator.validateLoanGroupIsActive(loan);
    }

    @Override
    public void validateLoanNotClosedOrOverpaidForTransactions(Loan loan) {
        loanTransactionValidator.validateLoanNotClosedOrOverpaidForTransactions(loan);
    }

    @Override
    public void validateLoanNotClosedOrOverpaidForTransactions(Loan loan, LoanTransactionType loanTransactionType) {
        loanTransactionValidator.validateLoanNotClosedOrOverpaidForTransactions(loan, loanTransactionType);
    }

    @Override
    public void validateActivityNotBeforeLastTransactionDate(Loan loan, LocalDate activityDate, LoanEvent event) {
        loanTransactionValidator.validateActivityNotBeforeLastTransactionDate(loan, activityDate, event);
    }

    @Override
    public void validateRepaymentDateIsOnNonWorkingDay(LocalDate repaymentDate, WorkingDays workingDays,
            boolean allowTransactionsOnNonWorkingDay) {
        loanTransactionValidator.validateRepaymentDateIsOnNonWorkingDay(repaymentDate, workingDays, allowTransactionsOnNonWorkingDay);
    }

    @Override
    public void validateRepaymentDateIsOnHoliday(LocalDate repaymentDate, boolean allowTransactionsOnHoliday, List<Holiday> holidays) {
        loanTransactionValidator.validateRepaymentDateIsOnHoliday(repaymentDate, allowTransactionsOnHoliday, holidays);
    }

    @Override
    public void validateLoanTransactionInterestPaymentWaiver(JsonCommand command) {
        loanTransactionValidator.validateLoanTransactionInterestPaymentWaiver(command);
    }

    @Override
    public void validateLoanTransactionInterestPaymentWaiverAfterRecalculation(Loan loan) {
        loanTransactionValidator.validateLoanTransactionInterestPaymentWaiverAfterRecalculation(loan);
    }

    @Override
    public void validateRefund(String json) {
        loanTransactionValidator.validateRefund(json);
    }

    @Override
    public void validateRefund(Loan loan, LoanTransactionType loanTransactionType, LocalDate transactionDate,
            ScheduleGeneratorDTO scheduleGeneratorDTO) {
        loanTransactionValidator.validateRefund(loan, loanTransactionType, transactionDate, scheduleGeneratorDTO);
    }

    @Override
    public void validateRefundDateIsAfterLastRepayment(Loan loan, LocalDate refundTransactionDate) {
        loanTransactionValidator.validateRefundDateIsAfterLastRepayment(loan, refundTransactionDate);
    }

    @Override
    public void validateActivityNotBeforeClientOrGroupTransferDate(Loan loan, LoanEvent event, LocalDate activityDate) {
        loanTransactionValidator.validateActivityNotBeforeClientOrGroupTransferDate(loan, event, activityDate);
    }

    @Override
    public void validatePaymentDetails(DataValidatorBuilder baseDataValidator, JsonElement element) {
        loanTransactionValidator.validatePaymentDetails(baseDataValidator, element);
    }

    @Override
    public void validateIfTransactionIsChargeback(LoanTransaction chargebackTransaction) {
        loanTransactionValidator.validateIfTransactionIsChargeback(chargebackTransaction);
    }

    @Override
    public void validateLoanRescheduleDate(Loan loan) {
        loanTransactionValidator.validateLoanRescheduleDate(loan);
    }

    @Override
    public void validateNote(DataValidatorBuilder baseDataValidator, JsonElement element) {
        loanTransactionValidator.validateNote(baseDataValidator, element);
    }

    @Override
    public void validateExternalId(DataValidatorBuilder baseDataValidator, JsonElement element) {
        loanTransactionValidator.validateExternalId(baseDataValidator, element);
    }

    @Override
    public void validateReversalExternalId(final DataValidatorBuilder baseDataValidator, final JsonElement element) {
        loanTransactionValidator.validateReversalExternalId(baseDataValidator, element);
    }

    @Override
    public void validateManualRefundTransaction(final String json) {
        loanTransactionValidator.validateManualRefundTransaction(json);
    }

    @Override
    public void validateClassificationCodeValue(final String codeName, final Long transactionClassificationId,
            DataValidatorBuilder baseDataValidator) {
        loanTransactionValidator.validateClassificationCodeValue(codeName, transactionClassificationId, baseDataValidator);
    }

    private Set<String> getCapitalizedIncomeParameters() {
        return new HashSet<>(Arrays.asList(TRANSACTION_DATE, DATE_FORMAT, LOCALE, TRANSACTION_AMOUNT, PAYMENT_TYPE_ID, NOTE, EXTERNAL_ID,
                LoanTransactionApiConstants.TRANSACTION_CLASSIFICATIONID_PARAMNAME));
    }

    private Set<String> getCapitalizedIncomeAdjustmentParameters() {
        return new HashSet<>(Arrays.asList(TRANSACTION_DATE, DATE_FORMAT, LOCALE, TRANSACTION_AMOUNT, PAYMENT_TYPE_ID, NOTE, EXTERNAL_ID));
    }

    private Set<String> getEarlyTerminationParameters() {
        return new HashSet<>(Arrays.asList(TRANSACTION_DATE, DATE_FORMAT, LOCALE, NOTE, EXTERNAL_ID));
    }

    private Set<String> getEarlyTerminationUndoParameters() {
        return new HashSet<>(Arrays.asList(NOTE, "reversalExternalId"));
    }

    private Set<String> getBuyDownFeeAdjustmentParameters() {
        return new HashSet<>(Arrays.asList(TRANSACTION_DATE, DATE_FORMAT, LOCALE, TRANSACTION_AMOUNT, PAYMENT_TYPE_ID, NOTE, EXTERNAL_ID));
    }

    private record EarlyTerminationRules(String resource, String title, Predicate<Loan> appliedOn,
            Function<Loan, LoanTransaction> transactionFinder, String notAppliedCode, String notAppliedMessage,
            String transactionNotFoundCode, String notLastUserTransactionCode, boolean backdatingAllowed) {

        String label() {
            return StringUtils.capitalize(lowerCaseLabel());
        }

        String lowerCaseLabel() {
            return title.toLowerCase(Locale.ROOT);
        }
    }
}
