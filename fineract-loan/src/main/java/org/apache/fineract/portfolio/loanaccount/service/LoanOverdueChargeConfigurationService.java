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

import java.util.List;
import java.util.Map;
import org.apache.fineract.portfolio.charge.domain.ChargeConfiguration;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;

/**
 * Resolves which overdue-installment charge configurations apply to a loan (FINERACT-3412).
 * <p>
 * Fail-closed: when the loan has a snapshot, the snapshot <em>is</em> the configuration — it defines both which overdue
 * charges apply and their values, so a charge added to the product after disbursement never reaches an
 * already-disbursed loan. Only a loan with no snapshot (disbursed before this feature shipped; no backfill) reads
 * through to the product's current configuration.
 */
public interface LoanOverdueChargeConfigurationService {

    /**
     * The overdue-installment charge configurations that apply to {@code loan}, in a stable order.
     */
    List<ChargeConfiguration> resolveOverdueChargeConfigurations(Loan loan);

    /**
     * Same set as {@link #resolveOverdueChargeConfigurations(Loan)}, keyed by {@code m_charge.id}.
     */
    Map<Long, ChargeConfiguration> resolveOverdueChargeConfigurationsByChargeId(Loan loan);
}
