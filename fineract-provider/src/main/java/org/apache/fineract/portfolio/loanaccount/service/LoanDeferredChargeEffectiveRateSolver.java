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
package org.apache.fineract.portfolio.loanaccount.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;

/**
 * Solves annual {@code r} in {@code Σ CFᵢ / (1+r)^yᵢ = N} with Newton–Raphson and a bisection fallback.
 */
final class LoanDeferredChargeEffectiveRateSolver {

    private static final int MAX_ITERATIONS = 500;
    private static final BigDecimal TOLERANCE = new BigDecimal("1E-12");
    private static final BigDecimal LOWER_BOUND = new BigDecimal("-0.999999");
    private static final BigDecimal UPPER_BOUND = BigDecimal.TEN;
    /** The rate column holds 7 digits before the decimal point. */
    private static final BigDecimal MAX_RATE = new BigDecimal("9999999");

    private static final String DID_NOT_CONVERGE = "error.msg.loan.effective.rate.did.not.converge";

    private LoanDeferredChargeEffectiveRateSolver() {}

    static BigDecimal solve(final BigDecimal carryingAmount, final List<BigDecimal> cashFlows, final List<BigDecimal> yearFractions) {
        if (carryingAmount == null || carryingAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw fail("error.msg.loan.effective.rate.carrying.amount.not.positive", "Effective-rate carrying amount must be positive");
        }
        if (cashFlows == null || yearFractions == null || cashFlows.isEmpty() || cashFlows.size() != yearFractions.size()) {
            throw fail("error.msg.loan.effective.rate.no.cash.flows", "Effective-rate solve requires later contractual cash flows");
        }
        final MathContext mc = MoneyHelper.getMathContext();
        try {
            return newton(carryingAmount, cashFlows, yearFractions, mc);
        } catch (final GeneralPlatformDomainRuleException newtonFailure) {
            return bisection(carryingAmount, cashFlows, yearFractions, mc);
        }
    }

    private static BigDecimal newton(final BigDecimal carryingAmount, final List<BigDecimal> cashFlows,
            final List<BigDecimal> yearFractions, final MathContext mc) {
        BigDecimal r = BigDecimal.ZERO;
        for (int iter = 0; iter < MAX_ITERATIONS; iter++) {
            if (r.compareTo(LOWER_BOUND) <= 0) {
                r = LOWER_BOUND.add(TOLERANCE, mc);
            }
            final BigDecimal f = npv(carryingAmount, cashFlows, yearFractions, r, mc);
            final BigDecimal fPrime = npvDerivative(cashFlows, yearFractions, r, mc);
            if (fPrime.signum() == 0) {
                throw fail(DID_NOT_CONVERGE, "Effective-rate Newton derivative is zero");
            }
            final BigDecimal correction = f.divide(fPrime, mc);
            r = r.subtract(correction, mc);
            if (correction.abs().compareTo(TOLERANCE) < 0) {
                if (r.compareTo(LOWER_BOUND) <= 0 || r.compareTo(MAX_RATE) > 0) {
                    throw fail(DID_NOT_CONVERGE, "Effective-rate Newton left the allowed range");
                }
                return r;
            }
        }
        throw fail(DID_NOT_CONVERGE, "Effective-rate Newton did not converge");
    }

    private static BigDecimal bisection(final BigDecimal carryingAmount, final List<BigDecimal> cashFlows,
            final List<BigDecimal> yearFractions, final MathContext mc) {
        BigDecimal low = LOWER_BOUND;
        BigDecimal high = UPPER_BOUND;
        BigDecimal fLow = npv(carryingAmount, cashFlows, yearFractions, low, mc);
        BigDecimal fHigh = npv(carryingAmount, cashFlows, yearFractions, high, mc);
        if (fLow.signum() == 0) {
            return low;
        }
        if (fHigh.signum() == 0) {
            return high;
        }
        if (fLow.signum() == fHigh.signum()) {
            throw fail(DID_NOT_CONVERGE, "Effective-rate solve did not converge");
        }
        for (int iter = 0; iter < MAX_ITERATIONS; iter++) {
            final BigDecimal mid = low.add(high, mc).divide(BigDecimal.valueOf(2), mc);
            final BigDecimal fMid = npv(carryingAmount, cashFlows, yearFractions, mid, mc);
            if (fMid.abs().compareTo(TOLERANCE) < 0 || high.subtract(low, mc).abs().compareTo(TOLERANCE) < 0) {
                return mid;
            }
            if (fLow.signum() == fMid.signum()) {
                low = mid;
                fLow = fMid;
            } else {
                high = mid;
            }
        }
        throw fail(DID_NOT_CONVERGE, "Effective-rate solve did not converge");
    }

    static BigDecimal npv(final BigDecimal carryingAmount, final List<BigDecimal> cashFlows, final List<BigDecimal> yearFractions,
            final BigDecimal rate, final MathContext mc) {
        BigDecimal presentValue = BigDecimal.ZERO;
        for (int i = 0; i < cashFlows.size(); i++) {
            presentValue = presentValue.add(cashFlows.get(i).divide(pow(BigDecimal.ONE.add(rate, mc), yearFractions.get(i), mc), mc), mc);
        }
        return presentValue.subtract(carryingAmount, mc);
    }

    private static BigDecimal npvDerivative(final List<BigDecimal> cashFlows, final List<BigDecimal> yearFractions, final BigDecimal rate,
            final MathContext mc) {
        BigDecimal derivative = BigDecimal.ZERO;
        final BigDecimal onePlusR = BigDecimal.ONE.add(rate, mc);
        for (int i = 0; i < cashFlows.size(); i++) {
            final BigDecimal yearFraction = yearFractions.get(i);
            final BigDecimal discount = pow(onePlusR, yearFraction.add(BigDecimal.ONE, mc), mc);
            derivative = derivative.subtract(yearFraction.multiply(cashFlows.get(i), mc).divide(discount, mc), mc);
        }
        return derivative;
    }

    static BigDecimal pow(final BigDecimal base, final BigDecimal exponent, final MathContext mc) {
        if (exponent.signum() == 0) {
            return BigDecimal.ONE;
        }
        if (base.compareTo(BigDecimal.ZERO) <= 0) {
            throw fail("error.msg.loan.effective.rate.invalid.discount.base", "Effective-rate discount base must be positive");
        }
        final double result = Math.pow(base.doubleValue(), exponent.doubleValue());
        if (!Double.isFinite(result) || result == 0D) {
            throw fail(DID_NOT_CONVERGE, "Effective-rate discount factor is out of range");
        }
        return BigDecimal.valueOf(result).round(mc);
    }

    static BigDecimal growthFactor(final BigDecimal rate, final BigDecimal yearFraction, final MathContext mc) {
        return pow(BigDecimal.ONE.add(rate, mc), yearFraction, mc);
    }

    private static GeneralPlatformDomainRuleException fail(final String code, final String message) {
        return new GeneralPlatformDomainRuleException(code, message);
    }
}
