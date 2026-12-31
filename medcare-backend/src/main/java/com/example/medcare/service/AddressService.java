package com.example.medcare.service;

import com.example.medcare.dto.AddressDtos;
import com.example.medcare.entity.Address;
import com.example.medcare.entity.User;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.AddressRepository;
import com.example.medcare.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<AddressDtos.AddressResponse> listForUser(Long userId) {
        return addressRepository.findByUserIdOrderByIdDesc(userId)
                .stream()
                .map(AddressDtos.AddressResponse::from)
                .toList();
    }

    @Transactional
    public AddressDtos.AddressResponse create(Long userId, AddressDtos.AddressRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Address address = Address.builder()
                .user(user)
                .fullName(req.fullName().trim())
                .phone(req.phone().trim())
                .street(req.street().trim())
                .city(req.city().trim())
                .state(req.state().trim())
                .pincode(req.pincode().trim())
                .build();
        return AddressDtos.AddressResponse.from(addressRepository.save(address));
    }

    @Transactional
    public AddressDtos.AddressResponse update(Long userId, Long addressId, AddressDtos.AddressRequest req) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));
        address.setFullName(req.fullName().trim());
        address.setPhone(req.phone().trim());
        address.setStreet(req.street().trim());
        address.setCity(req.city().trim());
        address.setState(req.state().trim());
        address.setPincode(req.pincode().trim());
        return AddressDtos.AddressResponse.from(addressRepository.save(address));
    }

    @Transactional
    public void delete(Long userId, Long addressId) {
        Address address = addressRepository.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found"));
        addressRepository.delete(address);
    }
}
