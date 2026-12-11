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
package org.apache.fineract.test.helper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.ExternalAssetOwnersApi;
import org.apache.fineract.client.feign.services.JournalEntriesApi;
import org.apache.fineract.client.models.ExternalOwnerJournalEntryData;
import org.apache.fineract.client.models.ExternalOwnerTransferJournalEntryData;
import org.apache.fineract.client.models.GetJournalEntriesTransactionIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionIdResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionsResponse;
import org.apache.fineract.client.models.JournalEntryData;
import org.apache.fineract.client.models.JournalEntryTransactionItem;
import org.apache.fineract.client.models.PageJournalEntryData;

/**
 * Reads all the pages of a list API. A list API gives a maximum of {@link #PAGE_SIZE} rows in one page.
 */
public final class PageReader {

    public static final int PAGE_SIZE = 100;

    private PageReader() {}

    /**
     * Reads the pages one after the other until a page has less than {@link #PAGE_SIZE} rows.
     *
     * @param pageReader
     *            gives the rows of the page with the given number. The first page has the number 0.
     * @return the rows of all the pages
     */
    public static <T> List<T> readAll(final IntFunction<List<T>> pageReader) {
        final List<T> rows = new ArrayList<>();
        List<T> page;
        int pageNumber = 0;
        do {
            page = pageReader.apply(pageNumber++);
            if (page == null) {
                break;
            }
            rows.addAll(page);
        } while (page.size() == PAGE_SIZE);
        return rows;
    }

    /**
     * Reads all the transactions of a working capital loan. The content of the response has the transactions of all the
     * pages.
     */
    public static GetWorkingCapitalLoanTransactionsResponse readAllWorkingCapitalLoanTransactions(final FineractFeignClient client,
            final Long loanId) {
        final List<GetWorkingCapitalLoanTransactionsResponse> responses = new ArrayList<>();
        final List<GetWorkingCapitalLoanTransactionIdResponse> transactions = readAll(page -> {
            final GetWorkingCapitalLoanTransactionsResponse response = client.workingCapitalLoanTransactions()
                    .retrieveWorkingCapitalLoanTransactionsByIdUniversal(loanId, Map.of("page", page, "size", PAGE_SIZE));
            responses.add(response);
            return response.getContent();
        });
        final GetWorkingCapitalLoanTransactionsResponse result = responses.getFirst();
        result.setContent(transactions);
        return result;
    }

    /**
     * Reads all the journal entries that agree with the filters. The page items of the response have the journal
     * entries of all the pages.
     */
    public static GetJournalEntriesTransactionIdResponse readAllJournalEntries(final JournalEntriesApi api,
            final Map<String, Object> filters) {
        final List<GetJournalEntriesTransactionIdResponse> responses = new ArrayList<>();
        final List<JournalEntryTransactionItem> journalEntries = readAll(page -> {
            final Map<String, Object> queryParams = new HashMap<>(filters);
            queryParams.put("offset", page * PAGE_SIZE);
            queryParams.put("limit", PAGE_SIZE);
            final GetJournalEntriesTransactionIdResponse response = api.retrieveAllJournalEntries(queryParams);
            responses.add(response);
            return response.getPageItems();
        });
        final GetJournalEntriesTransactionIdResponse result = responses.getFirst();
        result.setPageItems(journalEntries);
        return result;
    }

    /**
     * Reads all the journal entries of an external asset owner. The content of the response has the journal entries of
     * all the pages. For this API, the offset is the page number.
     */
    public static ExternalOwnerJournalEntryData readAllJournalEntriesOfOwner(final ExternalAssetOwnersApi api,
            final String ownerExternalId) {
        final List<ExternalOwnerJournalEntryData> responses = new ArrayList<>();
        final List<JournalEntryData> journalEntries = readAll(page -> {
            final ExternalOwnerJournalEntryData response = api.getJournalEntriesOfOwner(ownerExternalId,
                    Map.of("offset", page, "limit", PAGE_SIZE));
            responses.add(response);
            return response.getJournalEntryData() == null ? null : response.getJournalEntryData().getContent();
        });
        final ExternalOwnerJournalEntryData result = responses.getFirst();
        setContent(result.getJournalEntryData(), journalEntries);
        return result;
    }

    /**
     * Reads all the journal entries of an external asset owner transfer. The content of the response has the journal
     * entries of all the pages. For this API, the offset is the page number.
     */
    public static ExternalOwnerTransferJournalEntryData readAllJournalEntriesOfTransfer(final ExternalAssetOwnersApi api,
            final Long transferId) {
        final List<ExternalOwnerTransferJournalEntryData> responses = new ArrayList<>();
        final List<JournalEntryData> journalEntries = readAll(page -> {
            final ExternalOwnerTransferJournalEntryData response = api.getJournalEntriesOfTransfer(transferId,
                    Map.of("offset", page, "limit", PAGE_SIZE));
            responses.add(response);
            return response.getJournalEntryData() == null ? null : response.getJournalEntryData().getContent();
        });
        final ExternalOwnerTransferJournalEntryData result = responses.getFirst();
        setContent(result.getJournalEntryData(), journalEntries);
        return result;
    }

    private static void setContent(final PageJournalEntryData page, final List<JournalEntryData> journalEntries) {
        if (page != null) {
            page.setContent(journalEntries);
            page.setNumberOfElements(journalEntries.size());
        }
    }
}
