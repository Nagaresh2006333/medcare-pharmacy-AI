package com.example.medcare.service;

import com.example.medcare.dto.UserDtos;
import com.example.medcare.entity.User;
import com.example.medcare.exception.ResourceNotFoundException;
import com.example.medcare.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public UserDtos.UserResponse getById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return UserDtos.UserResponse.from(user);
    }

    @Transactional
    public UserDtos.UserResponse updateProfile(Long id, UserDtos.UpdateProfileRequest req) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setName(req.name().trim());
        return UserDtos.UserResponse.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public List<UserDtos.UserResponse> listAll() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(UserDtos.UserResponse::from)
                .toList();
    }
}
