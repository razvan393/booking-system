package com.booking.dto;

import com.booking.domain.UserRole;

public record UserResponse(Long id, String email, String firstName, String lastName, String phone, UserRole role) {
}
