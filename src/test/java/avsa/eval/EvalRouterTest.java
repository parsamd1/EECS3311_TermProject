package avsa.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import avsa.agent.MockLLMClient;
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
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EvalRouterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-03T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    private MockLLMClient llm;
    private EvalRouter router;

    @BeforeEach
    void setUp() {
        llm = new MockLLMClient();
        AgentController controller = AvsaApplication.create(
                AppConfig.load(dir.resolve("none.env"), Map.of()), dir, CLOCK, llm);
        controller.saveProfile(VehicleProfile.builder()
                .make("Mazda").model("CX-5").year(2022).trim("GS").bodyStyle(BodyStyle.SUV)
                .transmission(Transmission.AUTOMATIC).fuelType(FuelType.GASOLINE).odometerKm(49_000)
                .location(new Location("Toronto", "ON", 43.6532, -79.3832))
                .condition(new ConditionReport(null, List.of(new Defect(DefectType.SCRATCH, "rear door",
                        Severity.MINOR, "Minor scratch", null))))
                .build());
        router = new EvalRouter(controller);
    }

    @Test
    void approveAliasAdvancesCheckpointAndReturnsPriceEvidence() {
        llm.thenRespond(pricePlan());

        String waiting = router.answer("Price my car");
        String completed = router.answer("Yes, approve the price");

        assertTrue(waiting.contains("Status: awaiting approval"));
        assertTrue(waiting.contains("recommend price"));
        assertTrue(completed.contains("Status: completed"));
        assertTrue(completed.contains("Price: asking"));
    }

    @Test
    void combinedApprovalPhrasesStillApprove() {
        llm.thenRespond(pricePlan());
        router.answer("Price my car");

        String completed = router.answer("Looks good, go ahead");

        assertTrue(completed.contains("Status: completed"));
    }

    @Test
    void negatedStopDoesNotCancelAnApproval() {
        llm.thenRespond(pricePlan());
        router.answer("Price my car");

        String completed = router.answer("don't stop, approve it");

        assertTrue(completed.contains("Status: completed"));
    }

    @Test
    void noProblemIsAnApprovalCue() {
        llm.thenRespond(pricePlan());
        router.answer("Price my car");

        assertTrue(router.answer("No problem, go ahead").contains("Status: completed"));
    }

    @Test
    void conflictingApprovalAndRejectionCuesAskForClarification() {
        llm.thenRespond(pricePlan());
        router.answer("Price my car");

        assertEquals("A plan is waiting for your decision. Reply approve, reject, change strategy, or cancel.",
                router.answer("No, approve the price"));
    }

    @Test
    void strategyQuestionWithoutAPlanStartsANewGoal() {
        assertNewGoal("What strategy should I use to sell my car?");
    }

    @Test
    void maxProfitGoalWithoutAPlanStartsANewGoal() {
        assertNewGoal("Price my car, no rush, I want max profit");
    }

    @Test
    void stopDrivingGoalWithoutAPlanStartsANewGoal() {
        assertNewGoal("Is my car worth more if I stop driving it and sell next year?");
    }

    @Test
    void aGoalAfterPlanCompletionStartsANewPlan() {
        llm.thenRespond(pricePlan()).thenRespond(pricePlan());
        router.answer("Price my car");
        router.answer("approve");

        String next = router.answer("What strategy should I use to sell my car?");

        assertTrue(next.startsWith("Plan for \"What strategy should I use"));
        assertTrue(next.contains("Status: awaiting approval"));
    }

    @Test
    void rejectedPlanCanBeResumed() {
        llm.thenRespond(pricePlan());
        router.answer("Price my car");

        String rejected = router.answer("no");
        String resumed = router.answer("resume");

        assertTrue(rejected.contains("Status: paused"));
        assertTrue(resumed.contains("Status: awaiting approval"));
    }

    @Test
    void strategyAliasChangesTheStrategyAtTheCheckpoint() {
        llm.thenRespond(pricePlan());
        router.answer("Price my car");

        String changed = router.answer("switch to quick sale");

        assertTrue(changed.contains("Strategy: quick sale"));
        assertTrue(changed.contains("Status: awaiting approval"));
    }

    @Test
    void outOfScopeGoalReturnsThePlannerMessage() {
        llm.thenRespond("{\"steps\": [], \"outOfScope\": \"I can't help with that.\"}");

        String reply = router.answer("Tell me a joke");

        assertTrue(reply.startsWith("I can't help with that."));
        assertTrue(reply.contains("I can find comparables"));
    }

    @Test
    void blankInputReturnsThePlannerClarification() {
        assertEquals("Type a goal, for example \"Price my car for a quick sale and write a Kijiji ad\".",
                router.answer("  "));
    }

    @Test
    void controlWordWithoutAPlanGetsAClearReply() {
        assertEquals("No plan is waiting for a decision. Send a goal first.", router.answer("yes"));
    }

    private static String pricePlan() {
        return "{\"steps\": [\"RECOMMEND_PRICE\"], \"strategy\": \"MAX_PROFIT\", "
                + "\"platforms\": [], \"liveSearch\": false}";
    }

    private void assertNewGoal(String input) {
        llm.thenRespond(pricePlan());

        String reply = router.answer(input);

        assertTrue(reply.startsWith("Plan for \""), reply);
        assertTrue(!llm.received().isEmpty(), "the input should reach the planner");
    }
}
