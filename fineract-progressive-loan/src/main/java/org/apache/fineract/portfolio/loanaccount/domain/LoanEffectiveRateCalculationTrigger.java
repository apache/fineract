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
package org.apache.fineract.portfolio.loanaccount.domain;

/**
 * Event that caused an effective-rate solve to be stored for a loan.
 */
public enum LoanEffectiveRateCalculationTrigger {

    INITIAL, //
    DEFERRED_CHARGE, //
    DISBURSEMENT, //
    UNDO_DISBURSEMENT, //
    RESCHEDULE, //
    REAGE, //
    UNDO_REAGE, //
    REAMORTIZE, //
    UNDO_REAMORTIZE, //
    INTEREST_RATE_CHANGE, //
    MATURITY_CHANGE, //
    PREPAYMENT, //
    UNDO_PREPAYMENT, //
    WAIVE, //
    CHARGE_ADJUSTMENT, //
    CHARGE_REFUND, //
    FEE_REFUND, //
    CHARGE_DELETED
}
