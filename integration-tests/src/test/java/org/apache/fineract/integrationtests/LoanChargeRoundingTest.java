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
package org.apache.fineract.integrationtests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.ChargeCreateResponse;
import org.apache.fineract.client.models.ChargeUpdateRequest;
import org.apache.fineract.client.models.GetLoansLoanIdLoanChargeData;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.PostLoanProductsRequest;
import org.apache.fineract.client.models.PostLoansDisbursementData;
import org.apache.fineract.client.models.PostLoansLoanIdChargesRequest;
import org.apache.fineract.client.models.PostLoansRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.modules.LoanRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

@Slf4j
public class LoanChargeRoundingTest extends FeignLoanTestBase {

    private static final String ROUNDED_TO_ZERO_CODE = "error.msg.loanCharge.cannot.be.added.as.amount.rounded.to.zero";

    private Long clientId;

    private static final String DATE = "01 January 2026";
    private static final String LATER_DATE = "01 June 2026";

    @BeforeAll
    public void createSharedClient() {
        clientId = createClient();
    }

    /** FLAT, PERCENTAGE OF AMOUNT AND PERCENTAGE OF AMOUNT + INTEREST CHARGES ON ONE APPROVED LOAN **/
    @Test
    public void shouldApplyRoundingRules_forChargesOnApprovedLoan() {
        runAt(DATE, () -> {

            Long productId = createLoanProduct(0, 1);

            Long loanId = applyAndApproveLoan(productId, 10000.0, 1);

            // Flat charge that rounds to zero
            ChargeCreateResponse flatZeroCharge = createFlatCharge(0.5);
            assertNotNull(flatZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, flatZeroCharge.getResourceId(), DATE, 0.5);

            // Percentage of amount charge that rounds to zero
            ChargeCreateResponse percentageZeroCharge = createPercentageOfAmountCharge(0.005);
            assertNotNull(percentageZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, percentageZeroCharge.getResourceId(), DATE, 0.005);

            assertNoChargesPersisted(loanId, flatZeroCharge.getResourceId(), percentageZeroCharge.getResourceId());

            BigDecimal principal = getLoanPrincipal(loanId);

            // Flat charge
            ChargeCreateResponse flatCharge = createFlatCharge(19.8);
            assertNotNull(flatCharge.getResourceId());
            addLoanCharge(loanId, flatCharge.getResourceId(), DATE, 19.8);
            assertBigDecimalEquals(applyRoundingRules(new BigDecimal("19.8"), 0, 1),
                    getLoanChargeAmount(loanId, flatCharge.getResourceId()));

            // Flat charge that rounds up
            ChargeCreateResponse flatRoundUpCharge = createFlatCharge(0.6);
            assertNotNull(flatRoundUpCharge.getResourceId());
            addLoanCharge(loanId, flatRoundUpCharge.getResourceId(), DATE, 0.6);
            BigDecimal flatRoundUpAmount = getLoanChargeAmount(loanId, flatRoundUpCharge.getResourceId());
            assertBigDecimalEquals(applyRoundingRules(new BigDecimal("0.6"), 0, 1), flatRoundUpAmount);
            assertBigDecimalEquals(BigDecimal.ONE, flatRoundUpAmount);

            // Percentage of amount charge that rounds up
            ChargeCreateResponse percentageRoundUpCharge = createPercentageOfAmountCharge(0.006);
            assertNotNull(percentageRoundUpCharge.getResourceId());
            addLoanCharge(loanId, percentageRoundUpCharge.getResourceId(), DATE, 0.006);
            BigDecimal percentageRoundUpAmount = getLoanChargeAmount(loanId, percentageRoundUpCharge.getResourceId());
            assertBigDecimalEquals(calculateExpectedPercentageCharge(principal.toPlainString(), "0.00006", 0, 1), percentageRoundUpAmount);
            assertBigDecimalEquals(BigDecimal.ONE, percentageRoundUpAmount);

            // Percentage of amount + interest charge before interest accrual
            ChargeCreateResponse amountPlusInterestCharge = createPercentageOfAmountPlusInterestCharge(2.536);
            assertNotNull(amountPlusInterestCharge.getResourceId());
            addLoanCharge(loanId, amountPlusInterestCharge.getResourceId(), DATE, 2.536);
            assertBigDecimalEquals(calculateExpectedPercentageCharge(principal.toPlainString(), "0.02536", 0, 1),
                    getLoanChargeAmount(loanId, amountPlusInterestCharge.getResourceId()));
        });
    }

    /** PERCENTAGE OF AMOUNT CHARGE **/
    @Test
    public void shouldApplyRoundingRules_forPercentageOfAmountCharge() {
        runAt(DATE, () -> {

            Long productId = createLoanProduct(0, 3);

            Long loanId = applyAndApproveLoan(productId, 10000.0, 1);

            ChargeCreateResponse chargeResponse = createPercentageOfAmountCharge(2.5067);

            assertNotNull(chargeResponse.getResourceId());
            addLoanCharge(loanId, chargeResponse.getResourceId(), DATE, 2.5067);

            BigDecimal actualChargeAmount = getLoanChargeAmount(loanId, chargeResponse.getResourceId());

            BigDecimal principal = getLoanPrincipal(loanId);

            BigDecimal expectedChargeAmount = calculateExpectedPercentageCharge(principal.toPlainString(), "0.025067", 0, 3);

            assertBigDecimalEquals(expectedChargeAmount, actualChargeAmount);

        });
    }

    /** PERCENTAGE OF AMOUNT + INTEREST AND PERCENTAGE OF INTEREST AFTER INTEREST ACCRUAL VIA COB **/
    @Test
    public void shouldApplyRoundingRules_forInterestBasedCharges_afterInterestAccrualViaCOB() {
        AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt(DATE, () -> {
            loanIdRef.set(createAndDisburseProgressiveLoan(10000.0, 0, 1));
        });

        runAt(LATER_DATE, () -> {

            Long loanId = loanIdRef.get();

            BigDecimal totalInterest = executeCobAndGetTotalInterest(loanId);

            // Percentage of amount + interest charge
            ChargeCreateResponse amountPlusInterestCharge = createPercentageOfAmountPlusInterestCharge(2.536);
            assertNotNull(amountPlusInterestCharge.getResourceId());
            addLoanCharge(loanId, amountPlusInterestCharge.getResourceId(), LATER_DATE, 2.536);
            BigDecimal base = new BigDecimal("10000").add(totalInterest);
            assertBigDecimalEquals(calculateExpectedPercentageCharge(base.toPlainString(), "0.02536", 0, 1),
                    getLoanChargeAmount(loanId, amountPlusInterestCharge.getResourceId()));

            // Percentage of interest charge
            totalInterest = getTotalInterest(loanId);
            ChargeCreateResponse interestCharge = createPercentageOfInterestCharge(2.536);
            assertNotNull(interestCharge.getResourceId());
            addLoanCharge(loanId, interestCharge.getResourceId(), LATER_DATE, 2.536);
            assertBigDecimalEquals(calculateExpectedPercentageCharge(totalInterest.toPlainString(), "0.02536", 0, 1),
                    getLoanChargeAmount(loanId, interestCharge.getResourceId()));
        });
    }

    @Test
    public void shouldRoundInterestBasedCharges_onSmallLoan_afterInterestAccrualViaCOB() {
        AtomicReference<Long> loanIdRef = new AtomicReference<>();

        runAt(DATE, () -> {
            loanIdRef.set(createAndDisburseProgressiveLoan(100.0, 0, 1));
        });

        runAt(LATER_DATE, () -> {

            Long loanId = loanIdRef.get();

            BigDecimal totalInterest = executeCobAndGetTotalInterest(loanId);

            // Percentage of amount + interest charge that rounds to zero
            ChargeCreateResponse amountPlusInterestZeroCharge = createPercentageOfAmountPlusInterestCharge(0.38);
            assertNotNull(amountPlusInterestZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, amountPlusInterestZeroCharge.getResourceId(), DATE, 0.38);

            // Percentage of interest charge that rounds to zero
            ChargeCreateResponse interestZeroCharge = createPercentageOfInterestCharge(1.68);
            assertNotNull(interestZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, interestZeroCharge.getResourceId(), DATE, 1.68);

            assertNoChargesPersisted(loanId, amountPlusInterestZeroCharge.getResourceId(), interestZeroCharge.getResourceId());

            // Percentage of amount + interest charge that rounds up
            ChargeCreateResponse amountPlusInterestCharge = createPercentageOfAmountPlusInterestCharge(0.56);
            assertNotNull(amountPlusInterestCharge.getResourceId());
            addLoanCharge(loanId, amountPlusInterestCharge.getResourceId(), LATER_DATE, 0.56);
            BigDecimal amountPlusInterestAmount = getLoanChargeAmount(loanId, amountPlusInterestCharge.getResourceId());
            BigDecimal base = new BigDecimal("100").add(totalInterest);
            assertBigDecimalEquals(calculateExpectedPercentageCharge(base.toPlainString(), "0.0056", 0, 1), amountPlusInterestAmount);
            assertBigDecimalEquals(BigDecimal.ONE, amountPlusInterestAmount);

            // Percentage of interest charge that rounds up
            totalInterest = getTotalInterest(loanId);
            ChargeCreateResponse interestCharge = createPercentageOfInterestCharge(2.068);
            assertNotNull(interestCharge.getResourceId());
            addLoanCharge(loanId, interestCharge.getResourceId(), LATER_DATE, 2.068);
            BigDecimal interestAmount = getLoanChargeAmount(loanId, interestCharge.getResourceId());
            assertBigDecimalEquals(calculateExpectedPercentageCharge(totalInterest.toPlainString(), "0.02068", 0, 1), interestAmount);
            assertBigDecimalEquals(BigDecimal.ONE, interestAmount);
        });
    }

    /** PERCENTAGE OF TRANCHE DISBURSEMENT AND PERCENTAGE OF DISBURSEMENT ON ONE MULTI-TRANCHE LOAN */
    @Test
    public void shouldApplyRoundingRules_forDisbursementChargesOnMultiTrancheLoan() {
        runAt(DATE, () -> {

            Long productId = createMultiDisbursementLoanProduct(0, 1);

            List<PostLoansDisbursementData> disbursements = List.of(
                    new PostLoansDisbursementData().expectedDisbursementDate("01 January 2026").principal(new BigDecimal("615")),
                    new PostLoansDisbursementData().expectedDisbursementDate("01 February 2026").principal(new BigDecimal("385")));

            Long loanId = applyAndApproveMultiTrancheLoan(productId, disbursements);

            // Tranche charge where one tranche rounds to zero
            ChargeCreateResponse trancheOneZeroCharge = createPercentageOfTrancheDisbursementCharge(0.09);
            assertNotNull(trancheOneZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, trancheOneZeroCharge.getResourceId(), DATE, 0.09);

            // Tranche charge where all tranches round to zero
            ChargeCreateResponse trancheAllZeroCharge = createPercentageOfTrancheDisbursementCharge(0.04);
            assertNotNull(trancheAllZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, trancheAllZeroCharge.getResourceId(), DATE, 0.04);

            // Disbursement charge that rounds to zero
            ChargeCreateResponse disbursementZeroCharge = createPercentageOfDisbursementCharge(0.04);
            assertNotNull(disbursementZeroCharge.getResourceId());
            assertAddChargeFailsAsRoundedToZero(loanId, disbursementZeroCharge.getResourceId(), DATE, 0.04);

            List<GetLoansLoanIdLoanChargeData> chargesAfterRejections = getLoanChargeData(loanId);
            assertTrue(chargesAfterRejections == null || chargesAfterRejections.isEmpty(),
                    "Expected no charges since rounded amount becomes 0");
            assertNoChargesPersisted(loanId, trancheOneZeroCharge.getResourceId(), trancheAllZeroCharge.getResourceId(),
                    disbursementZeroCharge.getResourceId());

            // Tranche charge
            ChargeCreateResponse trancheCharge = createPercentageOfTrancheDisbursementCharge(0.5);
            assertNotNull(trancheCharge.getResourceId());
            addLoanCharge(loanId, trancheCharge.getResourceId(), DATE, 0.5);

            List<GetLoansLoanIdLoanChargeData> trancheCharges = getLoanChargesByChargeId(loanId, trancheCharge.getResourceId());
            assertEquals(2, trancheCharges.size());

            List<BigDecimal> actualAmounts = extractAndSortAmounts(trancheCharges);
            assertTrue(actualAmounts.stream().allMatch(amount -> amount.compareTo(BigDecimal.ZERO) > 0));

            List<BigDecimal> expectedAmounts = calculateExpectedTrancheCharges(disbursements, "0.005", 0, 1);

            assertFalse(expectedAmounts.isEmpty());
            assertEquals(expectedAmounts.size(), actualAmounts.size());
            assertBigDecimalListEquals(expectedAmounts, actualAmounts);

            // Disbursement charge
            ChargeCreateResponse disbursementCharge = createPercentageOfDisbursementCharge(0.5);
            assertNotNull(disbursementCharge.getResourceId());
            addLoanCharge(loanId, disbursementCharge.getResourceId(), DATE, 0.5);
            assertEquals(1, getLoanChargesByChargeId(loanId, disbursementCharge.getResourceId()).size());
            assertBigDecimalEquals(calculateExpectedPercentageCharge("615", "0.005", 0, 1),
                    getLoanChargeAmount(loanId, disbursementCharge.getResourceId()));

            // Disbursement charge that rounds up
            ChargeCreateResponse disbursementRoundUpCharge = createPercentageOfDisbursementCharge(0.09);
            assertNotNull(disbursementRoundUpCharge.getResourceId());
            addLoanCharge(loanId, disbursementRoundUpCharge.getResourceId(), DATE, 0.09);
            assertEquals(1, getLoanChargesByChargeId(loanId, disbursementRoundUpCharge.getResourceId()).size());
            BigDecimal disbursementRoundUpAmount = getLoanChargeAmount(loanId, disbursementRoundUpCharge.getResourceId());
            assertBigDecimalEquals(calculateExpectedPercentageCharge("615", "0.0009", 0, 1), disbursementRoundUpAmount);
            assertBigDecimalEquals(BigDecimal.ONE, disbursementRoundUpAmount);

            assertEquals(4, getLoanChargeData(loanId).size());
        });
    }

    // -----------------------------
    // HELPERS
    // -----------------------------

    @Test
    public void shouldApplyUpdatedCapsToNewTrancheCharges() {
        runAt(DATE, () -> {
            final Long productId = createMultiDisbursementLoanProduct(0, 1);
            final List<PostLoansDisbursementData> tranches = List.of(
                    new PostLoansDisbursementData().expectedDisbursementDate(DATE).principal(new BigDecimal("615")),
                    new PostLoansDisbursementData().expectedDisbursementDate("01 February 2026").principal(new BigDecimal("385")));
            final Long chargeId = createPercentageOfTrancheDisbursementCharge(5.0).getResourceId();
            final BigDecimal minCap = BigDecimal.valueOf(21);
            final BigDecimal maxCap = BigDecimal.valueOf(26);
            chargesHelper.updateCharge(chargeId, new ChargeUpdateRequest().locale("en").minCap(minCap).maxCap(maxCap));

            final Long loanId = applyAndApproveMultiTrancheLoan(productId, tranches);
            addLoanCharge(loanId, chargeId, DATE, 5.0);

            // The uncapped tranche fees are 30.75 and 19.25; the updated caps apply to each tranche.
            assertBigDecimalListEquals(List.of(minCap, maxCap), extractAndSortAmounts(getLoanChargesByChargeId(loanId, chargeId)));
        });
    }

    private Long createLoanProduct(int digitsAfterDecimal, int inMultiplesOf) {
        return createLoanProduct(baseLoanProductRequest().digitsAfterDecimal(digitsAfterDecimal).inMultiplesOf(inMultiplesOf));
    }

    private Long createMultiDisbursementLoanProduct(int digitsAfterDecimal, int inMultiplesOf) {
        return createLoanProduct(
                baseLoanProductRequestMultiRepayment().digitsAfterDecimal(digitsAfterDecimal).inMultiplesOf(inMultiplesOf));
    }

    private PostLoanProductsRequest baseLoanProductRequest() {
        return new PostLoanProductsRequest().name("LP-" + UUID.randomUUID()).shortName(Utils.uniqueRandomStringGenerator("", 8))
                .currencyCode("USD").locale("en").dateFormat("dd MMMM yyyy").principal(10000.00).numberOfRepayments(1).repaymentEvery(1)
                .repaymentFrequencyType(1L).interestRatePerPeriod(1.0).interestRateFrequencyType(1).amortizationType(1).interestType(0)
                .interestCalculationPeriodType(1).transactionProcessingStrategyCode("mifos-standard-strategy").accountingRule(1)
                .isInterestRecalculationEnabled(false).daysInYearType(1).daysInMonthType(1);
    }

    private PostLoanProductsRequest baseLoanProductRequestMultiRepayment() {
        return baseLoanProductRequest().interestCalculationPeriodType(0).multiDisburseLoan(true).maxTrancheCount(2)
                .outstandingLoanBalance(0.0).disallowExpectedDisbursements(false);
    }

    private Long applyAndApproveLoan(Long productId, double principal, int repayments) {
        Long loanId = applyForLoan(LoanRequestBuilders.applyLoanRequest(clientId, productId, DATE, principal, repayments));
        BigDecimal approvedPrincipal = getLoanPrincipal(loanId);
        assertNotNull(approvedPrincipal);
        approveLoan(loanId, approveLoanRequest(approvedPrincipal.doubleValue(), DATE));
        return loanId;
    }

    private BigDecimal getLoanPrincipal(Long loanId) {
        return getLoanDetails(loanId).getPrincipal();
    }

    private Long applyAndApproveMultiTrancheLoan(Long productId, List<PostLoansDisbursementData> disbursements) {
        double totalPrincipal = disbursements.stream().map(PostLoansDisbursementData::getPrincipal).mapToDouble(BigDecimal::doubleValue)
                .sum();

        PostLoansRequest request = LoanRequestBuilders.applyLoanRequest(clientId, productId, DATE, totalPrincipal, disbursements.size());
        request.interestCalculationPeriodType(0).setDisbursementData(disbursements);
        Long loanId = applyForLoan(request);
        approveLoan(loanId, approveLoanRequest(totalPrincipal, DATE));
        return loanId;
    }

    private ChargeCreateResponse createFlatCharge(double amount) {
        String uniqueChargeName = "Loan Flat Charge" + UUID.randomUUID().toString().replace("-", "");
        return chargesHelper.createCharge(new ChargeCreateRequest().name(uniqueChargeName).chargeAppliesTo(1).chargeTimeType(2)
                .chargeCalculationType(1).amount(amount).currencyCode("USD").locale("en").chargePaymentMode(0).active(true).penalty(false));
    }

    private ChargeCreateResponse createPercentageOfAmountCharge(double percentage) {
        String uniqueChargeName = "Loan Percentage of Amount Charge" + UUID.randomUUID().toString().replace("-", "");
        return chargesHelper
                .createCharge(new ChargeCreateRequest().name(uniqueChargeName).chargeAppliesTo(1).chargeTimeType(2).chargeCalculationType(2)
                        .amount(percentage).currencyCode("USD").locale("en").chargePaymentMode(0).active(true).penalty(false));
    }

    private ChargeCreateResponse createPercentageOfAmountPlusInterestCharge(double percentage) {
        String uniqueChargeName = "Loan Percentage of Amount Plus Interest Charge" + UUID.randomUUID().toString().replace("-", "");
        return chargesHelper
                .createCharge(new ChargeCreateRequest().name(uniqueChargeName).chargeAppliesTo(1).chargeTimeType(2).chargeCalculationType(3)
                        .amount(percentage).currencyCode("USD").locale("en").chargePaymentMode(0).active(true).penalty(false));
    }

    private ChargeCreateResponse createPercentageOfInterestCharge(double percentage) {
        String uniqueChargeName = "Loan Percentage of Interest Charge" + UUID.randomUUID().toString().replace("-", "");
        return chargesHelper
                .createCharge(new ChargeCreateRequest().name(uniqueChargeName).chargeAppliesTo(1).chargeTimeType(2).chargeCalculationType(4)
                        .amount(percentage).currencyCode("USD").locale("en").chargePaymentMode(0).active(true).penalty(false));
    }

    private ChargeCreateResponse createPercentageOfTrancheDisbursementCharge(double percentage) {
        String uniqueChargeName = "Loan Tranche Charge" + UUID.randomUUID().toString().replace("-", "");
        return chargesHelper.createCharge(
                new ChargeCreateRequest().name(uniqueChargeName).chargeAppliesTo(1).chargeTimeType(12).chargeCalculationType(5)
                        .amount(percentage).currencyCode("USD").locale("en").chargePaymentMode(0).active(true).penalty(false));
    }

    private ChargeCreateResponse createPercentageOfDisbursementCharge(double percentage) {
        String uniqueChargeName = "Loan Disbursement Charge" + UUID.randomUUID().toString().replace("-", "");
        return chargesHelper
                .createCharge(new ChargeCreateRequest().name(uniqueChargeName).chargeAppliesTo(1).chargeTimeType(1).chargeCalculationType(2)
                        .amount(percentage).currencyCode("USD").locale("en").chargePaymentMode(0).active(true).penalty(false));
    }

    private PostLoansLoanIdChargesRequest buildLoanChargeRequest(Long chargeId, String dueDate, Double amount) {
        return new PostLoansLoanIdChargesRequest().chargeId(chargeId).amount(amount).dueDate(dueDate).dateFormat("dd MMMM yyyy")
                .locale("en");
    }

    private BigDecimal getLoanChargeAmount(Long loanId, Long chargeId) {
        List<GetLoansLoanIdLoanChargeData> charges = getLoanChargeData(loanId);
        assertNotNull(charges);
        GetLoansLoanIdLoanChargeData charge = charges.stream().filter(c -> Objects.equals(c.getChargeId(), chargeId)).findFirst()
                .orElseThrow(() -> new AssertionError("Loan charge not found: " + chargeId));

        BigDecimal amount = charge.getAmount();
        assertNotNull(amount);
        return amount;
    }

    private BigDecimal calculateExpectedPercentageCharge(String baseAmount, String percentageAsDecimal, int digitsAfterDecimal,
            int inMultiplesOf) {
        BigDecimal base = new BigDecimal(baseAmount);
        BigDecimal percentage = new BigDecimal(percentageAsDecimal);
        BigDecimal rawCharge = base.multiply(percentage);
        return applyRoundingRules(rawCharge, digitsAfterDecimal, inMultiplesOf);
    }

    private List<GetLoansLoanIdLoanChargeData> getLoanChargeData(Long loanId) {
        GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);
        return loanDetails.getCharges();
    }

    private List<BigDecimal> extractAndSortAmounts(List<GetLoansLoanIdLoanChargeData> charges) {
        return charges.stream().map(GetLoansLoanIdLoanChargeData::getAmount).sorted().toList();
    }

    private BigDecimal applyRoundingRules(BigDecimal amount, int digitsAfterDecimal, int inMultiplesOf) {
        BigDecimal scaled;

        if (digitsAfterDecimal == 0) {
            BigDecimal fractionPart = amount.remainder(BigDecimal.ONE);

            if (fractionPart.compareTo(new BigDecimal("0.5")) <= 0) {
                scaled = amount.setScale(0, RoundingMode.DOWN);
            } else {
                scaled = amount.setScale(0, RoundingMode.UP);
            }
        } else {
            scaled = amount.setScale(digitsAfterDecimal, RoundingMode.HALF_UP);
        }

        if (digitsAfterDecimal == 0 && inMultiplesOf > 0) {
            BigDecimal divisor = new BigDecimal(inMultiplesOf);
            BigDecimal remainder = scaled.remainder(divisor);

            if (remainder.compareTo(BigDecimal.ZERO) != 0) {
                scaled = scaled.add(divisor.subtract(remainder));
            }
        }
        return scaled;
    }

    private List<BigDecimal> calculateExpectedTrancheCharges(List<PostLoansDisbursementData> disbursements, String percentageAsDecimal,
            int digitsAfterDecimal, int inMultiplesOf) {
        BigDecimal percentage = new BigDecimal(percentageAsDecimal);
        List<BigDecimal> expectedAmounts = new ArrayList<>();
        for (PostLoansDisbursementData disbursement : disbursements) {
            BigDecimal rawCharge = disbursement.getPrincipal().multiply(percentage);
            BigDecimal rounded = applyRoundingRules(rawCharge, digitsAfterDecimal, inMultiplesOf);
            if (rounded.compareTo(BigDecimal.ZERO) != 0) {
                expectedAmounts.add(rounded);
            }
        }
        Collections.sort(expectedAmounts);
        return expectedAmounts;
    }

    private void assertBigDecimalEquals(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    private void assertBigDecimalListEquals(List<BigDecimal> expected, List<BigDecimal> actual) {
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(0, expected.get(i).compareTo(actual.get(i)));
        }
    }

    /// AMOUNT + INTEREST
    private Long createAndDisburseProgressiveLoan(double principal, int digitsAfterDecimal, int inMultiplesOf) {
        Long productId = createLoanProduct(
                create4IProgressive().numberOfRepayments(12).interestRatePerPeriod(1.0).isInterestRecalculationEnabled(false)
                        .currencyCode("USD").digitsAfterDecimal(digitsAfterDecimal).inMultiplesOf(inMultiplesOf));

        PostLoansRequest request = LoanRequestBuilders.applyLoanRequest(clientId, productId, DATE, principal, 12);

        request.setInterestRatePerPeriod(new BigDecimal("1.0"));
        request.setInterestRateFrequencyType(1);
        request.setTransactionProcessingStrategyCode("advanced-payment-allocation-strategy");

        Long loanId = applyForLoan(request);

        approveLoan(loanId, approveLoanRequest(principal, DATE));

        disburseLoanWithAmount(loanId, DATE, principal);

        return loanId;
    }

    private BigDecimal executeCobAndGetTotalInterest(Long loanId) {
        executeInlineCOB(loanId);
        return getTotalInterest(loanId);
    }

    private BigDecimal getTotalInterest(Long loanId) {
        GetLoansLoanIdResponse loanDetails = getLoanDetails(loanId);

        BigDecimal totalInterest = loanDetails.getRepaymentSchedule().getPeriods().stream()
                .map(p -> p.getInterestDue() == null ? BigDecimal.ZERO : p.getInterestDue()).reduce(BigDecimal.ZERO, BigDecimal::add);

        assertTrue(totalInterest.compareTo(BigDecimal.ZERO) > 0);

        return totalInterest;
    }

    private void assertAddChargeFailsAsRoundedToZero(Long loanId, Long chargeId, String dueDate, Double amount) {
        PostLoansLoanIdChargesRequest request = buildLoanChargeRequest(chargeId, dueDate, amount);

        CallFailedRuntimeException exception = loanHelper.addLoanChargeExpectingError(loanId, request);

        assertEquals(403, exception.getStatus());
        assertErrorGlobalisationCode(exception, ROUNDED_TO_ZERO_CODE);
    }

    private List<GetLoansLoanIdLoanChargeData> getLoanChargesByChargeId(Long loanId, Long chargeId) {
        List<GetLoansLoanIdLoanChargeData> charges = getLoanChargeData(loanId);
        assertNotNull(charges);
        return charges.stream().filter(c -> Objects.equals(c.getChargeId(), chargeId)).toList();
    }

    private void assertNoChargesPersisted(Long loanId, Long... chargeIds) {
        List<GetLoansLoanIdLoanChargeData> charges = getLoanChargeData(loanId);

        for (Long chargeId : chargeIds) {
            boolean chargeExists = charges != null && charges.stream().anyMatch(c -> Objects.equals(c.getChargeId(), chargeId));
            assertFalse(chargeExists, "Expected charge " + chargeId + " not to persist since rounded amount becomes 0");
        }
    }
}
