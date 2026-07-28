# Distributed File Storage System on AWS S3

A Spring Boot backend that turns a set of plain S3 buckets into a
distributed, replicated, fault-tolerant file store — the same ideas
behind HDFS/Ceph, applied to S3 instead of local disks.

## How it's "distributed"

Instead of just uploading a file straight to one S3 bucket, the
system:

1. **Splits** every uploaded file into fixed-size chunks (default 5 MB).
2. **Distributes** each chunk across multiple independent S3 buckets
   ("storage nodes"), which can live in different AWS regions.
3. **Replicates** each chunk to `replicationFactor` nodes (default 2),
   so losing one bucket/region doesn't lose data.
4. **Tracks metadata** (which chunks make up a file, their order,
   checksums, and which node holds each replica) in **DynamoDB**,
   separate from the object bytes themselves. Each file is one
   DynamoDB item, with its chunks and their replicas nested inside it
   (via the AWS SDK's DynamoDB Enhanced Client) so a file's full
   metadata is written and read as a single unit.
5. **Reassembles** files on download by reading each chunk from the
   first healthy replica, and falls back to the next replica if a
   node is unreachable.
6. **Self-audits**: a scheduled job periodically checks every replica
   and marks a file `DEGRADED` if any chunk has fallen under the
   replication factor.

```
Client
  │  POST /api/v1/files (multipart)
  ▼
FileController → FileStorageService
                     │
        ┌────────────┼──────────────┐
        ▼            ▼              ▼
    chunk 0       chunk 1        chunk 2
     /  \          /  \            /  \
 node-1 node-2  node-2 node-3  node-3 node-1     (rotating replica placement)
  (S3)   (S3)    (S3)   (S3)    (S3)   (S3)

DynamoDB table "file_metadata" (partition key: id)
  └─ item per file: { id, originalName, checksumSha256, status,
                       chunks: [ { chunkIndex, checksumSha256,
                                   replicas: [ {nodeId, bucket, s3Key, status} ] } ] }
```

## Tech stack

- Java 17, Spring Boot 3.3
- AWS SDK for Java v2 — `s3` and `dynamodb-enhanced` (metadata store)
- Spring Security + JWT (`jjwt`) for a demo-auth login endpoint
- Maven

## Project layout

```
src/main/java/com/dfs/storage/
  config/      StorageProperties, AwsS3Config, DynamoDbConfig,
               DynamoDbTableInitializer (creates the table on startup)
  controller/  FileController, AuthController
  dto/         request/response objects
  exception/   domain exceptions + global handler
  model/       FileMetadata, ChunkMetadata, ChunkReplica
               (DynamoDB Enhanced Client @DynamoDbBean classes -
               ChunkMetadata/ChunkReplica are nested inside FileMetadata,
               not separate tables)
  security/    JwtService, JwtAuthFilter, SecurityConfig
  service/     FileStorageService (core), S3StorageService, NodeSelector,
               ReplicaHealthService (self-healing audit job)
```

## Setup

### 1. Create the S3 buckets (chunk storage)

You need at least as many buckets as `dfs.replication-factor`
(3 are configured by default, across 3 regions):

```bash
aws s3api create-bucket --bucket dfs-storage-node-1 --region us-east-1
aws s3api create-bucket --bucket dfs-storage-node-2 --region us-west-2 \
  --create-bucket-configuration LocationConstraint=us-west-2
aws s3api create-bucket --bucket dfs-storage-node-3 --region eu-west-1 \
  --create-bucket-configuration LocationConstraint=eu-west-1
```

Update the bucket names/regions in `src/main/resources/application.yml`
under `dfs.nodes` to match whatever you actually create — bucket names
are globally unique, so `dfs-storage-node-1` will need a suffix.

### 2. DynamoDB table (metadata store)

No manual table creation needed for local development —
`DynamoDbTableInitializer` creates the `file_metadata` table on
startup if it doesn't already exist (on-demand billing mode). For a
real deployment, provision it with Terraform/CloudFormation instead
and disable/remove that initializer.

To develop against DynamoDB Local instead of real AWS:

```bash
docker run -p 8000:8000 amazon/dynamodb-local
export DYNAMODB_ENDPOINT=http://localhost:8000
```

Leave `DYNAMODB_ENDPOINT` unset to use real AWS DynamoDB in the region
set under `aws.region`.

### 3. Set AWS credentials

The app uses the AWS SDK's default credential chain for both S3 and
DynamoDB. Easiest for local dev:

```bash
export AWS_ACCESS_KEY_ID=your-key
export AWS_SECRET_ACCESS_KEY=your-secret
```

The IAM user/role needs:
- `s3:PutObject`, `s3:GetObject`, `s3:DeleteObject`, `s3:HeadObject` on each chunk bucket
- `dynamodb:PutItem`, `dynamodb:GetItem`, `dynamodb:DeleteItem`, `dynamodb:Scan`, `dynamodb:CreateTable`, `dynamodb:DescribeTable` on the `file_metadata` table

### 4. Set a real JWT secret and admin password

```bash
export JWT_SECRET="a-long-random-string-at-least-32-chars"
export DFS_ADMIN_USER=admin
# generate a bcrypt hash for your own password, e.g. in a scratch file:
#   new BCryptPasswordEncoder().encode("yourpassword")
export DFS_ADMIN_PASSWORD_HASH='$2b$10$...'
```

The default demo credentials are `admin` / `admin123` — change these
before deploying anywhere reachable.

### 5. Run it

```bash
mvn spring-boot:run
```

The app starts on `http://localhost:8080`. This project was written
and reviewed offline (no Maven Central access in this environment),
so run `mvn clean compile` first and fix any version drift against
whatever Spring Boot/AWS SDK BOM versions you have cached.

## API

| Method | Path                     | Description                          |
|--------|--------------------------|---------------------------------------|
| POST   | `/api/v1/auth/login`     | Get a JWT (`{username, password}`)    |
| POST   | `/api/v1/files`          | Upload a file (`multipart/form-data`, field `file`) |
| GET    | `/api/v1/files`          | List uploaded files + status          |
| GET    | `/api/v1/files/{id}`     | Download and reassemble a file        |
| GET    | `/api/v1/files/{id}/info`| Chunk/replica metadata for a file     |
| DELETE | `/api/v1/files/{id}`     | Delete a file and all its chunk replicas |

All `/api/v1/files/**` routes require `Authorization: Bearer <token>`.

### Example

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | jq -r .token)

curl -X POST localhost:8080/api/v1/files \
  -H "Authorization: Bearer $TOKEN" \
  -F file=@/path/to/large-file.zip

curl -H "Authorization: Bearer $TOKEN" localhost:8080/api/v1/files

curl -H "Authorization: Bearer $TOKEN" \
  localhost:8080/api/v1/files/<fileId> -o downloaded.zip
```

## Extension points (good things to mention in an interview)

- **DynamoDB item size limit**: items are capped at 400 KB. This
  design nests all chunks/replicas inside one file item, which is
  fine for files with a reasonable chunk count, but a file split into
  thousands of tiny chunks could approach that limit. The fix is a
  second table keyed by `(fileId, chunkIndex)` instead of a nested
  list, trading one extra query per chunk for no item-size ceiling.
- **Self-healing re-replication**: `ReplicaHealthService` currently
  detects under-replicated chunks and marks the file `DEGRADED`; the
  next step is copying a healthy replica's bytes to a fresh node and
  appending a new replica entry automatically.
- **Consistent hashing**: `NodeSelector` uses a simple rotating
  offset; swapping in consistent hashing would minimize chunk
  movement when nodes are added/removed.
- **Multi-region S3 clients**: `AwsS3Config` builds one `S3Client`;
  for true multi-region writes, build one client per region and have
  `S3StorageService` pick the client matching each node's region.
- **Erasure coding**: replacing full-copy replication with
  Reed-Solomon-style erasure coding would cut storage overhead versus
  N-way replication, at the cost of more compute on reassembly.
- **Streaming reassembly**: `download()` currently buffers the whole
  file in memory; for very large files, stream chunks directly to the
  HTTP response instead.
- **Conditional writes**: DynamoDB's `putItem` here is unconditional
  (last write wins); adding a version attribute + conditional
  expression would guard against concurrent updates to the same file's
  metadata (e.g. an upload and a health-check reconciliation racing).
