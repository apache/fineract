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
package org.apache.fineract.portfolio.loanaccount.calculate;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;

public final class ProratedInterestCalculator {

    private ProratedInterestCalculator() {}

    public static Money calculate(final Money interestCharged, final LocalDate fromDate, final LocalDate dueDate, final LocalDate date,
            final Money interestSettled) {
        final MonetaryCurrency currency = interestCharged.getCurrency();

        if (!interestCharged.isGreaterThanZero()) {
            return interestCharged;
        }

        final long daysInInstallment = ChronoUnit.DAYS.between(fromDate, dueDate);
        final long daysTillDate = ChronoUnit.DAYS.between(fromDate, date);
        final MathContext mc = MoneyHelper.getMathContext();

        // Multiply first, as the product is exact: dividing first rounds the quotient, which can move a half cent to
        // the wrong side
        final Money prorated = Money.of(currency,
                interestCharged.getAmount().multiply(BigDecimal.valueOf(daysTillDate)).divide(BigDecimal.valueOf(daysInInstallment), mc),
                mc);

        return prorated.isGreaterThan(interestSettled) ? prorated : interestSettled;
    }
}
