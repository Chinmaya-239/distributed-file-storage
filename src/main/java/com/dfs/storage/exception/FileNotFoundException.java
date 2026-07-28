package com.dfs.storage.exception;

public class FileNotFoundException extends RuntimeException {
    public FileNotFoundException(String fileId) {
        super("No file found with id " + fileId);
    }
}
