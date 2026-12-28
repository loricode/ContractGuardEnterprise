package com.contractguard.application.github;

/** GitHub no respondió como se esperaba; la operación puede reintentarse. */
public class GithubUnavailableException extends RuntimeException {

    public GithubUnavailableException(String message) {
        super(message);
    }

    public GithubUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
