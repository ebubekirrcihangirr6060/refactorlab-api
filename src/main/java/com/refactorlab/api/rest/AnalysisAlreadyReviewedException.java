package com.refactorlab.api.rest;

// Yalnızca PENDING durumundaki analizler incelenebilir -> 409 Conflict
public class AnalysisAlreadyReviewedException extends RuntimeException {

    public AnalysisAlreadyReviewedException(String message) {
        super(message);
    }
}
