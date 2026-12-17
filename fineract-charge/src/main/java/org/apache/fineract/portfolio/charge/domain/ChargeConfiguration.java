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
package org.apache.fineract.portfolio.charge.domain;

import java.math.BigDecimal;

/**
 * The charge values a {@code LoanCharge} is built from.
 * <p>
 * Implemented both by the live {@link Charge} product definition and by a loan's own frozen overdue-charge snapshot,
 * taken at disbursement. Only the fields that are ever snapshotted are exposed here; everything that stays live
 * regardless of snapshot (name, currency, tax group, GL account) is read through {@link #getCharge()}.
 */
public interface ChargeConfiguration {

    /** The {@code m_charge} row this configuration belongs to; never {@code null}, always the real persisted entity. */
    Charge getCharge();

    BigDecimal getAmount();

    Integer getChargeTimeType();

    Integer getChargeCalculation();

    Integer getChargePaymentMode();

    boolean isPenalty();

    BigDecimal getMinCap();

    BigDecimal getMaxCap();

    Integer feeFrequency();

    Integer feeInterval();

    ChargeAmortizationPeriodType getAmortizationPeriodType();

    Integer getAmortizationDays();

    ChargeAmortizationCalculationType getAmortizationCalculationType();

    ChargeAmortizationIncomeType getAmortizationIncomeType();

    default Long getChargeId() {
        return getCharge().getId();
    }

    default String getChargeName() {
        return getCharge().getName();
    }

    default String getCurrencyCode() {
        return getCharge().getCurrencyCode();
    }

    default boolean isOverdueInstallment() {
        return ChargeTimeType.OVERDUE_INSTALLMENT.getValue().equals(getChargeTimeType());
    }

    default boolean isDownPaymentCharge() {
        return ChargeTimeType.DOWN_PAYMENT.getValue().equals(getChargeTimeType());
    }
}
