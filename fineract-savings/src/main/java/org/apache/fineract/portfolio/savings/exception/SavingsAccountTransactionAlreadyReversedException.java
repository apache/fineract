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
package org.apache.fineract.portfolio.savings.exception;

import org.apache.fineract.infrastructure.core.exception.AbstractPlatformDomainRuleException;

/**
 * {@link AbstractPlatformDomainRuleException} thrown when a savings account transaction that is already reversed is
 * asked to be undone. Undoing it again would reverse a transaction that no longer carries any amount, leaving the
 * balance untouched, so the caller is told rather than answered with a success it did not get.
 */
public class SavingsAccountTransactionAlreadyReversedException extends AbstractPlatformDomainRuleException {

    public SavingsAccountTransactionAlreadyReversedException(final Long savingsId, final Long transactionId) {
        super("error.msg.savings.account.transaction.already.reversed", "Savings account transaction " + transactionId
                + " of savings account " + savingsId + " is already reversed and cannot be undone", savingsId, transactionId);
    }
}
