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
import static org.apache.fineract.query.QAccGlAccount.accGlAccount;
import static org.apache.fineract.query.QAccRuleTags.accRuleTags;
import static org.apache.fineract.query.QMCode.mCode;
import static org.apache.fineract.query.QMCodeValue.mCodeValue;
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.data.GLAccountDataForLookup;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.rule.data.AccountingRuleData;
import org.apache.fineract.accounting.rule.data.AccountingTagRuleData;
import org.apache.fineract.accounting.rule.exception.AccountingRuleNotFoundException;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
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
@Import(AccountingRuleReadPlatformServiceImpl.class)
class AccountingRuleByIdDatabaseTest extends QuerydslDatabaseTest {

    private static final long FIRST_OFFICE = 9901L;
    private static final long SECOND_OFFICE = 9902L;
    private static final long DEBIT_ACCOUNT = 9911L;
    private static final long CREDIT_ACCOUNT = 9912L;
    private static final long SYSTEM_RULE = 9921L;
    private static final long TAGGED_RULE = 9922L;
    private static final long FIXED_CREDIT_RULE = 9923L;
    private static final long FIXED_DEBIT_RULE = 9924L;
    private static final long NO_OFFICE_RULE = 9925L;
    private static final int CASH_TAG = 9931;
    private static final int CLEARING_TAG = 9932;
    private static final long TAGGED_RULE_CASH_DEBIT = 9941L;
    private static final long TAGGED_RULE_CLEARING_DEBIT = 9942L;
    private static final long TAGGED_RULE_CASH_CREDIT = 9943L;
    private static final long FIXED_CREDIT_RULE_CLEARING_DEBIT = 9944L;
    private static final long FIXED_CREDIT_RULE_CLEARING_CREDIT = 9945L;

    private final AccountingRuleReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @MockitoBean
    private GLAccountReadPlatformService glAccountReadPlatformService;

    @BeforeAll
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertOffice(FIRST_OFFICE, "SQL 019 First Office");
            insertOffice(SECOND_OFFICE, "SQL 019 Second Office");
            insertAccount(DEBIT_ACCOUNT, "Fixed Debit", "SQL019-D");
            insertAccount(CREDIT_ACCOUNT, "Fixed Credit", "SQL019-C");

            final Integer tagCodeId = queryFactory.select(mCode.id).from(mCode).where(mCode.codeName.eq("AssetAccountTags")).fetchOne();
            assertThat(tagCodeId).isNotNull();
            insertTag(CASH_TAG, tagCodeId, "Cash");
            insertTag(CLEARING_TAG, tagCodeId, "Clearing");

            insertRule(SYSTEM_RULE, "SQL 019 System Rule", FIRST_OFFICE, DEBIT_ACCOUNT, CREDIT_ACCOUNT);
            queryFactory.update(accAccountingRule).where(accAccountingRule.id.eq(SYSTEM_RULE))
                    .set(accAccountingRule.description, "Fixed posting").set(accAccountingRule.systemDefined, true)
                    .set(accAccountingRule.allowMultipleDebits, true).execute();
            insertRule(TAGGED_RULE, null, SECOND_OFFICE, null, null);
            queryFactory.update(accAccountingRule).where(accAccountingRule.id.eq(TAGGED_RULE))
                    .set(accAccountingRule.allowMultipleCredits, true).execute();
            insertRule(FIXED_CREDIT_RULE, "SQL 019 Fixed Credit Rule", FIRST_OFFICE, null, CREDIT_ACCOUNT);
            insertRule(FIXED_DEBIT_RULE, "SQL 019 Fixed Debit Rule", FIRST_OFFICE, DEBIT_ACCOUNT, null);
            insertRule(NO_OFFICE_RULE, "SQL 019 Rule Without Office", null, null, null);

            insertRuleTag(TAGGED_RULE_CASH_DEBIT, TAGGED_RULE, CASH_TAG, JournalEntryType.DEBIT);
            insertRuleTag(TAGGED_RULE_CLEARING_DEBIT, TAGGED_RULE, CLEARING_TAG, JournalEntryType.DEBIT);
            insertRuleTag(TAGGED_RULE_CASH_CREDIT, TAGGED_RULE, CASH_TAG, JournalEntryType.CREDIT);
            insertRuleTag(FIXED_CREDIT_RULE_CLEARING_DEBIT, FIXED_CREDIT_RULE, CLEARING_TAG, JournalEntryType.DEBIT);
            insertRuleTag(FIXED_CREDIT_RULE_CLEARING_CREDIT, FIXED_CREDIT_RULE, CLEARING_TAG, JournalEntryType.CREDIT);
        });
    }

    @AfterAll
    void deleteFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(accRuleTags).where(accRuleTags.id.in(TAGGED_RULE_CASH_DEBIT, TAGGED_RULE_CLEARING_DEBIT,
                    TAGGED_RULE_CASH_CREDIT, FIXED_CREDIT_RULE_CLEARING_DEBIT, FIXED_CREDIT_RULE_CLEARING_CREDIT)).execute();
            queryFactory.delete(accAccountingRule)
                    .where(accAccountingRule.id.in(SYSTEM_RULE, TAGGED_RULE, FIXED_CREDIT_RULE, FIXED_DEBIT_RULE, NO_OFFICE_RULE))
                    .execute();
            queryFactory.delete(accGlAccount).where(accGlAccount.id.in(DEBIT_ACCOUNT, CREDIT_ACCOUNT)).execute();
            queryFactory.delete(mCodeValue).where(mCodeValue.id.in(CASH_TAG, CLEARING_TAG)).execute();
            queryFactory.delete(mOffice).where(mOffice.id.in(FIRST_OFFICE, SECOND_OFFICE)).execute();
        });
    }

    @Test
    void retrievesSystemRuleWithBothDirectAccounts() {
        final AccountingRuleData rule = service.retrieveAccountingRuleById(SYSTEM_RULE);

        assertThat(rule.getId()).isEqualTo(SYSTEM_RULE);
        assertThat(rule.getName()).isEqualTo("SQL 019 System Rule");
        assertThat(rule.getOfficeId()).isEqualTo(FIRST_OFFICE);
        assertThat(rule.getOfficeName()).isEqualTo("SQL 019 First Office");
        assertThat(rule.getDescription()).isEqualTo("Fixed posting");
        assertThat(rule.isSystemDefined()).isTrue();
        assertThat(rule.isAllowMultipleDebitEntries()).isTrue();
        assertThat(rule.isAllowMultipleCreditEntries()).isFalse();
        assertThat(rule.getDebitAccounts()).containsExactly(account(DEBIT_ACCOUNT, "Fixed Debit", "SQL019-D"));
        assertThat(rule.getCreditAccounts()).containsExactly(account(CREDIT_ACCOUNT, "Fixed Credit", "SQL019-C"));
        assertThat(rule.getDebitTags()).isNull();
        assertThat(rule.getCreditTags()).isNull();
    }

    @Test
    void retrievesOnlyTagsForTheRequestedRuleAndPostingSide() {
        final AccountingRuleData rule = service.retrieveAccountingRuleById(TAGGED_RULE);

        assertThat(rule.getId()).isEqualTo(TAGGED_RULE);
        assertThat(rule.getOfficeId()).isEqualTo(SECOND_OFFICE);
        assertThat(rule.getOfficeName()).isEqualTo("SQL 019 Second Office");
        assertThat(rule.getName()).isNull();
        assertThat(rule.getDescription()).isNull();
        assertThat(rule.isSystemDefined()).isFalse();
        assertThat(rule.isAllowMultipleDebitEntries()).isFalse();
        assertThat(rule.isAllowMultipleCreditEntries()).isTrue();
        assertThat(rule.getDebitAccounts()).isNull();
        assertThat(rule.getCreditAccounts()).isNull();
        assertThat(rule.getDebitTags()).satisfiesExactlyInAnyOrder(
                tag -> assertTag(tag, TAGGED_RULE_CASH_DEBIT, CASH_TAG, "Cash", JournalEntryType.DEBIT),
                tag -> assertTag(tag, TAGGED_RULE_CLEARING_DEBIT, CLEARING_TAG, "Clearing", JournalEntryType.DEBIT));
        assertThat(rule.getCreditTags()).singleElement()
                .satisfies(tag -> assertTag(tag, TAGGED_RULE_CASH_CREDIT, CASH_TAG, "Cash", JournalEntryType.CREDIT));
    }

    @Test
    void preservesDirectAccountPrecedenceAndEmptyTagListsIndependently() {
        final AccountingRuleData fixedCreditRule = service.retrieveAccountingRuleById(FIXED_CREDIT_RULE);
        assertThat(fixedCreditRule.getCreditAccounts()).containsExactly(account(CREDIT_ACCOUNT, "Fixed Credit", "SQL019-C"));
        assertThat(fixedCreditRule.getCreditTags()).isNull();
        assertThat(fixedCreditRule.getDebitAccounts()).isNull();
        assertThat(fixedCreditRule.getDebitTags()).singleElement()
                .satisfies(tag -> assertTag(tag, FIXED_CREDIT_RULE_CLEARING_DEBIT, CLEARING_TAG, "Clearing", JournalEntryType.DEBIT));

        final AccountingRuleData fixedDebitRule = service.retrieveAccountingRuleById(FIXED_DEBIT_RULE);
        assertThat(fixedDebitRule.getDebitAccounts()).containsExactly(account(DEBIT_ACCOUNT, "Fixed Debit", "SQL019-D"));
        assertThat(fixedDebitRule.getDebitTags()).isNull();
        assertThat(fixedDebitRule.getCreditAccounts()).isNull();
        assertThat(fixedDebitRule.getCreditTags()).isEmpty();
    }

    @Test
    void reportsMissingRuleForUnknownIdNullIdAndRuleWithoutOffice() {
        assertRuleNotFound(Long.MAX_VALUE);
        assertRuleNotFound(null);
        assertRuleNotFound(NO_OFFICE_RULE);
    }

    private void assertRuleNotFound(final Long id) {
        final AccountingRuleNotFoundException exception = assertThrows(AccountingRuleNotFoundException.class,
                () -> service.retrieveAccountingRuleById(id));
        assertThat(exception).hasMessage("Accounting Rule with identifier " + id + " does not exist");
        assertThat(exception.getGlobalisationMessageCode()).isEqualTo("error.msg.accounting.rule.id.invalid");
        assertThat(exception.getDefaultUserMessageArgs()).containsExactly(id);
    }

    private void insertOffice(final long id, final String name) {
        queryFactory.insert(mOffice).set(mOffice.id, id).set(mOffice.hierarchy, "." + id + ".").set(mOffice.name, name)
                .set(mOffice.openingDate, Date.valueOf(LocalDate.of(2025, 1, 1))).execute();
    }

    private void insertAccount(final long id, final String name, final String glCode) {
        queryFactory.insert(accGlAccount).set(accGlAccount.id, id).set(accGlAccount.name, name).set(accGlAccount.glCode, glCode)
                .set(accGlAccount.classificationEnum, GLAccountType.ASSET.getValue()).execute();
    }

    private void insertRule(final long id, final String name, final Long officeId, final Long debitId, final Long creditId) {
        queryFactory.insert(accAccountingRule).set(accAccountingRule.id, id).set(accAccountingRule.name, name)
                .set(accAccountingRule.officeId, officeId).set(accAccountingRule.debitAccountId, debitId)
                .set(accAccountingRule.creditAccountId, creditId).execute();
    }

    private void insertTag(final int id, final Integer codeId, final String name) {
        queryFactory.insert(mCodeValue).set(mCodeValue.id, id).set(mCodeValue.codeId, codeId).set(mCodeValue.codeValue, name).execute();
    }

    private void insertRuleTag(final long id, final long ruleId, final int tagId, final JournalEntryType type) {
        queryFactory.insert(accRuleTags).set(accRuleTags.id, id).set(accRuleTags.accRuleId, ruleId).set(accRuleTags.tagId, tagId)
                .set(accRuleTags.accTypeEnum, type.getValue()).execute();
    }

    private static GLAccountDataForLookup account(final long id, final String name, final String glCode) {
        return new GLAccountDataForLookup().setId(id).setName(name).setGlCode(glCode);
    }

    private static void assertTag(final AccountingTagRuleData tag, final long id, final long tagId, final String name,
            final JournalEntryType type) {
        assertThat(tag.getId()).isEqualTo(id);
        assertThat(tag.getTag()).isEqualTo(CodeValueData.instance(tagId, name));
        assertThat(tag.getTransactionType().getId()).isEqualTo(type.getValue().longValue());
    }
}
