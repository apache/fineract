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
package org.apache.fineract.integrationtests;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.ClientSearchData;
import org.apache.fineract.client.models.ClientTextSearch;
import org.apache.fineract.client.models.GetClientsResponse;
import org.apache.fineract.client.models.GetLoansLoanIdResponse;
import org.apache.fineract.client.models.GetLoansResponse;
import org.apache.fineract.client.models.PageClientSearchData;
import org.apache.fineract.client.models.PagedRequestClientTextSearch;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.integrationtests.client.feign.FeignLoanTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRoleHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignUserHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientTestData;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/**
 * The loan list and the client search show a user only the records of the office of the user and of its child offices.
 * The total number of records must agree with the records that the pages show.
 */
public class LoanAndClientListOfficeScopeIntegrationTest extends FeignLoanTestBase {

    private static final String PASSWORD = "A1b2c3d4e5f$";
    private static final LocalDate OFFICE_OPENING_DATE = LocalDate.of(2010, 1, 1);
    private static final String LOAN_DATE = "1 January 2024";
    private static final int DEFAULT_PAGE_LIMIT = 10;
    private static final int MAX_PAGE_LIMIT = 100;

    private final FeignOfficeHelper officeHelper = new FeignOfficeHelper(FineractFeignClientHelper.getFineractFeignClient());

    @Test
    public void testLoanListShowsOnlyLoansOfTheUserOfficeWithTheirTotal() {
        Long userOfficeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        Long siblingOfficeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        Long clientId = createClientInOffice(userOfficeId, Utils.randomLastNameGenerator());
        Long siblingClientId = createClientInOffice(siblingOfficeId, Utils.randomLastNameGenerator());
        Long productId = createLoanProduct(create4IProgressive());

        List<Long> loanIds = new ArrayList<>();
        List<Long> siblingLoanIds = new ArrayList<>();
        runAt(LOAN_DATE, () -> {
            for (int i = 0; i < 3; i++) {
                loanIds.add(applyForLoan(applyLP2ProgressiveLoanRequest(clientId, productId, LOAN_DATE, 1000.0, 7.0, 3, null)));
            }
            siblingLoanIds.add(applyForLoan(applyLP2ProgressiveLoanRequest(siblingClientId, productId, LOAN_DATE, 1000.0, 7.0, 3, null)));
        });

        FineractFeignClient officeUser = createUserInOffice(userOfficeId, Map.of("READ_LOAN", true));

        // The first page is full, thus the server counts the loans.
        GetLoansResponse firstPage = ok(() -> officeUser.loans().retrieveAllLoans(null, 0, 2, "id", "ASC", null, null, null, null));
        assertThat(firstPage.getTotalFilteredRecords()).isEqualTo(3);
        assertThat(ids(firstPage)).isEqualTo(List.of(loanIds.get(0), loanIds.get(1)));

        // The last page is not full, thus the page itself gives the total.
        GetLoansResponse lastPage = ok(() -> officeUser.loans().retrieveAllLoans(null, 2, 2, "id", "ASC", null, null, null, null));
        assertThat(lastPage.getTotalFilteredRecords()).isEqualTo(3);
        assertThat(ids(lastPage)).isEqualTo(List.of(loanIds.get(2)));

        // The account number order gives the same sequence on one page and on two pages.
        GetLoansResponse allByAccountNo = ok(
                () -> officeUser.loans().retrieveAllLoans(null, 0, 3, "accountNo", "DESC", null, null, null, null));
        List<String> accountNos = allByAccountNo.getPageItems().stream().map(GetLoansLoanIdResponse::getAccountNo).toList();
        assertThat(accountNos).hasSize(3).isEqualTo(accountNos.stream().sorted(Comparator.reverseOrder()).toList());
        GetLoansResponse secondPageByAccountNo = ok(
                () -> officeUser.loans().retrieveAllLoans(null, 1, 2, "accountNo", "DESC", null, null, null, null));
        assertThat(secondPageByAccountNo.getPageItems().stream().map(GetLoansLoanIdResponse::getAccountNo).toList())
                .isEqualTo(accountNos.subList(1, 3));

        // A page after the last row is empty, thus the server counts the loans.
        GetLoansResponse emptyPage = ok(() -> officeUser.loans().retrieveAllLoans(null, 4, 2, "id", "ASC", null, null, null, null));
        assertThat(emptyPage.getTotalFilteredRecords()).isEqualTo(3);
        assertThat(ids(emptyPage)).isEmpty();

        // The head office user sees the loans of all offices.
        GetLoansResponse siblingLoans = ok(
                () -> fineractClient().loans().retrieveAllLoans(null, 0, 10, null, null, null, null, siblingClientId, null));
        assertThat(siblingLoans.getTotalFilteredRecords()).isEqualTo(1);
        assertThat(ids(siblingLoans)).isEqualTo(siblingLoanIds);

        GetLoansResponse clientLoans = ok(
                () -> fineractClient().loans().retrieveAllLoans(null, 0, 2, null, null, null, null, clientId, null));
        assertThat(clientLoans.getTotalFilteredRecords()).isEqualTo(3);
        assertThat(clientLoans.getPageItems()).hasSize(2);
    }

    @Test
    public void testClientSearchShowsOnlyClientsOfTheUserOfficeWithTheirTotal() {
        Long userOfficeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        Long siblingOfficeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        String lastname = Utils.randomStringGenerator("Scope_", 8);
        Long firstClientId = createClientInOffice(userOfficeId, lastname);
        Long secondClientId = createClientInOffice(userOfficeId, lastname);
        createClientInOffice(siblingOfficeId, lastname);

        FineractFeignClient officeUser = createUserInOffice(userOfficeId, Map.of("READ_CLIENT", true));

        // An empty text matches all clients that the user can see.
        PageClientSearchData allClients = search(officeUser, "", 0, 1);
        assertThat(allClients.getTotalElements()).isEqualTo(2);
        assertThat(allClients.getContent()).hasSize(1);
        assertThat(allClients.getContent().get(0).getOfficeId()).isEqualTo(userOfficeId);

        PageClientSearchData byName = search(officeUser, lastname, 0, 10);
        assertThat(byName.getTotalElements()).isEqualTo(2);
        assertThat(byName.getContent().stream().map(ClientSearchData::getId).collect(Collectors.toSet()))
                .isEqualTo(Set.of(firstClientId, secondClientId));

        // The head office user sees the clients of all offices.
        PageClientSearchData allOffices = search(fineractClient(), lastname, 0, 10);
        assertThat(allOffices.getTotalElements()).isEqualTo(3);
    }

    @Test
    public void testListPageHasADefaultAndAMaximumLimit() {
        Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getOfficeId();
        int clientCount = MAX_PAGE_LIMIT + 1;
        for (int i = 0; i < clientCount; i++) {
            createClientInOffice(officeId, Utils.randomLastNameGenerator());
        }

        // A request without a limit gets the default page, and the total shows that there are more clients.
        GetClientsResponse defaultPage = clientHelper.retrieveClients(Map.of("officeId", officeId));
        assertThat(defaultPage.getTotalFilteredRecords()).isEqualTo(clientCount);
        assertThat(defaultPage.getPageItems()).hasSize(DEFAULT_PAGE_LIMIT);

        // A limit from 1 to the maximum does not change.
        GetClientsResponse smallerPage = clientHelper.retrieveClients(Map.of("officeId", officeId, "limit", 25));
        assertThat(smallerPage.getPageItems()).hasSize(25);

        // A larger limit, or a limit of 0 or less, gets the maximum.
        GetClientsResponse largerPage = clientHelper.retrieveClients(Map.of("officeId", officeId, "limit", 500));
        assertThat(largerPage.getPageItems()).hasSize(MAX_PAGE_LIMIT);
        GetClientsResponse noLimitPage = clientHelper.retrieveClients(Map.of("officeId", officeId, "limit", -1));
        assertThat(noLimitPage.getPageItems()).hasSize(MAX_PAGE_LIMIT);

        // The next page gives the last client.
        GetClientsResponse lastPage = clientHelper
                .retrieveClients(Map.of("officeId", officeId, "offset", MAX_PAGE_LIMIT, "limit", MAX_PAGE_LIMIT));
        assertThat(lastPage.getPageItems()).hasSize(1);

        // The client search gets the same page limits.
        assertThat(search(fineractClient(), "", 0, 500).getContent()).hasSize(MAX_PAGE_LIMIT);

        // The loan list also returns the default page when the request has no limit.
        GetLoansResponse loans = ok(() -> fineractClient().loans().retrieveAllLoans(null, null, null, "id", "ASC", null, null, null, null));
        assertThat(loans.getPageItems()).hasSize(Math.min(loans.getTotalFilteredRecords(), DEFAULT_PAGE_LIMIT));
    }

    private static List<Long> ids(GetLoansResponse response) {
        return response.getPageItems().stream().map(GetLoansLoanIdResponse::getId).toList();
    }

    private PageClientSearchData search(FineractFeignClient client, String text, int page, int size) {
        PagedRequestClientTextSearch request = new PagedRequestClientTextSearch().request(new ClientTextSearch().text(text)).page(page)
                .size(size);
        return ok(() -> client.clientSearchV2().searchClientsByText(request));
    }

    private Long createClientInOffice(Long officeId, String lastname) {
        return clientHelper
                .createClient(new PostClientsRequest().officeId(officeId).legalFormId(1L).firstname(Utils.randomFirstNameGenerator())
                        .lastname(lastname).active(true).activationDate(ClientTestData.DEFAULT_ACTIVATION_DATE)
                        .dateFormat(LoanTestData.DATETIME_PATTERN).locale(LoanTestData.LOCALE))
                .getClientId();
    }

    private FineractFeignClient createUserInOffice(Long officeId, Map<String, Boolean> permissions) {
        String username = Utils.uniqueRandomStringGenerator("usr", 8);
        Long roleId = FeignRoleHelper.createRole();
        FeignRoleHelper.addPermissionsToRole(roleId, permissions);
        FeignUserHelper.createUser(new PostUsersRequest().username(username).firstname("Test").lastname("User").email("test@localhost")
                .officeId(officeId).roles(List.of(roleId)).password(PASSWORD).repeatPassword(PASSWORD).sendPasswordToEmail(false));
        return FineractFeignClientHelper.createNewFineractFeignClient(username, PASSWORD);
    }
}
