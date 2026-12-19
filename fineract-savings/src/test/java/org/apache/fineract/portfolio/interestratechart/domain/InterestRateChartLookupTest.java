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
package org.apache.fineract.portfolio.interestratechart.domain;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * A chart update adds new slabs and incentives (which have no id until they are saved) to the chart before it looks up
 * the existing ones by id, so the lookups have to skip items without an id.
 */
class InterestRateChartLookupTest {

    @Test
    void findChartSlabSkipsSlabsWithoutAnId() {
        InterestRateChart chart = new InterestRateChart() {};
        chart.addChartSlab(new InterestRateChartSlab() {});

        assertNull(chart.findChartSlab(1L));
    }

    @Test
    void findChartSlabReturnsTheSlabWithTheId() {
        InterestRateChart chart = new InterestRateChart() {};
        InterestRateChartSlab existingSlab = new InterestRateChartSlab() {};
        existingSlab.setId(1L);
        chart.addChartSlab(new InterestRateChartSlab() {});
        chart.addChartSlab(existingSlab);

        assertSame(existingSlab, chart.findChartSlab(1L));
    }

    @Test
    void findInterestIncentiveSkipsIncentivesWithoutAnId() {
        InterestRateChartSlab slab = new InterestRateChartSlab() {};
        slab.addInterestIncentive(new InterestIncentives() {});

        assertNull(slab.findInterestIncentive(1L));
    }

    @Test
    void findInterestIncentiveReturnsTheIncentiveWithTheId() {
        InterestRateChartSlab slab = new InterestRateChartSlab() {};
        InterestIncentives existingIncentive = new InterestIncentives() {};
        existingIncentive.setId(1L);
        slab.addInterestIncentive(new InterestIncentives() {});
        slab.addInterestIncentive(existingIncentive);

        assertSame(existingIncentive, slab.findInterestIncentive(1L));
    }
}
