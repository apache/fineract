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
package org.apache.fineract.infrastructure.creditbureau.service;

import static org.apache.fineract.query.QMCreditbureau.mCreditbureau;
import static org.apache.fineract.query.QMCreditbureauLoanproductMapping.mCreditbureauLoanproductMapping;
import static org.apache.fineract.query.QMOrganisationCreditbureau.mOrganisationCreditbureau;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauLoanProductMappingData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.exception.UnAuthenticatedUserException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(CreditBureauLoanProductMappingReadPlatformServiceImpl.class)
class CreditBureauLoanProductMappingByLoanProductIdDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 912_001L;
    private static final long ORGANISATION_ID = 912_002L;
    private static final long PRODUCT_ID = 912_003L;
    private static final long OTHER_PRODUCT_ID = 912_004L;
    private static final long MAPPING_ID = 912_005L;
    private static final long OTHER_MAPPING_ID = 912_006L;

    private final CreditBureauLoanProductMappingReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @MockitoBean
    private PlatformSecurityContext context;

    @BeforeAll
    void setUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.insert(mCreditbureau).set(mCreditbureau.id, BUREAU_ID).set(mCreditbureau.product, "Consumer report")
                    .set(mCreditbureau.name, "North Bureau").set(mCreditbureau.country, "Canada").set(mCreditbureau.implementationKey, "42")
                    .execute();
            insertOrganisation(ORGANISATION_ID, "North");
            insertProduct(PRODUCT_ID, "CBL1", "Business loan");
            insertProduct(OTHER_PRODUCT_ID, "CBL2", "Personal loan");
            queryFactory.insert(mCreditbureauLoanproductMapping).set(mCreditbureauLoanproductMapping.id, MAPPING_ID)
                    .set(mCreditbureauLoanproductMapping.organisationCreditbureauId, ORGANISATION_ID)
                    .set(mCreditbureauLoanproductMapping.loanProductId, PRODUCT_ID)
                    .set(mCreditbureauLoanproductMapping.isCreditcheckMandatory, true)
                    .set(mCreditbureauLoanproductMapping.skipCreditcheckInFailure, false)
                    .set(mCreditbureauLoanproductMapping.stalePeriod, 14).set(mCreditbureauLoanproductMapping.isActive, false).execute();
            insertMapping(OTHER_MAPPING_ID, ORGANISATION_ID, OTHER_PRODUCT_ID);
        });
    }

    @AfterAll
    void tearDown() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mCreditbureauLoanproductMapping).where(mCreditbureauLoanproductMapping.id.in(MAPPING_ID, OTHER_MAPPING_ID))
                    .execute();
            queryFactory.delete(mProductLoan).where(mProductLoan.id.in(PRODUCT_ID, OTHER_PRODUCT_ID)).execute();
            queryFactory.delete(mOrganisationCreditbureau).where(mOrganisationCreditbureau.id.eq(ORGANISATION_ID)).execute();
            queryFactory.delete(mCreditbureau).where(mCreditbureau.id.eq(BUREAU_ID)).execute();
        });
    }

    @Test
    void readsTheInactiveMappingForTheRequestedLoanProduct() {
        final CreditBureauLoanProductMappingData expected = CreditBureauLoanProductMappingData.instance(MAPPING_ID, ORGANISATION_ID,
                "North", "Consumer report - North Bureau - Canada", "Business loan", PRODUCT_ID, true, false, 14, false);
        assertEquals(expected, service.readMappingByLoanId(PRODUCT_ID));
    }

    @Test
    void defaultsNullFlagsAndStalePeriodToFalseAndZero() {
        final CreditBureauLoanProductMappingData expected = CreditBureauLoanProductMappingData.instance(OTHER_MAPPING_ID, ORGANISATION_ID,
                "North", "Consumer report - North Bureau - Canada", "Personal loan", OTHER_PRODUCT_ID, false, false, 0, false);
        assertEquals(expected, service.readMappingByLoanId(OTHER_PRODUCT_ID));
    }

    @ParameterizedTest
    @ValueSource(longs = { MAPPING_ID, 0L, -1L })
    void requiresOneMappingEvenForAnUnknownProduct(final long id) {
        final EmptyResultDataAccessException failure = assertThrows(EmptyResultDataAccessException.class,
                () -> service.readMappingByLoanId(id));
        assertEquals(1, failure.getExpectedSize());
        assertEquals(0, failure.getActualSize());
    }

    @Test
    void reportsAllMatchingOrganisationsForTheSameProduct() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertOrganisation(912_007L, "East");
            insertOrganisation(912_008L, "West");
            insertMapping(912_009L, 912_007L, PRODUCT_ID);
            insertMapping(912_010L, 912_008L, PRODUCT_ID);
            final IncorrectResultSizeDataAccessException failure = assertThrows(IncorrectResultSizeDataAccessException.class,
                    () -> service.readMappingByLoanId(PRODUCT_ID));
            assertEquals(1, failure.getExpectedSize());
            assertEquals(3, failure.getActualSize());
            status.setRollbackOnly();
        });
    }

    @Test
    void readsChangesInTheCallerTransactionUntilRollback() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.update(mCreditbureauLoanproductMapping).set(mCreditbureauLoanproductMapping.skipCreditcheckInFailure, true)
                    .where(mCreditbureauLoanproductMapping.id.eq(OTHER_MAPPING_ID)).execute();
            queryFactory.update(mCreditbureauLoanproductMapping).set(mCreditbureauLoanproductMapping.isActive, true)
                    .where(mCreditbureauLoanproductMapping.id.eq(MAPPING_ID)).execute();
            final CreditBureauLoanProductMappingData mapping = service.readMappingByLoanId(PRODUCT_ID);
            assertFalse(mapping.isSkipCrediCheckInFailure());
            assertTrue(mapping.isActive());
            assertTrue(service.readMappingByLoanId(OTHER_PRODUCT_ID).isSkipCrediCheckInFailure());
            status.setRollbackOnly();
        });
        assertFalse(service.readMappingByLoanId(PRODUCT_ID).isActive());
    }

    @Test
    void authenticatesBeforeLookingUpAnUnknownProduct() {
        when(context.authenticatedUser()).thenThrow(UnAuthenticatedUserException.class);
        assertThrows(UnAuthenticatedUserException.class, () -> service.readMappingByLoanId(-1L));
    }

    private void insertProduct(final long id, final String shortName, final String name) {
        queryFactory.insert(mProductLoan).set(mProductLoan.id, id).set(mProductLoan.shortName, shortName).set(mProductLoan.name, name)
                .set(mProductLoan.currencyCode, "USD").set(mProductLoan.currencyDigits, 2).set(mProductLoan.interestMethodEnum, 0)
                .set(mProductLoan.repayEvery, 1).set(mProductLoan.repaymentPeriodFrequencyEnum, 2).set(mProductLoan.numberOfRepayments, 1)
                .set(mProductLoan.amortizationMethodEnum, 1).set(mProductLoan.accountingType, 1).execute();
    }

    private void insertOrganisation(final long id, final String alias) {
        queryFactory.insert(mOrganisationCreditbureau).set(mOrganisationCreditbureau.id, id).set(mOrganisationCreditbureau.alias, alias)
                .set(mOrganisationCreditbureau.creditbureauId, BUREAU_ID).set(mOrganisationCreditbureau.isActive, true).execute();
    }

    private void insertMapping(final long id, final long organisationId, final long productId) {
        queryFactory.insert(mCreditbureauLoanproductMapping).set(mCreditbureauLoanproductMapping.id, id)
                .set(mCreditbureauLoanproductMapping.organisationCreditbureauId, organisationId)
                .set(mCreditbureauLoanproductMapping.loanProductId, productId).execute();
    }
}
