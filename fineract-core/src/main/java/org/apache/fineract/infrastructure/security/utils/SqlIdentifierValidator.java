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
package org.apache.fineract.infrastructure.security.utils;

import com.google.common.base.Splitter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;

/**
 * Allow-list checks for values that are concatenated into SQL as identifiers rather than bound as parameters, such as
 * the orderBy and sortOrder of a paged read. Only plain identifiers, optionally qualified by one alias and separated by
 * commas, are accepted, so no expression, sub-select or function call can reach the ORDER BY clause.
 */
public final class SqlIdentifierValidator {

    private static final String IDENTIFIER = "[A-Za-z_][A-Za-z0-9_]*";
    private static final String QUALIFIED_IDENTIFIER = IDENTIFIER + "(\\." + IDENTIFIER + ")?";
    private static final Pattern ORDER_BY = Pattern.compile("^" + QUALIFIED_IDENTIFIER + "(\\s*,\\s*" + QUALIFIED_IDENTIFIER + ")*$");
    private static final Pattern SORT_PROPERTY = Pattern.compile(IDENTIFIER);
    private static final Pattern SORT_ORDER = Pattern.compile("^(?i)(asc|desc)$");

    // both used on the server-built query text, never on request values
    private static final Pattern SELECTED_ALIAS = Pattern.compile("(?i)\\bas\\s+(" + IDENTIFIER + ")");
    private static final Pattern SELECTED_COLUMN = Pattern.compile("\\b" + IDENTIFIER + "\\.(" + IDENTIFIER + ")");

    private SqlIdentifierValidator() {}

    /**
     * Rejects an orderBy that names anything the query does not refer to. Allowed are the column aliases of the query,
     * its qualified columns, and the names of those columns without the qualifier.
     *
     * @param orderBy
     *            the requested orderBy
     * @param query
     *            the server-built query that the ORDER BY clause is going to be appended to
     */
    public static void validateOrderByColumns(final String orderBy, final CharSequence query) {
        if (StringUtils.isBlank(orderBy)) {
            return;
        }
        final Set<String> allowed = new HashSet<>();
        SELECTED_ALIAS.matcher(query).results().forEach(match -> allowed.add(match.group(1).toLowerCase(Locale.ROOT)));
        SELECTED_COLUMN.matcher(query).results().forEach(match -> {
            allowed.add(match.group().toLowerCase(Locale.ROOT));
            allowed.add(match.group(1).toLowerCase(Locale.ROOT));
        });
        for (final String column : Splitter.on(',').trimResults().split(validateOrderBy(orderBy))) {
            if (!allowed.contains(column.toLowerCase(Locale.ROOT))) {
                throw new InputValidationException("orderBy column '" + column + "' is not supported");
            }
        }
    }

    /**
     * Returns the orderBy unchanged if it is blank or a comma-separated list of (optionally alias-qualified) column
     * identifiers; otherwise throws.
     */
    public static String validateOrderBy(final String orderBy) {
        if (StringUtils.isBlank(orderBy)) {
            return orderBy;
        }
        if (!ORDER_BY.matcher(orderBy.trim()).matches()) {
            throw new InputValidationException("orderBy must be a column name");
        }
        return orderBy.trim();
    }

    /**
     * Rejects a Pageable sort property that is not a single plain attribute name: a blank one, or a path into a related
     * entity.
     */
    public static String validateSortProperty(final String property) {
        if (property == null || !SORT_PROPERTY.matcher(property).matches()) {
            throw new InputValidationException("sort property must be a column name");
        }
        return property;
    }

    /**
     * Returns a blank sortOrder unchanged, and the literal ASC or DESC for those ASCII words in any case; otherwise
     * throws. The returned direction is never the request value itself.
     */
    public static String validateSortOrder(final String sortOrder) {
        if (StringUtils.isBlank(sortOrder)) {
            return sortOrder;
        }
        if (!SORT_ORDER.matcher(sortOrder.trim()).matches()) {
            throw new InputValidationException("sortOrder must be ASC or DESC");
        }
        // the pattern matches ASCII letters only, so the length tells the two directions apart
        return sortOrder.trim().length() == 3 ? "ASC" : "DESC";
    }
}
