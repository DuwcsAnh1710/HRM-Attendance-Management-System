package com.example.hrms.features.leave;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "leave_balance_transactions")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeaveBalanceTransaction {
    @Id
    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "balance_id", nullable = false)
    private UUID balanceId;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "transaction_type", nullable = false, length = 20)
    private String transactionType;

    @Column(name = "days_changed", nullable = false, precision = 6, scale = 2)
    private BigDecimal daysChanged;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
