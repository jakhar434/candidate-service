package com.rajat.candidates.exception;

/**
 * Thrown when another candidate already uses the email. Returned to the client as 409.
 * The message deliberately leaves out the email address so it never ends up in logs.
 */
public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException() {
        super("A candidate with this email already exists");
    }
}
