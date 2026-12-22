package org.example.sriptor.api;

public class ApiException extends Exception {
    private final int statusCode;
    private final boolean networkError;

    public ApiException(String message, int statusCode, boolean networkError) {
        super(message);
        this.statusCode = statusCode;
        this.networkError = networkError;
    }

    public int getStatusCode() { return statusCode; }
    public boolean isNetworkError() { return networkError; }
}

