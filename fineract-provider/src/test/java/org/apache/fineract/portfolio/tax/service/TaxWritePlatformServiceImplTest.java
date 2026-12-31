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
package org.apache.fineract.portfolio.tax.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.tax.api.TaxApiConstants;
import org.apache.fineract.portfolio.tax.domain.TaxComponent;
import org.apache.fineract.portfolio.tax.domain.TaxComponentRepository;
import org.apache.fineract.portfolio.tax.domain.TaxComponentRepositoryWrapper;
import org.apache.fineract.portfolio.tax.domain.TaxGroup;
import org.apache.fineract.portfolio.tax.domain.TaxGroupMappings;
import org.apache.fineract.portfolio.tax.domain.TaxGroupRepository;
import org.apache.fineract.portfolio.tax.domain.TaxGroupRepositoryWrapper;
import org.apache.fineract.portfolio.tax.exception.TaxMappingNotFoundException;
import org.apache.fineract.portfolio.tax.serialization.TaxValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TaxWritePlatformServiceImplTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2024, 1, 1);

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();

    @Mock
    private GLAccountRepositoryWrapper glAccountRepositoryWrapper;
    @Mock
    private TaxComponentRepository taxComponentRepository;
    @Mock
    private TaxComponentRepositoryWrapper taxComponentRepositoryWrapper;
    @Mock
    private TaxGroupRepository taxGroupRepository;
    @Mock
    private TaxGroupRepositoryWrapper taxGroupRepositoryWrapper;

    private TaxWritePlatformServiceImpl underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        final TaxValidator validator = new TaxValidator(fromJsonHelper);
        final TaxAssembler assembler = new TaxAssembler(fromJsonHelper, glAccountRepositoryWrapper, taxComponentRepositoryWrapper);
        underTest = new TaxWritePlatformServiceImpl(validator, assembler, taxComponentRepository, taxComponentRepositoryWrapper,
                taxGroupRepository, taxGroupRepositoryWrapper);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void updateTaxComponentChangesNameAndClearsEmptyNameWhilePreservingHistory() {
        final TaxComponent component = component(1L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(component);
        when(taxComponentRepository.isLinked(1L)).thenReturn(false);

        final CommandProcessingResult renamed = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {"name": "GST", "locale": "en"}
                """));

        assertEquals("GST", renamed.getChanges().get("name"));
        assertEquals("GST", component.getName());
        assertThat(component.getTaxComponentHistories()).isEmpty();
        verify(taxComponentRepository).saveAndFlush(component);
    }

    @Test
    void updateTaxComponentArchivesHistoryAndDefaultsStartDateToBusinessDateWhenOmitted() {
        final TaxComponent component = component(1L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(component);
        when(taxComponentRepository.isLinked(1L)).thenReturn(false);

        final CommandProcessingResult result = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {"percentage": 8.5, "locale": "en"}
                """));

        assertEquals(0, BigDecimal.valueOf(8.5).compareTo((BigDecimal) result.getChanges().get("percentage")));
        assertEquals(BUSINESS_DATE, result.getChanges().get("startDate"));
        assertEquals(0, BigDecimal.valueOf(8.5).compareTo(component.getPercentage()));
        assertEquals(BUSINESS_DATE, component.getStartDate());
        assertThat(component.getTaxComponentHistories()).singleElement().satisfies(history -> {
            assertThat(history.getPercentage()).isEqualByComparingTo("5");
            assertThat(history.startDate()).isEqualTo(LocalDate.of(2023, 1, 1));
            assertThat(history.endDate()).isEqualTo(BUSINESS_DATE);
        });
        verify(taxComponentRepository).saveAndFlush(component);
    }

    @Test
    void updateTaxComponentPercentageWithExplicitStartDateAndStandaloneReschedulePreservesHistoryContinuity() {
        final TaxComponent component = component(1L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(component);
        when(taxComponentRepository.isLinked(1L)).thenReturn(false);

        final CommandProcessingResult scheduled = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {"percentage": 7, "startDate": "01 March 2024", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """));

        assertEquals(LocalDate.of(2024, 3, 1), scheduled.getChanges().get("startDate"));
        assertEquals(0, BigDecimal.valueOf(7).compareTo(component.getPercentage()));

        final CommandProcessingResult rescheduled = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {"startDate": "01 April 2024", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """));

        assertThat(rescheduled.getChanges()).containsExactlyEntriesOf(Map.of(TaxApiConstants.startDateParamName, LocalDate.of(2024, 4, 1)));
        assertEquals(LocalDate.of(2024, 4, 1), component.getStartDate());
        assertThat(component.getTaxComponentHistories()).singleElement()
                .satisfies(history -> assertThat(history.endDate()).isEqualTo(LocalDate.of(2024, 4, 1)));

        final PlatformApiDataValidationException blankNameRejection = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.updateTaxComponent(1L, jsonCommand(1L, """
                        {"name": "", "locale": "en"}
                        """)));
        assertThat(blankNameRejection.getErrors().get(0).getUserMessageGlobalisationCode())
                .isEqualTo("validation.msg.tax.component.name.cannot.be.blank");
    }

    @Test
    void updateTaxComponentSkipsChangesWhenValuesMatchAndIgnoresUnchangedPastStartDate() {
        final TaxComponent component = component(1L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(component);
        when(taxComponentRepository.isLinked(1L)).thenReturn(false);

        final CommandProcessingResult result = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {"name": "VAT", "percentage": 5.00, "startDate": "01 January 2023", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                """));

        assertNull(result.getChanges());
        assertThat(component.getTaxComponentHistories()).isEmpty();
        verify(taxComponentRepository).saveAndFlush(component);
    }

    @Test
    void updateTaxComponentUpdatesGlAccountsAndRejectsLinkedComponentModificationsBeforeSave() {
        final TaxComponent component = component(1L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        final GLAccount newCredit = glAccount(9L, GLAccountType.LIABILITY.getValue());
        final GLAccount newDebit = glAccount(3L, GLAccountType.ASSET.getValue());
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(component);
        when(taxComponentRepository.isLinked(1L)).thenReturn(false).thenReturn(true).thenReturn(true);
        when(glAccountRepositoryWrapper.findOneWithNotFoundDetection(9L)).thenReturn(newCredit);
        when(glAccountRepositoryWrapper.findOneWithNotFoundDetection(3L)).thenReturn(newDebit);

        final CommandProcessingResult accountResult = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {"debitAccountType": 1, "debitAccountId": 3, "creditAccountType": 2, "creditAccountId": 9}
                """));

        assertThat(accountResult.getChanges()).containsEntry("debitAccountType", 1).containsEntry("debitAccountId", 3L)
                .containsEntry("creditAccountId", 9L);
        assertThat(component.getDebitAccount()).isSameAs(newDebit);
        assertThat(component.getCreditAccount()).isSameAs(newCredit);

        final CommandProcessingResult linkedRename = underTest.updateTaxComponent(1L, jsonCommand(1L, """
                {
                  "name": "VAT Renamed",
                  "percentage": 5,
                  "startDate": "01 January 2023",
                  "debitAccountType": 1,
                  "debitAccountId": 3,
                  "creditAccountType": 2,
                  "creditAccountId": 9,
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """));
        assertThat(linkedRename.getChanges()).containsExactlyEntriesOf(Map.of("name", "VAT Renamed"));

        final PlatformApiDataValidationException rejection = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.updateTaxComponent(1L, jsonCommand(1L, """
                        {"percentage": 9, "locale": "en"}
                        """)));
        assertThat(rejection.getErrors().get(0).getUserMessageGlobalisationCode())
                .isEqualTo("validation.msg.tax.component.percentage.cannot.be.modified.for.linked.tax.component");
        assertThat(component.getPercentage()).isEqualByComparingTo("5");
        verify(taxComponentRepository, times(2)).saveAndFlush(component);
    }

    @Test
    void updateTaxComponentRejectsUpdateWhenLinkedTaxGroupTotalExceedsOneHundredPercent() {
        final TaxComponent component = component(1L, "VAT", BigDecimal.valueOf(50), LocalDate.of(2023, 1, 1), 4L);
        final TaxComponent sibling = component(2L, "Excise", BigDecimal.valueOf(60), LocalDate.of(2023, 1, 1), 5L);
        component.getTaxGroupMappings().add(TaxGroupMappings.createTaxGroupMappings(1L, component, LocalDate.of(2023, 1, 1), null));
        component.getTaxGroupMappings().add(TaxGroupMappings.createTaxGroupMappings(2L, sibling, LocalDate.of(2023, 1, 1), null));

        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(1L)).thenReturn(component);
        when(taxComponentRepository.isLinked(1L)).thenReturn(false);

        final PlatformApiDataValidationException rejection = assertThrows(PlatformApiDataValidationException.class,
                () -> underTest.updateTaxComponent(1L, jsonCommand(1L, """
                        {"percentage": 55, "startDate": "01 February 2024", "dateFormat": "dd MMMM yyyy", "locale": "en"}
                        """)));

        assertThat(rejection.getErrors().get(0).getParameterName()).isEqualTo("group.total.percentage");
        verify(taxComponentRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateTaxGroupNameOnlyWhenTaxComponentsOmittedPreservesExistingMappings() {
        final TaxComponent component = component(10L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        final TaxGroupMappings existingMapping = TaxGroupMappings.createTaxGroupMappings(1L, component, LocalDate.of(2023, 1, 1), null);
        final TaxGroup group = TaxGroup.createTaxGroup("Old Group", new HashSet<>(Set.of(existingMapping)));
        when(taxGroupRepositoryWrapper.findOneWithNotFoundDetection(2L)).thenReturn(group);

        final CommandProcessingResult result = underTest.updateTaxGroup(2L, jsonCommand(2L, """
                {"name": "Renamed Group"}
                """));

        assertThat(result.getChanges()).containsExactlyEntriesOf(Map.of("name", "Renamed Group"));
        assertEquals("Renamed Group", group.getName());
        assertThat(group.getTaxGroupMappings()).containsExactly(existingMapping);
        verify(taxGroupRepository).saveAndFlush(group);
    }

    @Test
    void updateTaxGroupAddsNewComponentsAndModifiesExistingDatesWithMixedChanges() {
        final TaxComponent first = component(10L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        final TaxComponent second = component(20L, "City Tax", BigDecimal.valueOf(3), LocalDate.of(2023, 1, 1), 5L);
        final TaxGroupMappings existingMapping = TaxGroupMappings.createTaxGroupMappings(1L, first, LocalDate.of(2023, 1, 1), null);
        final TaxGroup group = TaxGroup.createTaxGroup("Standard", new HashSet<>(Set.of(existingMapping)));
        when(taxGroupRepositoryWrapper.findOneWithNotFoundDetection(2L)).thenReturn(group);
        when(taxGroupRepository.isLinked(2L)).thenReturn(false);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(10L)).thenReturn(first);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(20L)).thenReturn(second);

        final CommandProcessingResult result = underTest.updateTaxGroup(2L, jsonCommand(2L, """
                {
                  "name": "Extended",
                  "taxComponents": [
                    {"id": 1, "taxComponentId": 10, "endDate": "31 December 2024"},
                    {"taxComponentId": 20, "startDate": "01 February 2024"}
                  ],
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """));

        assertEquals("Extended", group.getName());
        assertEquals(LocalDate.of(2024, 12, 31), existingMapping.endDate());
        assertThat(group.getTaxGroupMappings()).hasSize(2);
        final Map<String, Object> modifiedMapping = Map.of(TaxApiConstants.endDateParamName, LocalDate.of(2024, 12, 31),
                TaxApiConstants.taxComponentIdParamName, 10L);
        assertThat(result.getChanges()).containsEntry("name", "Extended").containsEntry("addComponents", List.of(20L))
                .containsEntry("modifiedComponents", List.of(modifiedMapping));
        verify(taxGroupRepository).saveAndFlush(group);
    }

    @Test
    void updateTaxGroupNoOpProducesNullChangesAndUnknownMappingThrowsBeforeSave() {
        final TaxComponent component = component(10L, "VAT", BigDecimal.valueOf(5), LocalDate.of(2023, 1, 1), 4L);
        final TaxGroupMappings existingMapping = TaxGroupMappings.createTaxGroupMappings(1L, component, LocalDate.of(2023, 1, 1),
                LocalDate.of(2024, 1, 15));
        final TaxGroup group = TaxGroup.createTaxGroup("Standard", new HashSet<>(Set.of(existingMapping)));
        when(taxGroupRepositoryWrapper.findOneWithNotFoundDetection(2L)).thenReturn(group);
        when(taxGroupRepository.isLinked(2L)).thenReturn(false);
        when(taxComponentRepositoryWrapper.findOneWithNotFoundDetection(10L)).thenReturn(component);

        final CommandProcessingResult noOp = underTest.updateTaxGroup(2L, jsonCommand(2L, """
                {
                  "name": "Standard",
                  "taxComponents": [{"id": 1, "taxComponentId": 10, "endDate": "15 January 2024"}],
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """));

        assertNull(noOp.getChanges());
        verify(taxGroupRepository).saveAndFlush(group);

        assertThrows(TaxMappingNotFoundException.class, () -> underTest.updateTaxGroup(2L, jsonCommand(2L, """
                {
                  "taxComponents": [{"id": 99, "taxComponentId": 10, "endDate": "31 December 2024"}],
                  "dateFormat": "dd MMMM yyyy",
                  "locale": "en"
                }
                """)));
        verify(taxGroupRepository).saveAndFlush(group);
    }

    private static TaxComponent component(final Long id, final String name, final BigDecimal percentage, final LocalDate startDate,
            final Long creditAccountId) {
        final GLAccount account = glAccount(creditAccountId, GLAccountType.LIABILITY.getValue());
        final TaxComponent component = TaxComponent.createTaxComponent(name, percentage, null, null, GLAccountType.LIABILITY, account,
                startDate);
        component.setId(id);
        return component;
    }

    private static GLAccount glAccount(final Long id, final Integer accountType) {
        final GLAccount account = mock(GLAccount.class);
        lenient().when(account.getId()).thenReturn(id);
        lenient().when(account.getType()).thenReturn(accountType);
        lenient().when(account.isHeaderAccount()).thenReturn(false);
        return account;
    }

    private JsonCommand jsonCommand(final Long entityId, final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), fromJsonHelper, "TAX", entityId, null, null, null, null, null, null,
                "/taxes", null, null, null, null, null);
    }
}
