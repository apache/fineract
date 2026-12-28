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
package org.apache.fineract.portfolio.shareproducts.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShareProductDataTest {

    private static final BigDecimal UNIT_PRICE = BigDecimal.TEN;
    private static final LocalDate JAN_3 = LocalDate.of(2026, 1, 3);
    private static final LocalDate JAN_5 = LocalDate.of(2026, 1, 5);

    @Test
    void appliesAPriceFromItsStartDateOn() {
        ShareProductData product = product(price(1L, JAN_5, 30));

        assertThat(product.deriveMarketPrice(JAN_5.minusDays(1))).isEqualByComparingTo(UNIT_PRICE);
        assertThat(product.deriveMarketPrice(JAN_5)).isEqualByComparingTo("30");
    }

    @Test
    void usesTheLatestStartedPriceWhateverTheOrder() {
        ShareProductMarketPriceData older = price(2L, JAN_3, 20);
        ShareProductMarketPriceData newer = price(1L, JAN_5, 30);

        assertThat(product(older, newer).deriveMarketPrice(LocalDate.of(2026, 1, 10))).isEqualByComparingTo("30");
        assertThat(product(newer, older).deriveMarketPrice(LocalDate.of(2026, 1, 10))).isEqualByComparingTo("30");
    }

    @Test
    void treatsAPriceWithoutAStartDateAsTheOldest() {
        assertThat(product(price(1L, JAN_3, 20), price(2L, null, 30)).deriveMarketPrice(JAN_5)).isEqualByComparingTo("20");
        assertThat(product(price(1L, JAN_5, 20), price(2L, null, 30)).deriveMarketPrice(JAN_3)).isEqualByComparingTo("30");
    }

    @Test
    void usesTheUnitPriceWithoutMarketPrices() {
        assertThat(product().deriveMarketPrice(JAN_5)).isEqualByComparingTo(UNIT_PRICE);
    }

    private static ShareProductMarketPriceData price(Long id, LocalDate fromDate, long value) {
        return new ShareProductMarketPriceData(id, fromDate, BigDecimal.valueOf(value));
    }

    private static ShareProductData product(ShareProductMarketPriceData... prices) {
        return ShareProductData.data(1L, "p", "p", null, null, null, 100L, 100L, UNIT_PRICE, null, null, 1L, null, List.of(prices), null,
                true, null, null, null, null, null);
    }
}
