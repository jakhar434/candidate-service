package com.rajat.candidates.exception;

/** Thrown when another candidate already uses the email. Returned to the client as 409. */
public class DuplicateEmailException extends RuntimeException {
}
