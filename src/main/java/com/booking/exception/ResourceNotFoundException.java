package com.booking.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Long id) {
        super("%s %d not found.".formatted(resource,id));
    }
}
