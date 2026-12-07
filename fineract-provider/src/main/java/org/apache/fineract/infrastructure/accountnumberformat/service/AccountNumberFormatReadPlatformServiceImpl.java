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
package org.apache.fineract.infrastructure.accountnumberformat.service;

import static org.apache.fineract.query.QCAccountNumberFormat.cAccountNumberFormat;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.accountnumberformat.data.AccountNumberFormatData;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatEnumerations;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatEnumerations.AccountNumberPrefixType;
import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.apache.fineract.infrastructure.accountnumberformat.exception.AccountNumberFormatNotFoundException;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountNumberFormatReadPlatformServiceImpl implements AccountNumberFormatReadPlatformService {

    private static final Logger LOG = LoggerFactory.getLogger(AccountNumberFormatReadPlatformServiceImpl.class);

    private final JdbcTemplate jdbcTemplate;
    private final SQLQueryFactory queryFactory;

    // data mapper
    private final AccountNumberFormatMapper accountNumberFormatMapper = new AccountNumberFormatMapper();

    private static final class AccountNumberFormatMapper implements RowMapper<AccountNumberFormatData> {

        private static final String ACCOUNT_NUMBER_FORMAT_SCHEMA = """
                anf.id as id, anf.account_type_enum as accountTypeEnum, anf.prefix_type_enum as prefixTypeEnum, anf.prefix_character as prefixCharacter
                from c_account_number_format anf\s""";

        AccountNumberFormatMapper() {}

        private String schema() {
            return ACCOUNT_NUMBER_FORMAT_SCHEMA;
        }

        @Override
        public AccountNumberFormatData mapRow(final ResultSet rs, @SuppressWarnings("unused") final int rowNum) throws SQLException {

            final Long id = rs.getLong("id");
            final Integer accountTypeEnum = rs.getInt("accountTypeEnum");
            final Integer prefixTypeEnum = JdbcSupport.getInteger(rs, "prefixTypeEnum");
            final String prefixCharacter = rs.getString("prefixCharacter");
            return toData(id, accountTypeEnum, prefixTypeEnum, prefixCharacter);
        }
    }

    private static AccountNumberFormatData toData(final Long id, final Integer accountTypeEnum, final Integer prefixTypeEnum,
            final String prefixCharacter) {
        final EnumOptionData accountNumberType = AccountNumberFormatEnumerations.entityAccountType(accountTypeEnum);
        EnumOptionData prefixType = null;
        if (prefixTypeEnum != null) {
            prefixType = AccountNumberFormatEnumerations.accountNumberPrefixType(prefixTypeEnum);
        }
        return new AccountNumberFormatData(id, accountNumberType, prefixType, prefixCharacter);
    }

    @Override
    public List<AccountNumberFormatData> getAllAccountNumberFormats() {
        return this.queryFactory
                .select(cAccountNumberFormat.id, cAccountNumberFormat.accountTypeEnum, cAccountNumberFormat.prefixTypeEnum,
                        cAccountNumberFormat.prefixCharacter) //
                .from(cAccountNumberFormat) //
                .fetch() //
                .stream() //
                .map(row -> toData(row.get(cAccountNumberFormat.id), row.get(cAccountNumberFormat.accountTypeEnum),
                        row.get(cAccountNumberFormat.prefixTypeEnum), row.get(cAccountNumberFormat.prefixCharacter))) //
                .toList();
    }

    @Override
    public AccountNumberFormatData getAccountNumberFormat(Long id) {
        if (id == null) {
            throw new AccountNumberFormatNotFoundException(id);
        }

        final Tuple row = this.queryFactory
                .select(cAccountNumberFormat.id, cAccountNumberFormat.accountTypeEnum, cAccountNumberFormat.prefixTypeEnum,
                        cAccountNumberFormat.prefixCharacter) //
                .from(cAccountNumberFormat) //
                .where(cAccountNumberFormat.id.eq(id)) //
                .fetchOne();

        if (row == null) {
            throw new AccountNumberFormatNotFoundException(id);
        }

        return toData(row.get(cAccountNumberFormat.id), row.get(cAccountNumberFormat.accountTypeEnum),
                row.get(cAccountNumberFormat.prefixTypeEnum), row.get(cAccountNumberFormat.prefixCharacter));
    }

    @Override
    public AccountNumberFormatData retrieveTemplate(EntityAccountType entityAccountTypeForTemplate) {
        final List<EnumOptionData> entityAccountTypeOptions = AccountNumberFormatEnumerations.entityAccountType(EntityAccountType.values());

        Map<String, List<EnumOptionData>> accountNumberPrefixTypeOptions = new HashMap<>();
        /***
         * If an Account type is passed in, return prefixes only for the passed in account type, else return all allowed
         * prefixes keyed by all possible entity type
         **/
        if (entityAccountTypeForTemplate != null) {
            determinePrefixTypesForAccounts(accountNumberPrefixTypeOptions, entityAccountTypeForTemplate);
        } else {
            for (EntityAccountType entityAccountType : EntityAccountType.values()) {
                determinePrefixTypesForAccounts(accountNumberPrefixTypeOptions, entityAccountType);

            }
        }
        return new AccountNumberFormatData(entityAccountTypeOptions, accountNumberPrefixTypeOptions);
    }

    public void determinePrefixTypesForAccounts(Map<String, List<EnumOptionData>> accountNumberPrefixTypeOptions,
            EntityAccountType entityAccountType) {
        Set<AccountNumberPrefixType> accountNumberPrefixTypesSet = new HashSet<>();
        switch (entityAccountType) {
            case CLIENT:
                accountNumberPrefixTypesSet = AccountNumberFormatEnumerations.accountNumberPrefixesForClientAccounts;
            break;
            case LOAN:
                accountNumberPrefixTypesSet = AccountNumberFormatEnumerations.accountNumberPrefixesForLoanAccounts;
            break;
            case SAVINGS:
                accountNumberPrefixTypesSet = AccountNumberFormatEnumerations.accountNumberPrefixesForSavingsAccounts;
            break;
            case CENTER:
                accountNumberPrefixTypesSet = AccountNumberFormatEnumerations.accountNumberPrefixesForCenters;
            break;
            case GROUP:
                accountNumberPrefixTypesSet = AccountNumberFormatEnumerations.accountNumberPrefixesForGroups;
            break;
            case SHARES:
            // SHARES has no prefix
            break;
            case WORKING_CAPITAL_LOAN:
                accountNumberPrefixTypesSet = AccountNumberFormatEnumerations.accountNumberPrefixesForWorkingCapitalLoanAccounts;
            break;
        }

        Object[] array = accountNumberPrefixTypesSet.toArray();
        AccountNumberPrefixType[] accountNumberPrefixTypes = Arrays.copyOf(array, array.length, AccountNumberPrefixType[].class);

        accountNumberPrefixTypeOptions.put(entityAccountType.getCode(),
                AccountNumberFormatEnumerations.accountNumberPrefixType(accountNumberPrefixTypes));
    }
}
