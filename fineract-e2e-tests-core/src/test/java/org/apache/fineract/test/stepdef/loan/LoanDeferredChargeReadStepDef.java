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
package org.apache.fineract.test.stepdef.loan;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.GetLoansLoanIdChargesChargeIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdLoanChargeData;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansLoanIdSummary;
import org.apache.fineract.client.models.LoanDeferredChargeAmortizationPeriod;
import org.apache.fineract.client.models.LoanDeferredChargeAmortizationSchedule;
import org.apache.fineract.client.models.LoanDeferredChargeCombinedAmortizationSchedule;
import org.apache.fineract.client.models.LoanDeferredChargeDetails;
import org.apache.fineract.client.models.PostLoansResponse;
import org.apache.fineract.test.factory.LoanRequestFactory;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.apache.fineract.test.support.TestContextKey;

@RequiredArgsConstructor
public class LoanDeferredChargeReadStepDef extends AbstractStepDef {

    private final FineractFeignClient fineractClient;

    @Then("Deferred charges list contains the following data:")
    public void deferredChargesListContains(final DataTable table) {
        assertDeferredChargeRows(retrieveDeferredCharges(), table);
    }

    @Then("Deferred charges list by loan external id contains the following data:")
    public void deferredChargesListByExternalIdContains(final DataTable table) {
        final String loanExternalId = loanExternalId();
        assertDeferredChargeRows(ok(() -> fineractClient.loanDeferredCharges().fetchDeferredChargeDetailsByExternalId(loanExternalId)),
                table);
    }

    @Then("Deferred charges list is empty")
    public void deferredChargesListIsEmpty() {
        assertThat(retrieveDeferredCharges()).as("deferred charges").isEmpty();
    }

    @Then("Deferred charges list has {int} entries")
    public void deferredChargesListHasEntries(final int expectedSize) {
        assertThat(retrieveDeferredCharges()).as("deferred charges").hasSize(expectedSize);
    }

    @Then("Loan summary deferred charge totals match the deferred charges list")
    public void summaryTotalsMatchList() {
        final List<LoanDeferredChargeDetails> details = retrieveDeferredCharges();
        final GetLoansLoanIdSummary summary = loanSummary();
        final BigDecimal total = sum(details, LoanDeferredChargeDetails::getAmount);
        final BigDecimal recognized = sum(details, LoanDeferredChargeDetails::getRecognized);
        final BigDecimal unrecognized = sum(details, LoanDeferredChargeDetails::getUnrecognized);
        assertThat(nullToZero(summary.getTotalDeferredChargeIncome())).as("totalDeferredChargeIncome").isEqualByComparingTo(total);
        assertThat(nullToZero(summary.getTotalDeferredChargeIncomeRecognized())).as("totalDeferredChargeIncomeRecognized")
                .isEqualByComparingTo(recognized);
        assertThat(nullToZero(summary.getTotalDeferredChargeIncomeUnrecognized())).as("totalDeferredChargeIncomeUnrecognized")
                .isEqualByComparingTo(unrecognized);
    }

    @Then("Loan summary deferred charge totals are zero")
    public void summaryTotalsAreZero() {
        final GetLoansLoanIdSummary summary = loanSummary();
        assertThat(nullToZero(summary.getTotalDeferredChargeIncome())).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(nullToZero(summary.getTotalDeferredChargeIncomeRecognized())).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(nullToZero(summary.getTotalDeferredChargeIncomeUnrecognized())).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Then("Deferred charge schedule by loan external id actual amounts add up to the recognized amount")
    public void scheduleByLoanExternalIdMatchesRecognized() {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        final String loanExternalId = loanExternalId();
        final LoanDeferredChargeAmortizationSchedule schedule = ok(() -> fineractClient.loanDeferredCharges()
                .fetchDeferredChargeAmortizationScheduleByLoanExternalId(loanExternalId, loanChargeId(details)));
        assertThat(sumPeriods(schedulePeriods(schedule), LoanDeferredChargeAmortizationPeriod::getActualAmount))
                .isEqualByComparingTo(nullToZero(details.getRecognized()));
        assertBalanceIdentity(details);
    }

    @Then("Deferred charge schedule by loan external id periods have the following projected and actual amounts:")
    public void scheduleByLoanExternalIdPeriodsHaveProjectedAndActual(final DataTable table) {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        final String loanExternalId = loanExternalId();
        final LoanDeferredChargeAmortizationSchedule schedule = ok(() -> fineractClient.loanDeferredCharges()
                .fetchDeferredChargeAmortizationScheduleByLoanExternalId(loanExternalId, loanChargeId(details)));
        assertSchedulePeriods(schedulePeriods(schedule), table);
    }

    @Then("Deferred charge schedule by charge external id actual amounts add up to the recognized amount")
    public void scheduleByChargeExternalIdMatchesRecognized() {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        final String chargeExternalId = loanChargeExternalId();
        final LoanDeferredChargeAmortizationSchedule schedule = ok(() -> fineractClient.loanDeferredCharges()
                .fetchDeferredChargeAmortizationScheduleByChargeExternalId(loanId(), chargeExternalId));
        assertThat(sumPeriods(schedulePeriods(schedule), LoanDeferredChargeAmortizationPeriod::getActualAmount))
                .isEqualByComparingTo(nullToZero(details.getRecognized()));
    }

    @Then("Deferred charge schedule by charge external id periods have the following projected and actual amounts:")
    public void scheduleByChargeExternalIdPeriodsHaveProjectedAndActual(final DataTable table) {
        final String chargeExternalId = loanChargeExternalId();
        final LoanDeferredChargeAmortizationSchedule schedule = ok(() -> fineractClient.loanDeferredCharges()
                .fetchDeferredChargeAmortizationScheduleByChargeExternalId(loanId(), chargeExternalId));
        assertSchedulePeriods(schedulePeriods(schedule), table);
    }

    @Then("Combined deferred charge schedule amounts equal the sum of the per-charge schedules")
    public void combinedScheduleEqualsSumOfCharges() {
        final List<LoanDeferredChargeDetails> details = retrieveDeferredCharges();
        assertThat(details).as("deferred charges").hasSizeGreaterThanOrEqualTo(2);
        final LoanDeferredChargeCombinedAmortizationSchedule combined = ok(
                () -> fineractClient.loanDeferredCharges().fetchCombinedDeferredChargeAmortizationSchedule(loanId()));
        final List<LoanDeferredChargeAmortizationSchedule> perCharge = details.stream()
                .map(detail -> retrieveSchedule(loanChargeId(detail))).toList();
        final List<LoanDeferredChargeAmortizationPeriod> combinedPeriods = combinedPeriods(combined);
        assertThat(combinedPeriods).hasSameSizeAs(schedulePeriods(perCharge.getFirst()));
        for (int i = 0; i < combinedPeriods.size(); i++) {
            BigDecimal projected = BigDecimal.ZERO;
            BigDecimal actual = BigDecimal.ZERO;
            for (final LoanDeferredChargeAmortizationSchedule schedule : perCharge) {
                final LoanDeferredChargeAmortizationPeriod period = schedulePeriods(schedule).get(i);
                projected = projected.add(nullToZero(period.getProjectedAmount()));
                actual = actual.add(nullToZero(period.getActualAmount()));
            }
            final LoanDeferredChargeAmortizationPeriod combinedPeriod = combinedPeriods.get(i);
            assertThat(nullToZero(combinedPeriod.getProjectedAmount())).as("combined projected period " + (i + 1))
                    .isEqualByComparingTo(projected);
            assertThat(nullToZero(combinedPeriod.getActualAmount())).as("combined actual period " + (i + 1)).isEqualByComparingTo(actual);
        }
        for (final LoanDeferredChargeDetails detail : details) {
            assertBalanceIdentity(detail);
        }
    }

    @Then("Deferred charge schedule actual amounts add up to recognized plus charged off")
    public void scheduleActualAddsUpToRecognizedPlusChargedOff() {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        final LoanDeferredChargeAmortizationSchedule schedule = retrieveSchedule(loanChargeId(details));
        assertThat(sumPeriods(schedulePeriods(schedule), LoanDeferredChargeAmortizationPeriod::getActualAmount)).as("schedule actual")
                .isEqualByComparingTo(nullToZero(details.getRecognized()).add(nullToZero(details.getChargedOff())));
        assertBalanceIdentity(details);
    }

    @Then("Deferred charge schedule periods have the following projected and actual amounts:")
    public void schedulePeriodsHaveProjectedAndActual(final DataTable table) {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        assertSchedulePeriods(schedulePeriods(retrieveSchedule(loanChargeId(details))), table);
    }

    @Then("Each deferred charge schedule periods have the following projected and actual amounts:")
    public void eachSchedulePeriodsHaveProjectedAndActual(final DataTable table) {
        final List<LoanDeferredChargeDetails> details = retrieveDeferredCharges();
        assertThat(details).as("deferred charges").isNotEmpty();
        for (final LoanDeferredChargeDetails detail : details) {
            assertSchedulePeriods(schedulePeriods(retrieveSchedule(loanChargeId(detail))), table);
        }
    }

    @Then("Deferred charge schedules by loanChargeId have the following projected and actual amounts:")
    public void schedulesByLoanChargeIdHaveProjectedAndActual(final DataTable table) {
        final Map<Long, List<Map<String, String>>> expectedByLoanChargeId = new LinkedHashMap<>();
        for (final Map<String, String> row : table.asMaps()) {
            assertThat(row.get("loanCharge")).as("loanCharge").isNotBlank();
            final Long loanChargeId = resolveLoanChargeId(row.get("loanCharge"));
            expectedByLoanChargeId.computeIfAbsent(loanChargeId, ignored -> new ArrayList<>()).add(row);
        }
        for (final Map.Entry<Long, List<Map<String, String>>> expected : expectedByLoanChargeId.entrySet()) {
            assertSchedulePeriods(schedulePeriods(retrieveSchedule(expected.getKey())), expected.getValue(), expected.getKey());
        }
    }

    @Then("Combined deferred charge schedule periods have the following projected and actual amounts:")
    public void combinedSchedulePeriodsHaveProjectedAndActual(final DataTable table) {
        final LoanDeferredChargeCombinedAmortizationSchedule combined = ok(
                () -> fineractClient.loanDeferredCharges().fetchCombinedDeferredChargeAmortizationSchedule(loanId()));
        assertSchedulePeriods(combinedPeriods(combined), table);
    }

    @Then("Combined deferred charge schedule by loan external id periods have the following projected and actual amounts:")
    public void combinedScheduleByLoanExternalIdPeriodsHaveProjectedAndActual(final DataTable table) {
        final LoanDeferredChargeCombinedAmortizationSchedule combined = ok(
                () -> fineractClient.loanDeferredCharges().fetchCombinedDeferredChargeAmortizationScheduleByExternalId(loanExternalId()));
        assertSchedulePeriods(combinedPeriods(combined), table);
    }

    @Then("Deferred charge schedule projected amounts add up to {string}")
    public void scheduleProjectedAddsUpTo(final String expected) {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        final LoanDeferredChargeAmortizationSchedule schedule = retrieveSchedule(loanChargeId(details));
        assertThat(sumPeriods(schedulePeriods(schedule), LoanDeferredChargeAmortizationPeriod::getProjectedAmount)).as("schedule projected")
                .isEqualByComparingTo(new BigDecimal(expected));
    }

    @Then("Deferred charge schedule projected amounts are stored")
    public void storeScheduleProjectedAmounts() {
        testContext().set("deferredChargeScheduleProjected", projectedAmounts());
    }

    @Then("Deferred charge schedule projected amounts are unchanged")
    public void scheduleProjectedAmountsAreUnchanged() {
        final List<BigDecimal> stored = testContext().get("deferredChargeScheduleProjected");
        assertThat(stored).as("stored projected amounts").isNotNull();
        assertSameProjectedAmounts(projectedAmounts(), stored);
    }

    @Then("Deferred charge schedule projected amounts changed")
    public void scheduleProjectedAmountsChanged() {
        final List<BigDecimal> stored = testContext().get("deferredChargeScheduleProjected");
        assertThat(stored).as("stored projected amounts").isNotNull();
        final List<BigDecimal> current = projectedAmounts();
        assertThat(current).as("projected amounts").hasSameSizeAs(stored);
        boolean changed = false;
        for (int i = 0; i < current.size(); i++) {
            if (current.get(i).compareTo(stored.get(i)) != 0) {
                changed = true;
                break;
            }
        }
        assertThat(changed).as("projected amounts changed").isTrue();
    }

    @Then("Deferred charge recognized amount is greater than {string}")
    public void recognizedAmountIsGreaterThan(final String amount) {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        assertThat(nullToZero(details.getRecognized())).as("recognized amount").isGreaterThan(new BigDecimal(amount));
    }

    private static void assertSameProjectedAmounts(final List<BigDecimal> current, final List<BigDecimal> stored) {
        assertThat(current).as("projected amounts").hasSameSizeAs(stored);
        for (int i = 0; i < current.size(); i++) {
            assertThat(current.get(i)).as("projected amount of period " + (i + 1)).isEqualByComparingTo(stored.get(i));
        }
    }

    @Then("Deferred charge schedule actual amounts add up to the recognized amount")
    public void scheduleActualAddsUpToRecognized() {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        final LoanDeferredChargeAmortizationSchedule schedule = retrieveSchedule(loanChargeId(details));
        assertThat(sumPeriods(schedulePeriods(schedule), LoanDeferredChargeAmortizationPeriod::getActualAmount)).as("schedule actual")
                .isEqualByComparingTo(nullToZero(details.getRecognized()));
    }

    @Then("Each deferred charge schedule actual amounts add up to the recognized amount")
    public void eachScheduleActualAddsUpToRecognized() {
        final List<LoanDeferredChargeDetails> details = retrieveDeferredCharges();
        assertThat(details).as("deferred charges").isNotEmpty();
        for (final LoanDeferredChargeDetails detail : details) {
            final LoanDeferredChargeAmortizationSchedule schedule = retrieveSchedule(loanChargeId(detail));
            assertThat(sumPeriods(schedulePeriods(schedule), LoanDeferredChargeAmortizationPeriod::getActualAmount))
                    .as("schedule actual for loan charge " + loanChargeId(detail)).isEqualByComparingTo(nullToZero(detail.getRecognized()));
            assertBalanceIdentity(detail);
        }
    }

    @Then("Fetching deferred charges fails with error containing {string}")
    public void fetchingDeferredChargesFails(final String errorMessage) {
        final CallFailedRuntimeException failure = fail(() -> fineractClient.loanDeferredCharges().fetchDeferredChargeDetails(loanId()));
        assertThat(failure.getMessage()).contains(errorMessage);
    }

    @Then("Fetching deferred charge amortization schedule fails with error containing {string}")
    public void fetchingScheduleFails(final String errorMessage) {
        final Long loanChargeId = firstLoanChargeId();
        final CallFailedRuntimeException failure = fail(
                () -> fineractClient.loanDeferredCharges().fetchDeferredChargeAmortizationSchedule(loanId(), loanChargeId));
        assertThat(failure.getMessage()).contains(errorMessage);
    }

    private void assertDeferredChargeRows(final List<LoanDeferredChargeDetails> actual, final DataTable table) {
        final List<Map<String, String>> expectedRows = table.asMaps();
        assertThat(actual).as("deferred charges").hasSize(expectedRows.size());
        // The list API orders by date, then createdDate. Two charges on the same day can appear in either order,
        // while the effective-rate remainder goes to the last loanChargeId. Different dates stay in date order.
        final List<LoanDeferredChargeDetails> rows = actual.stream()
                .sorted(Comparator.comparing(LoanDeferredChargeDetails::getDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LoanDeferredChargeReadStepDef::loanChargeId))
                .toList();
        for (int i = 0; i < expectedRows.size(); i++) {
            final Map<String, String> expected = expectedRows.get(i);
            final LoanDeferredChargeDetails row = rows.get(i);
            assertAmount(row.getAmount(), expected.get("amount"), "amount");
            assertAmount(row.getAdjustment(), expected.get("adjustment"), "adjustment");
            assertAmount(row.getRecognized(), expected.get("recognized"), "recognized");
            assertAmount(row.getUnrecognized(), expected.get("unrecognized"), "unrecognized");
            assertAmount(row.getChargedOff(), expected.get("chargedOff"), "chargedOff");
            if (expected.get("periodType") != null) {
                assertThat(row.getPeriodType()).as("periodType").isEqualTo(expected.get("periodType"));
            }
            if (expected.get("calculationType") != null) {
                assertThat(row.getCalculationType()).as("calculationType").isEqualTo(expected.get("calculationType"));
            }
            if (expected.get("incomeType") != null) {
                assertThat(row.getIncomeType()).as("incomeType").isEqualTo(expected.get("incomeType"));
            }
            assertBalanceIdentity(row);
        }
    }

    private void assertBalanceIdentity(final LoanDeferredChargeDetails details) {
        final BigDecimal reconstructed = nullToZero(details.getRecognized()).add(nullToZero(details.getUnrecognized()))
                .add(nullToZero(details.getChargedOff())).add(nullToZero(details.getAdjustment()));
        assertThat(reconstructed).as("recognized + unrecognized + chargedOff + adjustment")
                .isEqualByComparingTo(nullToZero(details.getAmount()));
    }

    private List<BigDecimal> projectedAmounts() {
        final LoanDeferredChargeDetails details = singleDeferredCharge();
        return schedulePeriods(retrieveSchedule(loanChargeId(details))).stream().map(period -> nullToZero(period.getProjectedAmount()))
                .toList();
    }

    private List<LoanDeferredChargeDetails> retrieveDeferredCharges() {
        return Objects.requireNonNull(ok(() -> fineractClient.loanDeferredCharges().fetchDeferredChargeDetails(loanId())));
    }

    private LoanDeferredChargeAmortizationSchedule retrieveSchedule(final Long loanChargeId) {
        return Objects.requireNonNull(
                ok(() -> fineractClient.loanDeferredCharges().fetchDeferredChargeAmortizationSchedule(loanId(), loanChargeId)));
    }

    private LoanDeferredChargeDetails singleDeferredCharge() {
        final List<LoanDeferredChargeDetails> details = retrieveDeferredCharges();
        assertThat(details).as("deferred charges").hasSize(1);
        return details.getFirst();
    }

    private GetLoansLoanIdSummary loanSummary() {
        final GetLoansLoanIdResponse loan = Objects
                .requireNonNull(ok(() -> fineractClient.loans().retrieveOneLoan(loanId(), Map.of("associations", "summary"))));
        return Objects.requireNonNull(loan.getSummary(), "loan summary");
    }

    private Long loanId() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        return Objects.requireNonNull(loanResponse.getLoanId(), "loan id");
    }

    private String loanExternalId() {
        final PostLoansResponse loanResponse = testContext().get(TestContextKey.LOAN_CREATE_RESPONSE);
        final String loanExternalId = loanResponse.getResourceExternalId();
        assertThat(loanExternalId).as("loan external id").isNotBlank();
        return Objects.requireNonNull(loanExternalId);
    }

    private String loanChargeExternalId() {
        final List<GetLoansLoanIdChargesChargeIdResponse> charges = Objects
                .requireNonNull(ok(() -> fineractClient.loanCharges().retrieveAllLoanCharges(loanId())));
        assertThat(charges).as("loan charges").isNotEmpty();
        final String externalId = charges.getFirst().getExternalId();
        assertThat(externalId).as("loan charge external id").isNotBlank();
        return Objects.requireNonNull(externalId);
    }

    private Long firstLoanChargeId() {
        final List<LoanDeferredChargeDetails> details = retrieveDeferredCharges();
        if (!details.isEmpty()) {
            return loanChargeId(details.getFirst());
        }
        final GetLoansLoanIdResponse loan = Objects
                .requireNonNull(ok(() -> fineractClient.loans().retrieveOneLoan(loanId(), Map.of("associations", "charges"))));
        final List<GetLoansLoanIdLoanChargeData> charges = Objects.requireNonNull(loan.getCharges(), "loan charges");
        assertThat(charges).as("loan charges").isNotEmpty();
        return Objects.requireNonNull(charges.getFirst().getId(), "loan charge id");
    }

    private static Long loanChargeId(final LoanDeferredChargeDetails details) {
        return Objects.requireNonNull(details.getLoanChargeId(), "loan charge id");
    }

    private static List<LoanDeferredChargeAmortizationPeriod> schedulePeriods(final LoanDeferredChargeAmortizationSchedule schedule) {
        return Objects.requireNonNull(schedule.getPeriods(), "schedule periods");
    }

    private static List<LoanDeferredChargeAmortizationPeriod> combinedPeriods(
            final LoanDeferredChargeCombinedAmortizationSchedule schedule) {
        return Objects.requireNonNull(schedule.getPeriods(), "combined schedule periods");
    }

    private void assertSchedulePeriods(final List<LoanDeferredChargeAmortizationPeriod> periods, final DataTable table) {
        assertSchedulePeriods(periods, table.asMaps(), null);
    }

    private void assertSchedulePeriods(final List<LoanDeferredChargeAmortizationPeriod> periods,
            final List<Map<String, String>> expectedRows, final Long loanChargeId) {
        final String chargeLabel = loanChargeId == null ? "" : "loanChargeId " + loanChargeId + " ";
        assertThat(periods).as(chargeLabel + "schedule periods").hasSize(expectedRows.size());
        for (int i = 0; i < expectedRows.size(); i++) {
            final Map<String, String> expected = expectedRows.get(i);
            final LoanDeferredChargeAmortizationPeriod period = periods.get(i);
            assertThat(expected.get("period")).as("period").isNotBlank();
            assertThat(period.getPeriod()).as(chargeLabel + "period").isEqualTo(Integer.valueOf(expected.get("period")));
            assertAmount(period.getProjectedAmount(), expected.get("projected"),
                    chargeLabel + "projected period " + expected.get("period"));
            assertAmount(period.getActualAmount(), expected.get("actual"), chargeLabel + "actual period " + expected.get("period"));
        }
    }

    private Long resolveLoanChargeId(final String loanCharge) {
        if ("first".equals(loanCharge) || "last".equals(loanCharge)) {
            final List<Long> chargeDefinitionIds = createdChargeDefinitionIds();
            final Long chargeDefinitionId = "first".equals(loanCharge) ? chargeDefinitionIds.getFirst() : chargeDefinitionIds.getLast();
            return loanChargeIdOfDefinition(chargeDefinitionId);
        }
        return loanChargeIdOnDeferredChargeDate(loanCharge);
    }

    private List<Long> createdChargeDefinitionIds() {
        final List<Long> chargeDefinitionIds = testContext().get(ChargeAmortizationStepDef.CHARGE_IDS);
        if (chargeDefinitionIds != null && !chargeDefinitionIds.isEmpty()) {
            return chargeDefinitionIds;
        }
        final Long chargeDefinitionId = testContext().get(ChargeAmortizationStepDef.CHARGE_ID);
        assertThat(chargeDefinitionId).as("a charge must be created first in this scenario").isNotNull();
        return List.of(chargeDefinitionId);
    }

    private Long loanChargeIdOfDefinition(final Long chargeDefinitionId) {
        final GetLoansLoanIdResponse loan = ok(() -> fineractClient.loans().retrieveOneLoan(loanId(), Map.of("associations", "charges")));
        final List<GetLoansLoanIdLoanChargeData> matches = Objects.requireNonNull(loan.getCharges(), "loan charges").stream()
                .filter(charge -> chargeDefinitionId.equals(charge.getChargeId())).toList();
        assertThat(matches).as("loan charges for charge definition id " + chargeDefinitionId).hasSize(1);
        return Objects.requireNonNull(matches.getFirst().getId(), "loan charge id");
    }

    private Long loanChargeIdOnDeferredChargeDate(final String date) {
        final LocalDate chargeDate;
        try {
            chargeDate = LocalDate.parse(date, LoanRequestFactory.FORMATTER);
        } catch (final DateTimeParseException e) {
            throw new AssertionError("loanCharge must be first, last, or a deferred charge date, got: " + date, e);
        }
        final List<LoanDeferredChargeDetails> matches = retrieveDeferredCharges().stream()
                .filter(detail -> chargeDate.equals(detail.getDate())).toList();
        assertThat(matches).as("deferred charges dated " + date).hasSize(1);
        return loanChargeId(matches.getFirst());
    }

    private static void assertAmount(final BigDecimal actual, final String expected, final String field) {
        assertThat(expected).as(field).isNotBlank();
        assertThat(nullToZero(actual)).as(field).isEqualByComparingTo(new BigDecimal(expected));
    }

    private static BigDecimal sum(final List<LoanDeferredChargeDetails> details,
            final Function<LoanDeferredChargeDetails, BigDecimal> getter) {
        return details.stream().map(getter).map(LoanDeferredChargeReadStepDef::nullToZero).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal sumPeriods(final List<LoanDeferredChargeAmortizationPeriod> periods,
            final Function<LoanDeferredChargeAmortizationPeriod, BigDecimal> getter) {
        return periods.stream().map(getter).map(LoanDeferredChargeReadStepDef::nullToZero).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal nullToZero(final BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
