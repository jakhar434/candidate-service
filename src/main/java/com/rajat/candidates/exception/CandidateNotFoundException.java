package com.rajat.candidates.exception;

/** Thrown when no candidate exists with the requested id. Returned to the client as 404. */
public class CandidateNotFoundException extends RuntimeException {

    public CandidateNotFoundException(Long id) {
        super("Candidate with id " + id + " was not found");
    }
}
