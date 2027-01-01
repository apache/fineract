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
package org.apache.fineract.portfolio.account.domain;

import static org.apache.fineract.query.QMAccountTransferTransaction.mAccountTransferTransaction;
import static org.apache.fineract.query.QMCurrency.mCurrency;
import static org.apache.fineract.query.QMPaymentDetail.mPaymentDetail;
import static org.apache.fineract.query.QMPaymentType.mPaymentType;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.Expression;
import com.querydsl.core.types.MappingProjection;
import com.querydsl.core.types.dsl.Expressions;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.portfolio.account.PortfolioAccountType;
import org.apache.fineract.portfolio.account.data.AccountTransferData;
import org.apache.fineract.portfolio.account.data.PortfolioAccountData;
import org.apache.fineract.portfolio.account.service.AccountTransferEnumerations;
import org.apache.fineract.portfolio.client.data.ClientData;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;
import org.apache.fineract.query.QMClient;
import org.apache.fineract.query.QMLoan;
import org.apache.fineract.query.QMLoanTransaction;
import org.apache.fineract.query.QMOffice;
import org.apache.fineract.query.QMSavingsAccount;
import org.apache.fineract.query.QMSavingsAccountTransaction;

public final class AccountTransferProjection extends MappingProjection<AccountTransferData> {

    private static final Expression<Boolean> IS_REVERSED = mAccountTransferTransaction.isReversed.as("isReversed");
    private static final Expression<Date> TRANSFER_DATE = mAccountTransferTransaction.transactionDate.as("transferDate");
    private static final Expression<Timestamp> TRANSFER_TIME = Expressions
            .dateTimeTemplate(Timestamp.class, "{0}", mAccountTransferTransaction.transactionTime).as("transferTime");
    private static final Expression<Integer> TRANSFER_TIME_OFFSET = mAccountTransferTransaction.transactionTimeOffset
            .as("transferTimeOffset");
    private static final Expression<BigDecimal> TRANSFER_AMOUNT = mAccountTransferTransaction.amount.as("transferAmount");
    private static final Expression<String> TRANSFER_DESCRIPTION = mAccountTransferTransaction.description.as("transferDescription");
    private static final Expression<String> CURRENCY_CODE = mAccountTransferTransaction.currencyCode.as("currencyCode");
    private static final Expression<Integer> CURRENCY_DIGITS = mAccountTransferTransaction.currencyDigits.as("currencyDigits");
    private static final Expression<Integer> IN_MULTIPLES_OF = mAccountTransferTransaction.currencyMultiplesof.as("inMultiplesOf");

    private final Side from;
    private final Side to;

    public AccountTransferProjection(final Side from, final Side to) {
        super(AccountTransferData.class, mAccountTransferTransaction.id, IS_REVERSED, TRANSFER_DATE, TRANSFER_TIME, TRANSFER_TIME_OFFSET,
                TRANSFER_AMOUNT, TRANSFER_DESCRIPTION, CURRENCY_CODE, CURRENCY_DIGITS, IN_MULTIPLES_OF, mCurrency.name,
                mCurrency.internationalizedNameCode, mCurrency.displaySymbol, from.office.id, from.office.name, to.office.id,
                to.office.name, from.client.id, from.client.displayName, to.client.id, to.client.displayName, from.savings.id,
                from.savings.accountNo, from.loan.id, from.loan.accountNo, to.savings.id, to.savings.accountNo, to.loan.id,
                to.loan.accountNo, mPaymentDetail.id, mPaymentDetail.paymentTypeId, mPaymentType.value, mPaymentDetail.accountNumber,
                mPaymentDetail.checkNumber, mPaymentDetail.routingCode, mPaymentDetail.receiptNumber, mPaymentDetail.bankNumber);
        this.from = from;
        this.to = to;
    }

    @Override
    protected AccountTransferData map(final Tuple row) {
        final CurrencyData currency = new CurrencyData(row.get(CURRENCY_CODE), row.get(mCurrency.name),
                Objects.requireNonNull(row.get(CURRENCY_DIGITS)), row.get(IN_MULTIPLES_OF), row.get(mCurrency.displaySymbol),
                row.get(mCurrency.internationalizedNameCode));
        final LocalTime time = JdbcSupport.toLocalTime(row.get(TRANSFER_TIME));
        final OffsetTime transferTime = time == null ? null
                : OffsetTime.of(time, ZoneOffset.ofTotalSeconds(Objects.requireNonNull(row.get(TRANSFER_TIME_OFFSET))));
        return AccountTransferData.instance(row.get(mAccountTransferTransaction.id), Boolean.TRUE.equals(row.get(IS_REVERSED)),
                JdbcSupport.toLocalDate(row.get(TRANSFER_DATE)), transferTime, currency,
                JdbcSupport.defaultToZeroIfNull(row.get(TRANSFER_AMOUNT)), row.get(TRANSFER_DESCRIPTION), from.officeData(row),
                to.officeData(row), from.clientData(row), to.clientData(row), from.accountType(row), from.account(row), to.accountType(row),
                to.account(row), paymentDetail(row));
    }

    private static PaymentDetailData paymentDetail(final Tuple row) {
        final Long id = row.get(mPaymentDetail.id);
        if (id == null) {
            return null;
        }
        final Long typeId = Optional.ofNullable(row.get(mPaymentDetail.paymentTypeId)).map(Integer::longValue).orElse(null);
        final PaymentTypeData type = PaymentTypeData.builder().id(typeId).name(row.get(mPaymentType.value)).build();
        return new PaymentDetailData(id, type, row.get(mPaymentDetail.accountNumber), row.get(mPaymentDetail.checkNumber),
                row.get(mPaymentDetail.routingCode), row.get(mPaymentDetail.receiptNumber), row.get(mPaymentDetail.bankNumber));
    }

    public record Side(String prefix, QMOffice office, QMClient client, QMSavingsAccount savings, QMLoan loan,
            QMSavingsAccountTransaction savingsTransaction, QMLoanTransaction loanTransaction) {

        public Side(final String prefix) {
            this(prefix, new QMOffice(prefix + "Office"), new QMClient(prefix + "Client"), new QMSavingsAccount(prefix + "Savings"),
                    new QMLoan(prefix + "Loan"), new QMSavingsAccountTransaction(prefix + "SavingsTransaction"),
                    new QMLoanTransaction(prefix + "LoanTransaction"));
        }

        private OfficeData officeData(final Tuple row) {
            return OfficeData.dropdown(row.get(office.id), row.get(office.name), null);
        }

        private ClientData clientData(final Tuple row) {
            return ClientData.lookup(row.get(client.id), row.get(client.displayName), row.get(office.id), row.get(office.name));
        }

        private EnumOptionData accountType(final Tuple row) {
            if (row.get(savings.id) != null) {
                return AccountTransferEnumerations.accountType(PortfolioAccountType.SAVINGS);
            }
            return row.get(loan.id) == null ? null : AccountTransferEnumerations.accountType(PortfolioAccountType.LOAN);
        }

        private PortfolioAccountData account(final Tuple row) {
            if (row.get(savings.id) != null) {
                return PortfolioAccountData.lookup(row.get(savings.id), row.get(savings.accountNo));
            }
            return row.get(loan.id) == null ? null : PortfolioAccountData.lookup(row.get(loan.id), row.get(loan.accountNo));
        }
    }
}
