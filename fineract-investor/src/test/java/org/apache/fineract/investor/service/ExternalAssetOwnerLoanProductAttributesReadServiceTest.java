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
package org.apache.fineract.investor.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.investor.data.ExternalTransferLoanProductAttributesData;
import org.apache.fineract.investor.data.ExternalTransferLoanProductAttributesTemplateData;
import org.apache.fineract.investor.data.attribute.ExcludedTransactionTypesExternalAssetOwnerLoanProductAttribute;
import org.apache.fineract.investor.domain.ExternalAssetOwnerLoanProductAttributes;
import org.apache.fineract.investor.domain.ExternalAssetOwnerLoanProductAttributesRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.fineract.portfolio.loanproduct.exception.LoanProductNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

@ExtendWith(MockitoExtension.class)
public class ExternalAssetOwnerLoanProductAttributesReadServiceTest {

    @Mock
    private ExternalAssetOwnerLoanProductAttributesRepository externalAssetOwnerLoanProductAttributesRepository;

    @Mock
    private LoanProductRepository loanProductRepository;

    @Mock
    private ExternalAssetOwnerLoanProductAttributesMapper mapper;

    private ExternalAssetOwnerLoanProductAttributesReadService underTest;

    private static final int OFFSET = 0;

    private static final int LIMIT = 100;

    @BeforeEach
    public void setUp() {
        underTest = new ExternalAssetOwnerLoanProductAttributesReadServiceImpl(externalAssetOwnerLoanProductAttributesRepository,
                loanProductRepository, mapper, new ExternalAssetOwnerLoanProductAttributeProvider());
    }

    @ParameterizedTest
    @MethodSource("testRetrieveAllLoanProductAttributesByLoanProductIdDataProvider")
    public void testRetrieveAllLoanProductAttributesByLoanProductId(Long loanProductId, String attributeKey) {
        // given
        ExternalAssetOwnerLoanProductAttributes attributes = Mockito.mock(ExternalAssetOwnerLoanProductAttributes.class);
        ExternalTransferLoanProductAttributesData data = Mockito.mock(ExternalTransferLoanProductAttributesData.class);
        PageRequest pageRequest = PageRequest.of(OFFSET, LIMIT, Sort.by("id").ascending());
        org.springframework.data.domain.Page<ExternalAssetOwnerLoanProductAttributes> attributesPage = new PageImpl<>(List.of(attributes),
                pageRequest, 1);

        when(externalAssetOwnerLoanProductAttributesRepository
                .findAll(ArgumentMatchers.<Specification<ExternalAssetOwnerLoanProductAttributes>>any(), eq(pageRequest)))
                .thenReturn(attributesPage);
        when(loanProductRepository.existsById(loanProductId)).thenReturn(true);
        when(mapper.mapLoanProductAttributes(attributes)).thenReturn(data);

        // when
        Page<ExternalTransferLoanProductAttributesData> result = underTest.retrieveAllLoanProductAttributesByLoanProductId(loanProductId,
                attributeKey);

        // then
        assertEquals(1, result.getTotalFilteredRecords());
        assertEquals(data, result.getPageItems().getFirst());
        verify(loanProductRepository, times(1)).existsById(loanProductId);
        verify(mapper, times(1)).mapLoanProductAttributes(attributes);
    }

    @Test
    public void testRetrieveExternalAssetOwnerLoanProductAttributesTemplate() {
        // when
        List<ExternalTransferLoanProductAttributesTemplateData> result = underTest
                .retrieveExternalAssetOwnerLoanProductAttributesTemplate();

        // then
        // verify available attribute size
        assertEquals(4, result.size());

        // verify SETTLEMENT_MODEL
        ExternalTransferLoanProductAttributesTemplateData settlementModel = result.stream()
                .filter(attribute -> "SETTLEMENT_MODEL".equals(attribute.getAttributeKey())).findFirst().orElseThrow();
        assertEquals(List.of("DEFAULT_SETTLEMENT", "DELAYED_SETTLEMENT"), settlementModel.getAttributeValues());
        assertFalse(settlementModel.isMultiValue());

        // verify EXCLUDED_TRANSACTION_TYPES
        ExternalTransferLoanProductAttributesTemplateData excludedTransactionTypes = result.stream()
                .filter(attribute -> ExcludedTransactionTypesExternalAssetOwnerLoanProductAttribute.ATTRIBUTE_KEY
                        .equals(attribute.getAttributeKey()))
                .findFirst().orElseThrow();
        assertTrue(excludedTransactionTypes.isMultiValue());
        assertEquals(Arrays.stream(LoanTransactionType.values()).filter(type -> !LoanTransactionType.INVALID.equals(type)).map(Enum::name)
                .toList(), excludedTransactionTypes.getAttributeValues());

        // verify CAPITALIZED_INCOME_AMORTIZATION_STRATEGY
        ExternalTransferLoanProductAttributesTemplateData capitalizedIncomeAmortizationStrategy = result.stream()
                .filter(attribute -> "CAPITALIZED_INCOME_AMORTIZATION_STRATEGY".equals(attribute.getAttributeKey())).findFirst()
                .orElseThrow();
        assertEquals(List.of("DEFERRED", "IMMEDIATE"), capitalizedIncomeAmortizationStrategy.getAttributeValues());
        assertFalse(capitalizedIncomeAmortizationStrategy.isMultiValue());

        // verify BUY_DOWN_FEE_AMORTIZATION_STRATEGY
        ExternalTransferLoanProductAttributesTemplateData buyDownFeeAmortizationStrategy = result.stream()
                .filter(attribute -> "BUY_DOWN_FEE_AMORTIZATION_STRATEGY".equals(attribute.getAttributeKey())).findFirst().orElseThrow();
        assertEquals(List.of("DEFERRED", "IMMEDIATE"), buyDownFeeAmortizationStrategy.getAttributeValues());
        assertFalse(buyDownFeeAmortizationStrategy.isMultiValue());
    }

    @Test
    public void testRetrieveAllLoanProductAttributesByLoanProductIdAndInvalidAttributeKey() {
        // given
        Long loanProductId = 1L;
        ExternalAssetOwnerLoanProductAttributes attributes = Mockito.mock(ExternalAssetOwnerLoanProductAttributes.class);
        PageRequest pageRequest = PageRequest.of(OFFSET, LIMIT, Sort.by("id").ascending());
        org.springframework.data.domain.Page<ExternalAssetOwnerLoanProductAttributes> attributesPage = new PageImpl<>(List.of(attributes),
                pageRequest, 0);

        when(externalAssetOwnerLoanProductAttributesRepository
                .findAll(ArgumentMatchers.<Specification<ExternalAssetOwnerLoanProductAttributes>>any(), eq(pageRequest)))
                .thenReturn(attributesPage);
        when(loanProductRepository.existsById(loanProductId)).thenReturn(true);
        when(mapper.mapLoanProductAttributes(attributes)).thenReturn(null);

        // when
        Page<ExternalTransferLoanProductAttributesData> result = underTest.retrieveAllLoanProductAttributesByLoanProductId(loanProductId,
                "BAD_KEY");

        // then
        assertEquals(1, result.getTotalFilteredRecords());
        assertNull(result.getPageItems().getFirst());
        verify(externalAssetOwnerLoanProductAttributesRepository, times(1))
                .findAll(ArgumentMatchers.<Specification<ExternalAssetOwnerLoanProductAttributes>>any(), eq(pageRequest));
        verify(loanProductRepository, times(1)).existsById(loanProductId);
        verify(mapper, times(1)).mapLoanProductAttributes(attributes);
    }

    @Test
    public void testRetrieveLoanProductAttributesDataByLoanProductIdIllegalArgument() {
        // given

        // when
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> underTest.retrieveAllLoanProductAttributesByLoanProductId(null, null));

        // then
        assertEquals("At least one of the following parameters must be provided: loanProductId", exception.getMessage());
        verifyNoInteractions(externalAssetOwnerLoanProductAttributesRepository);
        verifyNoInteractions(loanProductRepository);
        verifyNoInteractions(mapper);
    }

    @Test
    public void testRetrieveLoanProductAttributesDataByLoanProductIdNotFound() {
        // given
        Long loanProductId = 1L;
        when(loanProductRepository.existsById(loanProductId)).thenReturn(false);

        // when
        LoanProductNotFoundException exception = assertThrows(LoanProductNotFoundException.class,
                () -> underTest.retrieveAllLoanProductAttributesByLoanProductId(loanProductId, null));

        // then
        assertEquals("Loan product with identifier 1 does not exist", exception.getMessage());
        verify(loanProductRepository, times(1)).existsById(loanProductId);
        verifyNoInteractions(externalAssetOwnerLoanProductAttributesRepository);
        verifyNoInteractions(mapper);
    }

    /**
     * The cache key holds the loan product id and the attribute key. Concatenated with nothing in between, loan product
     * 1 with attribute key "23" and loan product 12 with attribute key "3" both key on "123", and the read path does
     * not reject a numeric attribute key.
     */
    @Test
    void theCacheKeyKeepsTheLoanProductIdApartFromTheAttributeKey() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        try {
            final String first = cacheKey(Map.of("loanProductId", 1L, "attributeKey", "23"));
            final String second = cacheKey(Map.of("loanProductId", 12L, "attributeKey", "3"));

            assertEquals(2, Stream.of(first, second).collect(Collectors.toSet()).size(),
                    "two different requests must not share a key: " + first);
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    private static String cacheKey(final Map<String, Object> arguments) {
        final Method method = Arrays.stream(ExternalAssetOwnerLoanProductAttributesReadServiceImpl.class.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals("retrieveAllLoanProductAttributesByLoanProductId")
                        && candidate.isAnnotationPresent(Cacheable.class))
                .findFirst().orElseThrow(() -> new AssertionError("retrieveAllLoanProductAttributesByLoanProductId is not cached"));
        final StandardEvaluationContext evaluationContext = new StandardEvaluationContext();
        arguments.forEach(evaluationContext::setVariable);
        return new SpelExpressionParser().parseExpression(method.getAnnotation(Cacheable.class).key()).getValue(evaluationContext,
                String.class);
    }

    private static Stream<Arguments> testRetrieveAllLoanProductAttributesByLoanProductIdDataProvider() {
        return Stream.of(Arguments.of(1L, "CAPITALIZED_INCOME_AMORTIZATION_STRATEGY"), Arguments.of(1L, "SETTLEMENT_MODEL"),
                Arguments.of(1L, null));
    }
}
