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
package org.apache.fineract.infrastructure.core.jersey.serializer;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Collection;
import java.util.Map;
import org.apache.fineract.accounting.producttoaccountmapping.data.ChargeToGLAccountMapper;
import org.apache.fineract.portfolio.charge.data.ChargeData;
import org.apache.fineract.portfolio.loanaccount.data.LoanTermVariationsData;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.data.LoanRescheduleRequestData;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductBorrowerCycleVariationData;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductInterestRecalculationData;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductConfigurableAttributes;
import org.apache.fineract.portfolio.shareproducts.data.ShareProductData;

/** Runtime-only field visibility: keep the Gson response fields without adding them to the OpenAPI models. */
public final class LoanApiJacksonMixins {

    public static final Map<Class<?>, Class<?>> MIXINS = Map.of(LoanProductData.class, LoanProductDataMixin.class,
            LoanProductInterestRecalculationData.class, Fields.class, LoanProductConfigurableAttributes.class, Fields.class,
            LoanProductBorrowerCycleVariationData.class, Fields.class, LoanRescheduleRequestData.class, Fields.class,
            LoanTermVariationsData.class, Fields.class, ShareProductData.class, ShareProductDataMixin.class, ChargeToGLAccountMapper.class,
            ChargeToGLAccountMapperMixin.class);

    private LoanApiJacksonMixins() {}

    @JsonAutoDetect(fieldVisibility = Visibility.ANY, getterVisibility = Visibility.NONE, isGetterVisibility = Visibility.NONE, setterVisibility = Visibility.NONE, creatorVisibility = Visibility.NONE)
    private interface Fields {}

    @JsonAutoDetect(fieldVisibility = Visibility.ANY, getterVisibility = Visibility.NONE, isGetterVisibility = Visibility.NONE, setterVisibility = Visibility.NONE, creatorVisibility = Visibility.NONE)
    private abstract static class LoanProductDataMixin {

        @JsonIgnoreProperties("overdueInstallmentCharge")
        Collection<ChargeData> charges;

        @JsonIgnoreProperties("overdueInstallmentCharge")
        Collection<ChargeData> chargeOptions;

        @JsonIgnoreProperties("overdueInstallmentCharge")
        Collection<ChargeData> penaltyOptions;
    }

    @SuppressWarnings("UnusedMethod")
    private interface ShareProductDataMixin {

        @JsonIgnoreProperties("overdueInstallmentCharge")
        Collection<ChargeData> getCharges();

        @JsonIgnoreProperties("overdueInstallmentCharge")
        Collection<ChargeData> getChargeOptions();
    }

    @SuppressWarnings("UnusedMethod")
    private interface ChargeToGLAccountMapperMixin {

        @JsonIgnoreProperties("overdueInstallmentCharge")
        ChargeData getCharge();
    }
}
