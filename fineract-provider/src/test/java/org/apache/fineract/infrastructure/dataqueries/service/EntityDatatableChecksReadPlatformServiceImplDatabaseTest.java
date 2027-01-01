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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.apache.fineract.query.QMEntityDatatableCheck.mEntityDatatableCheck;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.apache.fineract.query.QMSavingsProduct.mSavingsProduct;
import static org.apache.fineract.query.QXRegisteredTable.xRegisteredTable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.data.StringEnumOptionData;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.EntityDataTableChecksData;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecksRepository;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.portfolio.savings.service.SavingsProductReadPlatformService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(EntityDatatableChecksReadPlatformServiceImpl.class)
@MockitoBean(types = { DatabaseSpecificSQLGenerator.class, EntityDatatableChecksRepository.class, DatatableReadService.class,
        LoanProductReadPlatformService.class, SavingsProductReadPlatformService.class })
class EntityDatatableChecksReadPlatformServiceImplDatabaseTest extends QuerydslDatabaseTest {

    private static final long PRODUCT_ID = 41001L;
    private static final String LOAN = "m_loan";
    private static final String SAVINGS = "m_savings_account";
    private static final String OTHER = "unknown_entity";
    private static final StringEnumOptionData LOAN_DATA = new StringEnumOptionData("LOAN", LOAN, "Loan");
    private static final EnumOptionData CREATE = new EnumOptionData(100L, "statusEnum.create", "CREATE");
    private static final EnumOptionData APPROVE = new EnumOptionData(200L, "statusEnum.approve", "APPROVE");
    private static final EntityDataTableChecksData LOAN_CREATE = new EntityDataTableChecksData(41001, LOAN, LOAN_DATA, CREATE,
            "loan_checks", true, PRODUCT_ID, "Check loan");
    private static final EntityDataTableChecksData LOAN_APPROVE = new EntityDataTableChecksData(41002, LOAN, LOAN_DATA, APPROVE,
            "loan_checks", false, PRODUCT_ID, "Check loan");
    private static final EntityDataTableChecksData SAVINGS_CREATE = new EntityDataTableChecksData(41003, SAVINGS,
            new StringEnumOptionData("SAVINGS", SAVINGS, "Savings Account"), CREATE, "savings_checks", false, PRODUCT_ID, "Check savings");
    private static final EntityDataTableChecksData MISSING_PRODUCT = new EntityDataTableChecksData(41004, LOAN, LOAN_DATA, CREATE,
            "loan_checks", false, 41002L, null);
    private static final EntityDataTableChecksData NO_PRODUCT = new EntityDataTableChecksData(41005, LOAN, LOAN_DATA, APPROVE,
            "loan_checks", false, null, null);
    private static final EntityDataTableChecksData UNKNOWN = new EntityDataTableChecksData(41006, OTHER,
            new StringEnumOptionData(OTHER, OTHER, OTHER), null, "other_checks", false, PRODUCT_ID, null);

    private final EntityDatatableChecksReadService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @BeforeAll
    void createFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.insert(mProductLoan).set(mProductLoan.id, PRODUCT_ID).set(mProductLoan.shortName, "CKLN")
                    .set(mProductLoan.name, "Check loan").set(mProductLoan.currencyCode, "USD").set(mProductLoan.currencyDigits, 2)
                    .set(mProductLoan.interestMethodEnum, 0).set(mProductLoan.repayEvery, 1)
                    .set(mProductLoan.repaymentPeriodFrequencyEnum, 2).set(mProductLoan.numberOfRepayments, 1)
                    .set(mProductLoan.amortizationMethodEnum, 1).set(mProductLoan.accountingType, 1).execute();
            queryFactory.insert(mSavingsProduct).set(mSavingsProduct.id, PRODUCT_ID).set(mSavingsProduct.shortName, "CKSV")
                    .set(mSavingsProduct.name, "Check savings").set(mSavingsProduct.currencyCode, "USD")
                    .set(mSavingsProduct.currencyDigits, 2).set(mSavingsProduct.nominalAnnualInterestRate, BigDecimal.ZERO)
                    .set(mSavingsProduct.interestCompoundingPeriodEnum, 1).set(mSavingsProduct.interestCalculationTypeEnum, 1)
                    .set(mSavingsProduct.interestCalculationDaysInYearTypeEnum, 365).set(mSavingsProduct.accountingType, 1).execute();
            register("loan_checks", LOAN);
            register("savings_checks", SAVINGS);
            register("other_checks", OTHER);
            insertCheck(41001, LOAN, "loan_checks", 100, true, PRODUCT_ID);
            insertCheck(41002, LOAN, "loan_checks", 200, false, PRODUCT_ID);
            insertCheck(41003, SAVINGS, "savings_checks", 100, false, PRODUCT_ID);
            insertCheck(41004, LOAN, "loan_checks", 100, false, 41002L);
            insertCheck(41005, LOAN, "loan_checks", 200, false, null);
            insertCheck(41006, OTHER, "other_checks", 999, false, PRODUCT_ID);
        });
    }

    @AfterAll
    void removeFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mEntityDatatableCheck).where(mEntityDatatableCheck.id.in(41001, 41002, 41003, 41004, 41005, 41006))
                    .execute();
            queryFactory.delete(xRegisteredTable)
                    .where(xRegisteredTable.registeredTableName.in("loan_checks", "savings_checks", "other_checks")).execute();
            queryFactory.delete(mSavingsProduct).where(mSavingsProduct.id.eq(PRODUCT_ID)).execute();
            queryFactory.delete(mProductLoan).where(mProductLoan.id.eq(PRODUCT_ID)).execute();
        });
    }

    @Test
    void mapsEveryCheckAndSelectsTheProductByEntity() {
        assertChecks(null, null, null, LOAN_CREATE, LOAN_APPROVE, SAVINGS_CREATE, MISSING_PRODUCT, NO_PRODUCT, UNKNOWN);
    }

    @Test
    void filtersByEntityAndProductIndependentlyWithoutStatus() {
        assertChecks(null, LOAN, null, LOAN_CREATE, LOAN_APPROVE, MISSING_PRODUCT, NO_PRODUCT);
        assertChecks(null, null, PRODUCT_ID, LOAN_CREATE, LOAN_APPROVE, SAVINGS_CREATE, UNKNOWN);
        assertChecks(null, LOAN, PRODUCT_ID, LOAN_CREATE, LOAN_APPROVE);
        assertChecks(null, "", null);
        assertChecks(null, null, 0L);
    }

    @Test
    void combinesStatusWithEachOptionalFilter() {
        assertChecks(100, null, null, LOAN_CREATE, SAVINGS_CREATE, MISSING_PRODUCT);
        assertChecks(100, LOAN, null, LOAN_CREATE, MISSING_PRODUCT);
        assertChecks(100, null, PRODUCT_ID, LOAN_CREATE, SAVINGS_CREATE);
        assertChecks(100, LOAN, PRODUCT_ID, LOAN_CREATE);
        assertChecks(200, SAVINGS, PRODUCT_ID);
    }

    @Test
    void countsAllFilteredRowsEvenWhenThePageIsPartialOrEmpty() {
        assertLoanPage(2, 0, 2);
        assertLoanPage(3, 3, 1);
        assertLoanPage(2, 5, 0);
        assertLoanPage(null, 5, 4);
        assertLoanPage(0, 5, 4);
        assertLoanPage(-1, 5, 4);
    }

    @Test
    void negativeOffsetFailsOnlyWithAPositiveLimit() {
        assertLoanPage(null, -1, 4);
        final SearchParameters parameters = SearchParameters.builder().limit(1).offset(-1).build();
        assertThrows(IllegalArgumentException.class, () -> service.retrieveAll(parameters, 100, null, null));
    }

    @Test
    void readsUncommittedChecksInTheCallerTransaction() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertCheck(41007, SAVINGS, "savings_checks", 200, false, PRODUCT_ID);
            assertChecks(200, SAVINGS, PRODUCT_ID,
                    new EntityDataTableChecksData(41007, SAVINGS, new StringEnumOptionData("SAVINGS", SAVINGS, "Savings Account"), APPROVE,
                            "savings_checks", false, PRODUCT_ID, "Check savings"));
            status.setRollbackOnly();
        });
        assertChecks(200, SAVINGS, PRODUCT_ID);
    }

    private void assertLoanPage(final Integer limit, final Integer offset, final int size) {
        final SearchParameters parameters = SearchParameters.builder().limit(limit).offset(offset).build();
        final Page<EntityDataTableChecksData> page = service.retrieveAll(parameters, null, LOAN, null);
        assertThat(page.getTotalFilteredRecords()).isEqualTo(4);
        assertThat(page.getPageItems()).hasSize(size).extracting("id").doesNotHaveDuplicates().isSubsetOf(41001L, 41002L, 41004L, 41005L);
    }

    private void assertChecks(final Integer status, final String entity, final Long productId,
            final EntityDataTableChecksData... expected) {
        final Page<EntityDataTableChecksData> page = service.retrieveAll(SearchParameters.builder().build(), status, entity, productId);
        assertThat(page.getTotalFilteredRecords()).isEqualTo(expected.length);
        assertThat(page.getPageItems()).usingRecursiveFieldByFieldElementComparator().containsExactlyInAnyOrder(expected);
    }

    private void register(final String name, final String entity) {
        queryFactory.insert(xRegisteredTable).set(xRegisteredTable.registeredTableName, name)
                .set(xRegisteredTable.applicationTableName, entity).execute();
    }

    private void insertCheck(final int id, final String entity, final String table, final int status, final boolean systemDefined,
            final Long productId) {
        queryFactory.insert(mEntityDatatableCheck).set(mEntityDatatableCheck.id, id).set(mEntityDatatableCheck.applicationTableName, entity)
                .set(mEntityDatatableCheck.xRegisteredTableName, table).set(mEntityDatatableCheck.statusEnum, status)
                .set(mEntityDatatableCheck.systemDefined, systemDefined).set(mEntityDatatableCheck.productId, productId).execute();
    }
}
