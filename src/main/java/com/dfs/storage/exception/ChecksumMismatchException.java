package com.dfs.storage.exception;

public class ChecksumMismatchException extends RuntimeException {
    public ChecksumMismatchException(String context) {
        super("Checksum mismatch: " + context + ". File may be corrupted.");
    }
}
