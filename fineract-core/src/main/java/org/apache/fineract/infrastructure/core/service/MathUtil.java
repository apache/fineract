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
package org.apache.fineract.infrastructure.core.service;

import java.math.BigDecimal;
import java.math.MathContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.jspecify.annotations.NonNull;

public final class MathUtil {

    private MathUtil() {

    }

    public static <E extends Number> E nullToDefault(E value, E def) {
        return value == null ? def : value;
    }

    public static Long nullToZero(Long value) {
        return nullToDefault(value, 0L);
    }

    public static Integer nullToZero(Integer value) {
        return nullToDefault(value, 0);
    }

    public static Long zeroToNull(Long value) {
        return isEmpty(value) ? null : value;
    }

    /** Returns the parameter value, or ZERO if it is null or negative. */
    public static Long negativeToZero(Long value) {
        return isGreaterThanZero(value) ? value : 0L;
    }

    public static boolean isEmpty(Long value) {
        return value == null || value.equals(0L);
    }

    public static boolean isGreaterThanZero(Long value) {
        return value != null && value > 0L;
    }

    public static boolean isLessThanZero(Long value) {
        return value != null && value < 0L;
    }

    public static boolean isZero(Long value) {
        return value != null && value.equals(0L);
    }

    public static boolean isEqualTo(Long first, Long second) {
        return nullToZero(first).equals(nullToZero(second));
    }

    public static boolean isGreaterThan(Long first, Long second) {
        return nullToZero(first) > nullToZero(second);
    }

    public static boolean isLessThan(Long first, Long second) {
        return nullToZero(first) < nullToZero(second);
    }

    public static boolean isGreaterThanOrEqualTo(Long first, Long second) {
        return nullToZero(first) >= nullToZero(second);
    }

    public static boolean isLessThanOrEqualZero(Long value) {
        return nullToZero(value) <= 0L;
    }

    /** Returns the absolute value of the parameter, or ZERO if it is null. */
    public static Long abs(Long value) {
        return value == null ? 0L : Math.abs(value);
    }

    /**
     * Calculates the minimum of the two values considering null values.
     *
     * @param notNull
     *            if true then null parameter is omitted, otherwise returns null
     * @return the minimum of the two values
     */
    public static Long min(Long first, Long second, boolean notNull) {
        if (first == null) {
            return notNull ? second : null;
        }
        if (second == null) {
            return notNull ? first : null;
        }
        return Math.min(first, second);
    }

    /**
     * Calculates the minimum of the values considering null values.
     *
     * @param notNull
     *            if true then null parameter is omitted, otherwise returns null
     * @return the minimum of the values
     */
    public static Long min(boolean notNull, Long first, Long... amounts) {
        Long result = first;
        for (Long amount : amounts) {
            result = min(result, amount, notNull);
        }
        return result;
    }

    /** Returns the sum of the two values considering null values. */
    public static Long add(Long first, Long second) {
        return first == null ? second : second == null ? first : Math.addExact(first, second);
    }

    /** Returns the sum of the values considering null values. */
    public static Long add(Long... amounts) {
        Long result = null;
        for (Long amount : amounts) {
            result = add(result, amount);
        }
        return result;
    }

    /** Returns the first value minus the second one considering null values, the result may be negative. */
    public static Long subtract(Long first, Long second) {
        return first == null ? null : second == null ? first : Math.subtractExact(first, second);
    }

    /** Returns the first value minus all the others considering null values, the result may be negative. */
    public static Long subtract(Long first, Long... amounts) {
        Long result = first;
        for (Long amount : amounts) {
            result = subtract(result, amount);
        }
        return result;
    }

    /**
     * Returns the first value minus all the others considering null values, the result is never negative.
     */
    public static Long subtractToZero(Long first, Long... amounts) {
        Long result = first;
        for (Long amount : amounts) {
            result = subtractToZero(result, amount);
        }
        return result;
    }

    /** Returns the first value minus the second one considering null values, the result is never negative. */
    public static Long subtractToZero(Long first, Long second) {
        return negativeToZero(subtract(first, second));
    }

    /** Returns the null safe negation of the Long amount. */
    public static Long negate(Long amount) {
        return isEmpty(amount) ? amount : Math.negateExact(amount);
    }

    // ----------------- BigDecimal -----------------

    public static BigDecimal nullToZero(BigDecimal value) {
        return nullToDefault(value, BigDecimal.ZERO);
    }

    public static BigDecimal nullToDefault(BigDecimal value, BigDecimal def) {
        return value == null ? def : value;
    }

    public static BigDecimal zeroToNull(BigDecimal value) {
        return isEmpty(value) ? null : value;
    }

    /** Returns the parameter value, or ZERO if it is null or negative. */
    public static BigDecimal negativeToZero(BigDecimal value) {
        return isGreaterThanZero(value) ? value : BigDecimal.ZERO;
    }

    public static boolean isEmpty(BigDecimal value) {
        return value == null || BigDecimal.ZERO.compareTo(value) == 0;
    }

    public static boolean isGreaterThanZero(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    public static boolean isLessThanZero(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) < 0;
    }

    public static boolean isZero(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) == 0;
    }

    public static boolean isEqualTo(BigDecimal first, BigDecimal second) {
        return nullToZero(first).compareTo(nullToZero(second)) == 0;
    }

    public static boolean isGreaterThan(BigDecimal first, BigDecimal second) {
        return nullToZero(first).compareTo(nullToZero(second)) > 0;
    }

    public static boolean isLessThan(BigDecimal first, BigDecimal second) {
        return nullToZero(first).compareTo(nullToZero(second)) < 0;
    }

    public static boolean isLessThanOrEqualTo(BigDecimal first, BigDecimal second) {
        return nullToZero(first).compareTo(second) <= 0;
    }

    public static boolean isGreaterThanOrEqualTo(BigDecimal first, BigDecimal second) {
        return nullToZero(first).compareTo(nullToZero(second)) >= 0;
    }

    public static boolean isLessThanOrEqualZero(BigDecimal value) {
        return nullToZero(value).compareTo(BigDecimal.ZERO) <= 0;
    }

    /** Returns the absolute value of the parameter, or ZERO if it is null. */
    public static BigDecimal abs(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value.abs();
    }

    /**
     * Calculates the minimum of the two values considering null values.
     *
     * @param notNull
     *            if true then a null parameter is omitted, otherwise a null is compared as zero
     * @return the minimum of the two values
     */
    public static BigDecimal min(BigDecimal first, BigDecimal second, boolean notNull) {
        return notNull ? (first == null ? second : (second == null ? first : min(first, second, false)))
                : isLessThan(first, second) ? first : second;
    }

    /**
     * Calculates the minimum of the values considering null values.
     *
     * @param notNull
     *            if true then a null parameter is omitted, otherwise a null is compared as zero
     * @return the minimum of the values
     */
    public static BigDecimal min(boolean notNull, BigDecimal first, BigDecimal... amounts) {
        BigDecimal result = first;
        for (BigDecimal amount : amounts) {
            result = min(result, amount, notNull);
        }
        return result;
    }

    /** Returns the sum of the two values considering null values. */
    public static BigDecimal add(BigDecimal first, BigDecimal second) {
        return add(first, second, MoneyHelper.getMathContext());
    }

    /** Returns the sum of the two values considering null values. */
    public static BigDecimal add(BigDecimal first, BigDecimal second, MathContext mc) {
        return first == null ? second : second == null ? first : first.add(second, mc);
    }

    /** Returns the sum of the values considering null values. */
    public static BigDecimal add(BigDecimal... amounts) {
        return add(MoneyHelper.getMathContext(), amounts);
    }

    public static BigDecimal add(MathContext mc, BigDecimal... amounts) {
        BigDecimal result = null;
        for (BigDecimal amount : amounts) {
            result = add(result, amount, mc);
        }
        return result;
    }

    /** Returns the first value minus all the others considering null values, the result may be negative. */
    public static BigDecimal subtract(BigDecimal first, BigDecimal... amounts) {
        BigDecimal result = first;
        for (BigDecimal amount : amounts) {
            result = subtract(result, amount, MoneyHelper.getMathContext());
        }
        return result;
    }

    /** Returns the first value minus the second one considering null values, the result may be negative. */
    public static BigDecimal subtract(BigDecimal first, BigDecimal second, MathContext mc) {
        return first == null ? null : second == null ? first : first.subtract(second, mc);
    }

    /** Returns the first value minus all the others considering null values, the result is never negative. */
    public static BigDecimal subtractToZero(BigDecimal first, BigDecimal... amounts) {
        BigDecimal result = subtract(first, amounts);
        return negativeToZero(result);
    }

    /**
     * Returns the BigDecimal with scale set to the 'digitsAfterDecimal' of the parameter currency.
     */
    public static BigDecimal normalizeAmount(BigDecimal amount, @NonNull MonetaryCurrency currency) {
        return amount == null ? null : amount.setScale(currency.getDigitsAfterDecimal(), MoneyHelper.getRoundingMode());
    }

    /** Returns the null safe negation of the BigDecimal amount. */
    public static BigDecimal negate(BigDecimal amount) {
        return negate(amount, MoneyHelper.getMathContext());
    }

    /** Returns the null safe negation of the BigDecimal amount. */
    public static BigDecimal negate(BigDecimal amount, MathContext mc) {
        return isEmpty(amount) ? amount : amount.negate(mc);
    }

    public static String formatToSql(BigDecimal amount) {
        return amount == null ? null : amount.toPlainString();
    }

    public static Money toMoney(BigDecimal amount, @NonNull MonetaryCurrency currency) {
        return amount == null ? null : Money.of(currency, amount);
    }

    // ----------------- Money -----------------

    public static BigDecimal toBigDecimal(Money value) {
        return value == null ? null : value.getAmount();
    }

    public static Money nullToZero(Money value, @NonNull MonetaryCurrency currency) {
        return nullToDefault(value, Money.zero(currency));
    }

    public static Money nullToZero(Money value, @NonNull MonetaryCurrency currency, @NonNull MathContext mc) {
        return nullToDefault(value, Money.zero(currency, mc));
    }

    public static Money nullToDefault(Money value, Money def) {
        return value == null ? def : value;
    }

    public static Money zeroToNull(Money value) {
        return isEmpty(value) ? null : value;
    }

    /** Returns the parameter value, null if it is null, or ZERO if it is negative. */
    public static Money negativeToZero(Money value) {
        return value == null || isGreaterThanZero(value) ? value : Money.zero(value.getCurrencyData());
    }

    /** Returns the parameter value, null if it is null, or ZERO if it is negative. */
    public static Money negativeToZero(Money value, MathContext mc) {
        return value == null || isGreaterThanZero(value, mc) ? value : Money.zero(value.getCurrencyData(), mc);
    }

    public static boolean isEmpty(Money value) {
        return value == null || value.isZero();
    }

    public static boolean isGreaterThanZero(Money value) {
        return value != null && value.isGreaterThanZero();
    }

    public static boolean isGreaterThanZero(Money value, MathContext mc) {
        return value != null && value.isGreaterThanZero(mc);
    }

    public static boolean isLessThanZero(Money value) {
        return value != null && value.isLessThanZero();
    }

    public static boolean isEqualTo(Money first, Money second) {
        return first == null ? second == null : (second != null && first.isEqualTo(second));
    }

    public static boolean isGreaterThan(Money first, Money second) {
        return second == null || (first != null && first.isGreaterThan(second));
    }

    public static boolean isLessThan(Money first, Money second) {
        return first == null || (second != null && first.isLessThan(second));
    }

    public static Money plus(Money first, Money second) {
        return first == null ? second : second == null ? first : first.plus(second);
    }

    public static Money plus(Money first, Money second, MathContext mc) {
        return first == null ? second : second == null ? first : first.plus(second, mc);
    }

    public static Money plus(Money... multipleAmounts) {
        Money result = null;
        for (Money amount : multipleAmounts) {
            result = plus(result, amount);
        }
        return result;
    }

    public static Money plus(MathContext mc, Money... multipleAmounts) {
        Money result = null;
        for (Money amount : multipleAmounts) {
            result = plus(result, amount, mc);
        }
        return result;
    }

    public static Money minus(Money first, Money second) {
        return first == null ? null : second == null ? first : first.minus(second);
    }

    public static Money minus(Money first, Money... multipleAmounts) {
        Money result = first;
        for (Money amount : multipleAmounts) {
            result = minus(result, amount);
        }
        return result;
    }

    /**
     * Returns the first value minus all the others considering null values, the result is never negative.
     */
    public static Money minusToZero(Money first, Money... multipleAmounts) {
        return negativeToZero(minus(first, multipleAmounts));
    }

    /**
     * Calculates the minimum of the two values considering null values.
     *
     * @param notNull
     *            if true then null parameter is omitted, otherwise returns null
     * @return the minimum of the two values
     */
    public static Money min(Money first, Money second, boolean notNull) {
        return notNull ? first == null ? second : second == null ? first : min(first, second, false)
                : isLessThan(first, second) ? first : second;
    }

    /**
     * Calculates the minimum of the values considering null values.
     *
     * @param notNull
     *            if true then null parameter is omitted, otherwise returns null
     * @return the minimum of the values
     */
    public static Money min(boolean notNull, Money first, Money... amounts) {
        Money result = first;
        for (Money amount : amounts) {
            result = min(result, amount, notNull);
        }
        return result;
    }

    /** Returns the null safe negation of the Money amount. */
    public static Money negate(Money amount) {
        return negate(amount, MoneyHelper.getMathContext());
    }

    /** Returns the null safe negation of the Money amount. */
    public static Money negate(Money amount, MathContext mc) {
        return isEmpty(amount) ? amount : amount.negated(mc);
    }

    /**
     * Calculate percentage of a value
     *
     * @param value
     * @param percentage
     * @param precision
     * @return
     */
    public static BigDecimal percentageOf(final BigDecimal value, final BigDecimal percentage, final int precision) {
        return percentageOf(value, percentage, new MathContext(precision, MoneyHelper.getRoundingMode()));
    }

    /**
     * Calculate percentage of a value
     *
     * @param value
     * @param percentage
     * @param mc
     * @return
     */
    public static BigDecimal percentageOf(final BigDecimal value, final BigDecimal percentage, final MathContext mc) {
        BigDecimal percentageOf = BigDecimal.ZERO;
        if (isGreaterThanZero(value)) {
            final BigDecimal multiplicand = percentage.divide(BigDecimal.valueOf(100L), mc);
            percentageOf = value.multiply(multiplicand, mc);
        }
        return percentageOf;
    }

    /**
     * Remove unused zeros from end of BigDecimal fraction and keep the format "0.0"
     *
     * @param value
     * @return
     */
    public static BigDecimal stripTrailingZeros(final BigDecimal value) {
        return value == null ? null : new BigDecimal(value.stripTrailingZeros().toPlainString());
    }

    /**
     * Calculates the maximum of the two values considering null values.
     *
     * @param notNull
     *            currently has no effect, a null parameter is always omitted
     * @return the maximum of the two values
     */
    public static Money max(Money first, Money second, boolean notNull) {
        return notNull ? first == null ? second : second == null ? first : max(first, second, false)
                : isGreaterThan(first, second) ? first : second;
    }

    public static boolean isEqualTo(Integer first, Integer second) {
        return nullToZero(first).equals(nullToZero(second));
    }
}
