package ma.badr.conciergerie.contract.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import ma.badr.conciergerie.shared.Money;

/**
 * The commercial terms in force for a property on a given date.
 *
 * <p>A snapshot, not a live reference. Terms change, and a statement issued
 * under 18% must keep saying 18% after the rate rises.
 */
public record ContractTerms(
        UUID contractId,
        UUID propertyId,
        UUID ownerId,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal commissionRate,
        CommissionBasis commissionBasis,
        SettlementModel settlementModel,
        Money autoApproveLimit,
        int reportDay) {
}
