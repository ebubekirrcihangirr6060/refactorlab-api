package com.refactorlab.api.rest;

public class SnippetAccessDeniedException extends RuntimeException {

    public SnippetAccessDeniedException(String message) {
        super(message);
    }

    public SnippetAccessDeniedException(String message, Throwable cause) {
        super(message, cause);
    }

    public SnippetAccessDeniedException(Throwable cause) {
        super(cause);
    }
}
