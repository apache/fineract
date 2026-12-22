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

import static org.apache.fineract.query.QMClient.mClient;
import static org.apache.fineract.query.QMClientIdentifier.mClientIdentifier;
import static org.apache.fineract.query.QMOffice.mOffice;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.SubQueryExpression;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.query.QMClient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds clients by a part of their account number, name, external ID, mobile number or identifier on PostgreSQL.
 * <p>
 * The query gives the same clients as the JPA query of {@link SearchingClientRepositoryImpl}, but PostgreSQL can use
 * the trigram indexes of the columns (Liquibase part 0301) for it. The JPA query compares the identifiers in an
 * {@code EXISTS} subquery inside an {@code OR}. PostgreSQL cannot use an index for such an {@code OR}, thus it reads
 * all the clients. This query has two parts:
 * <ol>
 * <li>the clients whose own columns contain the text, which PostgreSQL finds with the indexes of the 4 columns;</li>
 * <li>the clients that only an identifier matches, which PostgreSQL finds with the index of the identifiers.</li>
 * </ol>
 * The second part does not include the clients of the first part, thus a client occurs only one time.
 */
@Component
@RequiredArgsConstructor
public class PostgreSQLClientTextSearch {

    /**
     * The minimum length of a text that can use a trigram index. PostgreSQL reads all the clients for a shorter text,
     * and then the JPA query is faster, because it can stop when the page is full.
     */
    static final int MIN_TEXT_LENGTH = 3;

    /** The clients that the two parts of the query give. */
    private static final QMClient MATCHED_CLIENT = new QMClient("matched_client");

    /** The client attributes that the search can sort by, and the result columns for them. */
    private static final Map<String, ComparableExpressionBase<?>> SORT_COLUMNS = Map.of("id", MATCHED_CLIENT.id, "displayName",
            MATCHED_CLIENT.displayName, "accountNumber", MATCHED_CLIENT.accountNo, "externalId", MATCHED_CLIENT.externalId, "mobileNo",
            MATCHED_CLIENT.mobileNo, "status", MATCHED_CLIENT.statusEnum, "activationDate", MATCHED_CLIENT.activationDate, "createdDate",
            MATCHED_CLIENT.createdOnUtc);

    private final SQLQueryFactory queryFactory;

    /**
     * Tells if this search can do the request. The search needs a text that is long enough for a trigram index, and a
     * sort that it knows.
     */
    public boolean supports(final String searchText, final Pageable pageable) {
        if (searchText == null || searchText.length() < MIN_TEXT_LENGTH) {
            return false;
        }
        return pageable.getSort().stream().allMatch(order -> SORT_COLUMNS.containsKey(order.getProperty()));
    }

    @Transactional(readOnly = true)
    public Page<SearchedClient> search(final String searchText, final Pageable pageable, final String officeHierarchy,
            final Collection<ClientStatus> statuses) {
        final String pattern = "%" + searchText.toLowerCase(Locale.ROOT) + "%";
        // All offices are in the hierarchy of the head office, thus the filter is necessary only for other offices.
        final boolean allOffices = Office.ROOT_HIERARCHY.equals(officeHierarchy);

        final SQLQuery<SearchedClient> query = selectFromMatchedClients(new SearchedClientProjection(MATCHED_CLIENT, mOffice), pattern,
                statuses).join(mOffice).on(mOffice.id.eq(MATCHED_CLIENT.officeId)).orderBy(orderBy(pageable.getSort()));
        if (!allOffices) {
            query.where(isInHierarchy(officeHierarchy));
        }
        if (pageable.isPaged()) {
            query.limit(pageable.getPageSize()).offset(pageable.getOffset());
        }

        return PageableExecutionUtils.getPage(query.fetch(), pageable, () -> {
            final SQLQuery<Long> countQuery = selectFromMatchedClients(MATCHED_CLIENT.id.count(), pattern, statuses);
            // The count does not need the office name, thus the join is necessary only for the office filter.
            if (!allOffices) {
                countQuery.join(mOffice).on(mOffice.id.eq(MATCHED_CLIENT.officeId)).where(isInHierarchy(officeHierarchy));
            }
            return countQuery.fetchOne();
        });
    }

    private <T> SQLQuery<T> selectFromMatchedClients(final Expression<T> projection, final String pattern,
            final Collection<ClientStatus> statuses) {
        final BooleanExpression ownColumnsMatch = mClient.accountNo.lower().like(pattern).or(mClient.displayName.lower().like(pattern))
                .or(mClient.externalId.lower().like(pattern)).or(mClient.mobileNo.lower().like(pattern));
        final BooleanExpression identifierMatches = mClient.id.in(SQLExpressions.select(mClientIdentifier.clientId).from(mClientIdentifier)
                .where(mClientIdentifier.documentKey.lower().like(pattern)));
        // The external ID and the mobile number can be NULL. Then the comparison gives NULL, and NOT NULL is not true.
        final BooleanExpression onlyIdentifierMatches = identifierMatches.and(ownColumnsMatch.coalesce(false).not());

        return queryFactory.select(projection).from(
                SQLExpressions.unionAll(List.of(selectClients(ownColumnsMatch, statuses), selectClients(onlyIdentifierMatches, statuses))),
                MATCHED_CLIENT);
    }

    private static SubQueryExpression<Tuple> selectClients(final BooleanExpression condition, final Collection<ClientStatus> statuses) {
        final SQLQuery<Tuple> query = SQLExpressions.select(mClient.id, mClient.officeId, mClient.displayName, mClient.externalId,
                mClient.accountNo, mClient.mobileNo, mClient.statusEnum, mClient.activationDate, mClient.createdOnUtc).from(mClient)
                .where(condition);
        if (statuses != null && !statuses.isEmpty()) {
            query.where(mClient.statusEnum.in(statuses.stream().map(ClientStatus::getValue).toList()));
        }
        return query;
    }

    private static BooleanExpression isInHierarchy(final String officeHierarchy) {
        return mOffice.hierarchy.like(officeHierarchy + "%");
    }

    private static OrderSpecifier<?>[] orderBy(final Sort sort) {
        if (sort.isUnsorted()) {
            return new OrderSpecifier<?>[] { MATCHED_CLIENT.id.desc() };
        }
        return sort.stream().map(PostgreSQLClientTextSearch::orderBy).toArray(OrderSpecifier<?>[]::new);
    }

    private static OrderSpecifier<?> orderBy(final Sort.Order order) {
        final ComparableExpressionBase<?> column = SORT_COLUMNS.get(order.getProperty());
        if (column == null) {
            throw new IllegalArgumentException("The client search cannot sort by " + order.getProperty());
        }
        return order.isAscending() ? column.asc() : column.desc();
    }
}
