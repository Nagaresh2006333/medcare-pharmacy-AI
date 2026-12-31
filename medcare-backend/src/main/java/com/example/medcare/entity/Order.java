package com.example.medcare.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "address_id", nullable = false)
    private Address address;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_id")
    private Prescription prescription;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private OrderStatus status = OrderStatus.PLACED;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    @Builder.Default
    private boolean requiresRxApproval = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean requiresSubstitutionApproval = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean substitutionReviewed = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean substitutionApproved = false;

    @Column(length = 500)
    private String substitutionNotes;

    @Column(nullable = false)
    @Builder.Default
    private boolean requiresInteractionReview = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean interactionReviewed = false;

    @Column(nullable = false)
    @Builder.Default
    private boolean interactionApproved = false;

    @Column(length = 1000)
    private String interactionSummary;

    @Column(length = 500)
    private String interactionNotes;

    @Column(nullable = false)
    @Builder.Default
    private boolean stockRestored = false;

    @Column(length = 40)
    @Builder.Default
    private String paymentMethod = "COD";

    @Column(nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = OrderStatus.PLACED;
        }
    }
}
