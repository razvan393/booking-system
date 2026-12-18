package com.booking.mapper;

import com.booking.domain.User;
import com.booking.dto.UserResponse;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    /** Never exposes the password hash. */
    public UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.getRole()
        );
    }
}
