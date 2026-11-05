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
package org.apache.fineract.portfolio.client.contract;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.apache.fineract.organisation.monetary.domain.Money;

/**
 * Savings funding of client charge payments. All operations participate in the caller's transaction.
 */
public interface ClientChargeSavingsFundingService {

    /** Lock the savings account before acquiring the client charge lock. */
    void lockAccount(Long savingsAccountId);

    /** Withdraw the rounded payment amount and return the persisted savings transaction ID. */
    Long withdraw(Long savingsAccountId, Long chargeOfficeId, String chargeCurrency, boolean chargeAccountingEnabled, Money amount,
            LocalDate date, DateTimeFormatter formatter);

    /** Authorize undo and lock the funding account before acquiring any client charge locks. */
    void lockForUndo(Long savingsTransactionId);

    /** Undo the funding withdrawal after lockForUndo and the client charge locks have been acquired. */
    void undo(Long savingsTransactionId);
}
