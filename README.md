# Resilient REST API Data Ingestion Engine

A reusable Java 25 application that connects to a REST API, authenticates with HTTP Basic Auth, follows
cursor-based pagination, retries temporary failures, parses JSON dynamically and saves the result to a JSON file.
It uses only the JDK `HttpClient` plus Jackson, and is built to be small enough to explain line by line.

## Architecture and workflow

```
Main
 ├─ ConfigLoader.loadDefault()            env vars override config file; fails fast if required values are missing
 └─ IngestionService.run()
      └─ CursorPaginator.fetchAll(fetchPage)        loops until the API returns no next cursor
            └─ fetchPage(cursor)
                  ├─ EndpointUriBuilder.build(cursor)     base URL + endpoint + ?cursor=...
                  ├─ ApiClient.get(uri)
                  │     └─ RetryExecutor.execute(...)     wraps ONE http call (not the whole loop)
                  │           ├─ AuthProvider             adds the Authorization header
                  │           ├─ HttpClient.send(...)     connect + request timeouts
                  │           └─ ResponseHandler          status check -> body or typed exception
                  └─ ResponseParser.parse(body)           JsonNode -> Page(records, nextCursor)
      └─ JsonFileStore.save(records)           temp file + atomic move, only after every page succeeded
```

Each layer only knows the layer beneath it: pagination knows nothing about HTTP, storage knows nothing about the API.

Key design decisions:

- **Retry wraps one request.** A failure on page 7 retries page 7; it never restarts from page 1.
- **One place decides what is retryable** (`RetryPolicy`): network failures, timeouts, HTTP 429 and 5xx.
  Other 4xx responses fail immediately.
- **Bounded exponential backoff**: delay doubles per retry (capped at 30 s). Total attempts = `maxRetries + 1`.
- **All-or-nothing storage.** Records are held in memory, written to a temp file, then atomically moved over the
  target. A failed run never damages an existing valid output file.
- **Structure-agnostic parsing.** The records field and next-cursor field are configurable; a value starting with
  `/` is treated as a JSON Pointer for nested layouts (`/meta/paging/next`). A bare top-level array is accepted too.
- **`AuthProvider` is an interface**, so Bearer tokens or API keys can be added without touching `ApiClient`.
- **Loop protection.** If an API keeps returning a cursor it already returned, ingestion stops with an error.

## Technology stack

Java 25+, Maven, `java.net.http.HttpClient`, Jackson (`jackson-databind`), JUnit 5, `java.util.logging`.
Tests use the JDK's built-in `com.sun.net.httpserver.HttpServer`, so there are no mocking libraries.

## Project structure

```
├── pom.xml
├── config/application.properties.example
├── scripts/mock_server.py                  local fake API for trying the app
└── src
    ├── main/java/com/example/ingestion
    │   ├── Main.java                       starts the app and wires components
    │   ├── IngestionService.java           fetch -> parse -> store
    │   ├── config/      AppConfig, ConfigLoader
    │   ├── auth/        AuthProvider, BasicAuthProvider
    │   ├── client/      ApiClient, ResponseHandler, EndpointUriBuilder
    │   ├── pagination/  CursorPaginator
    │   ├── retry/       RetryPolicy, RetryExecutor, Sleeper
    │   ├── parser/      ResponseParser
    │   ├── storage/     JsonFileStore
    │   ├── exception/   IngestionException + 6 subtypes
    │   └── model/       Page, ApiResponse
    └── test/java/...                       mirrors the main packages (+ support/TestServer)
```

## Configuration

Copy the example file and fill in real values (the real file is git-ignored):

```bash
cp config/application.properties.example config/application.properties
```

Every key can also be set as an environment variable: uppercase it and replace dots with underscores
(`api.base.url` -> `API_BASE_URL`). **Environment variables win over the file.** Use `CONFIG_FILE=/path/x.properties`
to load a different file.

| Key | Required | Default | Meaning |
|---|---|---|---|
| `api.base.url` | yes | | e.g. `https://api.example.com` |
| `api.endpoint` | yes | | e.g. `/v1/records` |
| `api.username` / `api.password` | yes | | Basic Auth credentials |
| `http.connect.timeout.seconds` | no | 10 | connection timeout |
| `http.request.timeout.seconds` | no | 30 | per-request timeout |
| `retry.max.retries` | no | 3 | retries after the first attempt (0 = no retries) |
| `retry.delay.millis` | no | 1000 | first retry delay; doubles each retry |
| `pagination.cursor.param` | no | `cursor` | query parameter that carries the cursor |
| `pagination.next.cursor.field` | no | `next_cursor` | where the next cursor is in the response |
| `pagination.records.field` | no | `data` | where the records array is in the response |
| `output.file` | no | `output/records.json` | output path |

## How to run

Requirements: JDK 25+ and Maven 3.8+.

**Try it against the bundled mock API** (it is flaky on purpose so you can watch retries happen):

```bash
# terminal 1
python3 scripts/mock_server.py

# terminal 2
export API_BASE_URL=http://localhost:8080 API_ENDPOINT=/v1/records \
       API_USERNAME=alice API_PASSWORD=s3cret RETRY_DELAY_MILLIS=300
mvn -q compile exec:java
cat output/records.json
```

PowerShell: replace `export A=b` with `$env:A="b"`.

**Run against a real API:** create `config/application.properties` (see above), then `mvn -q compile exec:java`.
The process exits with code 0 on success and 1 on failure, printing a one-line reason.

## How to run the tests

```bash
mvn test
```

66 tests, no network needed. They cover successful responses, auth header generation, JSON parsing, multi-page
pagination, 429 and 5xx retries, permanent errors, network failures and timeouts, invalid JSON, and end-to-end
runs that prove an existing output file survives a failed extraction.

## Example API response

```json
{
  "data": [
    { "id": 1, "name": "Record 1", "active": false },
    { "id": 2, "name": "Record 2", "active": true }
  ],
  "next_cursor": "page-2"
}
```

The last page has `"next_cursor": null` (or omits the field), which ends pagination.

## Error-handling strategy

| Situation | Exception | Retried? |
|---|---|---|
| Missing or invalid configuration | `ConfigurationException` | no, fails at startup |
| Connection refused, I/O error, timeout | `NetworkException` | yes |
| HTTP 429 or 5xx | `RetryableHttpException` | yes, up to `retry.max.retries` |
| HTTP 400/401/403/404/other | `PermanentHttpException` | no |
| 2xx body is not JSON, empty, or wrong shape | `InvalidResponseException` | no |
| Cannot write the output file | `StorageException` | no |

All extend `IngestionException` (unchecked). `Main` prints the message and exits with code 1. Error messages
contain the status code and a truncated response snippet, never credentials or query strings.

## Limitations and future improvements

- All records are held in memory before saving; very large datasets would need streaming writes (JSON Lines).
- A failed run discards everything fetched; there is no checkpoint/resume.
- `Retry-After` headers are not honored yet; backoff has no jitter.
- Only Basic Auth is implemented (the `AuthProvider` interface is the extension point).
- A 200 response with a malformed body is not retried.
- Only GET and cursor pagination are supported (no offset/page-number pagination).
- Possible next steps: SLF4J logging, metrics, a CLI for overrides, Docker image, GitHub Actions CI.
