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
package org.apache.fineract.accounting.journalentry.data;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class LoanChargeDTO {

    private final Long chargeId;
    private final boolean penalty;
    private final boolean amortized;
    /** True when a non-deleted deferred-charge balance exists for the loan charge (receivable already booked). */
    private final boolean deferredReceivableBooked;

    public LoanChargeDTO(final Long chargeId, final boolean penalty) {
        this(chargeId, penalty, false, false);
    }

    public LoanChargeDTO(final Long chargeId, final boolean penalty, final boolean amortized) {
        this(chargeId, penalty, amortized, false);
    }
}
