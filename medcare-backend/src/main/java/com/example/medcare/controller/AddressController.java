package com.example.medcare.controller;

import com.example.medcare.dto.AddressDtos;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.AddressService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/address")
@RequiredArgsConstructor
public class AddressController {

    private final AddressService addressService;

    @GetMapping
    public List<AddressDtos.AddressResponse> list(@AuthenticationPrincipal CustomUserDetails user) {
        return addressService.listForUser(user.getId());
    }

    @PostMapping
    public ResponseEntity<AddressDtos.AddressResponse> create(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody AddressDtos.AddressRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(addressService.create(user.getId(), request));
    }

    @PutMapping("/{id}")
    public AddressDtos.AddressResponse update(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody AddressDtos.AddressRequest request) {
        return addressService.update(user.getId(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal CustomUserDetails user,
            @PathVariable Long id) {
        addressService.delete(user.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
