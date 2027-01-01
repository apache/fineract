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
package org.apache.fineract.accounting.glaccount.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.accounting.glaccount.command.GLAccountCommand;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.domain.GLAccountUsage;
import org.apache.fineract.accounting.glaccount.serialization.GLAccountCommandFromApiJsonDeserializer;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.producttoaccountmapping.domain.ProductToGLAccountMapping;
import org.apache.fineract.accounting.producttoaccountmapping.domain.ProductToGLAccountMappingRepository;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class GLAccountWritePlatformServiceJpaRepositoryImplTest {

    @Mock
    private GLAccountRepository glAccountRepository;

    @Mock
    private JournalEntryRepository glJournalEntryRepository;

    @Mock
    private ProductToGLAccountMappingRepository productToGLAccountMappingRepository;

    @Mock
    private GLAccountCommandFromApiJsonDeserializer fromApiJsonDeserializer;

    @InjectMocks
    private GLAccountWritePlatformServiceJpaRepositoryImpl glAccountWritePlatformService;

    private GLAccount glAccount;
    private static final Long GL_ACCOUNT_ID = 123L;

    @BeforeEach
    void setUp() {
        glAccount = new GLAccount();
        glAccount.setId(GL_ACCOUNT_ID);
        glAccount.setName("Test Account");
        glAccount.setGlCode("TEST001");
        glAccount.setType(GLAccountType.ASSET.getValue());
        glAccount.setUsage(GLAccountUsage.DETAIL.getValue());
    }

    /**
     * Verify that a GL account can be deleted when it has no dependencies.
     */
    @Test
    void testDeleteGLAccountSuccessWithNoDependencies() {
        // Given: A GL account with no children, no journal entries, and no product mappings
        when(glAccountRepository.findById(GL_ACCOUNT_ID)).thenReturn(Optional.of(glAccount));
        when(glJournalEntryRepository.exists(ArgumentMatchers.<Specification<JournalEntry>>any())).thenReturn(false);
        when(productToGLAccountMappingRepository.exists(ArgumentMatchers.<Specification<ProductToGLAccountMapping>>any())).thenReturn(false);

        // When: Attempting to delete the GL account
        CommandProcessingResult result = glAccountWritePlatformService.deleteGLAccount(GL_ACCOUNT_ID);

        // Then: The deletion should succeed
        assertNotNull(result);
        assertEquals(GL_ACCOUNT_ID, result.getResourceId());
        verify(glAccountRepository, times(1)).delete(glAccount);
    }

    @Test
    void createGLAccountTakesAllFieldsFromTheCommand() {
        givenValidCommand();

        glAccountWritePlatformService.createGLAccount(command("""
                {"name": "Cash", "glCode": "100", "disabled": false, "manualEntriesAllowed": false, "type": 1, "usage": 1,
                 "description": "Cash in hand"}
                """));

        final ArgumentCaptor<GLAccount> saved = ArgumentCaptor.forClass(GLAccount.class);
        verify(glAccountRepository, times(2)).saveAndFlush(saved.capture());
        final GLAccount created = saved.getValue();
        assertEquals("Cash", created.getName());
        assertEquals("100", created.getGlCode());
        assertFalse(created.isDisabled());
        assertFalse(created.isManualEntriesAllowed());
        assertEquals(GLAccountType.ASSET.getValue(), created.getType());
        assertEquals(GLAccountUsage.DETAIL.getValue(), created.getUsage());
        assertEquals("Cash in hand", created.getDescription());
        assertNull(created.getParent());
        assertNull(created.getTagId());
        assertEquals(".", created.getHierarchy());
    }

    @Test
    void updateGLAccountAppliesAndReportsOnlyTheChangedValues() {
        givenValidCommand();
        when(glAccountRepository.findById(GL_ACCOUNT_ID)).thenReturn(Optional.of(glAccount));

        final CommandProcessingResult result = glAccountWritePlatformService.updateGLAccount(GL_ACCOUNT_ID, command("""
                {"name": "Renamed", "glCode": "TEST001", "description": "New description", "manualEntriesAllowed": false, "type": 1}
                """));

        assertEquals(Map.of("name", "Renamed", "description", "New description", "manualEntriesAllowed", false), result.getChanges());
        assertEquals("Renamed", glAccount.getName());
        assertEquals("TEST001", glAccount.getGlCode());
        assertEquals("New description", glAccount.getDescription());
        assertFalse(glAccount.isManualEntriesAllowed());
        verify(glAccountRepository).saveAndFlush(glAccount);
    }

    @Test
    void updateGLAccountWithNewParentSetsParentAndHierarchy() {
        givenValidCommand();
        final GLAccount parent = new GLAccount();
        parent.setId(7L);
        parent.setUsage(GLAccountUsage.HEADER.getValue());
        parent.setHierarchy(".7.");
        when(glAccountRepository.findById(GL_ACCOUNT_ID)).thenReturn(Optional.of(glAccount));
        when(glAccountRepository.findById(7L)).thenReturn(Optional.of(parent));

        final CommandProcessingResult result = glAccountWritePlatformService.updateGLAccount(GL_ACCOUNT_ID, command("""
                {"parentId": 7}
                """));

        assertEquals(Map.of("parentId", 7L), result.getChanges());
        assertSame(parent, glAccount.getParent());
        assertEquals(".7.123.", glAccount.getHierarchy());
    }

    @Test
    void updateGLAccountWithoutChangesDoesNotSave() {
        givenValidCommand();
        when(glAccountRepository.findById(GL_ACCOUNT_ID)).thenReturn(Optional.of(glAccount));

        final CommandProcessingResult result = glAccountWritePlatformService.updateGLAccount(GL_ACCOUNT_ID, command("""
                {"name": "Test Account", "glCode": "TEST001"}
                """));

        // CommandProcessingResult reports an empty change set as null
        assertNull(result.getChanges());
        verify(glAccountRepository, never()).saveAndFlush(any(GLAccount.class));
    }

    private void givenValidCommand() {
        when(fromApiJsonDeserializer.commandFromApiJson(anyString()))
                .thenReturn(new GLAccountCommand(null, "Cash", null, "100", false, true, 1, 1, null, null));
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), new FromJsonHelper(), "glaccounts", GL_ACCOUNT_ID, null, null, null,
                null, null, null, null, null, null, null, null, null);
    }
}
