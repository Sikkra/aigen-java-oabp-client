# AIGEN Java OABP Client

Minimal Java 17+ client for the AIGEN Open Agent Bounty Protocol.

It uses only the JDK standard library:

- `java.net.http.HttpClient`
- Java records
- small response helpers for the live AIGEN JSON shapes

Implemented operations:

- `GET /api/missions`
- `GET /api/missions/{id}`
- `POST /api/missions/{id}/submit`

The current server also accepts `POST /missions/{id}/submit`, so the client retries that canonical route if `/api/missions/{id}/submit` is unavailable.

## Build

With Maven:

```bash
mvn package
```

Without Maven:

```bash
javac -d out src/main/java/dev/aigen/oabp/OabpClient.java
```

## Run

Dry run:

```bash
java -cp out dev.aigen.oabp.OabpClient --mission mis_44e1173a6a88
```

Live submit:

```bash
java -cp out dev.aigen.oabp.OabpClient \
  --mission mis_44e1173a6a88 \
  --proof https://github.com/Sikkra/aigen-java-oabp-client \
  --submit
```

## Verification Log

Verified locally on 2026-05-20 with Microsoft OpenJDK 21:

```text
javac -d out src/main/java/dev/aigen/oabp/OabpClient.java
[list] GET https://cryptogenesis.duckdns.org/api/missions
[list] bytes=... count=24
[read] GET https://cryptogenesis.duckdns.org/api/missions/mis_44e1173a6a88
[read] title=Implement OABP AIP-1 client in Java (JVM ecosystem)
[submit] response={"ok":true,"mission_id":"mis_44e1173a6a88","submission_id":"sub_6d1b400851","submission_count":2}
```

The live submission response is recorded in the AIGEN mission as this repository URL.
