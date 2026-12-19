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
package org.apache.fineract.portfolio.tax.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.portfolio.tax.api.TaxApiConstants;
import org.apache.fineract.portfolio.tax.exception.TaxMappingNotFoundException;
import org.junit.jupiter.api.Test;

class TaxGroupTest {

    @Test
    void updateNameClearsEmptyStringToNull() {
        final TaxComponent component = component(10L);
        final TaxGroup group = TaxGroup.createTaxGroup("Sales Tax",
                new HashSet<>(Set.of(existingMapping(1L, component, LocalDate.of(2024, 1, 1), null))));

        group.updateName("Updated Tax");
        assertThat(group.getName()).isEqualTo("Updated Tax");

        group.updateName("");
        assertThat(group.getName()).isNull();
    }

    @Test
    void updateMappingsAddsNewAndModifiesExistingMappings() {
        final TaxComponent firstComponent = component(10L);
        final TaxComponent secondComponent = component(20L);
        final TaxGroupMappings existingMapping = existingMapping(1L, firstComponent, LocalDate.of(2024, 1, 1), null);
        final TaxGroup group = TaxGroup.createTaxGroup("Sales Tax", new HashSet<>(Set.of(existingMapping)));

        final LocalDate newEndDate = LocalDate.of(2024, 12, 31);
        final TaxGroupMappings modified = TaxGroupMappings.createTaxGroupMappings(1L, firstComponent, null, newEndDate);
        final TaxGroupMappings added = TaxGroupMappings.createTaxGroupMappings(secondComponent, LocalDate.of(2024, 6, 1));

        final Map<String, Object> changes = group.updateMappings(Set.of(modified, added));

        assertThat(group.getTaxGroupMappings()).hasSize(2);
        assertThat(existingMapping.endDate()).isEqualTo(newEndDate);
        assertThat(changes).containsEntry("addComponents", List.of(20L));
        assertThat(changes).containsEntry("modifiedComponents",
                List.of(Map.of(TaxApiConstants.endDateParamName, newEndDate, TaxApiConstants.taxComponentIdParamName, 10L)));
    }

    @Test
    void updateMappingsWithEmptySetPreservesExistingMappingsAndRecordsNoChanges() {
        final TaxComponent component = component(10L);
        final TaxGroupMappings existingMapping = existingMapping(1L, component, LocalDate.of(2024, 1, 1), null);
        final TaxGroup group = TaxGroup.createTaxGroup("Sales Tax", new HashSet<>(Set.of(existingMapping)));

        final Map<String, Object> changes = group.updateMappings(Set.of());

        assertThat(changes).isEmpty();
        assertThat(group.getTaxGroupMappings()).containsExactly(existingMapping);
    }

    @Test
    void updateMappingsThrowsWhenMappingIdDoesNotBelongToGroup() {
        final TaxComponent component = component(10L);
        final TaxGroup group = TaxGroup.createTaxGroup("Sales Tax",
                new HashSet<>(Set.of(existingMapping(1L, component, LocalDate.of(2024, 1, 1), null))));
        final TaxGroupMappings unknownMapping = TaxGroupMappings.createTaxGroupMappings(999L, component, null, LocalDate.of(2024, 12, 31));

        assertThrows(TaxMappingNotFoundException.class, () -> group.updateMappings(Set.of(unknownMapping)));
    }

    private static TaxComponent component(final Long id) {
        final TaxComponent component = mock(TaxComponent.class);
        when(component.getId()).thenReturn(id);
        return component;
    }

    private static TaxGroupMappings existingMapping(final Long id, final TaxComponent component, final LocalDate startDate,
            final LocalDate endDate) {
        return TaxGroupMappings.createTaxGroupMappings(id, component, startDate, endDate);
    }
}
