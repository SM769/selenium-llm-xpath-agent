package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jsoup.nodes.Element;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;

public class LlmAdvisor {

    public record Decision(int choice, String name, String reason) {}

    private static final String MODEL = "llama3.2:3b";   // must match `ollama list`
    private static final int BATCH_SIZE = 3;

    private static final String SYSTEM = """
        You are a test-automation expert choosing the most robust XPath for each UI element.
        For every element you receive its HTML and a list of candidate XPaths, all already
        verified to match exactly one element.

        Prefer dedicated test attributes (data-test, data-testid), then stable ids/names,
        then accessible labels. Avoid auto-generated ids, styling classes and absolute paths.

        Reply with ONLY a JSON object in exactly this shape:
        {"results":[{"id": <element id>, "choice": <candidate index>, "name": "<camelCase name>", "reason": "<max 12 words>"}]}
        Choose only from the candidate indexes given.
        """;

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    /** Returns decisions keyed by the element's position in the input list. */
    public Map<Integer, Decision> advise(List<ElementInfo> elements) {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < elements.size(); i++)
            if (!elements.get(i).unique().isEmpty()) ids.add(i);

        Map<Integer, Decision> decisions = new HashMap<>();

        for (int s = 0; s < ids.size(); s += BATCH_SIZE) {
            List<Integer> batch = ids.subList(s, Math.min(s + BATCH_SIZE, ids.size()));
            try {
                ArrayNode payload = mapper.createArrayNode();
                for (int id : batch) {
                    ElementInfo info = elements.get(id);
                    ObjectNode item = payload.addObject();
                    item.put("id", id);
                    item.put("html", info.html());
                    ArrayNode cands = item.putArray("candidates");
                    List<ElementInfo.Cand> u = info.unique();
                    for (int c = 0; c < u.size(); c++) {
                        ObjectNode cn = cands.addObject();
                        cn.put("index", c);
                        cn.put("strategy", u.get(c).strategy());
                        cn.put("xpath", u.get(c).xpath());
                    }
                }

                JsonNode root = mapper.readTree(stripFences(call(payload.toString())));
                JsonNode result = root.isArray() ? root : root.path("results");
                for (JsonNode r : result) {
                    int id = r.path("id").asInt(-1);
                    if (!batch.contains(id)) continue;
                    int choice = r.path("choice").asInt(-1);
                    if (choice < 0 || choice >= elements.get(id).unique().size()) continue;
                    decisions.put(id, new Decision(choice, r.path("name").asText(""), r.path("reason").asText("")));
                }
            } catch (Exception e) {
                System.err.println("LLM batch failed: " + e.getMessage());
            }
        }
        return decisions;
    }

    private String call(String userContent) throws Exception {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", MODEL);
        body.put("stream", false);
        body.put("format", "json");
        body.putObject("options").put("temperature", 0);
        ArrayNode msgs = body.putArray("messages");
        msgs.addObject().put("role", "system").put("content", SYSTEM);
        msgs.addObject().put("role", "user").put("content", userContent);

        HttpRequest req = HttpRequest.newBuilder(URI.create("http://localhost:11434/api/chat"))
                .header("content-type", "application/json")
                .timeout(java.time.Duration.ofMinutes(5))
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();

        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200)
            throw new RuntimeException("Ollama error " + res.statusCode() + ": " + res.body());

        JsonNode resp = mapper.readTree(res.body());
        System.out.println("tokens in=" + resp.path("prompt_eval_count").asInt()
                + " out=" + resp.path("eval_count").asInt());
        return resp.path("message").path("content").asText();
    }

    /** Shrinks an element's HTML before it is sent: no scripts, no secrets, max 400 chars. */
    public static String cleanHtml(Element el) {
        Element copy = el.clone();
        copy.select("script, style, svg").remove();
        if ("password".equalsIgnoreCase(copy.attr("type"))) copy.removeAttr("value");
        String html = copy.outerHtml().replaceAll("\\s+", " ").trim();
        return html.length() > 400 ? html.substring(0, 400) + "..." : html;
    }

    private static String stripFences(String s) {
        return s.replaceAll("(?s)^\\s*```(?:json)?\\s*|\\s*```\\s*$", "").trim();
    }
}