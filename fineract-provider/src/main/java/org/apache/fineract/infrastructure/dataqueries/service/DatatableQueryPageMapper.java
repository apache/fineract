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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Builds the response of the advanced datatable query with exactly the fields the Gson serializer wrote for the Spring
 * {@link Page}: {@code total}, {@code content} and {@code pageable}. Jackson would write the Page getters instead
 * ({@code totalElements}, {@code totalPages}, {@code first}, ...), which is a different response.
 */
public final class DatatableQueryPageMapper {

    private DatatableQueryPageMapper() {}

    public static Map<String, Object> toResponse(final Page<Map<String, Object>> page) {
        final Pageable pageable = page.getPageable();

        final List<Map<String, Object>> orders = new ArrayList<>();
        for (final Sort.Order order : pageable.getSort()) {
            final Map<String, Object> o = new LinkedHashMap<>();
            o.put("direction", order.getDirection().name());
            o.put("property", order.getProperty());
            o.put("ignoreCase", order.isIgnoreCase());
            o.put("nullHandling", order.getNullHandling().name());
            orders.add(o);
        }
        final Map<String, Object> sort = new LinkedHashMap<>();
        sort.put("orders", orders);

        final Map<String, Object> pageableData = new LinkedHashMap<>();
        pageableData.put("sort", sort);
        pageableData.put("pageNumber", pageable.getPageNumber());
        pageableData.put("pageSize", pageable.getPageSize());

        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", page.getTotalElements());
        result.put("content", page.getContent());
        result.put("pageable", pageableData);
        return result;
    }
}
