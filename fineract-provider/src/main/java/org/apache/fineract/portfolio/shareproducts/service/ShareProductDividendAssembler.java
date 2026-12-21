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
package org.apache.fineract.portfolio.shareproducts.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.data.DataValidatorBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.products.service.ShareProductReadPlatformService;
import org.apache.fineract.portfolio.shareaccounts.data.ShareAccountData;
import org.apache.fineract.portfolio.shareaccounts.data.ShareAccountTransactionData;
import org.apache.fineract.portfolio.shareaccounts.domain.PurchasedSharesStatusType;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountDividendDetails;
import org.apache.fineract.portfolio.shareaccounts.service.ShareAccountReadPlatformService;
import org.apache.fineract.portfolio.shareproducts.constants.ShareProductApiConstants;
import org.apache.fineract.portfolio.shareproducts.data.ShareProductData;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProductDividendPayOutDetails;
import org.apache.fineract.portfolio.shareproducts.exception.ShareAccountsNotFoundException;

@RequiredArgsConstructor
public class ShareProductDividendAssembler {

    private final ShareProductReadPlatformService shareProductReadPlatformService;
    private final ShareAccountReadPlatformService shareAccountReadPlatformService;

    public ShareProductDividendPayOutDetails calculateDividends(final Long productId, final BigDecimal amount,
            final LocalDate dividendPeriodStartDate, final LocalDate dividendPeriodEndDate) {

        ShareProductData product = (ShareProductData) this.shareProductReadPlatformService.retrieveOne(productId, false);
        MonetaryCurrency currency = new MonetaryCurrency(product.getCurrency().getCode(), product.getCurrency().getDecimalPlaces(),
                product.getCurrency().getInMultiplesOf());
        validateAmountInMultiplesOf(amount, currency);
        Collection<ShareAccountData> shareAccountDatas = this.shareAccountReadPlatformService.retrieveAllShareAccountDataForDividends(
                productId, product.getAllowDividendCalculationForInactiveClients(), dividendPeriodStartDate);
        if (shareAccountDatas == null || shareAccountDatas.isEmpty()) {
            throw new ShareAccountsNotFoundException(product.getId());
        }

        ShareProductDividendPayOutDetails productDividendPayOutDetails = null;
        int minimumActivePeriod = 0;
        if (product.getMinimumActivePeriod() != null) { // minimum active period
                                                        // may be null
            minimumActivePeriod = product.getMinimumActivePeriod();
        }
        final Map<Long, Long> numberOfSharesdaysPerAccount = new HashMap<>();
        long numberOfShareDays = calculateNumberOfShareDays(dividendPeriodEndDate, dividendPeriodStartDate, minimumActivePeriod,
                shareAccountDatas, numberOfSharesdaysPerAccount);

        if (numberOfShareDays > 0) {
            final BigDecimal totalAmount = Money.of(currency, amount).getAmount();
            productDividendPayOutDetails = new ShareProductDividendPayOutDetails(productId, totalAmount, dividendPeriodStartDate,
                    dividendPeriodEndDate);
            final Map<Long, BigDecimal> amountPerAccount = allocate(totalAmount, currency, numberOfShareDays, numberOfSharesdaysPerAccount);
            for (ShareAccountData accountData : shareAccountDatas) {
                ShareAccountDividendDetails dividendDetails = new ShareAccountDividendDetails(accountData.getId(),
                        amountPerAccount.get(accountData.getId()), productDividendPayOutDetails);
                productDividendPayOutDetails.getAccountDividendDetails().add(dividendDetails);
            }
        }

        return productDividendPayOutDetails;
    }

    /**
     * Splits the total by share-days so that the parts add up exactly to the total. Each account's share is rounded
     * down to the currency's smallest unit (or inMultiplesOf), and the units left over go one at a time to the largest
     * cut-off remainders (ties: lower account id).
     */
    private static Map<Long, BigDecimal> allocate(final BigDecimal totalAmount, final MonetaryCurrency currency, final long totalShareDays,
            final Map<Long, Long> shareDaysPerAccount) {
        final BigDecimal unit = smallestUnit(currency);
        final BigInteger totalUnits = totalAmount.divide(unit).toBigIntegerExact();
        final BigInteger divisor = BigInteger.valueOf(totalShareDays);

        final Map<Long, BigInteger> unitsPerAccount = new HashMap<>();
        final Map<Long, BigInteger> remainderPerAccount = new HashMap<>();
        BigInteger allocatedUnits = BigInteger.ZERO;
        for (Map.Entry<Long, Long> entry : shareDaysPerAccount.entrySet()) {
            final BigInteger[] quotientAndRemainder = totalUnits.multiply(BigInteger.valueOf(entry.getValue())).divideAndRemainder(divisor);
            BigInteger units = quotientAndRemainder[0];
            BigInteger remainder = quotientAndRemainder[1];
            if (remainder.signum() < 0) { // round down, not towards zero
                units = units.subtract(BigInteger.ONE);
                remainder = remainder.add(divisor);
            }
            unitsPerAccount.put(entry.getKey(), units);
            remainderPerAccount.put(entry.getKey(), remainder);
            allocatedUnits = allocatedUnits.add(units);
        }

        final long leftoverUnits = totalUnits.subtract(allocatedUnits).longValueExact();
        remainderPerAccount.entrySet().stream()
                .sorted(Map.Entry.<Long, BigInteger>comparingByValue().reversed().thenComparing(Map.Entry::getKey)).limit(leftoverUnits)
                .forEach(entry -> unitsPerAccount.merge(entry.getKey(), BigInteger.ONE, BigInteger::add));

        final Map<Long, BigDecimal> amountPerAccount = new HashMap<>();
        unitsPerAccount.forEach((accountId, units) -> amountPerAccount.put(accountId,
                new BigDecimal(units).multiply(unit).setScale(currency.getDigitsAfterDecimal(), RoundingMode.UNNECESSARY)));
        return amountPerAccount;
    }

    private static boolean usesMultiples(final MonetaryCurrency currency) {
        // same rule as Money: inMultiplesOf applies only to currencies without decimals
        return currency.getDigitsAfterDecimal() == 0 && currency.getInMultiplesOf() != null && currency.getInMultiplesOf() > 0;
    }

    private static BigDecimal smallestUnit(final MonetaryCurrency currency) {
        if (usesMultiples(currency)) {
            return BigDecimal.valueOf(currency.getInMultiplesOf());
        }
        return BigDecimal.ONE.movePointLeft(currency.getDigitsAfterDecimal());
    }

    private static void validateAmountInMultiplesOf(final BigDecimal amount, final MonetaryCurrency currency) {
        if (usesMultiples(currency) && amount.remainder(smallestUnit(currency)).signum() != 0) {
            final List<ApiParameterError> dataValidationErrors = new ArrayList<>();
            new DataValidatorBuilder(dataValidationErrors).resource("sharesproduct.dividend.processing")
                    .parameter(ShareProductApiConstants.dividendAmountParamName).value(amount)
                    .failWithCode("not.in.multiples.of", currency.getInMultiplesOf());
            throw new PlatformApiDataValidationException(dataValidationErrors);
        }
    }

    private long calculateNumberOfShareDays(final LocalDate postingDate, final LocalDate lastDividendPostDate,
            final int minimumActivePeriod, final Collection<ShareAccountData> shareAccountDatas,
            final Map<Long, Long> numberOfSharesdaysPerAccount) {
        long numberOfShareDays = 0;
        for (ShareAccountData accountData : shareAccountDatas) {
            long numberOfShareDaysPerAccount = 0;
            Collection<ShareAccountTransactionData> purchasedShares = accountData.getPurchasedShares();
            long numberOfShares = 0;
            LocalDate lastDividendAppliedDate = null;
            for (ShareAccountTransactionData purchasedSharesData : purchasedShares) {
                final PurchasedSharesStatusType status = PurchasedSharesStatusType
                        .fromInt(purchasedSharesData.getStatus().getId().intValue());
                final PurchasedSharesStatusType type = PurchasedSharesStatusType.fromInt(purchasedSharesData.getType().getId().intValue());
                if (status.isApproved() && !type.isChargePayment()) {

                    LocalDate shareStartDate = purchasedSharesData.getPurchasedDate();
                    if (DateUtils.isAfter(shareStartDate, postingDate)) { // no effect on the shares held in the period
                        continue;
                    }
                    int holdingAgeInDays = DateUtils.getExactDifferenceInDays(shareStartDate, postingDate);
                    if (type.isPurchased() && holdingAgeInDays < minimumActivePeriod) {
                        continue;
                    }
                    if (DateUtils.isBefore(shareStartDate, lastDividendPostDate)) {
                        shareStartDate = lastDividendPostDate;
                    }

                    if (lastDividendAppliedDate != null) {
                        numberOfShareDaysPerAccount += DateUtils.getExactDifferenceInDays(lastDividendAppliedDate, shareStartDate)
                                * numberOfShares;
                    }
                    lastDividendAppliedDate = shareStartDate;
                    if (type.isPurchased()) {
                        numberOfShares += purchasedSharesData.getNumberOfShares();
                    } else {
                        numberOfShares -= purchasedSharesData.getNumberOfShares();
                    }

                }
            }
            if (lastDividendAppliedDate != null) {
                numberOfShareDaysPerAccount += DateUtils.getExactDifferenceInDays(lastDividendAppliedDate, postingDate) * numberOfShares;
            }
            numberOfShareDays += numberOfShareDaysPerAccount;
            numberOfSharesdaysPerAccount.put(accountData.getId(), numberOfShareDaysPerAccount);
        }
        return numberOfShareDays;
    }

}
