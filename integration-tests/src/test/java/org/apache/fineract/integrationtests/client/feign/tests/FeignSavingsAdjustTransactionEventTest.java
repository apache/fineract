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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.fineract.infrastructure.event.external.data.ExternalEventResponse;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignExternalEventHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignNoteHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.externalevents.ExternalEventsExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(ExternalEventsExtension.class)
public class FeignSavingsAdjustTransactionEventTest extends FeignSavingsTestBase {

    private static final String DATE = "01 January 2024";
    private static final String DEPOSIT_EVENT = "SavingsDepositBusinessEvent";
    private static final String ADJUST_EVENT = "SavingsAdjustTransactionBusinessEvent";

    private final FeignExternalEventHelper externalEventHelper = new FeignExternalEventHelper(
            FineractFeignClientHelper.getFineractFeignClient());
    private final FeignNoteHelper noteHelper = new FeignNoteHelper(FineractFeignClientHelper.getFineractFeignClient());

    @Test
    public void undoRaisesTheEventWithTheUndoneTransactionOnly() {
        externalEventHelper.enableBusinessEvents(List.of(DEPOSIT_EVENT, ADJUST_EVENT));
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long depositId = deposit(savingsId, "100", DATE).getResourceId();
            assertThat(externalEventHelper.getExternalEvents(DEPOSIT_EVENT, savingsId)).hasSize(1);
            assertThat(externalEventHelper.getExternalEvents(ADJUST_EVENT, savingsId)).isEmpty();

            savingsTransactionHelper.undoTransaction(savingsId, depositId);

            Map<String, Object> payload = onlyAdjustEvent(savingsId);
            assertTransaction(payload.get("transactionToAdjust"), depositId, "100", true);
            assertThat(payload.get("newTransactionDetail")).isNull();
        });
    }

    @Test
    public void reverseRaisesTheEventWithTheReversalTransaction() {
        externalEventHelper.enableBusinessEvent(ADJUST_EVENT);
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long depositId = deposit(savingsId, "100", DATE).getResourceId();

            Long reversalId = savingsTransactionHelper.reverseTransaction(savingsId, depositId).getResourceId();

            Map<String, Object> payload = onlyAdjustEvent(savingsId);
            assertTransaction(payload.get("transactionToAdjust"), depositId, "100", true);
            assertReversal(payload.get("newTransactionDetail"), reversalId, depositId, "100");
        });
    }

    @Test
    public void modifyRaisesTheEventWithTheReplacementTransaction() {
        externalEventHelper.enableBusinessEvent(ADJUST_EVENT);
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long depositId = deposit(savingsId, "100", DATE).getResourceId();

            Long replacementId = savingsTransactionHelper.modifyTransaction(savingsId, depositId, "40", DATE).getResourceId();

            Map<String, Object> payload = onlyAdjustEvent(savingsId);
            assertTransaction(payload.get("transactionToAdjust"), depositId, "100", true);
            assertTransaction(payload.get("newTransactionDetail"), replacementId, "40", false);
        });
    }

    @Test
    public void undoOfAWithdrawalWithAFeeRaisesOneEventForTheWithdrawal() {
        externalEventHelper.enableBusinessEvent(ADJUST_EVENT);
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long withdrawalId = withdrawWithFee(savingsId);

            savingsTransactionHelper.undoTransaction(savingsId, withdrawalId);

            assertTransaction(onlyAdjustEvent(savingsId).get("transactionToAdjust"), withdrawalId, "100", true);
        });
    }

    @Test
    public void bulkReverseRaisesOneEventPerReversedTransactionWithItsOwnReversal() {
        externalEventHelper.enableBusinessEvent(ADJUST_EVENT);
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long withdrawalId = withdrawWithFee(savingsId);

            savingsTransactionHelper.reverseTransaction(savingsId, withdrawalId, true);

            List<Map<String, Object>> payloads = externalEventHelper.getExternalEvents(ADJUST_EVENT, savingsId).stream()
                    .map(ExternalEventResponse::getPayLoad).toList();
            assertThat(payloads).hasSize(2);
            Set<Long> reversedIds = payloads.stream().map(payload -> transactionId(payload.get("transactionToAdjust")))
                    .collect(Collectors.toSet());
            assertThat(reversedIds.size()).isEqualTo(2);
            assertThat(reversedIds.contains(withdrawalId)).isTrue();
            for (Map<String, Object> payload : payloads) {
                Map<String, Object> original = transaction(payload.get("transactionToAdjust"));
                Map<String, Object> reversal = transaction(payload.get("newTransactionDetail"));
                assertReversal(reversal, transactionId(reversal), transactionId(original), String.valueOf(original.get("amount")));
            }
        });
    }

    @Test
    public void undoOfATransactionWithTwoNotesRaisesOneEvent() {
        externalEventHelper.enableBusinessEvent(ADJUST_EVENT);
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long depositId = deposit(savingsId, "100", DATE).getResourceId();
            noteHelper.addNote("savingsTransactions", depositId, "first note");
            noteHelper.addNote("savingsTransactions", depositId, "second note");

            savingsTransactionHelper.undoTransaction(savingsId, depositId);

            assertTransaction(onlyAdjustEvent(savingsId).get("transactionToAdjust"), depositId, "100", true);
            assertThat(savingsTransactionHelper.getTransaction(savingsId, depositId).getNote()).isEqualTo("first note");
            assertThat(savingsTransactionHelper.getTransactions(savingsId).size()).isEqualTo(1);
        });
    }

    @Test
    public void noExternalEventIsCreatedWhileTheEventIsDisabled() {
        externalEventHelper.enableBusinessEvent(DEPOSIT_EVENT);
        externalEventHelper.disableBusinessEvent(ADJUST_EVENT);
        runAt(DATE, () -> {
            Long savingsId = createActiveSavings();
            Long depositId = deposit(savingsId, "100", DATE).getResourceId();

            savingsTransactionHelper.undoTransaction(savingsId, depositId);

            assertThat(externalEventHelper.getExternalEvents(DEPOSIT_EVENT, savingsId)).hasSize(1);
            assertThat(externalEventHelper.getExternalEvents(ADJUST_EVENT, savingsId)).isEmpty();
        });
    }

    private Long createActiveSavings() {
        return createApproveActivateSavings(createClient(DATE), createDefaultSavingsProduct().getResourceId(), DATE);
    }

    private Long withdrawWithFee(Long savingsId) {
        savingsChargeHelper.addChargeToSavings(savingsId, savingsChargeHelper.createWithdrawalFeeCharge().getResourceId(), 10f);
        deposit(savingsId, "1000", DATE);
        Long withdrawalId = withdraw(savingsId, "100", DATE).getResourceId();
        boolean feeCharged = savingsTransactionHelper.getTransactions(savingsId).stream()
                .anyMatch(transaction -> BigDecimal.TEN.compareTo(transaction.getAmount()) == 0);
        assertThat(feeCharged).isTrue();
        return withdrawalId;
    }

    private Map<String, Object> onlyAdjustEvent(Long savingsId) {
        List<ExternalEventResponse> events = externalEventHelper.getExternalEvents(ADJUST_EVENT, savingsId);
        assertThat(events).hasSize(1);
        return events.getFirst().getPayLoad();
    }

    private static void assertReversal(Object actual, Long id, Long originalId, String amount) {
        assertTransaction(actual, id, amount, false);
        assertThat(transaction(actual).get("isReversal")).isEqualTo(true);
        assertThat(transaction(actual).get("originalTransactionId")).isEqualTo(String.valueOf(originalId));
    }

    private static void assertTransaction(Object actual, Long id, String amount, boolean reversed) {
        assertThat(transactionId(actual)).isEqualTo(id);
        assertThat(new BigDecimal(String.valueOf(transaction(actual).get("amount")))).isEqualByComparingTo(amount);
        assertThat(transaction(actual).get("reversed")).isEqualTo(reversed);
    }

    private static Long transactionId(Object transaction) {
        return ((Number) transaction(transaction).get("id")).longValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> transaction(Object transaction) {
        return (Map<String, Object>) transaction;
    }
}
