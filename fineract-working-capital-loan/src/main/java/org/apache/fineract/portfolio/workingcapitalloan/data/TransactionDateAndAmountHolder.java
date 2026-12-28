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
package org.apache.fineract.portfolio.workingcapitalloan.data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.function.Predicate;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;

public record TransactionDateAndAmountHolder(LocalDate transactionDate, BigDecimal transactionAmount) {

    /** The total amount dated from {@code fromDate} to {@code toDate}, the two dates included. */
    public static BigDecimal sumBetween(final Collection<TransactionDateAndAmountHolder> amounts, final LocalDate fromDate,
            final LocalDate toDate) {
        return sum(amounts, amount -> DateUtils.isDateInRangeInclusive(amount.transactionDate(), fromDate, toDate));
    }

    /** The total amount dated after {@code date}. */
    public static BigDecimal sumAfter(final Collection<TransactionDateAndAmountHolder> amounts, final LocalDate date) {
        return sum(amounts, amount -> DateUtils.isAfter(amount.transactionDate(), date));
    }

    private static BigDecimal sum(final Collection<TransactionDateAndAmountHolder> amounts,
            final Predicate<TransactionDateAndAmountHolder> filter) {
        return amounts.stream().filter(filter).map(TransactionDateAndAmountHolder::transactionAmount).map(MathUtil::nullToZero)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
