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
package org.apache.fineract.portfolio.account.service;

import static org.apache.fineract.query.QMAccountTransferDetails.mAccountTransferDetails;
import static org.apache.fineract.query.QMAccountTransferStandingInstructions.mAccountTransferStandingInstructions;
import static org.apache.fineract.query.QMAccountTransferTransaction.mAccountTransferTransaction;
import static org.apache.fineract.query.QMCurrency.mCurrency;
import static org.apache.fineract.query.QMPaymentDetail.mPaymentDetail;
import static org.apache.fineract.query.QMPaymentType.mPaymentType;

import com.querydsl.core.types.Expression;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.core.types.dsl.Wildcard;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.portfolio.account.PortfolioAccountType;
import org.apache.fineract.portfolio.account.data.AccountTransferData;
import org.apache.fineract.portfolio.account.data.PortfolioAccountDTO;
import org.apache.fineract.portfolio.account.data.PortfolioAccountData;
import org.apache.fineract.portfolio.account.domain.AccountTransferProjection;
import org.apache.fineract.portfolio.account.domain.AccountTransferProjection.Side;
import org.apache.fineract.portfolio.account.domain.AccountTransferType;
import org.apache.fineract.portfolio.account.exception.AccountTransferNotFoundException;
import org.apache.fineract.portfolio.account.mapper.AccountTransfersMapper;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

@RequiredArgsConstructor
public class AccountTransfersReadPlatformServiceImpl implements AccountTransfersReadPlatformService {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Side FROM = new Side("from");
    private static final Side TO = new Side("to");
    private static final AccountTransferProjection PROJECTION = new AccountTransferProjection(FROM, TO);
    private static final Map<String, ComparableExpressionBase<?>> ORDER_BY_COLUMNS = Map.ofEntries(
            Map.entry("id", mAccountTransferTransaction.id), Map.entry("att.id", mAccountTransferTransaction.id),
            Map.entry("transferdate", mAccountTransferTransaction.transactionDate),
            Map.entry("att.transaction_date", mAccountTransferTransaction.transactionDate),
            Map.entry("transfertime", mAccountTransferTransaction.transactionTime),
            Map.entry("att.transaction_time", mAccountTransferTransaction.transactionTime),
            Map.entry("transfertimeoffset", mAccountTransferTransaction.transactionTimeOffset),
            Map.entry("att.transaction_time_offset", mAccountTransferTransaction.transactionTimeOffset),
            Map.entry("transferamount", mAccountTransferTransaction.amount), Map.entry("att.amount", mAccountTransferTransaction.amount),
            Map.entry("transferdescription", mAccountTransferTransaction.description),
            Map.entry("att.description", mAccountTransferTransaction.description),
            Map.entry("isreversed", mAccountTransferTransaction.isReversed),
            Map.entry("att.is_reversed", mAccountTransferTransaction.isReversed),
            Map.entry("currencycode", mAccountTransferTransaction.currencyCode),
            Map.entry("att.currency_code", mAccountTransferTransaction.currencyCode),
            Map.entry("currencydigits", mAccountTransferTransaction.currencyDigits),
            Map.entry("att.currency_digits", mAccountTransferTransaction.currencyDigits), Map.entry("fromofficename", FROM.office().name),
            Map.entry("fromoff.name", FROM.office().name), Map.entry("toofficename", TO.office().name),
            Map.entry("tooff.name", TO.office().name), Map.entry("fromclientname", FROM.client().displayName),
            Map.entry("fromclient.display_name", FROM.client().displayName), Map.entry("toclientname", TO.client().displayName),
            Map.entry("toclient.display_name", TO.client().displayName));

    protected final JdbcTemplate jdbcTemplate;
    protected final ClientReadPlatformService clientReadPlatformService;
    protected final OfficeReadPlatformService officeReadPlatformService;
    protected final PortfolioAccountReadPlatformService portfolioAccountReadPlatformService;
    protected final ColumnValidator columnValidator;
    protected final DatabaseSpecificSQLGenerator sqlGenerator;
    // mapper
    protected final AccountTransfersMapper accountTransfersMapper;
    // pagination
    protected final PaginationHelper paginationHelper;
    protected final SqlValidator sqlValidator;
    protected final SQLQueryFactory queryFactory;

    @Override
    public AccountTransferData retrieveTemplate(final Long fromOfficeId, final Long fromClientId, final Long fromAccountId,
            final Integer fromAccountType, final Long toOfficeId, final Long toClientId, final Long toAccountId,
            final Integer toAccountType) {

        final EnumOptionData loanAccountType = AccountTransferEnumerations.accountType(PortfolioAccountType.LOAN);
        final EnumOptionData savingsAccountType = AccountTransferEnumerations.accountType(PortfolioAccountType.SAVINGS);

        final Integer mostRelevantFromAccountType = fromAccountType;
        final Collection<EnumOptionData> fromAccountTypeOptions = Arrays.asList(savingsAccountType, loanAccountType);
        final Collection<EnumOptionData> toAccountTypeOptions;
        if (mostRelevantFromAccountType != null && mostRelevantFromAccountType == 1) {
            // overpaid loan amt transfer to savings account
            toAccountTypeOptions = Arrays.asList(savingsAccountType);
        } else {
            toAccountTypeOptions = Arrays.asList(loanAccountType, savingsAccountType);
        }
        final Integer mostRelevantToAccountType = toAccountType;

        final EnumOptionData fromAccountTypeData = AccountTransferEnumerations.accountType(mostRelevantFromAccountType);
        final EnumOptionData toAccountTypeData = AccountTransferEnumerations.accountType(mostRelevantToAccountType);

        // from settings
        OfficeData fromOffice = null;
        ClientData fromClient = null;
        PortfolioAccountData fromAccount = null;

        OfficeData toOffice = null;
        ClientData toClient = null;
        PortfolioAccountData toAccount = null;

        // template
        Collection<PortfolioAccountData> fromAccountOptions = null;
        Collection<PortfolioAccountData> toAccountOptions = null;

        Long mostRelevantFromOfficeId = fromOfficeId;
        Long mostRelevantFromClientId = fromClientId;

        Long mostRelevantToOfficeId = toOfficeId;
        Long mostRelevantToClientId = toClientId;

        if (fromAccountId != null) {
            Integer accountType;
            if (mostRelevantFromAccountType == 1) {
                accountType = PortfolioAccountType.LOAN.getValue();
            } else {
                accountType = PortfolioAccountType.SAVINGS.getValue();
            }
            fromAccount = this.portfolioAccountReadPlatformService.retrieveOne(fromAccountId, accountType);

            // override provided fromClient with client of account
            mostRelevantFromClientId = fromAccount.getClientId();
        }

        if (mostRelevantFromClientId != null) {
            fromClient = this.clientReadPlatformService.retrieveOne(mostRelevantFromClientId);
            mostRelevantFromOfficeId = fromClient.getOfficeId();
            long[] loanStatus = null;
            if (mostRelevantFromAccountType == 1) {
                loanStatus = new long[] { 300, 700 };
            }
            PortfolioAccountDTO portfolioAccountDTO = new PortfolioAccountDTO(mostRelevantFromAccountType, mostRelevantFromClientId,
                    loanStatus);
            fromAccountOptions = this.portfolioAccountReadPlatformService.retrieveAllForLookup(portfolioAccountDTO);
        }

        Collection<OfficeData> fromOfficeOptions = null;
        Collection<ClientData> fromClientOptions = null;
        if (mostRelevantFromOfficeId != null) {
            fromOffice = this.officeReadPlatformService.retrieveOffice(mostRelevantFromOfficeId);
            fromOfficeOptions = this.officeReadPlatformService.retrieveAllOfficesForDropdown();
            fromClientOptions = this.clientReadPlatformService.retrieveAllForLookupByOfficeId(mostRelevantFromOfficeId);
        }

        // defaults
        final LocalDate transferDate = DateUtils.getBusinessLocalDate();
        Collection<OfficeData> toOfficeOptions = fromOfficeOptions;
        Collection<ClientData> toClientOptions = null;

        if (toAccountId != null && fromAccount != null) {
            toAccount = this.portfolioAccountReadPlatformService.retrieveOne(toAccountId, mostRelevantToAccountType,
                    fromAccount.getCurrencyCodeFromCurrency());
            mostRelevantToClientId = toAccount.getClientId();
        }

        if (mostRelevantToClientId != null) {
            toClient = this.clientReadPlatformService.retrieveOne(mostRelevantToClientId);
            mostRelevantToOfficeId = toClient.getOfficeId();

            toClientOptions = this.clientReadPlatformService.retrieveAllForLookupByOfficeId(mostRelevantToOfficeId);

            toAccountOptions = retrieveToAccounts(fromAccount, mostRelevantToAccountType, mostRelevantToClientId);
        }

        if (mostRelevantToOfficeId != null) {
            toOffice = this.officeReadPlatformService.retrieveOffice(mostRelevantToOfficeId);
            toOfficeOptions = this.officeReadPlatformService.retrieveAllOfficesForDropdown();

            toClientOptions = this.clientReadPlatformService.retrieveAllForLookupByOfficeId(mostRelevantToOfficeId);
            if (toClientOptions != null && toClientOptions.size() == 1) {
                toClient = new ArrayList<>(toClientOptions).get(0);

                toAccountOptions = retrieveToAccounts(fromAccount, mostRelevantToAccountType, mostRelevantToClientId);
            }
        }

        return AccountTransferData.template(fromOffice, fromClient, fromAccountTypeData, fromAccount, transferDate, toOffice, toClient,
                toAccountTypeData, toAccount, fromOfficeOptions, fromClientOptions, fromAccountTypeOptions, fromAccountOptions,
                toOfficeOptions, toClientOptions, toAccountTypeOptions, toAccountOptions);
    }

    private Collection<PortfolioAccountData> retrieveToAccounts(final PortfolioAccountData excludeThisAccountFromOptions,
            final Integer toAccountType, final Long toClientId) {

        final String currencyCode = excludeThisAccountFromOptions != null ? excludeThisAccountFromOptions.getCurrencyCodeFromCurrency()
                : null;

        PortfolioAccountDTO portfolioAccountDTO = new PortfolioAccountDTO(toAccountType, toClientId, currencyCode, null, null);
        Collection<PortfolioAccountData> accountOptions = this.portfolioAccountReadPlatformService
                .retrieveAllForLookup(portfolioAccountDTO);
        if (!CollectionUtils.isEmpty(accountOptions)) {
            accountOptions.remove(excludeThisAccountFromOptions);
        } else {
            accountOptions = null;
        }

        return accountOptions;
    }

    @Override
    public Page<AccountTransferData> retrieveAll(final SearchParameters searchParameters, final Long accountDetailId) {
        Stream.of(searchParameters.getOrderBy(), searchParameters.getSortOrder(), searchParameters.getExternalId())
                .forEach(sqlValidator::validate);
        final StringBuilder sqlBuilder = new StringBuilder(200);
        sqlBuilder.append("select " + sqlGenerator.calcFoundRows() + " ");
        sqlBuilder.append(this.accountTransfersMapper.schema());
        Object[] finalObjectArray = {};
        if (accountDetailId != null) {
            sqlBuilder.append(" where att.account_transfer_details_id=?");
            finalObjectArray = new Object[] { accountDetailId };
        }

        if (searchParameters.hasOrderBy()) {
            sqlBuilder.append(" order by ").append(searchParameters.getOrderBy());
            this.columnValidator.validateSqlInjection(sqlBuilder.toString(), searchParameters.getOrderBy());
            if (searchParameters.hasSortOrder()) {
                sqlBuilder.append(' ').append(searchParameters.getSortOrder());
                this.columnValidator.validateSqlInjection(sqlBuilder.toString(), searchParameters.getSortOrder());
            }
        }

        if (searchParameters.hasLimit()) {
            sqlBuilder.append(" limit ").append(searchParameters.getLimit());
            if (searchParameters.hasOffset()) {
                sqlBuilder.append(" offset ").append(searchParameters.getOffset());
            }
        }

        return this.paginationHelper.fetchPage(this.jdbcTemplate, sqlBuilder.toString(), finalObjectArray, this.accountTransfersMapper);
    }

    @Override
    public AccountTransferData retrieveOne(final Long transferId) {

        try {
            final String sql = "select " + this.accountTransfersMapper.schema() + " where att.id = ?";

            return this.jdbcTemplate.queryForObject(sql, this.accountTransfersMapper, new Object[] { transferId }); // NOSONAR
        } catch (final EmptyResultDataAccessException e) {
            throw new AccountTransferNotFoundException(transferId, e);
        }
    }

    @Override
    public Collection<Long> fetchPostInterestTransactionIds(final Long accountId) {
        final String sql = "select att.from_savings_transaction_id from m_account_transfer_transaction att inner join m_account_transfer_details atd on atd.id = att.account_transfer_details_id where atd.from_savings_account_id=? and att.is_reversed = false and atd.transfer_type = ?";

        return this.jdbcTemplate.queryForList(sql, Long.class, accountId, AccountTransferType.INTEREST_TRANSFER.getValue());
    }

    @Override
    public Collection<Long> fetchPostInterestTransactionIdsWithPivotDate(final Long accountId, final LocalDate pivotDate) {
        final String sql = "select att.from_savings_transaction_id from m_account_transfer_transaction att inner join m_account_transfer_details atd on atd.id = att.account_transfer_details_id where atd.from_savings_account_id=? and att.is_reversed = false and atd.transfer_type = ? and att.transaction_date >= ?";

        return this.jdbcTemplate.queryForList(sql, Long.class, accountId, AccountTransferType.INTEREST_TRANSFER.getValue(), pivotDate);
    }

    @Override
    public boolean isAccountTransfer(final Long transactionId, final PortfolioAccountType accountType) {
        final StringBuilder sql = new StringBuilder("select count(*) from m_account_transfer_transaction at where ");
        if (PortfolioAccountType.LOAN.equals(accountType)) {
            sql.append("at.from_loan_transaction_id=").append(transactionId).append(" or at.to_loan_transaction_id=").append(transactionId);
        } else {
            sql.append("at.from_savings_transaction_id=").append(transactionId).append(" or at.to_savings_transaction_id=")
                    .append(transactionId);
        }

        final int count = this.jdbcTemplate.queryForObject(sql.toString(), Integer.class);
        return count > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AccountTransferData> retrieveByStandingInstruction(final Long id, final SearchParameters searchParameters) {
        final SQLQuery<AccountTransferData> page = standingInstructionQuery(PROJECTION, id);
        if (searchParameters.hasOrderBy()) {
            applyOrdering(page, searchParameters);
        }
        final Integer limit = searchParameters.hasLimit() ? searchParameters.getLimit() : null;
        final int offset = limit != null && searchParameters.hasOffset() ? searchParameters.getOffset() : 0;
        if (limit != null) {
            page.limit(limit).offset(offset);
        }
        final List<AccountTransferData> items = page.fetch();
        if (limit == null || (items.size() < limit && (offset == 0 || !items.isEmpty()))) {
            return new Page<>(items, Math.addExact(offset, items.size()));
        }
        final Long total = standingInstructionQuery(Wildcard.count, id).fetchOne();
        return new Page<>(items, Math.toIntExact(Objects.requireNonNull(total)));
    }

    private void applyOrdering(final SQLQuery<AccountTransferData> page, final SearchParameters parameters) {
        final String orderBy = parameters.getOrderBy();
        sqlValidator.validate("column", orderBy);
        final String sortOrder = parameters.getSortOrder();
        if (parameters.hasSortOrder()) {
            sqlValidator.validate("column", sortOrder);
        }
        final String[] keys = StringUtils.split(orderBy, ',');
        for (int index = 0; index < keys.length; index++) {
            final String key = keys[index].trim();
            final ComparableExpressionBase<?> column = ORDER_BY_COLUMNS.get(key.toLowerCase(Locale.ROOT));
            if (column == null) {
                throw new InputValidationException("orderBy column '" + key + "' is not supported");
            }
            final boolean descending = index == keys.length - 1 && "DESC".equalsIgnoreCase(sortOrder);
            page.orderBy(descending ? column.desc() : column.asc());
        }
    }

    private <T> SQLQuery<T> standingInstructionQuery(final Expression<T> projection, final Long id) {
        return transferQuery(projection).join(mAccountTransferStandingInstructions)
                .on(mAccountTransferStandingInstructions.accountTransferDetailsId.eq(mAccountTransferTransaction.accountTransferDetailsId))
                .where(mAccountTransferStandingInstructions.id.eq(id));
    }

    private <T> SQLQuery<T> transferQuery(final Expression<T> projection) {
        return queryFactory.select(projection).from(mAccountTransferTransaction)
                .leftJoin(mAccountTransferTransaction.mAccountTransferTransactionAccountDetailFK, mAccountTransferDetails)
                .leftJoin(mAccountTransferTransaction.mAccountTransferTransactionMPaymentDetailFK, mPaymentDetail)
                .leftJoin(mPaymentDetail.mPaymentDetailMPaymentTypeFK, mPaymentType).join(mCurrency)
                .on(mCurrency.code.eq(mAccountTransferTransaction.currencyCode))
                .join(mAccountTransferDetails.mAccountTransferDetailsFromOfficeFK, FROM.office())
                .join(mAccountTransferDetails.mAccountTransferDetailsToOfficeFK, TO.office())
                .join(mAccountTransferDetails.mAccountTransferDetailsFromClientFK, FROM.client())
                .join(mAccountTransferDetails.mAccountTransferDetailsToClientFK, TO.client())
                .leftJoin(mAccountTransferDetails.mAccountTransferDetailsFromSavingsAccountFK, FROM.savings())
                .leftJoin(mAccountTransferDetails.mAccountTransferDetailsFromLoanAccountFK, FROM.loan())
                .leftJoin(mAccountTransferDetails.mAccountTransferDetailsToSavingsAccountFK, TO.savings())
                .leftJoin(mAccountTransferDetails.mAccountTransferDetailsToLoanAccountFK, TO.loan())
                .leftJoin(mAccountTransferTransaction.mAccountTransferTransactionFromMSavingsTransactionFK, FROM.savingsTransaction())
                .leftJoin(mAccountTransferTransaction.mAccountTransferTransactionToMSavingsTransactionFK, TO.savingsTransaction())
                .leftJoin(FROM.loanTransaction()).on(FROM.loanTransaction().id.eq(mAccountTransferTransaction.fromSavingsTransactionId))
                .leftJoin(TO.loanTransaction()).on(TO.loanTransaction().id.eq(mAccountTransferTransaction.toSavingsTransactionId));
    }

    @Override
    public AccountTransferData retrieveRefundByTransferTemplate(final Long fromOfficeId, final Long fromClientId, final Long fromAccountId,
            final Integer fromAccountType, final Long toOfficeId, final Long toClientId, final Long toAccountId,
            final Integer toAccountType) {
        final EnumOptionData loanAccountType = AccountTransferEnumerations.accountType(PortfolioAccountType.LOAN);
        final EnumOptionData savingsAccountType = AccountTransferEnumerations.accountType(PortfolioAccountType.SAVINGS);

        final Integer mostRelevantFromAccountType = fromAccountType;
        final Collection<EnumOptionData> fromAccountTypeOptions = Arrays.asList(savingsAccountType, loanAccountType);
        final Collection<EnumOptionData> toAccountTypeOptions;
        if (mostRelevantFromAccountType == 1) {
            // overpaid loan amt transfer to savings account
            toAccountTypeOptions = Arrays.asList(savingsAccountType);
        } else {
            toAccountTypeOptions = Arrays.asList(loanAccountType, savingsAccountType);
        }
        final Integer mostRelevantToAccountType = toAccountType;

        final EnumOptionData fromAccountTypeData = AccountTransferEnumerations.accountType(mostRelevantFromAccountType);
        final EnumOptionData toAccountTypeData = AccountTransferEnumerations.accountType(mostRelevantToAccountType);

        // from settings
        OfficeData fromOffice = null;
        ClientData fromClient = null;
        PortfolioAccountData fromAccount = null;

        OfficeData toOffice = null;
        ClientData toClient = null;
        PortfolioAccountData toAccount = null;

        // template
        Collection<PortfolioAccountData> fromAccountOptions = null;
        Collection<PortfolioAccountData> toAccountOptions = null;

        Long mostRelevantFromOfficeId = fromOfficeId;
        Long mostRelevantFromClientId = fromClientId;

        Long mostRelevantToOfficeId = toOfficeId;
        Long mostRelevantToClientId = toClientId;

        if (fromAccountId != null) {
            Integer accountType;
            if (mostRelevantFromAccountType == 1) {
                accountType = PortfolioAccountType.LOAN.getValue();
            } else {
                accountType = PortfolioAccountType.SAVINGS.getValue();
            }
            fromAccount = this.portfolioAccountReadPlatformService.retrieveOneByPaidInAdvance(fromAccountId, accountType);

            // override provided fromClient with client of account
            mostRelevantFromClientId = fromAccount.getClientId();
        }

        if (mostRelevantFromClientId != null) {
            fromClient = this.clientReadPlatformService.retrieveOne(mostRelevantFromClientId);
            mostRelevantFromOfficeId = fromClient.getOfficeId();
            long[] loanStatus = null;
            if (mostRelevantFromAccountType == 1) {
                loanStatus = new long[] { 300, 700 };
            }
            PortfolioAccountDTO portfolioAccountDTO = new PortfolioAccountDTO(mostRelevantFromAccountType, mostRelevantFromClientId,
                    loanStatus);
            fromAccountOptions = this.portfolioAccountReadPlatformService.retrieveAllForLookup(portfolioAccountDTO);
        }

        Collection<OfficeData> fromOfficeOptions = null;
        Collection<ClientData> fromClientOptions = null;
        if (mostRelevantFromOfficeId != null) {
            fromOffice = this.officeReadPlatformService.retrieveOffice(mostRelevantFromOfficeId);
            fromOfficeOptions = this.officeReadPlatformService.retrieveAllOfficesForDropdown();
            fromClientOptions = this.clientReadPlatformService.retrieveAllForLookupByOfficeId(mostRelevantFromOfficeId);
        }

        // defaults
        final LocalDate transferDate = DateUtils.getBusinessLocalDate();
        Collection<OfficeData> toOfficeOptions = fromOfficeOptions;
        Collection<ClientData> toClientOptions = null;

        if (toAccountId != null && fromAccount != null) {
            toAccount = this.portfolioAccountReadPlatformService.retrieveOne(toAccountId, mostRelevantToAccountType,
                    fromAccount.getCurrencyCodeFromCurrency());
            mostRelevantToClientId = toAccount.getClientId();
        }

        if (mostRelevantToClientId != null) {
            toClient = this.clientReadPlatformService.retrieveOne(mostRelevantToClientId);
            mostRelevantToOfficeId = toClient.getOfficeId();

            toClientOptions = this.clientReadPlatformService.retrieveAllForLookupByOfficeId(mostRelevantToOfficeId);

            toAccountOptions = retrieveToAccounts(fromAccount, mostRelevantToAccountType, mostRelevantToClientId);
        }

        if (mostRelevantToOfficeId != null) {
            toOffice = this.officeReadPlatformService.retrieveOffice(mostRelevantToOfficeId);
            toOfficeOptions = this.officeReadPlatformService.retrieveAllOfficesForDropdown();

            toClientOptions = this.clientReadPlatformService.retrieveAllForLookupByOfficeId(mostRelevantToOfficeId);
            if (toClientOptions != null && toClientOptions.size() == 1) {
                toClient = new ArrayList<>(toClientOptions).get(0);

                toAccountOptions = retrieveToAccounts(fromAccount, mostRelevantToAccountType, mostRelevantToClientId);
            }
        }

        return AccountTransferData.template(fromOffice, fromClient, fromAccountTypeData, fromAccount, transferDate, toOffice, toClient,
                toAccountTypeData, toAccount, fromOfficeOptions, fromClientOptions, fromAccountTypeOptions, fromAccountOptions,
                toOfficeOptions, toClientOptions, toAccountTypeOptions, toAccountOptions);
    }

    @Override
    public BigDecimal getTotalTransactionAmount(Long accountId, Integer accountType, LocalDate transactionDate) {
        final String sql = """
                select sum(trans.amount) as totalTransactionAmount
                from m_account_transfer_details as det
                inner join m_account_transfer_transaction as trans
                on det.id = trans.account_transfer_details_id
                where trans.is_reversed = false
                and trans.transaction_date = ?
                and IF(1=?, det.from_loan_account_id = ?, det.from_savings_account_id = ?)\s""";

        return this.jdbcTemplate.queryForObject(sql, BigDecimal.class, DATE_TIME_FORMATTER.format(transactionDate), accountType, accountId,
                accountId);
    }
}
