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

import com.querydsl.core.Tuple;
import com.querydsl.core.types.MappingProjection;
import java.sql.Date;
import java.time.ZoneOffset;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.query.QMClient;
import org.apache.fineract.query.QMOffice;

/**
 * Maps the columns of {@code m_client} and {@code m_office} to {@link SearchedClient}.
 */
final class SearchedClientProjection extends MappingProjection<SearchedClient> {

    private final QMClient client;
    private final QMOffice office;

    SearchedClientProjection(final QMClient client, final QMOffice office) {
        super(SearchedClient.class, client.id, client.displayName, client.externalId, client.accountNo, office.id, office.name,
                client.mobileNo, client.statusEnum, client.activationDate, client.createdOnUtc);
        this.client = client;
        this.office = office;
    }

    @Override
    protected SearchedClient map(final Tuple row) {
        final Date activationDate = row.get(client.activationDate);

        return new SearchedClient(row.get(client.id), row.get(client.displayName), ExternalIdFactory.produce(row.get(client.externalId)),
                row.get(client.accountNo), row.get(office.id), row.get(office.name), row.get(client.mobileNo), row.get(client.statusEnum),
                activationDate == null ? null : activationDate.toLocalDate(),
                // created_on_utc is NOT NULL
                row.get(client.createdOnUtc).toInstant().atOffset(ZoneOffset.UTC));
    }
}
