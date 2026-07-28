package com.dfs.storage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the Distributed File Storage System.
 *
 * Core idea:
 *  - Every uploaded file is split into fixed-size chunks.
 *  - Each chunk is written to multiple "storage nodes" (modeled as
 *    separate S3 buckets or key-prefixes) so the system tolerates the
 *    loss of any single node up to the configured replication factor.
 *  - A relational metadata store tracks which chunks belong to which
 *    file, their order, checksums, and which nodes hold a healthy copy.
 *  - Reads reassemble a file by fetching each chunk from the first
 *    healthy replica, falling back to the next replica on failure.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class DfsApplication {
    public static void main(String[] args) {
        SpringApplication.run(DfsApplication.class, args);
    }
}
