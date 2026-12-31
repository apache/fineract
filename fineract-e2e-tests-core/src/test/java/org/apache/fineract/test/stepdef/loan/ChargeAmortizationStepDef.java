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
import io.cucumber.java.en.When;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ChargeCreateRequest;
import org.apache.fineract.client.models.ChargeData;
import org.apache.fineract.client.models.ChargeUpdateRequest;
import org.apache.fineract.client.models.StringEnumOptionData;
import org.apache.fineract.test.data.ChargeCalculationType;
import org.apache.fineract.test.data.ChargePaymentMode;
import org.apache.fineract.test.data.ChargeProductAppliesTo;
import org.apache.fineract.test.data.ChargeTimeType;
import org.apache.fineract.test.helper.Utils;
import org.apache.fineract.test.stepdef.AbstractStepDef;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Steps for the amortization configuration of a charge definition. In the data tables an empty cell means the field is
 * not sent, or is expected to be empty.
 */
public class ChargeAmortizationStepDef extends AbstractStepDef {

    static final String CHARGE_ID = "chargeAmortizationChargeId";
    static final String CHARGE_IDS = "chargeAmortizationChargeIds";
    static final String CHARGE_NAME = "chargeAmortizationChargeName";
    static final String CHARGE_NAMES = "chargeAmortizationChargeNames";
    private static final String CURRENCY_CODE = "EUR";
    private static final String LOCALE_EN = "en";
    private static final String PERIOD_TYPE = "amortizationPeriodType";
    private static final String DAYS = "amortizationDays";
    private static final String CALCULATION_TYPE = "amortizationCalculationType";
    private static final String INCOME_TYPE = "amortizationIncomeType";

    @Autowired
    private FineractFeignClient fineractClient;

    @When("Admin creates a loan fee with {string} charge time type and the following amortization configuration:")
    public void createLoanFeeWithAmortization(final String chargeTimeType, final DataTable table) {
        final String chargeName = Utils.randomStringGenerator("AMORTIZED_FEE_", 8);
        final ChargeCreateRequest request = withAmortization(loanCharge(ChargeTimeType.valueOf(chargeTimeType), false, chargeName),
                table.asMaps().get(0));
        final Long chargeId = ok(() -> fineractClient.charges().createCharge(request)).getResourceId();
        testContext().set(CHARGE_ID, chargeId);
        testContext().set(CHARGE_NAME, chargeName);
        List<String> chargeNames = testContext().get(CHARGE_NAMES);
        if (chargeNames == null) {
            chargeNames = new ArrayList<>();
            testContext().set(CHARGE_NAMES, chargeNames);
        }
        chargeNames.add(chargeName);
        List<Long> chargeIds = testContext().get(CHARGE_IDS);
        if (chargeIds == null) {
            chargeIds = new ArrayList<>();
            testContext().set(CHARGE_IDS, chargeIds);
        }
        chargeIds.add(chargeId);
    }

    @When("Admin creates a loan fee in {string} currency with {string} charge time type")
    public void createLoanFeeInCurrency(final String currencyCode, final String chargeTimeType) {
        final String chargeName = Utils.randomStringGenerator("CURRENCY_FEE_", 8);
        final ChargeCreateRequest request = loanCharge(ChargeTimeType.valueOf(chargeTimeType), false, chargeName)
                .currencyCode(currencyCode);
        final Long chargeId = ok(() -> fineractClient.charges().createCharge(request)).getResourceId();
        testContext().set(CHARGE_ID, chargeId);
        testContext().set(CHARGE_NAME, chargeName);
    }

    @When("Admin updates the amortization configuration of the charge to:")
    public void updateAmortization(final DataTable table) {
        final Map<String, String> data = table.asMaps().get(0);
        final String days = cell(data, DAYS);
        final ChargeUpdateRequest request = new ChargeUpdateRequest().locale(LOCALE_EN).amortizationPeriodType(cell(data, PERIOD_TYPE)) //
                .amortizationDays(days == null ? null : Integer.valueOf(days)) //
                .amortizationCalculationType(cell(data, CALCULATION_TYPE)) //
                .amortizationIncomeType(cell(data, INCOME_TYPE));
        ok(() -> fineractClient.charges().updateCharge(createdChargeId(), request));
    }

    @Then("The charge has the following amortization configuration:")
    public void verifyAmortization(final DataTable table) {
        final Map<String, String> expected = table.asMaps().get(0);
        final ChargeData charge = ok(() -> fineractClient.charges().retrieveOneCharge(createdChargeId(), (Boolean) null));

        assertThat(idOf(charge.getAmortizationPeriodType())).as(PERIOD_TYPE).isEqualTo(cell(expected, PERIOD_TYPE));
        assertThat(charge.getAmortizationDays() == null ? null : String.valueOf(charge.getAmortizationDays())).as(DAYS)
                .isEqualTo(cell(expected, DAYS));
        assertThat(idOf(charge.getAmortizationCalculationType())).as(CALCULATION_TYPE).isEqualTo(cell(expected, CALCULATION_TYPE));
        assertThat(idOf(charge.getAmortizationIncomeType())).as(INCOME_TYPE).isEqualTo(cell(expected, INCOME_TYPE));
    }

    @Then("Creating a loan charge with {string} charge time type, penalty {string} and the following amortization configuration results an error:")
    public void createLoanChargeWithAmortizationFails(final String chargeTimeType, final String penalty, final DataTable table) {
        final Map<String, String> data = table.asMaps().get(0);
        final ChargeCreateRequest request = withAmortization(loanCharge(ChargeTimeType.valueOf(chargeTimeType),
                Boolean.parseBoolean(penalty), Utils.randomStringGenerator("AMORTIZED_FEE_", 8)), data);
        assertFailure(fail(() -> fineractClient.charges().createCharge(request)), data);
    }

    @Then("Creating a savings charge with the following amortization configuration results an error:")
    public void createSavingsChargeWithAmortizationFails(final DataTable table) {
        final Map<String, String> data = table.asMaps().get(0);
        final ChargeCreateRequest request = withAmortization(
                loanCharge(ChargeTimeType.SAVINGS_ACTIVATION, false, Utils.randomStringGenerator("AMORTIZED_SAVINGS_FEE_", 8))
                        .chargeAppliesTo(ChargeProductAppliesTo.SAVINGS.value),
                data);
        assertFailure(fail(() -> fineractClient.charges().createCharge(request)), data);
    }

    @Then("Updating the charge with the following values results an error:")
    public void updateChargeFails(final DataTable table) {
        final Map<String, String> data = table.asMaps().get(0);
        final String chargeTimeType = cell(data, "chargeTimeType");
        final String days = cell(data, DAYS);
        final ChargeUpdateRequest request = new ChargeUpdateRequest().locale(LOCALE_EN) //
                .chargeTimeType(chargeTimeType == null ? null : ChargeTimeType.valueOf(chargeTimeType).value) //
                .amortizationPeriodType(cell(data, PERIOD_TYPE)) //
                .amortizationDays(days == null ? null : Integer.valueOf(days)) //
                .amortizationCalculationType(cell(data, CALCULATION_TYPE)) //
                .amortizationIncomeType(cell(data, INCOME_TYPE));
        assertFailure(fail(() -> fineractClient.charges().updateCharge(createdChargeId(), request)), data);
    }

    @Then("Turning the charge into a penalty results an error:")
    public void turnChargeIntoPenaltyFails(final DataTable table) {
        final ChargeUpdateRequest request = new ChargeUpdateRequest().penalty(true).locale(LOCALE_EN);
        assertFailure(fail(() -> fineractClient.charges().updateCharge(createdChargeId(), request)), table.asMaps().get(0));
    }

    @Then("The loan charge template lists the following amortization options:")
    public void verifyTemplateOptions(final DataTable table) {
        final Map<String, String> expected = table.asMaps().get(0);
        final ChargeData template = ok(
                () -> fineractClient.charges().retrieveTemplateCharge(ChargeProductAppliesTo.LOAN.value.longValue(), null));

        assertThat(ids(template.getAmortizationPeriodTypeOptions())).as("amortizationPeriodTypeOptions")
                .isEqualTo(List.of(expected.get("amortizationPeriodTypeOptions").split(",\\s*")));
        assertThat(ids(template.getAmortizationCalculationTypeOptions())).as("amortizationCalculationTypeOptions")
                .isEqualTo(List.of(expected.get("amortizationCalculationTypeOptions").split(",\\s*")));
        assertThat(ids(template.getAmortizationIncomeTypeOptions())).as("amortizationIncomeTypeOptions")
                .isEqualTo(List.of(expected.get("amortizationIncomeTypeOptions").split(",\\s*")));
    }

    private Long createdChargeId() {
        final Long chargeId = testContext().get(CHARGE_ID);
        assertThat(chargeId).as("a charge must be created first in this scenario").isNotNull();
        return chargeId;
    }

    private static ChargeCreateRequest loanCharge(final ChargeTimeType chargeTimeType, final boolean penalty, final String chargeName) {
        return new ChargeCreateRequest() //
                .chargeAppliesTo(ChargeProductAppliesTo.LOAN.value) //
                .chargeTimeType(chargeTimeType.value) //
                .chargeCalculationType(ChargeCalculationType.FLAT.value) //
                .chargePaymentMode(ChargePaymentMode.REGULAR.value) //
                .name(chargeName) //
                .amount(10.0D) //
                .active(true) //
                .currencyCode(CURRENCY_CODE) //
                .locale(LOCALE_EN) //
                .penalty(penalty);
    }

    private static ChargeCreateRequest withAmortization(final ChargeCreateRequest request, final Map<String, String> data) {
        final String days = cell(data, DAYS);
        return request.amortizationPeriodType(cell(data, PERIOD_TYPE)) //
                .amortizationDays(days == null ? null : Integer.valueOf(days)) //
                .amortizationCalculationType(cell(data, CALCULATION_TYPE)) //
                .amortizationIncomeType(cell(data, INCOME_TYPE));
    }

    private static void assertFailure(final CallFailedRuntimeException failure, final Map<String, String> data) {
        final int expectedHttpCode = Integer.parseInt(data.get("httpCode"));
        final String expectedErrorMessage = data.get("errorMessage").trim();
        assertThat(failure.getStatus()).as("HTTP status code").isEqualTo(expectedHttpCode);
        assertThat(failure.getMessage()).as("Error message should contain: " + expectedErrorMessage).contains(expectedErrorMessage);
    }

    private static String cell(final Map<String, String> data, final String column) {
        final String value = data.get(column);
        return StringUtils.isBlank(value) ? null : value.trim();
    }

    private static String idOf(final StringEnumOptionData option) {
        return option == null ? null : option.getId();
    }

    private static List<String> ids(final List<StringEnumOptionData> options) {
        assertThat(options).as("template options").isNotEmpty();
        return options.stream().map(StringEnumOptionData::getId).toList();
    }
}
