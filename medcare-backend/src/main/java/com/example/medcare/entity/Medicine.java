package com.example.medcare.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "medicines")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Medicine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 200)
    private String activeSalt;

    @Column(length = 300)
    private String ingredient;

    @Column(length = 120)
    private String strength;

    @Column(nullable = false, length = 140)
    private String manufacturer;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(nullable = false, length = 80)
    private String dosageForm;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(nullable = false)
    @Builder.Default
    private Integer stockQuantity = 0;

    @Column(nullable = false)
    @Builder.Default
    private boolean rxRequired = false;

    @Column(nullable = false, length = 60)
    private String batchNumber;

    @Column(nullable = false)
    private LocalDate expiryDate;

    @Column(length = 500)
    private String imageUrl;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "pharmacy_id")
    private Pharmacy pharmacy;

    @PrePersist
    @PreUpdate
    void validateStockNonNegative() {
        if (this.stockQuantity == null || this.stockQuantity < 0) {
            throw new IllegalStateException("Medicine stock quantity cannot be negative");
        }
    }
}
