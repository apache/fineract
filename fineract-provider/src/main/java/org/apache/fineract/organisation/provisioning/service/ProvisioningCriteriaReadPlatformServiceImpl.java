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
package org.apache.fineract.organisation.provisioning.service;

import static org.apache.fineract.query.QMAppuser.mAppuser;
import static org.apache.fineract.query.QMProvisionCategory.mProvisionCategory;
import static org.apache.fineract.query.QMProvisioningCriteria.mProvisioningCriteria;
import static org.apache.fineract.query.QMProvisioningCriteriaDefinition.mProvisioningCriteriaDefinition;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.data.GLAccountData;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCategoryData;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCriteriaData;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCriteriaDefinitionData;
import org.apache.fineract.organisation.provisioning.exception.ProvisioningCriteriaNotFoundException;
import org.apache.fineract.portfolio.loanproduct.data.LoanProductData;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.query.QAccGlAccount;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class ProvisioningCriteriaReadPlatformServiceImpl implements ProvisioningCriteriaReadPlatformService {

    protected final JdbcTemplate jdbcTemplate;
    protected final ProvisioningCategoryReadPlatformService provisioningCategoryReadPlatformService;
    protected final LoanProductReadPlatformService loanProductReadPlatformService;
    protected final GLAccountReadPlatformService glAccountReadPlatformService;
    protected final LoanProductReadPlatformService loanProductReaPlatformService;
    protected final SQLQueryFactory queryFactory;

    // acc_gl_account is joined twice, so each join needs its own alias.
    private static final QAccGlAccount LIABILITY_ACCOUNT = new QAccGlAccount("lia");
    private static final QAccGlAccount EXPENSE_ACCOUNT = new QAccGlAccount("expe");

    @Override
    public ProvisioningCriteriaData retrievePrivisiongCriteriaTemplate() {
        boolean onlyActive = true;
        final Collection<ProvisioningCategoryData> categories = this.provisioningCategoryReadPlatformService
                .retrieveAllProvisionCategories();
        final Collection<LoanProductData> allLoanProducts = this.loanProductReadPlatformService
                .retrieveAllLoanProductsForLookup(onlyActive);
        final Collection<GLAccountData> glAccounts = this.glAccountReadPlatformService.retrieveAllEnabledDetailGLAccounts();
        return ProvisioningCriteriaData.toTemplate(constructCriteriaTemplate(categories), allLoanProducts, glAccounts);
    }

    @Override
    public ProvisioningCriteriaData retrievePrivisiongCriteriaTemplate(ProvisioningCriteriaData data) {
        boolean onlyActive = true;
        final Collection<ProvisioningCategoryData> categories = this.provisioningCategoryReadPlatformService
                .retrieveAllProvisionCategories();
        final Collection<LoanProductData> allLoanProducts = this.loanProductReadPlatformService
                .retrieveAllLoanProductsForLookup(onlyActive);
        final Collection<GLAccountData> glAccounts = this.glAccountReadPlatformService.retrieveAllEnabledDetailGLAccounts();
        return ProvisioningCriteriaData.toTemplate(data, constructCriteriaTemplate(categories), allLoanProducts, glAccounts);
    }

    private Collection<ProvisioningCriteriaDefinitionData> constructCriteriaTemplate(Collection<ProvisioningCategoryData> categories) {
        List<ProvisioningCriteriaDefinitionData> definitions = new ArrayList<>();
        for (ProvisioningCategoryData data : categories) {
            definitions.add(ProvisioningCriteriaDefinitionData.template(data.getId(), data.getCategoryName()));
        }
        return definitions;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProvisioningCriteriaData> retrieveAllProvisioningCriterias() {
        return queryFactory.select(mProvisioningCriteria.id, mProvisioningCriteria.criteriaName, mAppuser.username)
                .from(mProvisioningCriteria).leftJoin(mAppuser).on(mProvisioningCriteria.createdbyId.eq(mAppuser.id)).fetch().stream()
                .map(row -> ProvisioningCriteriaData.toLookup(row.get(mProvisioningCriteria.id),
                        row.get(mProvisioningCriteria.criteriaName), row.get(mAppuser.username)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProvisioningCriteriaData retrieveProvisioningCriteria(Long criteriaId) {
        try {
            String criteriaName = retrieveCriteriaName(criteriaId);
            Collection<LoanProductData> loanProducts = loanProductReaPlatformService.retrieveAllLoanProductsForLookup(
                    "select product_id from m_loanproduct_provisioning_mapping where m_loanproduct_provisioning_mapping.criteria_id="
                            + criteriaId);
            List<ProvisioningCriteriaDefinitionData> definitions = retrieveProvisioningDefinitions(criteriaId);
            return ProvisioningCriteriaData.toLookup(criteriaId, criteriaName, loanProducts, definitions);
        } catch (EmptyResultDataAccessException e) {
            throw new ProvisioningCriteriaNotFoundException(criteriaId, e);
        }

    }

    private List<ProvisioningCriteriaDefinitionData> retrieveProvisioningDefinitions(Long criteriaId) {
        return queryFactory
                .select(mProvisioningCriteriaDefinition.id, mProvisioningCriteriaDefinition.categoryId, mProvisionCategory.categoryName,
                        mProvisioningCriteriaDefinition.minAge, mProvisioningCriteriaDefinition.maxAge,
                        mProvisioningCriteriaDefinition.provisionPercentage, mProvisioningCriteriaDefinition.liabilityAccount,
                        LIABILITY_ACCOUNT.glCode, LIABILITY_ACCOUNT.name, mProvisioningCriteriaDefinition.expenseAccount,
                        EXPENSE_ACCOUNT.glCode, EXPENSE_ACCOUNT.name) //
                .from(mProvisioningCriteriaDefinition) //
                .leftJoin(LIABILITY_ACCOUNT).on(LIABILITY_ACCOUNT.id.eq(mProvisioningCriteriaDefinition.liabilityAccount)) //
                .leftJoin(EXPENSE_ACCOUNT).on(EXPENSE_ACCOUNT.id.eq(mProvisioningCriteriaDefinition.expenseAccount)) //
                .leftJoin(mProvisionCategory).on(mProvisionCategory.id.eq(mProvisioningCriteriaDefinition.categoryId)) //
                .where(mProvisioningCriteriaDefinition.criteriaId.eq(criteriaId)) //
                .fetch().stream().map(ProvisioningCriteriaReadPlatformServiceImpl::toDefinition).toList();
    }

    private static ProvisioningCriteriaDefinitionData toDefinition(final Tuple row) {
        // Keep the old ResultSet defaults: getLong gave 0 for NULL.
        return new ProvisioningCriteriaDefinitionData().setId(zeroIfNull(row.get(mProvisioningCriteriaDefinition.id)))
                .setCategoryId(zeroIfNull(row.get(mProvisioningCriteriaDefinition.categoryId)))
                .setCategoryName(row.get(mProvisionCategory.categoryName))
                .setMinAge(zeroIfNull(row.get(mProvisioningCriteriaDefinition.minAge)))
                .setMaxAge(zeroIfNull(row.get(mProvisioningCriteriaDefinition.maxAge)))
                .setProvisioningPercentage(row.get(mProvisioningCriteriaDefinition.provisionPercentage))
                .setLiabilityAccount(zeroIfNull(row.get(mProvisioningCriteriaDefinition.liabilityAccount)))
                .setLiabilityCode(row.get(LIABILITY_ACCOUNT.glCode)).setLiabilityName(row.get(LIABILITY_ACCOUNT.name))
                .setExpenseAccount(zeroIfNull(row.get(mProvisioningCriteriaDefinition.expenseAccount)))
                .setExpenseCode(row.get(EXPENSE_ACCOUNT.glCode)).setExpenseName(row.get(EXPENSE_ACCOUNT.name));
    }

    private static Long zeroIfNull(final Long value) {
        return value == null ? 0L : value;
    }

    private String retrieveCriteriaName(Long criteriaId) {
        ProvisioningCriteriaNameRowMapper rowMapper = new ProvisioningCriteriaNameRowMapper();
        final String sql = "select " + rowMapper.schema() + " from m_provisioning_criteria pc where pc.id = ?";
        return this.jdbcTemplate.queryForObject(sql, rowMapper, new Object[] { criteriaId }); // NOSONAR
    }

    private static final class ProvisioningCriteriaNameRowMapper implements RowMapper<String> {

        @Override
        public String mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {
            return rs.getString("criteriaName");
        }

        private String schema() {
            return " pc.criteria_name as criteriaName";
        }
    }
}
