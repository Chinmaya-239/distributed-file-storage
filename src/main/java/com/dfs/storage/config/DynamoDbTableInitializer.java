package com.dfs.storage.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.services.dynamodb.model.ResourceInUseException;

import com.dfs.storage.model.FileMetadata;

/**
 * Convenience for local development / demos: creates the file_metadata
 * table on startup if it doesn't exist yet. In a real deployment you'd
 * provision the table via Terraform/CloudFormation instead and remove
 * this (or gate it behind a profile).
 */
@Component
public class DynamoDbTableInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DynamoDbTableInitializer.class);

    private final DynamoDbTable<FileMetadata> fileMetadataTable;

    public DynamoDbTableInitializer(DynamoDbTable<FileMetadata> fileMetadataTable) {
        this.fileMetadataTable = fileMetadataTable;
    }

    @Override
    public void run(String... args) {
        try {
            fileMetadataTable.createTable();
            log.info("Created DynamoDB table for file metadata");
        } catch (ResourceInUseException e) {
            log.info("DynamoDB table already exists, skipping creation");
        } catch (Exception e) {
            log.warn("Could not verify/create DynamoDB table on startup: {}", e.getMessage());
        }
    }
}
