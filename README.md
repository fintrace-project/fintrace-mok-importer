# fintrace-mok-importer

Brings your history from MOK, a third-party personal finance app, into
[fintrace](https://github.com/fintrace-project/fintrace-core). Upload the file MOK exports, and the accounts,
categories, operations and transfers in it appear in a new fintrace workspace.

Kotlin, Spring Boot 4, Java 25. The service is stateless and has no database.

## What it does

A MOK export is a SQLite file with a single table, `Chronicle`: a log of everything the user ever did,
as JSON. There is no list of accounts or balances to copy, so the importer:

1. reads the log and replays it in order, following MOK's own rules for balances;
2. turns the final state into fintrace's terms, with a recorded balance for each account so the figures match;
3. sends everything to fintrace-core in one request, which succeeds or fails as a whole.

Event types and currencies it does not know are skipped and logged. Accounts deleted in MOK arrive archived.

All knowledge of the MOK format stays here; Core knows nothing about it.

## The API

```
POST /api/v1/workspaces/{workspaceId}/import?timeZone=Europe/Berlin
```

The dump goes in the multipart field `file`, up to 50 MB. MOK stores times without a zone, so `timeZone`, an
IANA name, says where they were written. The workspace must be new and empty.

```bash
curl -H "Authorization: Bearer $TOKEN" -F file=@export.mok \
  "http://localhost:8090/api/v1/workspaces/$WORKSPACE_ID/import?timeZone=Europe/Berlin"
```

| Status | Meaning |
| --- | --- |
| 200 | Imported; the body has the counts |
| 409 | The workspace is not new and empty, or an import is already running |
| 422 | Refused: the file is not a readable dump, or the body lists the problems found |
| 503 | Core or the identity provider could not be reached; nothing was imported |
| 504 | Core did not answer in time; check the workspace's status before trying again |

Swagger UI, at `/swagger-ui.html`, describes the rest.

## Run it

You need JDK 25, a running fintrace-core, and a Keycloak realm that both services use.

```bash
export FINTRACE_OAUTH2_ISSUER_URI=https://<keycloak-host>/realms/<realm>
export FINTRACE_MOK_IMPORTER_CLIENT_SECRET=<secret>
SERVER_PORT=8090 FINTRACE_CORE_URL=http://localhost:8080 ./gradlew bootRun
```

| Variable | Default | Meaning |
| --- | --- | --- |
| `FINTRACE_OAUTH2_ISSUER_URI` | none, required | The realm; it must be reachable at startup |
| `FINTRACE_MOK_IMPORTER_CLIENT_SECRET` | none | The secret of the `fintrace-mok-importer` client |
| `FINTRACE_CORE_URL` | `http://fintrace-core:8080` | Where Core is |
| `LOG_LEVEL` | `INFO` | fintrace's own log level |

Callers need a token with `fintrace-mok-importer` in `aud`. The importer exchanges it for a Core token, so it
always acts as the user who uploaded the file.

## Build and test

```bash
./gradlew clean test
./gradlew generateSyntheticDumps     # rewrite the synthetic test dumps; -Pmok also writes .mok files
```

Neither Docker nor a running Core is needed. Local builds format the code with ktlint; CI only checks it.

The request types are generated from Core's `openapi.json`, downloaded from the Core release named by
`coreApiVersion` in `gradle.properties`. To build against an unreleased Core, name its file:

```bash
./gradlew clean test -PcoreSpec=../fintrace-core/openapi.json
```

**Never commit a real dump.** It is somebody's financial history. The tests use synthetic ones, in
`src/test/resources/synthetic`.

## Finding your way around

Under `src/main/kotlin/com/github/melancholic/fintrace/importer/`:

| Where | What is there |
| --- | --- |
| `service/MokOperationsLoader.kt`, `ChronicleParser.kt` | Reading the SQLite file and its JSON |
| `service/interpreter` | Replaying the log: the core of the service |
| `service/ImportRequestFactory.kt` | Building the request for Core |
| `integration` | Calling Core |

## Docker and releases

The Dockerfile copies a jar that is already built, so build it first:

```bash
./gradlew bootJar && docker build -t fintrace-mok-importer .
```

Pushing a `vX.Y.Z` tag publishes `ghcr.io/fintrace-project/fintrace-mok-importer`.

## Licence

No licence has been chosen yet, so all rights are reserved.
