package com.example.medcare.controller;

import com.example.medcare.dto.DashboardDtos;
import com.example.medcare.dto.UserDtos;
import com.example.medcare.entity.Role;
import com.example.medcare.security.CustomUserDetails;
import com.example.medcare.service.DashboardService;
import com.example.medcare.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final DashboardService dashboardService;

    @GetMapping("/user/dashboard/{userId}")
    public DashboardDtos.UserDashboardResponse dashboard(
            @PathVariable Long userId,
            @AuthenticationPrincipal CustomUserDetails currentUser) {
        ensureSelfOrAdmin(userId, currentUser);
        return dashboardService.getUserDashboard(userId);
    }

    @GetMapping("/users/me")
    public UserDtos.UserResponse getCurrent(@AuthenticationPrincipal CustomUserDetails currentUser) {
        return userService.getById(currentUser.getId());
    }

    @PutMapping("/users/me")
    public UserDtos.UserResponse updateCurrent(
            @AuthenticationPrincipal CustomUserDetails currentUser,
            @Valid @RequestBody UserDtos.UpdateProfileRequest request) {
        return userService.updateProfile(currentUser.getId(), request);
    }

    private void ensureSelfOrAdmin(Long targetUserId, CustomUserDetails currentUser) {
        if (!currentUser.getId().equals(targetUserId) && currentUser.getRole() != Role.ROLE_ADMIN) {
            throw new AccessDeniedException("Cannot access another user's dashboard");
        }
    }
}
