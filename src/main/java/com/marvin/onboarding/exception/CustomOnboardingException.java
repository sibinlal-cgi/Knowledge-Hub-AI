package com.marvin.onboarding.exception;

public class CustomOnboardingException extends RuntimeException {

    public CustomOnboardingException(String message) {
        super(message);
    }

    public CustomOnboardingException(String message, Throwable throwable) {
        super(message, throwable);
    }
}
