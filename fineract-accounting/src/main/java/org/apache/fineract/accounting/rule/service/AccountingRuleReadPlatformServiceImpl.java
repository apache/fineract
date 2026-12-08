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
package org.apache.fineract.accounting.rule.service;

import static org.apache.fineract.query.QAccAccountingRule.accAccountingRule;
import static org.apache.fineract.query.QAccRuleTags.accRuleTags;
import static org.apache.fineract.query.QMCodeValue.mCodeValue;
import static org.apache.fineract.query.QMOffice.mOffice;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.Param;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.rule.data.AccountingRuleData;
import org.apache.fineract.accounting.rule.data.AccountingTagRuleData;
import org.apache.fineract.accounting.rule.domain.AccountingRuleProjection;
import org.apache.fineract.accounting.rule.domain.AccountingTagRuleProjection;
import org.apache.fineract.accounting.rule.exception.AccountingRuleNotFoundException;
import org.apache.fineract.query.QAccGlAccount;
import org.springframework.dao.support.DataAccessUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class AccountingRuleReadPlatformServiceImpl implements AccountingRuleReadPlatformService {

    private static final QAccGlAccount CREDIT_ACCOUNT = new QAccGlAccount("creditAccount");
    private static final QAccGlAccount DEBIT_ACCOUNT = new QAccGlAccount("debitAccount");

    protected final JdbcTemplate jdbcTemplate;
    protected final GLAccountReadPlatformService glAccountReadPlatformService;
    private final SQLQueryFactory queryFactory;

    @Override
    @Transactional(readOnly = true)
    public List<AccountingRuleData> retrieveAllAccountingRules(final String hierarchySearchString,
            final boolean isAssociationParametersExists) {
        final SQLQuery<AccountingRuleData> query = this.queryFactory
                .select(new AccountingRuleProjection(accAccountingRule, mOffice, DEBIT_ACCOUNT, CREDIT_ACCOUNT)).from(accAccountingRule)
                .innerJoin(mOffice).on(mOffice.id.eq(accAccountingRule.officeId)).leftJoin(CREDIT_ACCOUNT)
                .on(accAccountingRule.creditAccountId.eq(CREDIT_ACCOUNT.id)).leftJoin(DEBIT_ACCOUNT)
                .on(accAccountingRule.debitAccountId.eq(DEBIT_ACCOUNT.id)).where(accAccountingRule.systemDefined.eq(Expressions.FALSE));
        if (hierarchySearchString != null) {
            final Param<String> hierarchyPattern = new Param<>(String.class, "hierarchyPattern");
            query.where(mOffice.hierarchy.like(hierarchyPattern));
            query.set(hierarchyPattern, hierarchySearchString);
        }
        final List<AccountingRuleData> rules = query.orderBy(accAccountingRule.id.asc()).fetch();
        final Map<Long, AccountingRuleData> extractedData = new HashMap<>();
        for (final AccountingRuleData rule : rules) {
            populateAssociations(rule, isAssociationParametersExists);
            extractedData.put(rule.getId(), rule);
        }
        return new ArrayList<>(extractedData.values());
    }

    private void populateAssociations(final AccountingRuleData rule, final boolean includeAccounts) {
        if (rule.getCreditAccounts() == null) {
            if (includeAccounts) {
                rule.setCreditAccounts(
                        this.glAccountReadPlatformService.retrieveAccountsByTagId(rule.getId(), JournalEntryType.CREDIT.getValue()));
            } else {
                rule.setCreditTags(getCreditOrDebitTags(rule.getId(), JournalEntryType.CREDIT.getValue()));
            }
        }
        if (rule.getDebitAccounts() == null) {
            if (includeAccounts) {
                rule.setDebitAccounts(
                        this.glAccountReadPlatformService.retrieveAccountsByTagId(rule.getId(), JournalEntryType.DEBIT.getValue()));
            } else {
                rule.setDebitTags(getCreditOrDebitTags(rule.getId(), JournalEntryType.DEBIT.getValue()));
            }
        }
    }

    private List<AccountingTagRuleData> getCreditOrDebitTags(final Long accountingRuleId, final Integer transactionType) {
        return queryFactory.select(new AccountingTagRuleProjection()).from(mCodeValue).innerJoin(accRuleTags)
                .on(accRuleTags.tagId.eq(mCodeValue.id)).innerJoin(accAccountingRule).on(accRuleTags.accRuleId.eq(accAccountingRule.id))
                .where(accAccountingRule.id.eq(accountingRuleId), accRuleTags.accTypeEnum.eq(transactionType)).fetch();
    }

    @Override
    @Transactional(readOnly = true)
    public AccountingRuleData retrieveAccountingRuleById(final Long accountingRuleId) {
        if (accountingRuleId == null) {
            throw new AccountingRuleNotFoundException(accountingRuleId);
        }

        final List<AccountingRuleData> rules = this.queryFactory
                .select(new AccountingRuleProjection(accAccountingRule, mOffice, DEBIT_ACCOUNT, CREDIT_ACCOUNT)).from(accAccountingRule)
                .innerJoin(mOffice).on(mOffice.id.eq(accAccountingRule.officeId)).leftJoin(CREDIT_ACCOUNT)
                .on(accAccountingRule.creditAccountId.eq(CREDIT_ACCOUNT.id)).leftJoin(DEBIT_ACCOUNT)
                .on(accAccountingRule.debitAccountId.eq(DEBIT_ACCOUNT.id)).where(accAccountingRule.id.eq(accountingRuleId)).fetch();
        final AccountingRuleData accountingRuleData = DataAccessUtils.singleResult(rules);
        if (accountingRuleData == null) {
            throw new AccountingRuleNotFoundException(accountingRuleId);
        }
        if (accountingRuleData.getCreditAccounts() == null) {
            accountingRuleData.setCreditTags(getCreditOrDebitTags(accountingRuleId, JournalEntryType.CREDIT.getValue()));
        }
        if (accountingRuleData.getDebitAccounts() == null) {
            accountingRuleData.setDebitTags(getCreditOrDebitTags(accountingRuleId, JournalEntryType.DEBIT.getValue()));
        }
        return accountingRuleData;
    }
}
