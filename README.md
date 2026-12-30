# SWEN3 Document Management

[![CI](https://github.com/lamthimateo/swen3_lamthi_mehmeti_markus/actions/workflows/ci.yml/badge.svg)](https://github.com/lamthimateo/swen3_lamthi_mehmeti_markus/actions/workflows/ci.yml)

A document management system (Paperless-style) built for the SWEN3 course at FH Technikum Wien. Users upload PDFs, browse and label them, and search inside their contents: an uploaded PDF is stored in MinIO, a background worker recognises its text (OCR), the text is indexed in Elasticsearch and a second worker asks Google Gemini for a summary. A separate batch service imports daily XML access logs into PostgreSQL.

Detailed notes on design decisions, testing and the team workflow are in [`documentation/protocol.md`](documentation/protocol.md).

## Architecture

![Architecture](documentation/architecture-diagram.png)

| Component | Technology | Job |
| --- | --- | --- |
| `swen3ui` | React (Vite), nginx | Upload, list, label and delete documents; search page. nginx also proxies `/api/` to the REST service. |
| `swen3rest` | Spring Boot 4.1.1, Java 25 | REST API in layers: controller, service (interfaces), repository (Spring Data JPA). DTO records and MapStruct mappers. |
| `ocr-worker` | Spring Boot, Ghostscript, Tesseract | Takes OCR jobs from the queue, fetches the PDF from MinIO, extracts the text, hands it to the indexing step. |
| `genai-worker` | Spring Boot, Google Gemini | Receives the OCR text, asks Gemini for a summary and sends it back to `swen3rest`, which stores it. |
| `batch-service` | Spring Boot, Spring scheduling | Once a day it imports XML access-log files from a folder into PostgreSQL and archives them. |
| `mobile` | Expo (React Native) | Smartphone app for the same REST API; see [`mobile/README.md`](mobile/README.md). |
| `integration-tests` | JUnit 5, JDK HTTP client | End-to-end tests against the running stack. |
| PostgreSQL 17 | | Metadata of documents and labels, summaries, imported access logs. |
| RabbitMQ 4 | | `ocr.queue` (REST to OCR worker), the `document.ocr-completed` exchange (OCR result to indexing, REST and GenAI worker), `summary.queue` (GenAI worker to REST). |
| MinIO | | Object storage for the original PDFs. |
| Elasticsearch 8 | | Full-text index of the OCR results. |

**What happens on upload**

1. `POST /api/documents`: the file is validated (not empty) and the service saves the document row.
2. The service stores the PDF in MinIO (`documents/<id>/<filename>`) and publishes an `OcrJobMessage` to `ocr.queue`. If either step fails, the row is rolled back, so there is no document without a file and a job. The API answers `201 Created`.
3. The worker takes the job, downloads the PDF from MinIO, renders each page with Ghostscript, recognises it with Tesseract (English and German) and publishes the text to the `document.ocr-completed` exchange.
4. Three consumers receive the text: the indexing step stores it in Elasticsearch under the document id, `swen3rest` stores it in the database (status `OCR_DONE`), and the GenAI worker asks Gemini for a summary.
5. The GenAI worker sends the summary to `summary.queue`; `swen3rest` stores it (status `SUMMARIZED`, or `FAILED` if Gemini could not summarise).
6. `GET /api/documents/search?q=term` asks Elasticsearch, then loads the matching documents from the database.

The REST API never calls the worker directly, so a slow or failing OCR job cannot affect uploads.

## How to run

Requires Docker with Docker Compose. Nothing else has to be installed.

```bash
cp .env.example .env        # then put your own Gemini API key into .env
docker compose up --build
```

The first start downloads images and builds several services, so it takes a few minutes. Elasticsearch needs about half a minute before the worker and the API start.

`.env` holds `GEMINI_API_KEY` and `GEMINI_MODEL` for the GenAI worker and is ignored by git. Without a real key everything else works; summaries then end with the status `FAILED`.

| Service | URL / port | Notes |
| --- | --- | --- |
| Web UI | http://localhost | |
| REST API | http://localhost:8080/api/documents | |
| RabbitMQ management | http://localhost:15672 | login `guest` / `guest` |
| MinIO console | http://localhost:9001 | login `minioadmin` / `minioadmin` |
| MinIO API | 9000 | |
| Elasticsearch | http://localhost:9200 | |
| PostgreSQL | localhost:5433 | database `swen3db`, user `postgres` |
| Batch service | none | no port; works on the `batch-data/` folder next to the compose file |
| RabbitMQ (AMQP) | 5672 | |

**Try it:** open http://localhost, upload a PDF that contains the word "Hello", wait a few seconds and search for `Hello`. The progress of the document can be followed in the logs:

```bash
docker logs -f swen3-ocr-worker     # Received OCR job -> OCR finished -> Indexed document
docker logs swen3rest               # Stored ... in MinIO, Published OCR job ...
```

Stop everything with `docker compose down` (add `-v` to delete the stored data as well).

## API

| Method and path | Description |
| --- | --- |
| `POST /api/documents` | Upload a file (multipart field `file`, up to 50 MB). `201` with a `Location` header. |
| `GET /api/documents?page=&size=&sort=` | Paginated list (default 20, maximum 100), sortable by `id`, `filename`, `uploadDate`. |
| `GET /api/documents/{id}` | One document. |
| `GET /api/documents/search?q=` | Fuzzy full-text search (tolerates typos), best match first. |
| `PUT /api/documents/{id}` | Rename a document (JSON body `{"filename": "..."}`, 1 to 255 characters); the search index is updated too. |
| `DELETE /api/documents/{id}` | Delete the document, its label links and its file. |
| `GET /api/labels`, `POST /api/labels?name=` | List and create labels. |
| `GET/POST /api/documents/{id}/labels`, `DELETE /api/documents/{id}/labels/{labelId}` | Labels of a document. |

Errors are returned as RFC 9457 problem details (`type`, `title`, `status`, `detail`, `instance`): `400` invalid request, `404` not found, `409` conflict, `503` when MinIO or Elasticsearch is unreachable.

## Additional use case: tagging documents with labels

Besides the required use cases, users can **tag documents with labels** and rank the labels per document. This adds two entities next to `Document`: `Label` (unique name) and `DocumentLabel`, the many-to-many link between a document and a label. The link carries a **weight** (relevance, default 1.0), so the labels of a document are ordered by importance and the same field can later hold a confidence score of an automatic classification.

| Layer | What exists |
| --- | --- |
| Database | tables `labels` and `document_labels` (unique pair of document and label, foreign keys to both) |
| Data access | `LabelRepository`, `DocumentLabelRepository` (Spring Data JPA) |
| Business logic | `LabelService`, `DocumentLabelService`: name rules, duplicate and not-found handling, labels removed together with their document |
| API | `GET/POST /api/labels`, `GET/POST /api/documents/{id}/labels`, `DELETE /api/documents/{id}/labels/{labelId}` |
| Web UI | document detail page: create a label, attach it with a weight, remove it; input validation in the browser and on the server |
| Mobile | the labels are shown on the document screen |

A second, independent addition is the access-log import described in the next section; it adds the entities `BatchImport` and `AccessLogEntry`.

## Batch service: daily access-log import

External systems (the web portal, the smartphone app, ...) write their access logs as XML files into a folder. The `batch-service` checks that folder on a schedule, imports every new file into PostgreSQL and moves it away. The folders live in `batch-data/` (mounted into the container):

| Folder | Content |
| --- | --- |
| `batch-data/input/` | Files waiting to be processed. |
| `batch-data/archive/` | Imported files, renamed with a timestamp prefix (or deleted, see `delete-processed`). |
| `batch-data/error/` | Files that are not valid access logs, kept for inspection. |

**XML format.** The schema is [`batch-service/src/main/resources/access-log.xsd`](batch-service/src/main/resources/access-log.xsd). Every file is validated against it before anything is stored. One file is one `<accessLog>` from one source system:

```xml
<accessLog xmlns="urn:swen3:access-log:1" source="web-portal">
  <entry>
    <documentId>1</documentId>                    <!-- optional, absent for SEARCH -->
    <user>alice</user>
    <action>VIEW</action>                         <!-- VIEW, DOWNLOAD, UPLOAD, DELETE or SEARCH -->
    <timestamp>2026-12-29T08:01:40Z</timestamp>   <!-- must carry a zone: Z or +01:00 -->
    <clientIp>10.0.0.21</clientIp>                <!-- optional -->
  </entry>
</accessLog>
```

Sample files are in [`batch-service/sample-data/`](batch-service/sample-data): two valid ones, and `invalid/` with a broken one.

**What it does per file:** validate, store all entries in one transaction (all or nothing), then archive the file. A file whose content was imported before (SHA-256 checksum) is archived without storing it again. An invalid file goes to `error/`. If the database is down, the file stays in `input/` and is tried again on the next run. Files modified in the last 5 seconds are skipped, so a file that is still being copied is not read half-way.

**Configuration** (`batch-service/src/main/resources/application.yaml`, prefix `app.batch`):

| Setting | Default | Meaning |
| --- | --- | --- |
| `cron` (compose: `BATCH_CRON`) | `0 0 1 * * *` | Spring cron expression, here every day at 01:00. `-` switches the schedule off. |
| `zone` | `Europe/Vienna` | Time zone of the cron expression. |
| `input-dir`, `archive-dir`, `error-dir` | `./batch-data/...` | Folders. |
| `file-pattern` | `access-log-*.xml` | Glob; other files in the input folder are ignored. |
| `delete-processed` | `false` | Delete processed files instead of archiving them. |
| `min-file-age` | `5s` | Ignore files modified more recently than this. |
| `run-on-startup` (compose: `BATCH_RUN_ON_STARTUP`) | `false` | Also run once right after the service starts. |

**Try it.** Do not wait until 01:00: start the stack so that the batch service checks the folder every minute, copy the samples in and look at the database.

```bash
BATCH_CRON="0 * * * * *" docker compose up -d --build
cp batch-service/sample-data/access-log-*.xml batch-data/input/
cp batch-service/sample-data/invalid/*.xml batch-data/input/        # optional: shows the error folder
sleep 70
docker logs swen3-batch-service | tail -n 20
ls batch-data/archive batch-data/error
```

Queries that show the result:

```bash
docker compose exec postgres psql -U postgres -d swen3db -c \
  "select id, file_name, source_system, entry_count, imported_at from batch_imports order by id"
docker compose exec postgres psql -U postgres -d swen3db -c \
  "select action, count(*) from access_log_entries group by action order by action"
docker compose exec postgres psql -U postgres -d swen3db -c \
  "select document_id, count(*) as accesses from access_log_entries where document_id is not null group by document_id order by accesses desc"
```

With the two valid samples there are two rows in `batch_imports` (8 and 3 entries) and 11 rows in `access_log_entries`. The broken sample appears only in `batch-data/error/`.

## Integration test

`integration-tests/` contains end-to-end tests that talk to the **running** stack over HTTP and JDBC. They cover two user stories:

1. *Upload a PDF and find it by a word in its text* (`DocumentPipelineIT`): `HelloWorld.pdf` is uploaded through the REST API, the test waits until the search for `Hello` finds it and the OCR text is stored, then deletes it again. With a real Gemini key it can also wait for the summary.
2. *An external system drops an access log into the folder* (`BatchImportIT`): the test writes an XML file into `batch-data/input/`, waits until the batch service has imported it, and checks the rows in PostgreSQL and that the file was archived. An invalid file must end up in `batch-data/error/` without any rows.

**How to run it**

```bash
cp .env.example .env        # once; the Gemini key may stay a placeholder
docker compose -f docker-compose.yml -f docker-compose.it.yml up -d --build --wait
cd integration-tests
./mvnw verify               # needs JDK 25
cd ..
docker compose -f docker-compose.yml -f docker-compose.it.yml down -v
```

`docker-compose.it.yml` only makes the batch service check its folder every 5 seconds instead of once a day, so the test does not wait until the next night. Each asynchronous step is awaited for up to two minutes; on a timeout the test says what it was waiting for.

| Option (`./mvnw verify -D...`) | Default | Meaning |
| --- | --- | --- |
| `it.expect.summary=true` | off | Also wait for the Gemini summary; needs a real key in `.env`. |
| `it.timeout.seconds=300` | 120 | Wait time per step, for slow machines. |
| `it.api=http://localhost:8080` | as shown | REST API. |
| `it.batch.dir=../batch-data` | as shown | Folder mounted into the batch service. |
| `it.db.url`, `it.db.user`, `it.db.password` | `jdbc:postgresql://localhost:5433/swen3db`, `postgres`, `postgres` | Database. |

The same steps run in GitHub Actions as the job "Integration test".

## Configuration

Defaults in each service's `application.yaml` work for running a service on the host next to the containers. `docker-compose.yml` overrides the host names with environment variables (`SPRING_RABBITMQ_HOST`, `SPRING_DATASOURCE_URL`, `APP_MINIO_ENDPOINT`, `APP_ELASTICSEARCH_URL`, ...), because inside Compose `localhost` is the container itself. The credentials in the compose file are development defaults.

## Testing strategy

All tests run without Docker or any external service, locally and in CI.

| Level | What is tested | Tools |
| --- | --- | --- |
| Repository | queries and constraints against an in-memory H2 database | `@DataJpaTest` |
| Service | business rules: upload flow and rollback paths, sorting rules, delete order, search | JUnit 5, Mockito |
| Mapper | entity to DTO mapping | JUnit 5 |
| Controller | HTTP mapping, validation, status codes, error bodies, CORS | `@WebMvcTest`, MockMvc |
| Messaging, storage, search clients | queue name and payload, retry and reject behaviour, MinIO and Elasticsearch calls and failures | Mockito, local fake HTTP server |
| OCR engine | page order, command arguments, clean-up of temporary files, failures | JUnit 5 with a fake command runner |
| Batch service | XML validation (schema violations, wrong namespace, truncated file, external entities), import into the database, archive / error / duplicate / young-file handling, database failures | JUnit 5, Mockito, `@DataJpaTest` with H2, temporary folders |
| End to end | upload, OCR, search, delete; XML drop folder to database | `integration-tests` against the running stack (see above) |
| UI | lint and production build (no UI tests yet) | ESLint, Vite |

Run the tests of one service with `./mvnw verify` inside `swen3rest`, `ocr-worker`, `genai-worker` or `batch-service`. The GitHub Actions workflow (`.github/workflows/ci.yml`) runs their tests, lints and builds the UI, builds all Docker images and finally starts the whole stack and runs the integration tests, on every push and pull request.

The unit tests of all services need no Docker; only `integration-tests` needs the running stack.

**Coverage.** Every Maven module uses JaCoCo. `./mvnw verify` writes an HTML report to `target/site/jacoco/index.html`. In CI each module prints its instruction coverage into the job summary and uploads the report as an artifact (`coverage-<module>`), so the numbers for the code review can be read from the latest run.

## Development workflow

Work happens on `feature/...` and `chore/...` branches that reach `main` through pull requests (there is no separate `develop` branch). GitHub Actions must pass on every pull request. Tasks are tracked in a [Notion workspace](https://app.notion.com/p/SWEN-3-Project-3db95a51409480b4a2b5f74d70324ced?source=copy_link) with a sprint tracker and a checklist per sprint.

## Lessons learned

| Problem | Cause | Fix |
| --- | --- | --- |
| Docker build of `swen3rest` failed with "Child module /build/messaging does not exist" | A generated `pom.xml` declared a Maven module the Dockerfile never copies | Messaging code is a package of the service, not a module |
| Worker crashed with `NoClassDefFoundError: tools/jackson/core/JacksonException` | The AMQP starter does not bring Jackson, which the JSON message converter needs | Added `spring-boot-starter-jackson` |
| `POST /api/documents` returned 500 (`AmqpConnectException`) | The container tried `localhost:5672`, which is itself | Host name set through `SPRING_RABBITMQ_HOST` |
| Failed uploads still created documents | The row was saved before the side effects were done | Upload is `@Transactional`; storing or queueing failures roll it back, and a stored file is removed again |
| Docker build failed although tests were skipped | `-DskipTests` still compiles the test sources, so a test referring to missing classes breaks the image build | Keep tests and the code they test in the same commit |

Takeaways:

- Read the first `Caused by:` line of a stack trace; the visible error is often a wrapper.
- Inside Docker Compose, use service names as host names and set them through environment variables.
- Put external systems behind small interfaces (`FileStorage`, `OcrEngine`, `DocumentIndexer`, `DocumentSearchClient`, `CommandRunner`): the logic can then be tested without MinIO, Tesseract or Elasticsearch.
- Retrying a message that can never succeed only wastes work: missing files and OCR errors are rejected at once, temporary failures are retried a few times.
- A queue separates the services, but sender and receiver must agree on the message format; the message record is currently duplicated in both projects.

## Known limitations

- The job is published before the database transaction commits; the usual fix (publish after commit, or an outbox) is not implemented.
- A message that keeps failing is dropped after three attempts; there is no dead-letter queue yet.
- Entries of deleted documents stay in the search index; they are filtered out when searching.
- Search is fuzzy (Elasticsearch `fuzziness: AUTO`, up to two typos depending on the word length) but has no highlighting.
- A document renamed before its OCR step has finished gets its original filename back in the search index when it is indexed; the database keeps the new name, which is what the API shows.
- The batch service reads one file completely into memory and stores it in one transaction; very large files (millions of entries) would need chunking.
- Files count as duplicates by content, so a corrected file with one changed byte is imported again as a new file.
- Access-log entries refer to document ids without a foreign key, so they stay when a document is deleted.
