package com.refactorlab.api.rest;

public class AnalysisResultNotFoundException extends RuntimeException {

    public AnalysisResultNotFoundException(String message) {
        super(message);
    }
}
