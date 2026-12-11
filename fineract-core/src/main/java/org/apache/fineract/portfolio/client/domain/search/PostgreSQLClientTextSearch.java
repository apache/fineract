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
package org.apache.fineract.portfolio.client.domain.search;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Finds clients by a part of their account number, name, external ID, mobile number or identifier on PostgreSQL.
 * <p>
 * The query gives the same clients as the JPA query of {@link SearchingClientRepositoryImpl}, but PostgreSQL can use
 * the trigram indexes of the columns (Liquibase part 0300) for it. The JPA query compares the identifiers in an
 * {@code EXISTS} subquery inside an {@code OR}. PostgreSQL cannot use an index for such an {@code OR}, thus it reads
 * all the clients. This query has two parts:
 * <ol>
 * <li>the clients whose own columns contain the text, which PostgreSQL finds with the indexes of the 4 columns;</li>
 * <li>the clients that only an identifier matches, which PostgreSQL finds with the index of the identifiers.</li>
 * </ol>
 * The second part does not include the clients of the first part, thus a client occurs only one time and the two counts
 * can be added.
 */
@Component
@RequiredArgsConstructor
public class PostgreSQLClientTextSearch {

    /**
     * The minimum length of a text that can use a trigram index. PostgreSQL reads all the clients for a shorter text,
     * and then the JPA query is faster, because it can stop when the page is full.
     */
    static final int MIN_TEXT_LENGTH = 3;

    /** The client attributes that the search can sort by, and the result columns for them. */
    static final Map<String, String> SORT_COLUMNS = Map.of("id", "id", "displayName", "display_name", "accountNumber", "account_no",
            "externalId", "external_id", "mobileNo", "mobile_no", "status", "status_enum", "activationDate", "activation_date",
            "createdDate", "created_on_utc");

    private static final String COLUMNS = "c.id AS id, c.display_name AS display_name, c.external_id AS external_id, "
            + "c.account_no AS account_no, o.id AS office_id, o.name AS office_name, c.mobile_no AS mobile_no, "
            + "c.status_enum AS status_enum, c.activation_date AS activation_date, c.created_on_utc AS created_on_utc";

    private static final String OWN_COLUMNS_MATCH = "(LOWER(c.account_no) LIKE :text OR LOWER(c.display_name) LIKE :text "
            + "OR LOWER(c.external_id) LIKE :text OR LOWER(c.mobile_no) LIKE :text)";

    private static final String ONLY_IDENTIFIER_MATCH = "c.id IN (SELECT i.client_id FROM m_client_identifier i "
            + "WHERE LOWER(i.document_key) LIKE :text) AND NOT COALESCE(" + OWN_COLUMNS_MATCH + ", FALSE)";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    /**
     * Tells if this search can do the request. The search needs a text that is long enough for a trigram index, and a
     * sort that it knows.
     */
    public boolean supports(String searchText, Pageable pageable) {
        if (searchText == null || searchText.length() < MIN_TEXT_LENGTH) {
            return false;
        }
        return pageable.getSort().stream().allMatch(order -> SORT_COLUMNS.containsKey(order.getProperty()));
    }

    public Page<SearchedClient> search(String searchText, Pageable pageable, String officeHierarchy, Collection<ClientStatus> statuses) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("text", "%" + searchText.toLowerCase(Locale.ROOT) + "%");
        String filters = filters(officeHierarchy, statuses, parameters);

        StringBuilder sql = new StringBuilder();
        sql.append("SELECT ").append(COLUMNS).append(" FROM m_client c JOIN m_office o ON o.id = c.office_id WHERE ").append(filters)
                .append(OWN_COLUMNS_MATCH);
        sql.append(" UNION ALL SELECT ").append(COLUMNS).append(" FROM m_client c JOIN m_office o ON o.id = c.office_id WHERE ")
                .append(filters).append(ONLY_IDENTIFIER_MATCH);
        SortColumns sortColumns = SortColumns.of(pageable.getSort());
        sql.append(" ORDER BY ").append(sortColumns.orderBySql());
        if (pageable.isPaged()) {
            sql.append(" LIMIT :limit OFFSET :offset");
            parameters.addValue("limit", pageable.getPageSize());
            parameters.addValue("offset", pageable.getOffset());
        }
        List<SearchedClient> content = jdbcTemplate.query(sql.toString(), parameters, (rs, rowNum) -> toSearchedClient(rs));

        return PageableExecutionUtils.getPage(content, pageable, () -> count(officeHierarchy, filters, parameters));
    }

    private long count(String officeHierarchy, String filters, MapSqlParameterSource parameters) {
        // The office name is not necessary for the count, thus the join is necessary only for the office filter.
        String from = Office.ROOT_HIERARCHY.equals(officeHierarchy) ? " FROM m_client c WHERE "
                : " FROM m_client c JOIN m_office o ON o.id = c.office_id WHERE ";
        String sql = "SELECT (SELECT COUNT(c.id)" + from + filters + OWN_COLUMNS_MATCH + ") + (SELECT COUNT(c.id)" + from + filters
                + ONLY_IDENTIFIER_MATCH + ")";
        Long total = jdbcTemplate.queryForObject(sql, parameters, Long.class);
        return total == null ? 0L : total;
    }

    /** Gives the office and status conditions, each followed by AND. */
    private static String filters(String officeHierarchy, Collection<ClientStatus> statuses, MapSqlParameterSource parameters) {
        StringBuilder filters = new StringBuilder();
        // All offices are in the hierarchy of the head office, thus the filter is necessary only for other offices.
        if (!Office.ROOT_HIERARCHY.equals(officeHierarchy)) {
            filters.append("o.hierarchy LIKE :hierarchy AND ");
            parameters.addValue("hierarchy", officeHierarchy + "%");
        }
        if (statuses != null && !statuses.isEmpty()) {
            filters.append("c.status_enum IN (:statuses) AND ");
            parameters.addValue("statuses", statuses.stream().map(ClientStatus::getValue).toList());
        }
        return filters.toString();
    }

    /** The ORDER BY items of a sort. Only the column names in {@link #SORT_COLUMNS} go into the SQL. */
    static final class SortColumns {

        private final String orderBySql;

        private SortColumns(String orderBySql) {
            this.orderBySql = orderBySql;
        }

        static SortColumns of(Sort sort) {
            if (sort.isUnsorted()) {
                return new SortColumns("id DESC");
            }
            List<String> items = new ArrayList<>();
            for (Sort.Order order : sort) {
                String column = SORT_COLUMNS.get(order.getProperty());
                if (column == null) {
                    throw new IllegalArgumentException("The client search cannot sort by " + order.getProperty());
                }
                items.add(column + (order.isAscending() ? " ASC" : " DESC"));
            }
            return new SortColumns(String.join(", ", items));
        }

        String orderBySql() {
            return orderBySql;
        }
    }

    private static SearchedClient toSearchedClient(ResultSet rs) throws SQLException {
        return new SearchedClient(rs.getLong("id"), rs.getString("display_name"), ExternalIdFactory.produce(rs.getString("external_id")),
                rs.getString("account_no"), rs.getLong("office_id"), rs.getString("office_name"), rs.getString("mobile_no"),
                rs.getObject("status_enum", Integer.class), rs.getObject("activation_date", LocalDate.class),
                rs.getObject("created_on_utc", OffsetDateTime.class));
    }
}
