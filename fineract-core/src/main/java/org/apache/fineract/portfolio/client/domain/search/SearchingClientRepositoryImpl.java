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

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.jpa.CriteriaQueryFactory;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientIdentifier;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class SearchingClientRepositoryImpl implements SearchingClientRepository {

    @PersistenceContext
    private EntityManager entityManager;

    private final CriteriaQueryFactory criteriaQueryFactory;
    private final DatabaseTypeResolver databaseTypeResolver;
    private final PostgreSQLClientTextSearch postgreSQLClientTextSearch;

    @Override
    public Page<SearchedClient> searchByText(String searchText, Pageable pageable, String officeHierarchy,
            Collection<ClientStatus> statuses) {
        // On PostgreSQL a text search can use the trigram indexes. The JPA query below reads all the clients.
        if (databaseTypeResolver.isPostgreSQL() && postgreSQLClientTextSearch.supports(searchText, pageable)) {
            return postgreSQLClientTextSearch.search(searchText, pageable, officeHierarchy, statuses);
        }
        /*
         * this whole thing can be replaced with Spring Data JPA 3+ with a findBy(Specification, Pageable) call but at
         * this point the upgrade is too costly
         *
         * https://github.com/spring-projects/spring-data-jpa/issues/2499
         */
        String hierarchyLikeValue = officeHierarchy + "%";

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<SearchedClient> query = cb.createQuery(SearchedClient.class);

        Root<Client> root = query.from(Client.class);
        Path<Office> office = root.get("office");

        // The count query uses the same specification. Thus each predicate must not repeat rows of a client: a repeated
        // row would need a DISTINCT, and a count of distinct rows is much slower than a plain count.
        Specification<Client> spec = (r, q, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            // All offices are in the hierarchy of the head office, thus the filter is necessary only for other offices.
            if (!Office.ROOT_HIERARCHY.equals(officeHierarchy)) {
                predicates.add(cb.like(r.get("office").get("hierarchy"), hierarchyLikeValue));
            }

            // An empty text matches all clients. Thus the query must not compare the text with each client.
            if (searchText != null && !searchText.isEmpty()) {
                String searchLikeValue = "%" + searchText.toLowerCase(Locale.ROOT) + "%";
                // A subquery finds the identifiers. A join to the identifiers would repeat a client for each
                // identifier.
                Subquery<Long> identifier = q.subquery(Long.class);
                Root<ClientIdentifier> identity = identifier.from(ClientIdentifier.class);
                identifier.select(identity.<Long>get("id")).where(cb.equal(identity.get("client"), r),
                        cb.like(cb.lower(identity.get("documentKey")), searchLikeValue));

                predicates.add(cb.or(cb.like(cb.lower(r.get("accountNumber")), searchLikeValue),
                        cb.like(cb.lower(r.get("displayName")), searchLikeValue),
                        cb.like(cb.function("LOWER", String.class, r.get("externalId")), searchLikeValue),
                        cb.like(cb.lower(r.get("mobileNo")), searchLikeValue), cb.exists(identifier)));
            }

            // no statuses requested means no status filter: every client matching the text is returned
            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(r.get("status").in(statuses.stream().map(ClientStatus::getValue).toList()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
        criteriaQueryFactory.applySpecificationToCriteria(root, spec, query);

        List<Order> orders = criteriaQueryFactory.ordersFromPageable(pageable, cb, root, () -> cb.desc(root.get("id")));
        query.orderBy(orders);

        query.select(cb.construct(SearchedClient.class, root.get("id"), root.get("displayName"), root.get("externalId"),
                root.get("accountNumber"), office.get("id"), office.get("name"), root.get("mobileNo"), root.get("status"),
                root.get("activationDate"), root.get("createdDate")));

        TypedQuery<SearchedClient> queryToExecute = entityManager.createQuery(query);

        return criteriaQueryFactory.readPage(queryToExecute, Client.class, pageable, spec);
    }
}
