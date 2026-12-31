package com.example.medcare.entity;

public enum InteractionSeverity {
    LOW,
    MODERATE,
    HIGH,
    CRITICAL;

    public boolean isSerious() {
        return this == HIGH || this == CRITICAL;
    }
}
