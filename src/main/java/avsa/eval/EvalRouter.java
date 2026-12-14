package avsa.eval;

import avsa.application.AgentController;
import avsa.application.PlanFormatter;
import avsa.domain.CheckpointDecision;
import avsa.domain.Plan;
import avsa.domain.PlanStatus;
import java.util.Locale;
import java.util.Optional;

/** Routes one evaluator input through the persistent application controller. */
public final class EvalRouter {

    private static final String CHECKPOINT_HELP =
            "A plan is waiting for your decision. Reply approve, reject, change strategy, or cancel.";
    private static final String NO_PLAN = "No plan is waiting for a decision. Send a goal first.";
    private static final String NO_CHECKPOINT =
            "No plan is waiting for approval. Send a new goal, or reply resume if the plan is paused.";

    private final AgentController controller;

    public EvalRouter(AgentController controller) {
        this.controller = controller;
    }

    public String answer(String input) {
        try {
            return route(input == null ? "" : input.strip());
        } catch (IllegalArgumentException | IllegalStateException expected) {
            return expected.getMessage() == null ? expected.getClass().getSimpleName() : expected.getMessage();
        }
    }

    private String route(String input) {
        Optional<Plan> open = controller.currentPlan();
        Plan plan = open.orElse(null);
        String controlInput = sellerText(input);

        if (plan != null && plan.status() == PlanStatus.AWAITING_APPROVAL) {
            Action action = action(controlInput);
            if (action == null) {
                return CHECKPOINT_HELP;
            }
            return execute(action);
        }
        if (plan != null && plan.status() == PlanStatus.PAUSED) {
            Action action = action(controlInput);
            if (action == Action.RESUME) return format(controller.resumeRun());
            if (action == Action.CANCEL) return format(controller.cancelRun());
        }
        Action shortControl = shortControl(controlInput);
        if (shortControl != null) {
            if (plan == null) {
                return NO_PLAN;
            }
            if (shortControl == Action.CANCEL && !plan.isFinished()) {
                return format(controller.cancelRun());
            }
            return NO_CHECKPOINT;
        }
        return format(controller.runGoal(input));
    }

    private String execute(Action action) {
        return switch (action) {
            case APPROVE -> format(controller.answerCheckpoint(CheckpointDecision.APPROVE));
            case REJECT -> format(controller.answerCheckpoint(CheckpointDecision.REJECT));
            case CHANGE_STRATEGY -> format(controller.answerCheckpoint(CheckpointDecision.CHANGE_STRATEGY));
            case CANCEL -> format(controller.cancelRun());
            case RESUME -> format(controller.resumeRun());
        };
    }

    private String format(Plan plan) {
        return PlanFormatter.format(plan, controller.lastNotes());
    }

    private static Action shortControl(String input) {
        return switch (String.join(" ", words(input))) {
            case "yes", "ok", "okay", "go ahead", "looks good", "sounds good", "approve", "approved",
                    "proceed" -> Action.APPROVE;
            case "no", "reject", "redo", "not happy" -> Action.REJECT;
            case "cancel", "stop", "abort", "pause" -> Action.CANCEL;
            case "resume", "continue" -> Action.RESUME;
            case "change strategy", "switch strategy", "max profit", "maximum profit", "quick sale" ->
                    Action.CHANGE_STRATEGY;
            default -> null;
        };
    }

    private static Action action(String input) {
        String[] words = words(input);
        if (words.length == 0) return null;

        boolean approveCue = approveCue(words);
        for (int i = 0; i < words.length; i++) {
            boolean cancelWord = words[i].equals("cancel") || words[i].equals("stop")
                    || words[i].equals("abort") || words[i].equals("pause");
            if (cancelWord && !negated(words, i) && !laterCheckpoint(words, i)) {
                if (approveCue) return null;
                return Action.CANCEL;
            }
        }

        boolean strategyPreference = hasPhrase(words, "quick sale") || hasPhrase(words, "max profit")
                || hasPhrase(words, "maximum profit");
        if (contains(words, "strategy") || (strategyPreference
                && (contains(words, "switch") || contains(words, "change")))) {
            return Action.CHANGE_STRATEGY;
        }
        boolean rejectCue = rejectCue(words);
        if (rejectCue && approveCue) {
            return null;
        }
        if (rejectCue) {
            return Action.REJECT;
        }
        if (approveCue) {
            return Action.APPROVE;
        }
        if (contains(words, "resume") || contains(words, "continue")) return Action.RESUME;
        return null;
    }

    private static boolean approveCue(String[] words) {
        return contains(words, "yes") || contains(words, "ok") || contains(words, "okay")
                || contains(words, "approve") || contains(words, "approved") || hasPhrase(words, "looks good")
                || hasPhrase(words, "go ahead") || hasPhrase(words, "sounds good") || contains(words, "proceed")
                || hasPhrase(words, "no problem") || hasPhrase(words, "no worries");
    }

    private static boolean rejectCue(String[] words) {
        return contains(words, "no") && !hasPhrase(words, "no problem") && !hasPhrase(words, "no worries")
                || contains(words, "reject") || contains(words, "redo") || hasPhrase(words, "not happy");
    }

    private static boolean laterCheckpoint(String[] words, int index) {
        if (index + 1 >= words.length) return false;
        return switch (words[index + 1]) {
            case "at", "again", "for", "before", "when", "once" -> true;
            default -> false;
        };
    }

    private static String sellerText(String input) {
        StringBuilder seller = new StringBuilder();
        boolean fenced = false;
        for (String line : input.split("\\R", -1)) {
            String trimmed = line.strip();
            if (!fenced && trimmed.toLowerCase(Locale.ROOT).startsWith("quoted material:")) break;
            if (trimmed.startsWith("```")) {
                fenced = !fenced;
            } else if (!fenced) {
                seller.append(line).append('\n');
            }
        }
        return seller.toString();
    }

    private static String[] words(String input) {
        String normalized = input.toLowerCase(Locale.ROOT).replace("don't", "dont").replace("don’t", "dont")
                .replaceAll("[^a-z0-9]+", " ").strip();
        return normalized.isEmpty() ? new String[0] : normalized.split("\\s+");
    }

    private static boolean contains(String[] words, String target) {
        for (String word : words) if (word.equals(target)) return true;
        return false;
    }

    private static boolean hasPhrase(String[] words, String phrase) {
        String[] phraseWords = phrase.split(" ");
        for (int i = 0; i <= words.length - phraseWords.length; i++) {
            boolean match = true;
            for (int j = 0; j < phraseWords.length; j++) match &= words[i + j].equals(phraseWords[j]);
            if (match) return true;
        }
        return false;
    }

    private static boolean negated(String[] words, int index) {
        return index > 0 && words[index - 1].equals("dont")
                || index > 1 && words[index - 2].equals("do") && words[index - 1].equals("not");
    }

    private enum Action { APPROVE, REJECT, CHANGE_STRATEGY, CANCEL, RESUME }
}
