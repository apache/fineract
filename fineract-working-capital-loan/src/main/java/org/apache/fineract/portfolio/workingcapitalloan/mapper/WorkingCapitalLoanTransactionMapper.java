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
package org.apache.fineract.portfolio.workingcapitalloan.mapper;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.core.config.MapstructMapperConfig;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionEnumData;
import org.apache.fineract.portfolio.loanaccount.data.LoanTransactionRelationData;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.service.LoanEnumerations;
import org.apache.fineract.portfolio.paymentdetail.data.PaymentDetailData;
import org.apache.fineract.portfolio.paymentdetail.domain.PaymentDetail;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeData;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanTransactionData;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(config = MapstructMapperConfig.class)
public interface WorkingCapitalLoanTransactionMapper {

    @Mapping(target = "wcLoanId", source = "wcLoan.id")
    @Mapping(target = "externalLoanId", source = "wcLoan.externalId")
    @Mapping(target = "type", source = "transactionType", qualifiedByName = "loanTransactionTypeToEnumData")
    @Mapping(target = "paymentDetailData", source = "paymentDetail", qualifiedByName = "paymentDetailToData")
    @Mapping(target = "classification", source = "classification", qualifiedByName = "codeValueToData")
    @Mapping(target = "transactionDate", source = "transactionDate")
    @Mapping(target = "principalPortion", source = "allocation.principalPortion")
    @Mapping(target = "feeChargesPortion", source = "allocation.feeChargesPortion")
    @Mapping(target = "penaltyChargesPortion", source = "allocation.penaltyChargesPortion")
    @Mapping(target = "overpaymentPortion", source = "allocation.overpaymentPortion")
    @Mapping(target = "currency", source = "wcLoan", qualifiedByName = "currencyData")
    @Mapping(target = "chargePaidByList", ignore = true)
    @Mapping(target = "transactionRelations", source = "loanTransactionRelations", qualifiedByName = "relationsToData")
    WorkingCapitalLoanTransactionData toData(WorkingCapitalLoanTransaction transaction);

    @Named("relationsToData")
    default List<LoanTransactionRelationData> relationsToData(final Set<WorkingCapitalLoanTransactionRelation> relations) {
        if (relations == null || relations.isEmpty()) {
            return List.of();
        }
        return relations.stream()
                .sorted(Comparator.comparing(WorkingCapitalLoanTransactionRelation::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::relationToData).toList();
    }

    default LoanTransactionRelationData relationToData(final WorkingCapitalLoanTransactionRelation relation) {
        final WorkingCapitalLoanTransaction to = relation.getToTransaction();
        return new LoanTransactionRelationData(relation.getFromTransaction().getId(), to == null ? null : to.getId(),
                relation.getToCharge() == null ? null : relation.getToCharge().getId(), relation.getRelationType(),
                to == null ? null : to.getTransactionAmount(), null);
    }

    @Named("loanTransactionTypeToEnumData")
    default LoanTransactionEnumData loanTransactionTypeToEnumData(final LoanTransactionType type) {
        return type == null ? null : LoanEnumerations.transactionType(type);
    }

    @Named("paymentDetailToData")
    default PaymentDetailData paymentDetailToData(final PaymentDetail paymentDetail) {
        if (paymentDetail == null) {
            return null;
        }
        return PaymentDetailData.builder().id(paymentDetail.getId()).paymentType(paymentTypeToData(paymentDetail.getPaymentType()))
                .accountNumber(paymentDetail.getAccountNumber()).checkNumber(paymentDetail.getCheckNumber())
                .routingCode(paymentDetail.getRoutingCode()).receiptNumber(paymentDetail.getReceiptNumber())
                .bankNumber(paymentDetail.getBankNumber()).build();
    }

    @Named("paymentTypeToData")
    default PaymentTypeData paymentTypeToData(final PaymentType paymentType) {
        if (paymentType == null) {
            return null;
        }
        return PaymentTypeData.builder().id(paymentType.getId()).name(paymentType.getName()).description(paymentType.getDescription())
                .isCashPayment(paymentType.getIsCashPayment()).position(paymentType.getPosition()).codeName(paymentType.getCodeName())
                .isSystemDefined(paymentType.getIsSystemDefined()).build();
    }

    @Named("codeValueToData")
    default CodeValueData codeValueToData(final CodeValue codeValue) {
        return codeValue == null ? null : CodeValueData.instance(codeValue.getId(), codeValue.getLabel());
    }

    @Named("currencyData")
    default CurrencyData currencyData(final WorkingCapitalLoan wcLoan) {
        return wcLoan.getLoanProduct().getCurrency().toData();
    }
}
