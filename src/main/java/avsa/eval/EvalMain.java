package avsa.eval;

import avsa.application.AgentController;
import avsa.application.AvsaApplication;
import avsa.domain.BodyStyle;
import avsa.domain.ConditionReport;
import avsa.domain.Defect;
import avsa.domain.DefectType;
import avsa.domain.FuelType;
import avsa.domain.Location;
import avsa.domain.Severity;
import avsa.domain.Transmission;
import avsa.domain.VehicleProfile;
import avsa.infrastructure.AppConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;

/** Persistent JSON-lines evaluation entry point; one controller/session is used per Case. */
public final class EvalMain {

    private EvalMain() {
    }

    public static void main(String[] args) {
        if (args.length != 1 || !"--eval-session".equals(args[0])) {
            System.err.println("Usage: java -jar my-agent.jar --eval-session");
            System.exit(2);
        }
        try {
            runSession();
        } catch (Exception unexpected) {
            System.err.println("Evaluation failed due to an unexpected agent or protocol error.");
            System.exit(1);
        }
    }

    private static void runSession() throws Exception {
        Path dataDir = dataDirectory();
        ensureWritable(dataDir);
        AgentController controller = AvsaApplication.createWithSeededSearch(
                AppConfig.load(), dataDir, Clock.systemDefaultZone());
        controller.saveProfile(demoVehicle());
        EvalRouter router = new EvalRouter(controller);
        ObjectMapper json = new ObjectMapper();

        try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
             PrintWriter output = new PrintWriter(System.out, true, StandardCharsets.UTF_8)) {
            String line;
            while ((line = input.readLine()) != null) {
                JsonNode request = json.readTree(line);
                String id = request.path("id").asText();
                String answer = router.answer(request.path("input").asText(""));
                ObjectNode response = json.createObjectNode()
                        .put("id", id)
                        .put("output", answer)
                        .put("telemetry_export_ok", false);
                output.println(json.writeValueAsString(response));
                if (output.checkError()) {
                    throw new IllegalStateException("Response pipe closed");
                }
            }
        }
    }

    private static Path dataDirectory() throws Exception {
        String configured = System.getenv("AVSA_DATA_DIR");
        return configured == null || configured.isBlank()
                ? Files.createTempDirectory("avsa-eval-") : Path.of(configured);
    }

    private static void ensureWritable(Path directory) throws Exception {
        Files.createDirectories(directory);
        Path probe = Files.createTempFile(directory, ".avsa-eval-write-check-", ".tmp");
        Files.delete(probe);
    }

    private static VehicleProfile demoVehicle() {
        return VehicleProfile.builder()
                .make("Mazda").model("CX-5").year(2022).trim("GS")
                .bodyStyle(BodyStyle.SUV).transmission(Transmission.AUTOMATIC).fuelType(FuelType.GASOLINE)
                .odometerKm(49_000).location(new Location("Toronto", "ON", 43.6532, -79.3832))
                .condition(new ConditionReport(null, List.of(new Defect(DefectType.SCRATCH, "rear door",
                        Severity.MINOR, "Minor scratch on the rear door", null))))
                .build();
    }
}
