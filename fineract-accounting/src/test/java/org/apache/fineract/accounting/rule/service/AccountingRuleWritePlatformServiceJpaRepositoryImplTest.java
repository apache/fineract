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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.Map;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.rule.domain.AccountingRule;
import org.apache.fineract.accounting.rule.domain.AccountingRuleRepository;
import org.apache.fineract.accounting.rule.domain.AccountingRuleRepositoryWrapper;
import org.apache.fineract.accounting.rule.serialization.AccountingRuleCommandFromApiJsonDeserializer;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountingRuleWritePlatformServiceJpaRepositoryImplTest {

    private static final Long RULE_ID = 4L;

    @Mock
    private AccountingRuleRepositoryWrapper accountingRuleRepositoryWrapper;
    @Mock
    private AccountingRuleRepository accountingRuleRepository;
    @Mock
    private GLAccountRepositoryWrapper accountRepositoryWrapper;
    @Mock
    private OfficeRepositoryWrapper officeRepositoryWrapper;
    @Mock
    private AccountingRuleCommandFromApiJsonDeserializer fromApiJsonDeserializer;
    @Mock
    private CodeValueRepository codeValueRepository;
    @Mock
    private Office office;

    private AccountingRuleWritePlatformServiceJpaRepositoryImpl service;
    private GLAccount debitAccount;
    private GLAccount creditAccount;

    @BeforeEach
    void setUp() {
        service = new AccountingRuleWritePlatformServiceJpaRepositoryImpl(accountingRuleRepositoryWrapper, accountingRuleRepository,
                accountRepositoryWrapper, officeRepositoryWrapper, fromApiJsonDeserializer, codeValueRepository);
        debitAccount = glAccount(10L);
        creditAccount = glAccount(20L);
    }

    @Test
    void createAccountingRuleTakesAllFieldsFromTheCommand() {
        when(officeRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(office);
        when(accountRepositoryWrapper.findOneWithNotFoundDetection(10L)).thenReturn(debitAccount);
        when(accountRepositoryWrapper.findOneWithNotFoundDetection(20L)).thenReturn(creditAccount);

        service.createAccountingRule(command("""
                {"officeId": 1, "accountToDebit": 10, "accountToCredit": 20, "name": "Cash rule", "description": "Moves cash"}
                """));

        final ArgumentCaptor<AccountingRule> saved = ArgumentCaptor.forClass(AccountingRule.class);
        verify(accountingRuleRepository).saveAndFlush(saved.capture());
        final AccountingRule rule = saved.getValue();
        assertEquals("Cash rule", rule.getName());
        assertEquals("Moves cash", rule.getDescription());
        assertSame(office, rule.getOffice());
        assertSame(debitAccount, rule.getAccountToDebit());
        assertSame(creditAccount, rule.getAccountToCredit());
        assertFalse(rule.getSystemDefined());
        assertFalse(rule.isAllowMultipleCreditEntries());
        assertFalse(rule.isAllowMultipleDebitEntries());
    }

    @Test
    void updateAccountingRuleAppliesAndReportsOnlyTheChangedValues() {
        final AccountingRule rule = existingRule();
        when(accountingRuleRepositoryWrapper.findOneWithNotFoundDetection(RULE_ID)).thenReturn(rule);

        final CommandProcessingResult result = service.updateAccountingRule(RULE_ID, command("""
                {"name": "Renamed rule", "description": "Moves cash", "accountToDebit": 10}
                """));

        assertEquals(Map.of("name", "Renamed rule"), result.getChanges());
        assertEquals("Renamed rule", rule.getName());
        assertEquals("Moves cash", rule.getDescription());
        verify(accountingRuleRepository).saveAndFlush(rule);
    }

    @Test
    void updateAccountingRuleWithNewDebitAccountLooksItUp() {
        final AccountingRule rule = existingRule();
        final GLAccount newDebitAccount = glAccount(30L);
        when(accountingRuleRepositoryWrapper.findOneWithNotFoundDetection(RULE_ID)).thenReturn(rule);
        when(accountRepositoryWrapper.findOneWithNotFoundDetection(30L)).thenReturn(newDebitAccount);

        final CommandProcessingResult result = service.updateAccountingRule(RULE_ID, command("""
                {"accountToDebit": 30}
                """));

        assertEquals(Map.of("accountToDebit", 30L), result.getChanges());
        assertSame(newDebitAccount, rule.getAccountToDebit());
    }

    @Test
    void updateAllowMultipleCreditEntriesIsReportedButNotAppliedWhileACreditAccountIsSet() {
        final AccountingRule rule = existingRule();
        when(accountingRuleRepositoryWrapper.findOneWithNotFoundDetection(RULE_ID)).thenReturn(rule);

        final CommandProcessingResult result = service.updateAccountingRule(RULE_ID, command("""
                {"allowMultipleCreditEntries": true}
                """));

        assertEquals(Map.of("allowMultipleCreditEntries", true), result.getChanges());
        assertFalse(rule.isAllowMultipleCreditEntries());
    }

    @Test
    void updateAccountingRuleWithoutChangesDoesNotSave() {
        final AccountingRule rule = existingRule();
        when(accountingRuleRepositoryWrapper.findOneWithNotFoundDetection(RULE_ID)).thenReturn(rule);

        final CommandProcessingResult result = service.updateAccountingRule(RULE_ID, command("""
                {"name": "Cash rule"}
                """));

        // CommandProcessingResult reports an empty change set as null
        assertNull(result.getChanges());
        verify(accountingRuleRepository, never()).saveAndFlush(any(AccountingRule.class));
    }

    private AccountingRule existingRule() {
        return new AccountingRule().setName("Cash rule").setDescription("Moves cash").setSystemDefined(false)
                .setAccountToDebit(debitAccount).setAccountToCredit(creditAccount);
    }

    private static GLAccount glAccount(final Long id) {
        final GLAccount account = new GLAccount();
        account.setId(id);
        return account;
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), new FromJsonHelper(), "accountingrules", RULE_ID, null, null, null,
                null, null, null, null, null, null, null, null, null);
    }
}
