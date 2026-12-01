package dev.chainguard.integration;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.chainguard.model.Block;
import dev.chainguard.model.TraceContext;
import dev.chainguard.repository.BlockRepository;
import dev.chainguard.repository.TraceRepository;
import dev.chainguard.service.BlockchainService;
import dev.chainguard.service.ChainValidationService;
import dev.chainguard.service.ExecutionObservationService;
import dev.chainguard.service.LabService;
import org.awaitility.Awaitility;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPairGenerator;
import java.util.*;
import java.util.concurrent.*;

/** Real HTTP server + PostgreSQL 16. Run via scripts/test-integration.sh. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BlockchainIT {
    private static final Path SECRETS;
    private static final String TOKEN =
            UUID.randomUUID().toString().replace("-", "")
                    + UUID.randomUUID().toString().replace("-", "");

    static {
        try {
            SECRETS =
                    Files.createTempDirectory(
                            "chainguard-it-",
                            PosixFilePermissions.asFileAttribute(
                                    PosixFilePermissions.fromString("rwx------")));
            var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            Files.write(SECRETS.resolve("private.der"), keys.getPrivate().getEncoded());
            Files.write(SECRETS.resolve("public.der"), keys.getPublic().getEncoded());
            Files.writeString(SECRETS.resolve("token"), TOKEN);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> required("TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> required("TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> required("TEST_DB_PASSWORD"));
        registry.add(
                "chainguard.keys.private-key-path",
                () -> SECRETS.resolve("private.der").toString());
        registry.add(
                "chainguard.keys.public-key-path", () -> SECRETS.resolve("public.der").toString());
        registry.add(
                "chainguard.security.write-token-file", () -> SECRETS.resolve("token").toString());
        registry.add("chainguard.debug.enabled", () -> "true");
        registry.add("chainguard.lab.reset-enabled", () -> "true");
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank())
            throw new IllegalStateException("Use scripts/test-integration.sh; missing " + name);
        return value;
    }

    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper mapper;
    @Autowired BlockchainService blockchain;
    @Autowired BlockRepository blocks;
    @Autowired ChainValidationService validator;
    @Autowired TraceRepository traces;
    @Autowired TransactionTemplate transaction;
    @Autowired JdbcClient jdbc;
    @Autowired ExecutionObservationService observations;
    @Autowired LabService lab;

    private ResponseEntity<JsonNode> post(String body, String token) {
        return post("/api/blocks", body, token);
    }

    private ResponseEntity<JsonNode> post(String path, String body, String token) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) headers.setBearerAuth(token);
        return http.exchange(
                path, HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    @AfterAll
    static void deleteTemporaryKeys() throws Exception {
        try (var files = Files.list(SECRETS)) {
            for (Path file : files.toList()) Files.delete(file);
        }
        Files.delete(SECRETS);
    }

    @Test
    void createsRealBlockAndPersistsQueryableSafeTrace() {
        var response = post("{\"data\":\"Criptografía 🔒 áé\\nsegunda línea\"}", TOKEN);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode result = response.getBody();
        long index = result.path("block").path("index").asLong();
        assertThat(response.getHeaders().getLocation().toString())
                .isEqualTo("/api/blocks/" + index);
        assertThat(blocks.get(index).data()).isEqualTo("Criptografía 🔒 áé\nsegunda línea");
        assertThat(blockchain.verifyChain().valid()).isTrue();
        var fetched = http.getForEntity("/api/blocks/" + index, JsonNode.class);
        assertThat(fetched.getBody()).isEqualTo(result.path("block"));
        var trace =
                http.getForEntity(
                        "/api/operations/" + result.path("operationId").asText() + "/trace",
                        JsonNode.class);
        assertThat(trace.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(trace.getBody().path("events").size()).isGreaterThan(0);
        assertThat(trace.getBody().toString()).doesNotContain(TOKEN, "Criptografía", "privateKey");
        var verification =
                http.getForEntity("/api/blocks/" + index + "/verification", JsonNode.class);
        assertThat(verification.getBody().path("block").path("status").asText()).isEqualTo("VALID");
        String keyId = result.path("block").path("signerKeyId").asText();
        var publicKey = http.getForEntity("/api/keys/" + keyId, JsonNode.class);
        assertThat(publicKey.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(publicKey.getBody().path("publicKey").asText()).isNotBlank();
    }

    @Test
    void concurrentHttpAppendsProduceUniqueContiguousIndicesAndCorrectLinks() throws Exception {
        int count = 24;
        long initialCount = jdbc.sql("SELECT count(*) FROM blocks").query(Long.class).single();
        var start = new CountDownLatch(1);
        List<Future<Long>> futures = new ArrayList<>();
        try (var executor = Executors.newFixedThreadPool(count)) {
            for (int i = 0; i < count; i++) {
                final int number = i;
                futures.add(
                        executor.submit(
                                () -> {
                                    start.await();
                                    var response =
                                            post("{\"data\":\"concurrent " + number + "\"}", TOKEN);
                                    assertThat(response.getStatusCode())
                                            .isEqualTo(HttpStatus.CREATED);
                                    return response.getBody().path("block").path("index").asLong();
                                }));
            }
            start.countDown();
            List<Long> indices = new ArrayList<>();
            for (var future : futures) indices.add(future.get(60, TimeUnit.SECONDS));
            assertThat(indices).doesNotHaveDuplicates();
            assertThat(indices)
                    .containsExactlyInAnyOrderElementsOf(
                            java.util.stream.LongStream.range(initialCount, initialCount + count)
                                    .boxed()
                                    .toList());
        }
        assertThat(jdbc.sql("SELECT count(*) FROM blocks").query(Long.class).single())
                .isEqualTo(initialCount + count);
        var report = http.getForEntity("/api/chain/verify", JsonNode.class);
        assertThat(report.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(report.getBody().path("valid").asBoolean()).isTrue();
        for (JsonNode block : report.getBody().path("blocks")) {
            Set<String> verifiedChecks = new HashSet<>();
            for (JsonNode check : block.path("checks")) {
                assertThat(check.path("success").asBoolean()).isTrue();
                verifiedChecks.add(check.path("type").asText());
            }
            assertThat(verifiedChecks).contains("VERIFY_HASH", "VERIFY_SIGNATURE");
        }
    }

    @Test
    void missingAndIncorrectTokensDoNotWriteBlocks() {
        long before = countBlocks();
        assertThat(post("{\"data\":\"unauthorized\"}", null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        var invalid = post("{\"data\":\"unauthorized\"}", "wrong");
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(invalid.getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(countBlocks()).isEqualTo(before);
    }

    @Test
    void malformedRequestsAreConsistentClientErrorsAndRollback() {
        long beforeBlocks = countBlocks();
        long beforeOperations =
                jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single();
        for (String body :
                List.of(
                        "{\"data\":\" \"}",
                        "{\"data\":null}",
                        "{\"data\":\"ok\",\"hash\":\"injected\"}",
                        "{\"data\":\"" + "a".repeat(8001) + "\"}",
                        "{\"data\":\"\\uD800\"}",
                        "{\"data\":\"\\u0000\"}",
                        "{\"data\":123}",
                        "{")) {
            var response = post(body, TOKEN);
            assertThat(response.getStatusCode())
                    .as("Invalid fixture: %s", body)
                    .isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getHeaders().getContentType())
                    .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        }
        assertThat(countBlocks()).isEqualTo(beforeBlocks);
        assertThat(jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single())
                .isEqualTo(beforeOperations);
    }

    @Test
    void notFoundAndInvalidQueryParametersReturnProblemDetails() {
        for (String path :
                List.of(
                        "/api/blocks/-1",
                        "/api/blocks?limit=501",
                        "/api/blocks?from=-1",
                        "/api/operations/not-a-uuid/trace")) {
            var response = http.getForEntity(path, JsonNode.class);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getHeaders().getContentType())
                    .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        }
        assertThat(
                        http.getForEntity("/api/blocks/9223372036854775807", JsonNode.class)
                                .getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(
                        http.getForEntity(
                                        "/api/blocks/9223372036854775807/verification",
                                        JsonNode.class)
                                .getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(
                        http.getForEntity(
                                        "/api/operations/" + UUID.randomUUID() + "/trace",
                                        JsonNode.class)
                                .getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void databaseRejectsMutationDeletionTruncationAndDuplicateIndex() {
        for (String sql :
                List.of(
                        "UPDATE blocks SET data = 'bad' WHERE block_index = 0",
                        "DELETE FROM blocks WHERE block_index = 0",
                        "TRUNCATE blocks")) {
            assertThatThrownBy(() -> jdbc.sql(sql).update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
        assertThatThrownBy(() -> blocks.insert(blocks.get(0)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(blockchain.verifyChain().valid()).isTrue();
    }

    @Test
    void alteredPersistedCopyFailsAndSavesFailureTraceWithoutMutatingHistory() {
        var created = blockchain.create("original data");
        List<Block> snapshot = blocks.all();
        var altered = new ArrayList<>(snapshot);
        Block b = created.block();
        altered.set(
                Math.toIntExact(b.index()),
                new Block(
                        b.index(),
                        b.timestamp(),
                        "tampered data",
                        b.previousHash(),
                        b.hash(),
                        b.signature(),
                        b.signerKeyId()));
        var trace = new TraceContext("ISOLATED_TEST_COPY");
        var report = validator.validate(altered, trace);
        assertThat(report.valid()).isFalse();
        assertThat(report.firstInvalidIndex()).isEqualTo(b.index());
        transaction.executeWithoutResult(status -> traces.save(trace));
        assertThat(traces.get(trace.id()).events()).anyMatch(event -> !event.success());
        assertThat(blocks.get(b.index()).data()).isEqualTo("original data");
        assertThat(blockchain.verifyChain().valid()).isTrue();
    }

    @Test
    void reinitializationPreservesGenesisAndHealthIncludesDatabase() {
        Block genesis = blocks.get(0);
        long before = countBlocks();
        blockchain.initializeGenesis();
        assertThat(blocks.get(0)).isEqualTo(genesis);
        assertThat(countBlocks()).isEqualTo(before);
        var health = http.getForEntity("/actuator/health/readiness", JsonNode.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody().path("status").asText()).isEqualTo("UP");
    }

    private long countBlocks() {
        return jdbc.sql("SELECT count(*) FROM blocks").query(Long.class).single();
    }

    @Test
    void simulationDetectsAlteredDataAndDependentBlocksWithoutChangingHistory() throws Exception {
        Block target = blockchain.create("Transferencia original: $100").block();
        Block successor = blockchain.create("Movimiento posterior").block();
        List<Block> savedChain = blocks.all();
        String body =
                mapper.writeValueAsString(
                        Map.of("index", target.index(), "data", "Transferencia alterada: $900"));

        ResponseEntity<JsonNode> response = post("/api/simulations/tamper", body, TOKEN);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode result = response.getBody();
        JsonNode alteredVerification = result.path("simulatedVerification");
        assertThat(result.path("originalVerification").path("valid").asBoolean()).isTrue();
        assertThat(alteredVerification.path("valid").asBoolean()).isFalse();
        assertThat(alteredVerification.path("firstInvalidIndex").asLong())
                .isEqualTo(target.index());
        assertThat(result.path("alteredBlock").path("hash").asText()).isEqualTo(target.hash());
        assertThat(result.path("alteredBlock").path("signature").asText())
                .isEqualTo(target.signature());
        assertThat(result.path("alteredBlock").path("data").asText())
                .isEqualTo("Transferencia alterada: $900");

        JsonNode targetReport =
                alteredVerification.path("blocks").get(Math.toIntExact(target.index()));
        JsonNode successorReport =
                alteredVerification.path("blocks").get(Math.toIntExact(successor.index()));
        assertThat(targetReport.path("status").asText()).isEqualTo("INVALID");
        assertThat(targetReport.path("contentAuthenticated").asBoolean()).isFalse();
        assertThat(successorReport.path("status").asText()).isEqualTo("DEPENDENT");
        assertThat(blocks.all()).isEqualTo(savedChain);
        assertThat(blockchain.verifyChain().valid()).isTrue();

        UUID operationId = UUID.fromString(result.path("operationId").asText());
        assertThat(alteredVerification.path("operationId").asText())
                .isEqualTo(operationId.toString());
        TraceRepository.OperationTrace trace = traces.get(operationId);
        assertThat(trace.kind()).isEqualTo("SIMULATE_DATA_TAMPERING");
        assertThat(trace.events()).anyMatch(event -> !event.success());
        assertThat(mapper.writeValueAsString(trace)).doesNotContain("Transferencia", TOKEN);
    }

    @Test
    void simulationRejectsUnauthorizedAndInvalidRequestsWithoutSavingChanges() throws Exception {
        String path = "/api/simulations/tamper";
        String validBody = "{\"index\":0,\"data\":\"Alteración temporal\"}";
        long savedBlocks = countBlocks();
        long savedOperations =
                jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single();

        assertThat(post(path, validBody, null).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post(path, validBody, "incorrect").getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        List<String> invalidBodies =
                List.of(
                        "{\"index\":-1,\"data\":\"Alterado\"}",
                        "{\"data\":\"Alterado\"}",
                        "{\"index\":0,\"data\":\" \"}",
                        "{\"index\":0,\"data\":\"\\u0000\"}",
                        "{\"index\":0,\"data\":\"\\uD800\"}",
                        mapper.writeValueAsString(Map.of("index", 0, "data", blocks.get(0).data())),
                        mapper.writeValueAsString(Map.of("index", 0, "data", "x".repeat(8001))));

        for (String body : invalidBodies) {
            ResponseEntity<JsonNode> response = post(path, body, TOKEN);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getHeaders().getContentType())
                    .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        }

        ResponseEntity<JsonNode> missing =
                post(path, "{\"index\":9223372036854775807,\"data\":\"Alterado\"}", TOKEN);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(countBlocks()).isEqualTo(savedBlocks);
        assertThat(jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single())
                .isEqualTo(savedOperations);
    }

    @Test
    void laboratoryResetDeletesOldHistoryAndNextBlockStartsAtOne() {
        var previous = blockchain.create("Antes del reinicio");
        long before = countBlocks();
        Block originalGenesis = blocks.get(0);
        String path = "/api/lab/reset";
        String confirmation = "{\"confirmation\":\"RESET_CHAIN\"}";

        assertThat(post(path, confirmation, null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post(path, "{\"confirmation\":\"wrong\"}", TOKEN).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(countBlocks()).isEqualTo(before);

        var response = post(path, confirmation, TOKEN);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().path("deletedBlocks").asLong()).isEqualTo(before);
        assertThat(countBlocks()).isEqualTo(1);
        assertThat(blocks.get(0)).isEqualTo(originalGenesis);
        assertThat(jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single())
                .isEqualTo(1);
        assertThat(http.getForEntity("/api/operations/" + previous.operationId() + "/trace", String.class)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(blockchain.create("Después del reinicio").block().index()).isEqualTo(1);
        assertThat(blockchain.verifyChain().valid()).isTrue();

        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                jdbc.sql("DELETE FROM blocks").update()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void laboratoryResetRollsBackDeletionAndGenesisTogetherOnFailure() {
        blockchain.create("Conservar si se revierte el reinicio");
        List<Block> original = blocks.all();
        long operations = jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single();
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            lab.reset();
            throw new IllegalStateException("Intentional rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(blocks.all()).isEqualTo(original);
        assertThat(jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single())
                .isEqualTo(operations);
        assertThat(jdbc.sql("SELECT current_setting('chainguard.lab_reset', true)")
                .query(String.class).optional().orElse("")).isNotEqualTo("on");
    }

    @Test
    void laboratoryResetAndConcurrentAppendLeaveAConsistentChain() throws Exception {
        blockchain.create("Estado previo a la carrera de reinicio");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var reset = executor.submit(() -> {
                start.await();
                return post("/api/lab/reset", "{\"confirmation\":\"RESET_CHAIN\"}", TOKEN);
            });
            var append = executor.submit(() -> {
                start.await();
                return post("{\"data\":\"Creación concurrente con reinicio\"}", TOKEN);
            });
            start.countDown();
            assertThat(reset.get(30, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(append.get(30, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }
        assertThat(countBlocks()).isBetween(1L, 2L);
        assertThat(blocks.all().getFirst().index()).isZero();
        assertThat(blockchain.verifyChain().valid()).isTrue();
    }

    @Test
    void swaggerDocumentsEveryRouteAndRequiresBearerOnlyForWrites() throws Exception {
        // The documentation is deeper than the intentionally shallow block request JSON.
        var response = http.getForEntity("/v3/api-docs", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode spec = new ObjectMapper().readTree(response.getBody());
        assertThat(spec.path("info").path("title").asText()).isEqualTo("ChainGuard API");
        assertThat(spec.at("/components/schemas/ApiProblem/properties/status/type").asText())
                .isEqualTo("integer");
        assertInternalReferencesResolve(spec, spec);
        JsonNode paths = spec.path("paths");
        assertThat(paths.size()).isEqualTo(11);
        for (String path :
                List.of(
                        "/api/blocks",
                        "/api/blocks/{index}",
                        "/api/chain/verify",
                        "/api/blocks/{index}/verification",
                        "/api/operations/{id}/trace",
                        "/api/keys/{keyId}")) {
            assertThat(paths.has(path)).as("Documented path %s", path).isTrue();
            assertThat(paths.path(path).path("get").path("summary").asText()).isNotBlank();
            assertThat(paths.path(path).path("get").has("security")).isFalse();
        }
        JsonNode create = paths.path("/api/blocks").path("post");
        assertThat(create.path("security").get(0).has("WriteToken")).isTrue();
        assertThat(create.path("responses").has("201")).isTrue();
        assertThat(
                        create.path("responses")
                                .path("401")
                                .path("content")
                                .has("application/problem+json"))
                .isTrue();
        JsonNode simulation = paths.path("/api/simulations/tamper").path("post");
        assertThat(simulation.path("summary").asText()).isNotBlank();
        assertThat(simulation.path("security").get(0).has("WriteToken")).isTrue();
        assertThat(simulation.path("responses").has("200")).isTrue();
        assertThat(simulation.path("responses").has("404")).isTrue();
        assertThat(paths.path("/api/lab/reset").path("post").path("security").get(0)
                .has("WriteToken")).isTrue();
        assertThat(
                        spec.path("components")
                                .path("securitySchemes")
                                .path("WriteToken")
                                .path("scheme")
                                .asText())
                .isEqualTo("bearer");
        assertThat(spec.toString()).doesNotContain(TOKEN);
        var ui = http.getForEntity("/swagger-ui/index.html", String.class);
        assertThat(ui.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ui.getBody()).contains("Swagger UI");
        var config = http.getForEntity("/v3/api-docs/swagger-config", JsonNode.class);
        assertThat(config.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(config.getBody().path("url").asText()).isEqualTo("/v3/api-docs");
    }

    private void assertInternalReferencesResolve(JsonNode node, JsonNode document) {
        if (node.isObject() && node.has("$ref")) {
            String reference = node.path("$ref").asText();
            if (reference.startsWith("#/")) {
                assertThat(document.at(reference.substring(1)).isMissingNode())
                        .as("OpenAPI reference must resolve: %s", reference)
                        .isFalse();
            }
        }
        node.elements().forEachRemaining(child -> assertInternalReferencesResolve(child, document));
    }

    @Test
    void observesRealMethodsSqlAndCommitWithoutExposingParameters() throws Exception {
        UUID identifier = UUID.randomUUID();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Debug-Id", identifier.toString());

        ResponseEntity<String> created = http.exchange("/api/blocks", HttpMethod.POST,
                new HttpEntity<>("{\"data\":\"private-observation-test-payload\"}", headers), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        JsonNode capture = readCapture(identifier);
        assertThat(capture.path("finished").asBoolean()).isTrue();
        assertThat(capture.path("httpStatus").asInt()).isEqualTo(201);
        assertThat(capture.path("droppedEvents").asInt()).isZero();
        List<JsonNode> events = new ArrayList<>();
        capture.path("events").forEach(events::add);
        assertThat(events).anyMatch(event -> event.path("type").asText().equals("METHOD_ENTER")
                && event.path("method").asText().equals("create"));
        assertThat(events).anyMatch(event -> event.path("type").asText().equals("SQL_EXECUTED")
                && event.path("sql").asText().contains("INSERT INTO blocks")
                && event.path("success").asBoolean());
        int insert = events.stream().filter(event -> event.path("sql").asText().contains("INSERT INTO blocks"))
                .findFirst().orElseThrow().path("sequence").asInt();
        int commit = events.stream().filter(event -> event.path("type").asText().equals("TRANSACTION_COMMIT"))
                .findFirst().orElseThrow().path("sequence").asInt();
        assertThat(commit).isGreaterThan(insert);
        assertThat(capture.toString()).doesNotContain(TOKEN, "private-observation-test-payload");

        ResponseEntity<String> source = authenticatedGet(
                "/api/debug/sources/dev.chainguard.service.BlockchainService");
        assertThat(source.getStatusCode()).isEqualTo(HttpStatus.OK);
        String code = new ObjectMapper().readTree(source.getBody()).path("code").asText();
        assertThat(code).contains("public CreatedBlock create", "@Transactional", "blocks.insert(block)");

        ResponseEntity<String> duplicate = http.exchange("/api/blocks", HttpMethod.POST,
                new HttpEntity<>("{\"data\":\"duplicate\"}", headers), String.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void capturesRealRollbackAndProtectsInspectionRoutes() throws Exception {
        UUID identifier = UUID.randomUUID();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        headers.set("X-Debug-Id", identifier.toString());
        // Missing block is thrown inside the transactional service, causing a real rollback.
        ResponseEntity<String> response = http.exchange(
                "/api/blocks/9223372036854775807", HttpMethod.GET,
                new HttpEntity<>(headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        JsonNode capture = readCapture(identifier);
        assertThat(capture.toString()).contains("TRANSACTION_ROLLBACK", "METHOD_ERROR");
        assertThat(capture.toString()).doesNotContain("TRANSACTION_COMMIT", TOKEN);

        assertThat(http.getForEntity("/api/debug/executions/" + identifier, String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(http.getForEntity("/api/debug/sources/dev.chainguard.service.BlockchainService", String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(authenticatedGet("/api/debug/sources/dev.chainguard.config.SecurityProperties").getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        HttpHeaders unauthorized = new HttpHeaders();
        unauthorized.set("X-Debug-Id", UUID.randomUUID().toString());
        assertThat(http.exchange("/api/blocks", HttpMethod.GET, new HttpEntity<>(unauthorized), String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private ResponseEntity<String> authenticatedGet(String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private JsonNode readCapture(UUID identifier) throws Exception {
        ResponseEntity<String> response = authenticatedGet("/api/debug/executions/" + identifier);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return new ObjectMapper().readTree(response.getBody());
    }

    @Test
    void creationReallyWaitsAtSevenStagesAndCommitsOnlyAfterFinalNext() throws Exception {
        UUID identifier = UUID.randomUUID();
        long initialCount = countBlocks();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<ResponseEntity<String>> request = executor.submit(() -> createSteppedBlock(identifier));
        try {
            String[] phases = {"LOCK_CHAIN", "READ_CHAIN", "VALIDATE_CHAIN", "SEAL_BLOCK",
                    "INSERT_BLOCK", "SAVE_TRACES", "COMMIT_TRANSACTION"};
            int previousSequence = -1;
            for (int index = 0; index < phases.length; index++) {
                JsonNode snapshot = awaitPause(identifier, previousSequence);
                JsonNode pause = snapshot.path("pause");
                assertThat(pause.path("phase").asText()).isEqualTo(phases[index]);
                assertThat(pause.path("number").asInt()).isEqualTo(index + 1);
                assertThat(request.isDone()).isFalse();
                // This independent PostgreSQL connection must not see the pending INSERT.
                assertThat(countBlocks()).isEqualTo(initialCount);
                int sequence = pause.path("sequence").asInt();
                if (index == 0) {
                    assertThat(snapshot.path("events").toString()).doesNotContain("SQL_EXECUTED");
                    assertThat(http.postForEntity("/api/debug/executions/" + identifier + "/commands",
                            Map.of("checkpointSequence", sequence, "command", "NEXT"), String.class).getStatusCode())
                            .isEqualTo(HttpStatus.UNAUTHORIZED);
                }
                assertThat(control(identifier, sequence, "NEXT").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
                // A retry of the same click cannot release a later stage.
                assertThat(control(identifier, sequence, "NEXT").getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                previousSequence = sequence;
            }
            assertThat(request.get(5, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(countBlocks()).isEqualTo(initialCount + 1);
            JsonNode finished = readCapture(identifier);
            assertThat(finished.path("finished").asBoolean()).isTrue();
            assertThat(finished.path("stageCount").asInt()).isEqualTo(7);
            assertThat(finished.path("events").toString()).contains("TRANSACTION_COMMIT");
            assertThat(finished.path("pausedNanos").asLong()).isPositive();
        } finally {
            cancelPendingCapture(identifier);
            executor.shutdownNow();
        }
    }

    @Test
    void cancellingAtCommitRollsBackTheInsertedBlockAndItsTraces() throws Exception {
        UUID identifier = UUID.randomUUID();
        long initialCount = countBlocks();
        long initialOperations = jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<ResponseEntity<String>> request = executor.submit(() -> createSteppedBlock(identifier));
        try {
            int previousSequence = -1;
            for (int stage = 1; stage <= 7; stage++) {
                JsonNode snapshot = awaitPause(identifier, previousSequence);
                int sequence = snapshot.path("pause").path("sequence").asInt();
                String command = stage == 7 ? "CANCEL" : "NEXT";
                assertThat(control(identifier, sequence, command).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
                previousSequence = sequence;
            }
            assertThat(request.get(5, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(countBlocks()).isEqualTo(initialCount);
            assertThat(jdbc.sql("SELECT count(*) FROM operations").query(Long.class).single()).isEqualTo(initialOperations);
            JsonNode capture = readCapture(identifier);
            assertThat(capture.path("cancelled").asBoolean()).isTrue();
            assertThat(capture.path("events").toString()).contains("TRANSACTION_ROLLBACK")
                    .doesNotContain("TRANSACTION_COMMIT");
        } finally {
            cancelPendingCapture(identifier);
            executor.shutdownNow();
        }
    }

    @Test
    void continueReleasesTheRealRequestWithoutMorePauses() throws Exception {
        UUID identifier = UUID.randomUUID();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<ResponseEntity<String>> request = executor.submit(() -> createSteppedBlock(identifier));
        try {
            JsonNode capture = awaitPause(identifier, -1);
            int sequence = capture.path("pause").path("sequence").asInt();
            assertThat(control(identifier, sequence, "CONTINUE").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
            assertThat(request.get(5, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(readCapture(identifier).path("stageCount").asInt()).isEqualTo(1);
        } finally {
            cancelPendingCapture(identifier);
            executor.shutdownNow();
        }
    }

    @Test
    void hundredBlockBatchCanBeVerifiedThroughCommitWithCompleteCapture() throws Exception {
        lab.reset();
        for (int index = 1; index <= 100; index++) {
            blockchain.create("100-block observation regression " + index);
        }
        List<Block> before = blocks.all();
        assertThat(before).hasSize(101);
        UUID identifier = UUID.randomUUID();
        var headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        headers.set("X-Debug-Id", identifier.toString());
        headers.set("X-Debug-Mode", "step");
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<ResponseEntity<JsonNode>> request = executor.submit(() -> http.exchange(
                "/api/chain/verify", HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class));
        try {
            int previous = -1;
            for (String phase : new String[] {"READ_CHAIN", "VALIDATE_CHAIN", "SAVE_TRACES", "COMMIT_TRANSACTION"}) {
                JsonNode pause = awaitPause(identifier, previous).path("pause");
                assertThat(pause.path("phase").asText()).isEqualTo(phase);
                int sequence = pause.path("sequence").asInt();
                assertThat(control(identifier, sequence, "NEXT").getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
                previous = sequence;
            }
            var response = request.get(5, TimeUnit.SECONDS);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            var report = response.getBody();
            assertThat(report.path("valid").asBoolean()).isTrue();
            assertThat(report.path("blocks").size()).isEqualTo(101);
            for (JsonNode block : report.path("blocks")) {
                Set<String> checked = new HashSet<>();
                for (JsonNode check : block.path("checks")) {
                    assertThat(check.path("success").asBoolean()).isTrue();
                    checked.add(check.path("type").asText());
                }
                assertThat(checked).contains("VERIFY_HASH", "VERIFY_SIGNATURE");
            }
            JsonNode capture = readCapture(identifier);
            assertThat(capture.path("events").size()).isGreaterThan(2000);
            assertThat(capture.path("droppedEvents").asInt()).isZero();
            assertThat(capture.path("cancelled").asBoolean()).isFalse();
            assertThat(capture.path("finished").asBoolean()).isTrue();
            assertThat(capture.path("httpStatus").asInt()).isEqualTo(200);
            assertThat(capture.path("events").toString()).contains("HTTP_END", "TRANSACTION_COMMIT");
            assertThat(blocks.all()).isEqualTo(before);
            UUID operationId = UUID.fromString(report.path("operationId").asText());
            assertThat(traces.get(operationId).events()).allMatch(event -> event.success());
        } finally {
            cancelPendingCapture(identifier);
            executor.shutdownNow();
            lab.reset();
        }
    }

    private ResponseEntity<String> createSteppedBlock(UUID identifier) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Debug-Id", identifier.toString());
        headers.set("X-Debug-Mode", "step");
        return http.exchange("/api/blocks", HttpMethod.POST,
                new HttpEntity<>("{\"data\":\"Real step-by-step integration test\"}", headers), String.class);
    }

    private JsonNode awaitPause(UUID identifier, int previousSequence) {
        AtomicReference<JsonNode> found = new AtomicReference<>();
        Awaitility.await().pollInterval(Duration.ofMillis(15)).atMost(Duration.ofSeconds(8)).untilAsserted(() -> {
            JsonNode capture = readCapture(identifier);
            assertThat(capture.path("finished").asBoolean()).isFalse();
            assertThat(capture.path("pause").isObject()).isTrue();
            assertThat(capture.path("pause").path("sequence").asInt()).isGreaterThan(previousSequence);
            found.set(capture);
        });
        return found.get();
    }

    private ResponseEntity<String> control(UUID identifier, int sequence, String command) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TOKEN);
        return http.exchange("/api/debug/executions/" + identifier + "/commands", HttpMethod.POST,
                new HttpEntity<>(Map.of("checkpointSequence", sequence, "command", command), headers), String.class);
    }

    private void cancelPendingCapture(UUID identifier) {
        try {
            ExecutionObservationService.Snapshot capture = observations.get(identifier);
            if (!capture.finished() && capture.pause() != null) {
                observations.command(identifier, capture.pause().sequence(), ExecutionObservationService.Command.CANCEL);
            }
        } catch (RuntimeException ignored) {
            // A failed test may end before its request created a capture.
        }
    }
}
