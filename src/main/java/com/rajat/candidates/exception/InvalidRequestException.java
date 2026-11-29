package com.rajat.candidates.exception;

/** A request that is well-formed but asks for something unsupported. Returned to the client as 400. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
