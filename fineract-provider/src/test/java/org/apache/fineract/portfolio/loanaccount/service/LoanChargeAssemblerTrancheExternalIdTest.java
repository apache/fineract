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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeRepositoryWrapper;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanChargeAssemblerTrancheExternalIdTest {

    private static final Long PRODUCT_ID = 7L;
    private static final Long CHARGE_ID = 11L;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    @Mock
    private ChargeRepositoryWrapper chargeRepository;
    @Mock
    private LoanChargeRepository loanChargeRepository;
    @Mock
    private LoanProductRepository loanProductRepository;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @Mock
    private LoanChargeService loanChargeService;
    @Mock
    private LoanProduct loanProduct;
    @Mock
    private Charge charge;

    private final List<ExternalId> createdWith = new ArrayList<>();
    private LoanChargeAssembler assembler;

    @BeforeEach
    void setUp() {
        assembler = new LoanChargeAssembler(new FromJsonHelper(), chargeRepository, loanChargeRepository, loanProductRepository,
                new ExternalIdFactory(configurationDomainService), loanChargeService);
        when(loanProductRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(loanProduct));
        when(loanProduct.isMultiDisburseLoan()).thenReturn(true);
        when(chargeRepository.findOneWithNotFoundDetection(CHARGE_ID)).thenReturn(charge);
        lenient().when(configurationDomainService.isExternalIdAutoGenerationEnabled()).thenReturn(true);
        lenient().when(loanChargeService.create(eq(null), eq(charge), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    createdWith.add(invocation.getArgument(10));
                    return mock(LoanCharge.class);
                });
    }

    @Test
    void eachTrancheChargeGetsItsOwnGeneratedExternalIdWhenNoneIsSent() {
        when(charge.getChargeTimeType()).thenReturn(ChargeTimeType.TRANCHE_DISBURSEMENT.getValue());

        Set<LoanCharge> charges = assembler.fromParsedJson(request(null), twoTranches("01 October 2026", "01 November 2026"));

        assertEquals(2, charges.size());
        assertEquals(2, createdWith.size());
        assertFalse(createdWith.get(0).isEmpty());
        assertFalse(createdWith.get(1).isEmpty());
        assertNotEquals(createdWith.get(0), createdWith.get(1));
    }

    @Test
    void theFirstTrancheChargeKeepsTheSentExternalIdAndTheOthersGetAGeneratedOne() {
        when(charge.getChargeTimeType()).thenReturn(ChargeTimeType.TRANCHE_DISBURSEMENT.getValue());

        assembler.fromParsedJson(request("fee-ext-1"),
                List.of(tranche("01 October 2026", "1000"), tranche("01 November 2026", "1000"), tranche("01 December 2026", "1000")));

        assertEquals(3, createdWith.size());
        assertEquals("fee-ext-1", createdWith.get(0).getValue());
        assertNotEquals("fee-ext-1", createdWith.get(1).getValue());
        assertNotEquals("fee-ext-1", createdWith.get(2).getValue());
        assertNotEquals(createdWith.get(1), createdWith.get(2));
        assertFalse(createdWith.get(1).isEmpty());
    }

    @Test
    void aDisbursementChargeMatchedToSeveralTranchesGetsAnExternalIdPerTranche() {
        when(charge.getChargeTimeType()).thenReturn(ChargeTimeType.DISBURSEMENT.getValue());

        assembler.fromParsedJson(request("fee-ext-2"), twoTranches("01 October 2026", "01 October 2026"));

        assertEquals(2, createdWith.size());
        assertEquals("fee-ext-2", createdWith.get(0).getValue());
        assertNotEquals(createdWith.get(0), createdWith.get(1));
        assertFalse(createdWith.get(1).isEmpty());
    }

    @Test
    void aDisbursementChargeOnOneTrancheKeepsTheSentExternalId() {
        when(charge.getChargeTimeType()).thenReturn(ChargeTimeType.DISBURSEMENT.getValue());

        assembler.fromParsedJson(request("fee-ext-3"), twoTranches("01 October 2026", "01 November 2026"));

        assertEquals(1, createdWith.size());
        assertEquals("fee-ext-3", createdWith.get(0).getValue());
    }

    @Test
    void withoutAutoGenerationTheOtherTranchesHaveNoExternalId() {
        when(configurationDomainService.isExternalIdAutoGenerationEnabled()).thenReturn(false);
        when(charge.getChargeTimeType()).thenReturn(ChargeTimeType.TRANCHE_DISBURSEMENT.getValue());

        assembler.fromParsedJson(request("fee-ext-4"), twoTranches("01 October 2026", "01 November 2026"));

        assertEquals("fee-ext-4", createdWith.get(0).getValue());
        assertTrue(createdWith.get(1).isEmpty());
    }

    private static JsonElement request(String externalId) {
        String sentExternalId = externalId == null ? "" : ",\"externalId\":\"" + externalId + "\"";
        String charge = "{\"chargeId\":" + CHARGE_ID + ",\"amount\":10" + sentExternalId + "}";
        return JsonParser.parseString("{\"productId\":" + PRODUCT_ID + ",\"principal\":3000,\"numberOfRepayments\":12,"
                + "\"dateFormat\":\"dd MMMM yyyy\",\"locale\":\"en\",\"expectedDisbursementDate\":\"01 October 2026\","
                + "\"disbursementData\":[{\"expectedDisbursementDate\":\"01 October 2026\",\"principal\":2000},"
                + "{\"expectedDisbursementDate\":\"01 November 2026\",\"principal\":1000}],\"charges\":[" + charge + "]}");
    }

    private static List<LoanDisbursementDetails> twoTranches(String first, String second) {
        return List.of(tranche(first, "2000"), tranche(second, "1000"));
    }

    private static LoanDisbursementDetails tranche(String date, String principal) {
        LoanDisbursementDetails detail = mock(LoanDisbursementDetails.class);
        lenient().when(detail.expectedDisbursementDateAsLocalDate()).thenReturn(LocalDate.parse(date, DATE_FORMAT));
        lenient().when(detail.getPrincipal()).thenReturn(new BigDecimal(principal));
        return detail;
    }
}
