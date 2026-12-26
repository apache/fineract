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
package org.apache.fineract.portfolio.loanaccount.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.core.data.StringEnumOptionData;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.jersey.JacksonWireFormatCharacterizationTest;
import org.apache.fineract.infrastructure.core.jersey.serializer.JacksonLocalDateBeanSerializerModifier;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.portfolio.account.data.AccountTransferData;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;
import org.junit.jupiter.api.Test;

/**
 * The loan transaction and transaction template resources used to write these objects with GSON. They now return them
 * typed, so Jersey's Jackson mapper writes them, with the dates as arrays through {@code @JsonLocalDateArrayFormat},
 * which {@link JacksonLocalDateBeanSerializerModifier#withLocalDateArrayFormat} stands in for here. Each test compares
 * the two, so the JSON the clients get stays the same.
 */
class LoanTransactionDataJsonFormatTest {

    private static final LocalDate DISBURSED = LocalDate.of(2026, 9, 1);
    private static final LocalDate PAID = LocalDate.of(2026, 10, 1);
    private static final LocalDate REVERSED = LocalDate.of(2026, 10, 3);
    private static final CurrencyData USD = CurrencyData.builder().code("USD").name("US Dollar").decimalPlaces(2).inMultiplesOf(0)
            .displaySymbol("$").nameCode("currency.USD").displayLabel("US Dollar ($)").build();
    private static final PaymentTypeData MONEY_TRANSFER = new PaymentTypeData(1L, "Money Transfer", "Bank transfer", false, 1L, null,
            false);
    private static final LoanTransactionEnumData REPAYMENT = new LoanTransactionEnumData(2L, "loanTransactionType.repayment", "Repayment");

    private final ObjectMapper jackson = JacksonWireFormatCharacterizationTest.webObjectMapper();
    private final Gson gson = GoogleGsonSerializerHelper.createSimpleGson();

    @Test
    void transactionMatchesGson() throws Exception {
        final LoanTransactionData transaction = LoanTransactionData.builder().id(15L).loanId(4L)
                .externalLoanId(new ExternalId("F3178-delinq-1")).officeId(1L).officeName("Head Office").type(REPAYMENT).date(PAID)
                .currency(USD).paymentDetailData(new PaymentDetailData(7L, MONEY_TRANSFER, "acc-1", "chk-2", null, "rcpt-3", null))
                .amount(new BigDecimal("500.000000")).principalPortion(new BigDecimal("400.000000"))
                .interestPortion(new BigDecimal("75.500000")).feeChargesPortion(new BigDecimal("24.500000"))
                .penaltyChargesPortion(new BigDecimal("0.000000")).overpaymentPortion(BigDecimal.ZERO)
                .unrecognizedIncomePortion(new BigDecimal("0.000000")).externalId(new ExternalId("txn-ext-1"))
                .transfer(
                        AccountTransferData.transferBasicDetails(3L, USD, new BigDecimal("50.000000"), PAID, "Standing instruction", false))
                .outstandingLoanBalance(new BigDecimal("600.000000")).submittedOnDate(PAID).manuallyReversed(false)
                .reversalExternalId(ExternalId.empty()).classification(CodeValueData.instance(3L, "Retail")).build();
        transaction.setLoanChargePaidByList(List.of(new LoanChargePaidByData(9L, new BigDecimal("24.500000"), 1, 5L, 15L, "Fee")));
        transaction.setTransactionRelations(List.of(new LoanTransactionRelationData(15L, 16L, null,
                LoanTransactionRelationTypeEnum.CHARGEBACK, new BigDecimal("10.000000"), "Money Transfer")));

        final String written = write(transaction);

        assertThat(written).doesNotContain("repaymentType", "reversalExternalId", "netDisbursalAmount", "rowIndex");
        assertThat(written).contains("\"date\":[2026,10,1]", "\"amount\":500.000000", "\"overpaymentPortion\":0,",
                "\"externalId\":\"txn-ext-1\"", "\"externalLoanId\":\"F3178-delinq-1\"", "\"transferDate\":[2026,10,1]",
                "\"relationType\":\"CHARGEBACK\"", "\"isCashPayment\":false", "\"manuallyReversed\":false");
        assertSameAsGson(transaction, written);
    }

    @Test
    void reversedTransactionMatchesGson() throws Exception {
        final LoanTransactionData transaction = LoanTransactionData.builder().id(16L).loanId(4L).externalLoanId(ExternalId.empty())
                .type(REPAYMENT).date(PAID).currency(USD).amount(new BigDecimal("10.000000")).externalId(ExternalId.empty())
                .manuallyReversed(true).reversalExternalId(new ExternalId("rev-ext-1")).reversedOnDate(REVERSED).build();
        transaction.setLoanChargePaidByList(List.of());

        final String written = write(transaction);

        assertThat(written).doesNotContain("\"externalId\"", "externalLoanId", "repaymentType");
        assertThat(written).contains("\"reversalExternalId\":\"rev-ext-1\"", "\"reversedOnDate\":[2026,10,3]",
                "\"loanChargePaidByList\":[]", "\"manuallyReversed\":true");
        assertSameAsGson(transaction, written);
    }

    @Test
    void repaymentTemplateMatchesGson() throws Exception {
        final LoanTransactionData template = LoanTransactionData.templateOnTop(
                LoanTransactionData.builder().type(REPAYMENT).date(PAID).currency(USD).amount(new BigDecimal("343.330000"))
                        .principalPortion(new BigDecimal("333.330000")).interestPortion(new BigDecimal("10.000000"))
                        .feeChargesPortion(BigDecimal.ZERO).penaltyChargesPortion(BigDecimal.ZERO).externalId(ExternalId.empty())
                        .externalLoanId(new ExternalId("F3178-delinq-1")).loanId(4L).manuallyReversed(false).build(),
                List.of(MONEY_TRANSFER, new PaymentTypeData(2L, "Cash", null, true, 2L, "cash", true)));

        final String written = write(template);

        assertThat(written).contains("\"paymentTypeOptions\":[{\"id\":1,", "\"isSystemDefined\":true", "\"amount\":343.330000");
        assertSameAsGson(template, written);
    }

    @Test
    void disbursementTemplateMatchesGson() throws Exception {
        final LoanTransactionData template = LoanTransactionData.loanTransactionDataForDisbursalTemplate(
                new LoanTransactionEnumData(1L, "loanTransactionType.disbursement", "Disbursement"), DISBURSED,
                new BigDecimal("1000.000000"), new BigDecimal("1000.000000"), List.of(MONEY_TRANSFER), null, PAID, USD,
                new BigDecimal("1000.000000"));
        template.setNumberOfRepayments(3);
        template.setLoanRepaymentScheduleInstallments(
                List.of(LoanRepaymentScheduleInstallmentData.instanceOf(21L, 1, PAID, new BigDecimal("343.330000")),
                        LoanRepaymentScheduleInstallmentData.instanceOf(22L, 2, LocalDate.of(2026, 11, 1), null)));

        final String written = write(template);

        assertThat(written).doesNotContain("externalId", "repaymentType", "fixedEmiAmount");
        assertThat(written).contains("\"possibleNextRepaymentDate\":[2026,10,1]", "\"numberOfRepayments\":3",
                "{\"id\":22,\"installmentId\":2,\"date\":[2026,11,1]}");
        assertSameAsGson(template, written);
    }

    @Test
    void reAgeTemplateMatchesGson() throws Exception {
        final LoanTransactionData template = LoanTransactionData.builder().loanId(4L).externalLoanId(new ExternalId("F3178-delinq-1"))
                .type(new LoanTransactionEnumData(37L, "loanTransactionType.reAge", "Re-age")).date(PAID).currency(USD)
                .amount(new BigDecimal("1000.000000")).netDisbursalAmount(new BigDecimal("1000.000000"))
                .reAgeReasonOptions(List.of(CodeValueData.instance(11L, "Hardship")))
                .periodFrequencyOptions(List.of(PeriodFrequencyType.DAYS, PeriodFrequencyType.MONTHS))
                .reAgeInterestHandlingOptions(List.of(new StringEnumOptionData("DEFAULT", "interestHandling.default", "Default")))
                .numberOfFutureInstallments(2).numberOfPastInstallments(1).nextInstallmentDueDate(LocalDate.of(2026, 11, 1))
                .calculatedStartDate(LocalDate.of(2026, 12, 1)).build();

        final String written = write(template);

        assertThat(written).contains("\"periodFrequencyOptions\":[\"DAYS\",\"MONTHS\"]", "\"calculatedStartDate\":[2026,12,1]",
                "\"reAgeInterestHandlingOptions\":[{\"id\":\"DEFAULT\",");
        assertSameAsGson(template, written);
    }

    @Test
    void htmlCharactersAreWrittenAsTheyAreInsteadOfGsonEscapes() throws Exception {
        final String text = "<b>A&B</b> 'x'=y";
        final LoanTransactionData transaction = LoanTransactionData.builder().id(17L).loanId(4L).externalLoanId(ExternalId.empty())
                .officeId(1L).officeName("Office " + text).type(REPAYMENT).date(PAID).currency(USD)
                .paymentDetailData(new PaymentDetailData(8L, MONEY_TRANSFER, "acc " + text, null, null, null, null))
                .amount(new BigDecimal("10.000000")).externalId(ExternalId.empty()).manuallyReversed(false)
                .classification(CodeValueData.instance(4L, "Class " + text)).build();
        transaction.setLoanChargePaidByList(List.of());

        final String fromJackson = write(transaction);
        final String fromGson = gson.toJson(transaction);

        assertEquals(jackson.readTree(fromGson), jackson.readTree(fromJackson),
                () -> "GSON wrote " + fromGson + ", Jackson writes " + fromJackson);
        assertThat(fromJackson).contains("\"officeName\":\"Office " + text + "\"", "\"accountNumber\":\"acc " + text + "\"",
                "\"name\":\"Class " + text + "\"");
        assertThat(fromGson).contains(gsonEscape('<'), gsonEscape('>'), gsonEscape('&'), gsonEscape('\''), gsonEscape('='))
                .doesNotContain("<", ">", "&", "'", "=");
        // apart from GSON's HTML escaping the two texts are the same
        String unescaped = fromGson;
        for (final char c : "<>&'=".toCharArray()) {
            unescaped = unescaped.replace(gsonEscape(c), String.valueOf(c));
        }
        assertEquals(fromJackson, unescaped);
    }

    /** GSON's HTML-safe escape for a character, built here so the escape is not written literally in the source. */
    private static String gsonEscape(final char c) {
        return String.format("\\u%04x", (int) c);
    }

    /** The response body as Jersey writes it for a resource method annotated with {@code @JsonLocalDateArrayFormat}. */
    private String write(final Object value) throws Exception {
        return JacksonLocalDateBeanSerializerModifier.withLocalDateArrayFormat(() -> jackson.writeValueAsString(value));
    }

    private void assertSameAsGson(final Object value, final String fromJackson) throws Exception {
        final String fromGson = gson.toJson(value);
        final JsonNode gsonTree = jackson.readTree(fromGson);
        final JsonNode jacksonTree = jackson.readTree(fromJackson);
        assertEquals(gsonTree, jacksonTree, () -> "GSON wrote " + fromGson + ", Jackson writes " + fromJackson);
        // the raw text also catches a reordered property or a changed number scale, which the trees above do not
        assertEquals(fromGson, fromJackson);
    }
}
