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
package org.apache.fineract.infrastructure.core.service;

import static org.apache.commons.collections4.CollectionUtils.isEmpty;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.Data;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.utils.SqlIdentifierValidator;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Data
public class PagedRequest<T> {

    public static final int DEFAULT_PAGE_SIZE = SearchParameters.DEFAULT_PAGE_LIMIT;

    private T request;

    private int page;
    private int size = DEFAULT_PAGE_SIZE;

    private final List<SortOrder> sorts = new ArrayList<>();

    public Optional<T> getRequest() {
        return Optional.ofNullable(request);
    }

    public PageRequest toPageable() {
        final int pageSize = SearchParameters.pageLimit(size);
        if (isEmpty(sorts)) {
            return PageRequest.of(page, pageSize);
        } else {
            List<Sort.Order> orders = sorts.stream().map(SortOrder::toOrder).toList();
            return PageRequest.of(page, pageSize, Sort.by(orders));
        }
    }

    @Data
    @SuppressWarnings({ "unused" })
    private static final class SortOrder {

        private Sort.Direction direction;
        private String property;

        // Enum binding ignores case by the rules of Java, which also accepts some non-ASCII letters
        public void setDirection(final String direction) {
            this.direction = StringUtils.isBlank(direction) ? null
                    : Sort.Direction.valueOf(SqlIdentifierValidator.validateSortOrder(direction));
        }

        private Sort.Order toOrder() {
            if (StringUtils.isBlank(property) || property.contains(".") || !StringUtils.isAsciiPrintable(property)) {
                throw new InputValidationException("sort property must be a column name");
            }
            return new Sort.Order(direction, property);
        }
    }
}
