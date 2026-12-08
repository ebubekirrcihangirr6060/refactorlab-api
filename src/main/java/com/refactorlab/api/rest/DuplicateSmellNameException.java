package com.refactorlab.api.rest;

// Aynı smellName ile ikinci kural eklenemez -> 409 Conflict
public class DuplicateSmellNameException extends RuntimeException {

    public DuplicateSmellNameException(String message) {
        super(message);
    }
}
