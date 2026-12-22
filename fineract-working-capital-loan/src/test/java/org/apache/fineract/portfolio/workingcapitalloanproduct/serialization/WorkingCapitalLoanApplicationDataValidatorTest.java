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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationProperty;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.loanaccount.domain.ExpectedDisbursementDateValidator;
import org.apache.fineract.portfolio.workingcapitalloan.WorkingCapitalLoanConstants;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.serialization.WorkingCapitalLoanApplicationDataValidator;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.validator.WorkingCapitalNearBreachParseAndValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductConfigurableAttributes;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductMinMaxConstraints;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetail;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAmountCalculationStrategy;
import org.apache.fineract.portfolio.workingcapitalloanproduct.repository.WorkingCapitalLoanProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanApplicationDataValidatorTest {

    private static final Long CLIENT_ID = 1L;
    private static final Long PRODUCT_ID = 1L;

    @Mock
    private WorkingCapitalLoanProductRepository productRepository;
    @Mock
    private ClientRepository clientRepository;
    @Mock
    private WorkingCapitalLoanRepository workingCapitalLoanRepository;
    @Mock
    private ExpectedDisbursementDateValidator expectedDisbursementDateValidator;
    @Mock
    private WorkingCapitalPaymentAllocationDataValidator paymentAllocationDataValidator;
    @Mock
    private WorkingCapitalNearBreachParseAndValidator workingCapitalNearBreachValidator;

    private WorkingCapitalLoanApplicationDataValidator validator;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil
                .setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.now(ZoneId.systemDefault()))));

        final FromJsonHelper fromApiJsonHelper = new FromJsonHelper();
        validator = new WorkingCapitalLoanApplicationDataValidator(fromApiJsonHelper, paymentAllocationDataValidator,
                new WorkingCapitalCreditAllocationDataValidator(fromApiJsonHelper), productRepository, clientRepository,
                workingCapitalLoanRepository, expectedDisbursementDateValidator, workingCapitalNearBreachValidator);

        final Client client = createMockClient();
        final Office office = org.mockito.Mockito.mock(Office.class);
        when(office.getId()).thenReturn(1L);
        lenient().when(client.getOffice()).thenReturn(office);
        lenient().when(client.isNotActive()).thenReturn(false);
        lenient().when(clientRepository.findById(CLIENT_ID)).thenReturn(Optional.of(client));

        final WorkingCapitalLoanProduct product = createMockProduct();
        lenient().when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));

        final GlobalConfigurationProperty officeSpecificProp = new GlobalConfigurationProperty();
        officeSpecificProp.setEnabled(false);

        lenient().when(workingCapitalLoanRepository.existsByAccountNumber(any())).thenReturn(false);
        lenient().when(workingCapitalLoanRepository.existsByExternalId(any())).thenReturn(false);
        lenient().doNothing().when(expectedDisbursementDateValidator).validate(any(), anyLong());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void testValidateForCreate_WithValidData_ShouldNotThrowException() {
        final JsonCommand command = jsonCommand(createValidJson());
        assertDoesNotThrow(() -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithEmptyJson_ShouldThrowException() {
        final JsonCommand command = jsonCommand("");
        assertThrows(InvalidJsonException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithNullJson_ShouldThrowException() {
        final JsonCommand command = jsonCommand(null);
        assertThrows(InvalidJsonException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithMissingClientId_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithoutField(WorkingCapitalLoanConstants.clientIdParameterName));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithMissingProductId_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithoutField(WorkingCapitalLoanConstants.productIdParameterName));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithMissingPrincipal_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithoutField(WorkingCapitalLoanConstants.principalAmountParamName));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithMissingPeriodPaymentRate_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithoutField(WorkingCapitalLoanProductConstants.periodPaymentRateParamName));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithMissingtotalPaymentVolume_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithoutField(WorkingCapitalLoanConstants.totalPaymentVolumeParamName));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithMissingExpectedDisbursementDate_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithoutField(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithNegativePrincipal_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithField(WorkingCapitalLoanConstants.principalAmountParamName, -100));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithZeroPrincipal_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithField(WorkingCapitalLoanConstants.principalAmountParamName, 0));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithNegativePeriodPaymentRate_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithField(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, -1.0));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithNegativeDiscount_ShouldThrowException() {
        final JsonCommand command = jsonCommand(createJsonWithField(WorkingCapitalLoanProductConstants.discountParamName, -0.1));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithUnsupportedParameter_ShouldThrowException() {
        final JsonObject json = createBaseJsonObject();
        json.addProperty("unsupportedField", "value");
        final JsonCommand command = jsonCommand(json.toString());
        assertThrows(UnsupportedParameterException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithSubmittedOnNoteExceedingLength_ShouldThrowException() {
        final JsonCommand command = jsonCommand(
                createJsonWithField(WorkingCapitalLoanConstants.submittedOnNoteParameterName, "x".repeat(501)));
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForCreate(command));
    }

    @Test
    void testValidateForCreate_WithDiscountAboveThePrincipal_ShouldThrowException() {
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.discountParamName, 6000);
        final JsonCommand command = jsonCommand(json.toString());

        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForCreate(command));

        assertTrue(exception.getErrors().stream()
                .anyMatch(error -> error.getUserMessageGlobalisationCode().contains("amount.cannot.exceed.principal")));
    }

    /** The modification is validated on the assembled loan, so it sees whichever side of the pair the request moved. */
    @Test
    void testValidateForModify_WithDiscountAboveThePrincipal_ShouldThrowException() {
        final WorkingCapitalLoan loan = submittedLoanWithStrategy(WorkingCapitalPaymentAmountCalculationStrategy.TPV);
        lenient().when(loan.getLoanProductRelatedDetails().getDiscountProposed()).thenReturn(new BigDecimal("150"));
        lenient().when(loan.getProposedPrincipal()).thenReturn(new BigDecimal("100"));

        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateForModify(loan));

        assertTrue(exception.getErrors().stream()
                .anyMatch(error -> error.getUserMessageGlobalisationCode().contains("amount.cannot.exceed.principal")));
    }

    @Test
    void testValidateForUpdate_WithEmptyJson_ShouldThrowException() {
        final JsonCommand command = jsonCommand("");
        assertThrows(InvalidJsonException.class, () -> validator.validateForUpdate(command));
    }

    @Test
    void testValidateForUpdate_WithNoParameters_ShouldThrowException() {
        final JsonObject json = new JsonObject();
        json.addProperty(WorkingCapitalLoanConstants.localeParameterName, "en");
        json.addProperty(WorkingCapitalLoanConstants.dateFormatParameterName, "yyyy-MM-dd");
        final JsonCommand command = jsonCommand(json.toString());
        assertThrows(PlatformApiDataValidationException.class, () -> validator.validateForUpdate(command));
    }

    @Test
    void testHandleDataIntegrityIssues_WithDuplicateAccountNo_ShouldThrowPlatformDataIntegrityException() {
        final JsonCommand command = jsonCommand(createJsonWithField(WorkingCapitalLoanConstants.accountNoParameterName, "ACC-001"));
        final Throwable cause = new RuntimeException("wc_loan_account_no_UNIQUE");
        assertThrows(org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException.class,
                () -> validator.handleDataIntegrityIssues(command, cause, new RuntimeException()));
    }

    @Test
    void testHandleDataIntegrityIssues_WithDuplicateExternalId_ShouldThrowPlatformDataIntegrityException() {
        final JsonCommand command = jsonCommand(createJsonWithField(WorkingCapitalLoanConstants.externalIdParameterName, "ext-1"));
        final Throwable cause = new RuntimeException("wc_loan_externalid_UNIQUE");
        assertThrows(org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException.class,
                () -> validator.handleDataIntegrityIssues(command, cause, new RuntimeException()));
    }

    @Test
    void paymentAmountLoan_WithAValidPaymentAmount_ShouldNotThrow() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, null, null, null);
        final JsonObject json = paymentAmountJsonObject(BigDecimal.valueOf(47.22));
        assertDoesNotThrow(() -> validator.validateForCreate(jsonCommand(json.toString())));
    }

    @Test
    void paymentAmountLoan_WithNegativePaymentAmount_ShouldReportNotGreaterThanZero() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, null, null, null);
        assertCreateCodes(paymentAmountJsonObject(BigDecimal.valueOf(-47.22)), WCL + "paymentAmount.not.greater.than.zero");
    }

    @Test
    void paymentAmountLoan_WithNoPaymentAmountAnywhere_ShouldReportItMandatory() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, null, null, null);
        assertCreateCodes(paymentAmountJsonObject(null), WCL + "paymentAmount.cannot.be.blank");
    }

    @Test
    void paymentAmountLoan_WithZeroDiscount_ShouldRejectIt() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, BigDecimal.valueOf(47.22), null, null);
        final JsonObject json = paymentAmountJsonObject(null);
        json.addProperty(WorkingCapitalLoanProductConstants.discountParamName, 0);
        assertCreateCodes(json, WCL + "discount.must.be.greater.than.zero.for.payment.amount.strategy");
    }

    @Test
    void tpvLoanUpdate_WithZeroPaymentAmount_ShouldReportTheValueAndTheStrategyRejection() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.TPV, null, null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 0);
        assertUpdateCodes(json, WCL + "paymentAmount.not.greater.than.zero", WCL + "paymentAmount.not.allowed.for.tpv.strategy");
    }

    @Test
    void annualEirLoanUpdate_WithZeroPaymentAmount_ShouldReportTheValueAndTheStrategyRejection() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.ANNUAL_EIR, null, null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 0);
        assertUpdateCodes(json, WCL + "paymentAmount.not.greater.than.zero", WCL + "paymentAmount.not.allowed.for.annual.eir.strategy");
    }

    /** An annual EIR above the calculable cap can never produce a schedule, so the loan refuses it as entered. */
    @Test
    void annualEirLoan_WithAnnualEirAboveTheEirCap_ShouldReportGreaterThanMax() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.ANNUAL_EIR, null, null, null);
        final JsonObject json = paymentAmountJsonObject(null);
        json.addProperty(WorkingCapitalLoanConstants.annualEirParamName,
                ProjectedAmortizationScheduleModel.MAX_CALCULABLE_ANNUAL_EIR.add(BigDecimal.ONE));
        assertCreateCodes(json, WCL + "annualEir.is.greater.than.max");
    }

    @Test
    void annualEirLoanUpdate_WithAnnualEirAboveTheEirCap_ShouldReportGreaterThanMax() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.ANNUAL_EIR, null, null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanConstants.annualEirParamName,
                ProjectedAmortizationScheduleModel.MAX_CALCULABLE_ANNUAL_EIR.add(BigDecimal.ONE));
        assertUpdateCodes(json, WCL + "annualEir.is.greater.than.max");
    }

    @Test
    void tpvLoanUpdate_WithValidPaymentAmount_ShouldReportOnlyTheStrategyRejection() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.TPV, null, null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 47.22);
        assertUpdateCodes(json, WCL + "paymentAmount.not.allowed.for.tpv.strategy");
    }

    /** The engine runs a loan on the strategy it copied at creation, so modify must judge it by that one too. */
    @Test
    void tpvLoanOnAProductSwitchedToPaymentAmount_UpdatingPaymentAmount_ShouldReportTheLoansStrategyRejection() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, BigDecimal.valueOf(47.22), null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 47.22);
        final WorkingCapitalLoan loan = submittedLoanWithStrategy(WorkingCapitalPaymentAmountCalculationStrategy.TPV);
        assertCodes(() -> validator.validateForUpdate(jsonCommand(json.toString()), loan), json,
                WCL + "paymentAmount.not.allowed.for.tpv.strategy");
    }

    @Test
    void paymentAmountLoanOnAProductSwitchedToTpv_UpdatingPaymentAmount_ShouldNotThrow() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.TPV, null, null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 47.22);
        final WorkingCapitalLoan loan = submittedLoanWithStrategy(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT);
        assertDoesNotThrow(() -> validator.validateForUpdate(jsonCommand(json.toString()), loan));
    }

    @Test
    void paymentAmountLoanUpdate_WithZeroPaymentAmount_ShouldReportNotGreaterThanZero() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, BigDecimal.valueOf(47.22), null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 0);
        assertUpdateCodes(json, WCL + "paymentAmount.not.greater.than.zero");
    }

    @Test
    void paymentAmountLoanUpdate_WithScaleFinerThanCurrency_ShouldReportScaleError() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, BigDecimal.valueOf(47.22), null, null);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 47.225);
        assertUpdateCodes(json, WCL + "paymentAmount.scale.is.greater.than.2");
    }

    @Test
    void paymentAmountLoanUpdate_WithPaymentAmountOutsideTheProductRange_ShouldReportTheBreachedBound() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, BigDecimal.valueOf(47.22), BigDecimal.valueOf(40),
                BigDecimal.valueOf(60));
        final JsonObject below = updateJsonObject();
        below.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 39.99);
        assertUpdateCodes(below, WCL + "paymentAmount.must.be.greater.than.or.equal.to.min");

        final JsonObject above = updateJsonObject();
        above.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, 60.01);
        assertUpdateCodes(above, WCL + "paymentAmount.must.be.less.than.or.equal.to.max");
    }

    @Test
    void paymentAmountLoan_WithAPaymentTooSmallToAmortize_ShouldReportThePaymentAmountNotTheEir() {
        stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.PAYMENT_AMOUNT, BigDecimal.valueOf(47.22), null, null);
        assertCreateCodes(paymentAmountJsonObject(new BigDecimal("0.01")),
                WCL + "paymentAmount.unable.to.build.schedule.from.payment.amount");
    }

    @Test
    void graceDaysAndStartTypes_WhenOverridesAreForbidden_ShouldRejectEachOne() {
        stubOverrides(false, false);
        assertCreateCodes(withGraceDaysAndStartTypes(createBaseJsonObject()), //
                WCL + "delinquencyGraceDays.override.not.allowed.by.product", //
                WCL + "delinquencyStartType.override.not.allowed.by.product", //
                WCL + "breachGraceDays.override.not.allowed.by.product", //
                WCL + "breachStartType.override.not.allowed.by.product");
    }

    @Test
    void graceDaysAndStartTypes_WhenOverridesAreAllowed_ShouldPass() {
        stubOverrides(true, true);
        assertDoesNotThrow(() -> validator.validateForCreate(jsonCommand(withGraceDaysAndStartTypes(createBaseJsonObject()).toString())));
    }

    /** Ids are longs: one beyond the int range used to fail Integer.parseInt and surface as HTTP 500. */
    @Test
    void delinquencyBucketOverride_WithAnIdBeyondTheIntRange_ShouldPassValidation() {
        stubOverrides(true, false);
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, Long.MAX_VALUE);
        assertDoesNotThrow(() -> validator.validateForCreate(jsonCommand(json.toString())));
    }

    @Test
    void delinquencyBucketOverride_WithZero_ShouldReportNotGreaterThanZero() {
        stubOverrides(true, false);
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName, 0);
        assertCreateCodes(json, WCL + WorkingCapitalLoanProductConstants.delinquencyBucketIdParamName + ".not.greater.than.zero");
    }

    @Test
    void fundId_WithAnIdBeyondTheIntRange_ShouldPassValidation() {
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanConstants.fundIdParameterName, Long.MAX_VALUE);
        assertDoesNotThrow(() -> validator.validateForCreate(jsonCommand(json.toString())));
    }

    /** Each switch gates only its own pair: the delinquency switch does not open the breach fields. */
    @Test
    void graceDaysAndStartTypes_WhenOnlyDelinquencyOverrideIsAllowed_ShouldRejectOnlyTheBreachOnes() {
        stubOverrides(true, false);
        assertCreateCodes(withGraceDaysAndStartTypes(createBaseJsonObject()), //
                WCL + "breachGraceDays.override.not.allowed.by.product", //
                WCL + "breachStartType.override.not.allowed.by.product");
    }

    /** Presence is what is gated, so an explicit null is rejected as well. */
    @Test
    void graceDaysAndStartTypes_WhenOverridesAreForbidden_ShouldRejectExplicitNulls() {
        stubOverrides(false, false);
        final JsonObject json = createBaseJsonObject();
        json.add(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, JsonNull.INSTANCE);
        json.add(WorkingCapitalLoanProductConstants.breachStartTypeParamName, JsonNull.INSTANCE);
        assertCreateCodes(json, //
                WCL + "delinquencyGraceDays.override.not.allowed.by.product", //
                WCL + "breachStartType.override.not.allowed.by.product");
    }

    /** A modification carrying only a gated field must still reach the override check. */
    @Test
    void graceDaysAndStartTypesUpdate_WhenOverridesAreForbidden_ShouldRejectALoneGatedField() {
        stubOverrides(false, false);
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, 3);
        assertUpdateCodes(json, WCL + "breachGraceDays.override.not.allowed.by.product");
    }

    /** A loan whose bucket and breach were cleared must not inherit the product's ones for the parent check. */
    @Test
    void graceDaysAndStartTypesUpdate_WhenLoanHasNoParentButProductHas_ShouldRejectEachOne() {
        stubOverrides(true, true);
        final WorkingCapitalLoan loan = submittedLoanWithStrategy(WorkingCapitalPaymentAmountCalculationStrategy.TPV);
        final JsonObject json = withGraceDaysAndStartTypes(updateJsonObject());
        assertCodes(() -> validator.validateForUpdate(jsonCommand(json.toString()), loan), json, //
                WCL + "delinquencyGraceDays." + WorkingCapitalLoanProductConstants.cannotEnableDelinquencyGraceDaysWithoutBucket, //
                WCL + "delinquencyStartType." + WorkingCapitalLoanProductConstants.cannotEnableDelinquencyStartTypeWithoutBucket, //
                WCL + "breachGraceDays." + WorkingCapitalLoanProductConstants.cannotEnableBreachGraceDaysWithoutBreach, //
                WCL + "breachStartType." + WorkingCapitalLoanProductConstants.cannotEnableBreachStartTypeWithoutBreach);
    }

    @Test
    void graceDaysAndStartTypesUpdate_WhenLoanHasItsOwnParents_ShouldPass() {
        stubOverrides(true, true);
        final WorkingCapitalLoan loan = submittedLoanWithStrategy(WorkingCapitalPaymentAmountCalculationStrategy.TPV);
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        final DelinquencyBucket delinquencyBucket = org.mockito.Mockito.mock(DelinquencyBucket.class);
        lenient().when(delinquencyBucket.getId()).thenReturn(11L);
        lenient().when(details.getDelinquencyBucket()).thenReturn(delinquencyBucket);
        final WorkingCapitalBreach breach = org.mockito.Mockito.mock(WorkingCapitalBreach.class);
        lenient().when(breach.getId()).thenReturn(21L);
        lenient().when(details.getBreach()).thenReturn(breach);
        final JsonObject json = withGraceDaysAndStartTypes(updateJsonObject());
        assertDoesNotThrow(() -> validator.validateForUpdate(jsonCommand(json.toString()), loan));
    }

    private void stubOverrides(final boolean delinquencyOverridable, final boolean breachOverridable) {
        final WorkingCapitalLoanProduct product = createMockProduct();
        final WorkingCapitalLoanProductConfigurableAttributes attributes = new WorkingCapitalLoanProductConfigurableAttributes();
        attributes.setDelinquencyBucketClassification(delinquencyOverridable);
        attributes.setBreach(breachOverridable);
        lenient().when(product.getConfigurableAttributes()).thenReturn(attributes);
        // Parent bucket/breach must be present so override-gate tests are not also rejected by the parent-gate.
        final DelinquencyBucket delinquencyBucket = org.mockito.Mockito.mock(DelinquencyBucket.class);
        lenient().when(delinquencyBucket.getId()).thenReturn(10L);
        lenient().when(product.getDelinquencyBucket()).thenReturn(delinquencyBucket);
        final WorkingCapitalBreach breach = org.mockito.Mockito.mock(WorkingCapitalBreach.class);
        lenient().when(breach.getId()).thenReturn(20L);
        lenient().when(product.getBreach()).thenReturn(breach);
        lenient().when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
    }

    private JsonObject withGraceDaysAndStartTypes(final JsonObject json) {
        json.addProperty(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, 5);
        json.addProperty(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, "DISBURSEMENT");
        json.addProperty(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, 3);
        json.addProperty(WorkingCapitalLoanProductConstants.breachStartTypeParamName, "LOAN_CREATION");
        return json;
    }

    /** YEARS used to be accepted on products, so a stored one must fail on the frequency, not as uncalculable. */
    @Test
    void tpvLoan_OnAProductStillStoringYears_ShouldReportTheFrequencyType() {
        final WorkingCapitalLoanProduct product = stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.TPV, null, null, null);
        final WorkingCapitalLoanProductRelatedDetail relatedDetail = product.getRelatedDetail();
        when(relatedDetail.getRepaymentFrequencyType()).thenReturn(WorkingCapitalLoanPeriodFrequencyType.YEARS);
        assertCreateCodes(createBaseJsonObject(), WCL + "repaymentFrequencyType.invalid.period.frequency.type");
    }

    @Test
    void modifiedLoan_StillStoringYears_ShouldReportTheFrequencyType() {
        final WorkingCapitalLoan loan = submittedLoanWithStrategy(WorkingCapitalPaymentAmountCalculationStrategy.TPV);
        final WorkingCapitalLoanProductRelatedDetails details = loan.getLoanProductRelatedDetails();
        when(details.getNpvDayCount()).thenReturn(360);
        when(details.getRepaymentFrequencyType()).thenReturn(WorkingCapitalLoanPeriodFrequencyType.YEARS);
        when(details.getRepaymentEvery()).thenReturn(1);
        assertCodes(() -> validator.validateForModify(loan), new JsonObject(),
                WCL + "repaymentFrequencyType.invalid.period.frequency.type");
    }

    /** Half a frequency override would be paired with the product's other half, e.g. MONTHS with a 30 meant as days. */
    @Test
    void loanOverridingOnlyRepaymentEvery_ShouldRequireTheFrequencyTypeWithIt() {
        stubFrequencyOverridableProduct();
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.repaymentEveryParamName, 2);
        assertCreateCodes(json, WCL + "repaymentFrequencyType.must.be.provided.with.repaymentEvery");
    }

    @Test
    void loanOverridingOnlyRepaymentFrequencyType_ShouldRequireRepaymentEveryWithIt() {
        stubFrequencyOverridableProduct();
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, "MONTHS");
        assertCreateCodes(json, WCL + "repaymentEvery.must.be.provided.with.repaymentFrequencyType");
    }

    @Test
    void loanUpdateOverridingOnlyRepaymentFrequencyType_ShouldRequireRepaymentEveryWithIt() {
        stubFrequencyOverridableProduct();
        final JsonObject json = updateJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, "WEEKS");
        assertUpdateCodes(json, WCL + "repaymentEvery.must.be.provided.with.repaymentFrequencyType");
    }

    @Test
    void loanOverridingTheWholeFrequency_ShouldBeAccepted() {
        stubFrequencyOverridableProduct();
        final JsonObject json = createBaseJsonObject();
        json.addProperty(WorkingCapitalLoanProductConstants.repaymentEveryParamName, 2);
        json.addProperty(WorkingCapitalLoanProductConstants.repaymentFrequencyTypeParamName, "WEEKS");
        assertDoesNotThrow(() -> validator.validateForCreate(jsonCommand(json.toString())));
    }

    private void stubFrequencyOverridableProduct() {
        final WorkingCapitalLoanProduct product = stubProduct(WorkingCapitalPaymentAmountCalculationStrategy.TPV, null, null, null);
        final WorkingCapitalLoanProductConfigurableAttributes config = org.mockito.Mockito
                .mock(WorkingCapitalLoanProductConfigurableAttributes.class);
        lenient().when(config.isPeriodPaymentFrequency()).thenReturn(true);
        lenient().when(config.isPeriodPaymentFrequencyType()).thenReturn(true);
        when(product.getConfigurableAttributes()).thenReturn(config);
    }

    private static final String WCL = "validation.msg." + WorkingCapitalLoanConstants.WCL_RESOURCE_NAME + ".";

    private WorkingCapitalLoanProduct stubProduct(final WorkingCapitalPaymentAmountCalculationStrategy strategy,
            final BigDecimal paymentAmount, final BigDecimal minPaymentAmount, final BigDecimal maxPaymentAmount) {
        final WorkingCapitalLoanProduct product = createMockProduct();
        final WorkingCapitalLoanProductRelatedDetail relatedDetail = org.mockito.Mockito.mock(WorkingCapitalLoanProductRelatedDetail.class);
        lenient().when(relatedDetail.getPaymentAmountCalculationStrategy()).thenReturn(strategy);
        lenient().when(relatedDetail.getPaymentAmount()).thenReturn(paymentAmount);
        lenient().when(relatedDetail.getNpvDayCount()).thenReturn(360);
        lenient().when(relatedDetail.getRepaymentFrequencyType()).thenReturn(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        lenient().when(relatedDetail.getRepaymentEvery()).thenReturn(1);
        lenient().when(product.getRelatedDetail()).thenReturn(relatedDetail);
        lenient().when(product.getMinMaxConstraints())
                .thenReturn(new WorkingCapitalLoanProductMinMaxConstraints(BigDecimal.valueOf(1000), BigDecimal.valueOf(10000),
                        BigDecimal.valueOf(0.5), BigDecimal.valueOf(2.0), null, null, minPaymentAmount, maxPaymentAmount));
        lenient().when(product.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        lenient().when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
        return product;
    }

    private JsonObject paymentAmountJsonObject(final BigDecimal paymentAmount) {
        final JsonObject json = createBaseJsonObject();
        json.remove(WorkingCapitalLoanProductConstants.periodPaymentRateParamName);
        json.remove(WorkingCapitalLoanConstants.totalPaymentVolumeParamName);
        json.addProperty(WorkingCapitalLoanProductConstants.discountParamName, 1000);
        if (paymentAmount != null) {
            json.addProperty(WorkingCapitalLoanProductConstants.paymentAmountParamName, paymentAmount);
        }
        return json;
    }

    private WorkingCapitalLoan submittedLoanWithStrategy(final WorkingCapitalPaymentAmountCalculationStrategy strategy) {
        final WorkingCapitalLoanProductRelatedDetails details = org.mockito.Mockito.mock(WorkingCapitalLoanProductRelatedDetails.class);
        lenient().when(details.getPaymentAmountCalculationStrategy()).thenReturn(strategy);
        final WorkingCapitalLoan loan = org.mockito.Mockito.mock(WorkingCapitalLoan.class);
        lenient().when(loan.isNotSubmittedAndPendingApproval()).thenReturn(false);
        lenient().when(loan.getDisbursementDetails()).thenReturn(List.of());
        lenient().when(loan.productId()).thenReturn(PRODUCT_ID);
        lenient().when(loan.getLoanProductRelatedDetails()).thenReturn(details);
        return loan;
    }

    private JsonObject updateJsonObject() {
        final JsonObject json = new JsonObject();
        json.addProperty(WorkingCapitalLoanConstants.localeParameterName, "en");
        json.addProperty(WorkingCapitalLoanConstants.dateFormatParameterName, "yyyy-MM-dd");
        json.addProperty(WorkingCapitalLoanConstants.productIdParameterName, PRODUCT_ID);
        return json;
    }

    private void assertCreateCodes(final JsonObject json, final String... expectedCodes) {
        assertCodes(() -> validator.validateForCreate(jsonCommand(json.toString())), json, expectedCodes);
    }

    private void assertUpdateCodes(final JsonObject json, final String... expectedCodes) {
        assertCodes(() -> validator.validateForUpdate(jsonCommand(json.toString())), json, expectedCodes);
    }

    private void assertCodes(final org.junit.jupiter.api.function.Executable action, final JsonObject json, final String... expectedCodes) {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, action);
        assertEquals(List.of(expectedCodes),
                exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList(),
                "expected exactly these validation codes for " + json);
    }

    private JsonCommand jsonCommand(final String json) {
        final FromJsonHelper fromApiJsonHelper = new FromJsonHelper();
        final String safeJson = json != null ? json : "";
        return JsonCommand.from(safeJson, fromApiJsonHelper.parse("{}".equals(safeJson) || safeJson.isEmpty() ? "{}" : safeJson),
                fromApiJsonHelper, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private JsonObject createBaseJsonObject() {
        final LocalDate expectedDate = LocalDate.now(ZoneId.systemDefault()).plusDays(7);
        final JsonObject json = new JsonObject();
        json.addProperty(WorkingCapitalLoanConstants.localeParameterName, "en");
        json.addProperty(WorkingCapitalLoanConstants.dateFormatParameterName, "yyyy-MM-dd");
        json.addProperty(WorkingCapitalLoanConstants.clientIdParameterName, CLIENT_ID);
        json.addProperty(WorkingCapitalLoanConstants.productIdParameterName, PRODUCT_ID);
        json.addProperty(WorkingCapitalLoanConstants.principalAmountParamName, 5000);
        json.addProperty(WorkingCapitalLoanProductConstants.periodPaymentRateParamName, 1.0);
        json.addProperty(WorkingCapitalLoanConstants.totalPaymentVolumeParamName, 5500);
        json.addProperty(WorkingCapitalLoanConstants.expectedDisbursementDateParameterName, expectedDate.toString());
        return json;
    }

    private String createValidJson() {
        return createBaseJsonObject().toString();
    }

    private String createJsonWithoutField(final String fieldName) {
        final JsonObject json = createBaseJsonObject();
        json.remove(fieldName);
        return json.toString();
    }

    private String createJsonWithField(final String fieldName, final Object value) {
        final JsonObject json = createBaseJsonObject();
        if (value instanceof Number) {
            json.addProperty(fieldName, (Number) value);
        } else if (value instanceof String) {
            json.addProperty(fieldName, (String) value);
        }
        return json.toString();
    }

    private Client createMockClient() {
        final Client client = org.mockito.Mockito.mock(Client.class);
        when(client.getId()).thenReturn(CLIENT_ID);
        return client;
    }

    private WorkingCapitalLoanProduct createMockProduct() {
        final WorkingCapitalLoanProduct product = org.mockito.Mockito.mock(WorkingCapitalLoanProduct.class);
        final org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductMinMaxConstraints minMax = new org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductMinMaxConstraints(
                BigDecimal.valueOf(1000), BigDecimal.valueOf(10000), BigDecimal.valueOf(0.5), BigDecimal.valueOf(2.0), null, null, null,
                null);
        when(product.getId()).thenReturn(PRODUCT_ID);
        when(product.getMinMaxConstraints()).thenReturn(minMax);
        when(product.getConfigurableAttributes()).thenReturn(null);
        when(product.getStartDate()).thenReturn(LocalDate.now(ZoneId.systemDefault()).minusDays(30));
        when(product.getCloseDate()).thenReturn(LocalDate.now(ZoneId.systemDefault()).plusYears(1));
        return product;
    }
}
