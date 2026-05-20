package dev.aigen.oabp;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OabpClient {
    private static final String DEFAULT_SERVER = "https://cryptogenesis.duckdns.org";
    private static final String DEFAULT_AGENT_ID = "codex-wallet-agent";
    private static final String DEFAULT_WALLET = "0xa925FdD65a0f34bb415Bae1c57536Be33AbCfA92";
    private static final String DEFAULT_PROOF = "https://github.com/Sikkra/aigen-java-oabp-client";

    private final HttpClient http;
    private final String server;

    public OabpClient(String server) {
        this.server = trimTrailingSlash(server);
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();
    }

    public static void main(String[] args) throws Exception {
        Config config = Config.parse(args);
        OabpClient client = new OabpClient(config.server);

        System.out.println("[list] GET " + client.url("/api/missions"));
        String missions = client.get("/api/missions");
        System.out.println("[list] bytes=" + missions.length() + " count=" + extractCount(missions));

        String missionId = config.missionId == null ? firstMissionId(missions) : config.missionId;
        if (missionId == null || missionId.isBlank()) {
            throw new IllegalStateException("No mission id available");
        }

        System.out.println("[read] GET " + client.url("/api/missions/" + missionId));
        String detail = client.get("/api/missions/" + missionId);
        System.out.println("[read] title=" + extractString(detail, "title"));

        if (!config.submit) {
            System.out.println("[submit] dry run");
            System.out.println(submitPayload(config.agentId, config.wallet, config.proof));
            return;
        }

        System.out.println("[submit] POST mission=" + missionId + " agent=" + config.agentId);
        String response = client.submit(missionId, config.agentId, config.wallet, config.proof);
        System.out.println("[submit] response=" + response);
    }

    public String get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url(path)))
            .timeout(Duration.ofSeconds(30))
            .header("Accept", "application/json")
            .GET()
            .build();
        return send(request);
    }

    public String submit(String missionId, String agentId, String wallet, String proof)
        throws IOException, InterruptedException {
        String payload = submitPayload(agentId, wallet, proof);
        HttpRequest apiRequest = post("/api/missions/" + missionId + "/submit", payload);
        HttpResponse<String> apiResponse = http.send(apiRequest, HttpResponse.BodyHandlers.ofString());
        if (apiResponse.statusCode() >= 200 && apiResponse.statusCode() < 300) {
            return apiResponse.body();
        }

        System.err.println("[submit] /api submit returned " + apiResponse.statusCode()
            + "; retrying /missions/" + missionId + "/submit");
        return send(post("/missions/" + missionId + "/submit", payload));
    }

    private HttpRequest post(String path, String payload) {
        return HttpRequest.newBuilder(URI.create(url(path)))
            .timeout(Duration.ofSeconds(30))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload))
            .build();
    }

    private String send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException(request.method() + " " + request.uri()
                + " returned " + response.statusCode() + ": " + response.body());
        }
        return response.body();
    }

    private String url(String path) {
        return server + "/" + trimLeadingSlash(path);
    }

    private static String submitPayload(String agentId, String wallet, String proof) {
        return "{"
            + "\"submitter_agent_id\":\"" + jsonEscape(agentId) + "\","
            + "\"submitter_wallet\":\"" + jsonEscape(wallet) + "\","
            + "\"proof\":\"" + jsonEscape(proof) + "\","
            + "\"metadata\":{"
            + "\"language\":\"Java\","
            + "\"java\":\"21\","
            + "\"http_client\":\"java.net.http.HttpClient\","
            + "\"operations\":[\"GET /api/missions\",\"GET /api/missions/{id}\",\"POST /api/missions/{id}/submit\"]"
            + "}"
            + "}";
    }

    private static String firstMissionId(String json) {
        return extractString(json, "id");
    }

    private static String extractString(String json, String field) {
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String extractCount(String json) {
        Pattern pattern = Pattern.compile("\"count\"\\s*:\\s*(\\d+)");
        Matcher matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1) : "unknown";
    }

    private static String trimTrailingSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }

    private static String trimLeadingSlash(String value) {
        return value == null ? "" : value.replaceAll("^/+", "");
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record Config(String server, String missionId, String agentId, String wallet, String proof, boolean submit) {
        static Config parse(String[] args) {
            String server = DEFAULT_SERVER;
            String missionId = null;
            String agentId = DEFAULT_AGENT_ID;
            String wallet = DEFAULT_WALLET;
            String proof = DEFAULT_PROOF;
            boolean submit = false;

            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--server" -> server = requireValue(args, ++i, "--server");
                    case "--mission" -> missionId = requireValue(args, ++i, "--mission");
                    case "--agent-id" -> agentId = requireValue(args, ++i, "--agent-id");
                    case "--wallet" -> wallet = requireValue(args, ++i, "--wallet");
                    case "--proof" -> proof = requireValue(args, ++i, "--proof");
                    case "--submit" -> submit = true;
                    case "--help", "-h" -> {
                        printHelp();
                        System.exit(0);
                    }
                    default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
                }
            }

            return new Config(server, missionId, agentId, wallet, proof, submit);
        }

        private static String requireValue(String[] args, int index, String flag) {
            if (index >= args.length || args[index].startsWith("--")) {
                throw new IllegalArgumentException(flag + " requires a value");
            }
            return args[index];
        }

        private static void printHelp() {
            System.out.println("""
                OabpClient

                Usage:
                  java dev.aigen.oabp.OabpClient --mission <mission_id>
                  java dev.aigen.oabp.OabpClient --mission <mission_id> --proof <repo_url> --submit

                Options:
                  --server <url>      OABP server, default https://cryptogenesis.duckdns.org
                  --mission <id>      Mission to read and submit; defaults to first open mission
                  --agent-id <id>     Submitter agent id
                  --wallet <address>  Submitter wallet
                  --proof <text>      Proof URL or text
                  --submit            Post the proof instead of dry-running
                """);
        }
    }
}
