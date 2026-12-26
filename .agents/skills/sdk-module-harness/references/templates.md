# SDK Starter & `demo-service` Slice Blueprints

## 1. Lean Hexagonal SDK Starter Layout (`blcpgt-infra-starter-<name>`)

```text
blcpgt-infra-starter-<name>/
├── pom.xml                                  # Parent: blcpgt-infra-sdk; ONLY core internal dep
└── src/
    ├── main/
    │   ├── java/com/blcpgt/sdk/<name>/
    │   │   ├── application/
    │   │   │   ├── port/                    # Pure Java Ports & SPIs (N + Ver / Operator / Strategy)
    │   │   │   ├── contract/                # Pure Java immutable Records / AutoCloseable streams
    │   │   │   └── exception/               # Extends core.BaseException (400 / 404 / 429 / 503)
    │   │   ├── infra/
    │   │   │   ├── support/                 # Non-adapter utilities (prefix resolvers, sanitizers)
    │   │   │   └── adapter/                 # Outbound engine implementations (...Impl)
    │   │   └── config/
    │   │       ├── <Name>SdkProperties.java         # @ConfigurationProperties("blcpgt.<name>")
    │   │       └── <Name>SdkAutoConfiguration.java  # @AutoConfiguration + @ConditionalOnMissingBean
    │   └── resources/META-INF/spring/
    │       └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
    └── test/java/com/blcpgt/sdk/<name>/
        ├── infra/support/*Test.java
        ├── infra/adapter/*Test.java
        └── config/<Name>SdkAutoConfigurationTest.java
```

## 2. `demo-service` CQRS Slice Layout (`com.infra.<name>`)

Follows `.agents/AGENTS.md` strictly:

```text
demo-service/src/main/java/com/infra/<name>/
├── application/
│   ├── contract/        # V+N+Command, V+N+Query, N+Gotten/Searched+Result
│   ├── port/in/         # Single-responsibility ...UseCase interfaces
│   ├── port/out/        # <Name>SampleGatewayPort (+ optional RepositoryPort)
│   └── service/         # <Name>SampleCommandService & <Name>SampleQueryService
├── infrastructure/
│   └── adapter/         # <Name>SampleGatewayAdapter
└── presentation/
    ├── resource/in/     # V+N+Resource (pure data carrier, zero conversion logic)
    ├── resource/out/    # N+Ved+Resource (pure data carrier, zero conversion logic)
    ├── assembler/       # <Name>ResourceAssembler (ACL mapping)
    └── rest/            # <Name>SampleController (injects ONLY UseCases + Assembler)
```

## 3. Mandatory 9-Category Naming Quick Reference

| Category | Pattern | Example |
| :--- | :--- | :--- |
| Request Resource | `V + N + Resource` | `UploadTextBlobResource`, `ExecuteDistributedLockResource` |
| Response Resource | `N + Ved + Resource` | `BlobUploadedResource`, `BlobRetrievedResource` |
| Domain/App Event | `N + Ved + Event` | `TaskCreatedEvent`, `DelaySampleTriggeredEvent` |
| Command | `V + N + Command` | `UploadTextBlobCommand`, `CopyBlobCommand` |
| Query | `V + N + Query` | `GetBlobMetadataQuery`, `ListBlobsQuery` |
| DTO Result | `N + Gotten/Searched + Result` | `BlobGottenResult`, `BlobSearchedResult` |
| Projection View | `N + Gotten/Searched + View` | `TaskGottenView`, `TaskSearchedView` |
| Port | `...UseCase` (in) / `...Port` (out) | `UploadBlobUseCase`, `S3BlobSampleGatewayPort` |
| Adapter / Service | `...CommandService` / `...QueryService` (in) / `...Adapter` (out) | `S3BlobSampleCommandService`, `S3BlobSampleGatewayAdapter` |
