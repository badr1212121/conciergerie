package ma.badr.conciergerie.contract.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import ma.badr.conciergerie.contract.api.CommissionBasis;
import ma.badr.conciergerie.contract.api.ContractQueryApi;
import ma.badr.conciergerie.contract.api.ContractTerms;
import ma.badr.conciergerie.contract.api.SettlementModel;
import ma.badr.conciergerie.shared.Money;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the terms in force for a property on a date.
 *
 * <p>Plain SQL rather than JPA: contracts are temporal, so this is a
 * point-in-time lookup against a half-open range, and the query is clearer
 * written out than inferred from a method name.
 */
@Service
@Transactional(readOnly = true)
public class ContractService implements ContractQueryApi {

    private final JdbcClient jdbc;

    ContractService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ContractTerms> termsFor(UUID propertyId, LocalDate on) {
        // An exclusion constraint guarantees at most one active mandate per
        // property at a time, so this can never be ambiguous.
        return jdbc.sql("""
                SELECT id, property_id, owner_id, start_date, end_date,
                       commission_rate, commission_basis, settlement_model,
                       auto_approve_limit, currency, report_day
                FROM contract
                WHERE property_id = :propertyId
                  AND status = 'ACTIVE'
                  AND start_date <= :on
                  AND (end_date IS NULL OR end_date >= :on)
                """)
                .param("propertyId", propertyId)
                .param("on", on)
                .query((rs, rowNum) -> new ContractTerms(
                        rs.getObject("id", UUID.class),
                        rs.getObject("property_id", UUID.class),
                        rs.getObject("owner_id", UUID.class),
                        rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class),
                        rs.getBigDecimal("commission_rate"),
                        CommissionBasis.valueOf(rs.getString("commission_basis")),
                        SettlementModel.valueOf(rs.getString("settlement_model")),
                        money(rs.getBigDecimal("auto_approve_limit"), rs.getString("currency")),
                        rs.getInt("report_day")))
                .optional();
    }

    public ContractTerms requireTermsFor(UUID propertyId, LocalDate on) {
        return termsFor(propertyId, on)
                .orElseThrow(() -> new ContractNotFoundException(propertyId, on));
    }

    private static Money money(BigDecimal amount, String currency) {
        return Money.of(amount, Money.Currency.valueOf(currency));
    }
}
