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

import java.util.List;
import java.util.Objects;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

@Component
public class PaginationHelper {

    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final DatabaseTypeResolver databaseTypeResolver;

    @Autowired
    public PaginationHelper(DatabaseSpecificSQLGenerator sqlGenerator, DatabaseTypeResolver databaseTypeResolver) {
        this.sqlGenerator = sqlGenerator;
        this.databaseTypeResolver = databaseTypeResolver;
    }

    public <E> Page<E> fetchPage(final JdbcTemplate jt, final String sqlFetchRows, final Object[] args, final RowMapper<E> rowMapper) {

        final List<E> items = jt.query(sqlFetchRows, rowMapper, args); // NOSONAR

        // determine how many rows are available
        final String sqlCountRows = sqlGenerator.countLastExecutedQueryResult(sqlFetchRows);
        final Integer totalFilteredRecords;
        if (databaseTypeResolver.isMySQL()) {
            totalFilteredRecords = jt.queryForObject(sqlCountRows, Integer.class); // NOSONAR
        } else {
            totalFilteredRecords = jt.queryForObject(sqlCountRows, Integer.class, args); // NOSONAR
        }

        return new Page<>(items, totalFilteredRecords);
    }

    /**
     * Fetches one page of rows and the total number of rows that match the filters.
     *
     * <p>
     * The caller gives a count query of its own. The count query must apply the same filters as the page query and use
     * the same arguments, but it must not have the joins, columns, order or limit that only the page needs. Thus the
     * database counts the matching rows without the cost of the full page query.
     *
     * <p>
     * The count query does not run when the page itself gives the total: when there is no limit, or when the page has
     * fewer rows than the limit and is not empty or starts at the first row.
     *
     * @param jt
     *            the JDBC template
     * @param sqlFetchRows
     *            the page query, with its limit and offset
     * @param sqlCountRows
     *            the count query, which returns one number
     * @param args
     *            the arguments of both queries
     * @param rowMapper
     *            the mapper for the rows of the page
     * @param offset
     *            the offset of the page query, or {@code null} if it has no offset
     * @param limit
     *            the limit of the page query, or {@code null} if it has no limit
     * @return the page and the total number of matching rows
     */
    public <E> Page<E> fetchPage(final JdbcTemplate jt, final String sqlFetchRows, final String sqlCountRows, final Object[] args,
            final RowMapper<E> rowMapper, final Integer offset, final Integer limit) {
        final List<E> items = jt.query(sqlFetchRows, rowMapper, args); // NOSONAR
        final int firstRow = offset == null ? 0 : offset;
        if (limit == null || (items.size() < limit && (!items.isEmpty() || firstRow == 0))) {
            return new Page<>(items, firstRow + items.size());
        }
        final Integer totalFilteredRecords = jt.queryForObject(sqlCountRows, Integer.class, args); // NOSONAR
        return new Page<>(items, Objects.requireNonNullElse(totalFilteredRecords, 0));
    }

    public <E> Page<Long> fetchPage(JdbcTemplate jdbcTemplate, String sql, Class<Long> type) {
        final List<Long> items = jdbcTemplate.queryForList(sql, type);

        // determine how many rows are available
        String sqlCountRows = sqlGenerator.countLastExecutedQueryResult(sql);
        Integer totalFilteredRecords = jdbcTemplate.queryForObject(sqlCountRows, Integer.class);

        return new Page<>(items, Objects.requireNonNullElse(totalFilteredRecords, 0));
    }
}
