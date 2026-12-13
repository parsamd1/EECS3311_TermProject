package avsa.application;

import avsa.domain.ExportedListing;
import avsa.domain.Plan;
import avsa.domain.PlanStep;
import avsa.domain.PriceRecommendation;
import avsa.domain.SalesPackage;
import avsa.domain.Money;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Shared human-readable plan evidence for the CLI and evaluation protocol. */
public final class PlanFormatter {

    private PlanFormatter() {
    }

    public static String format(Plan plan, List<String> additionalNotes) {
        StringBuilder text = new StringBuilder();
        text.append("Plan for \"").append(plan.goal()).append("\"")
                .append(plan.templatePlan() ? "  (template plan: AI unavailable)" : "  (planned by the AI, checked by the program)")
                .append('\n');
        text.append("Strategy: ").append(label(plan.strategy()));
        if (!plan.platforms().isEmpty()) {
            text.append("   Marketplaces: ")
                    .append(String.join(", ", plan.platforms().stream().map(p -> p.displayName()).toList()));
        }
        if (plan.liveSearch()) {
            text.append("   Live search requested (seeded data used in evaluation)");
        }
        if (plan.autoApprove()) {
            text.append("   Auto-approve on");
        }
        text.append('\n');

        int number = 1;
        for (PlanStep step : plan.steps()) {
            text.append(String.format(Locale.ROOT, "  %d. %-9s %-20s%s%s%n", number++,
                    "[" + label(step.status()) + "]", label(step.type()),
                    step.checkpoint() ? " (checkpoint) " : " ", step.resultSummary()));
        }
        LinkedHashSet<String> notes = new LinkedHashSet<>(plan.notes());
        if (additionalNotes != null) {
            notes.addAll(additionalNotes);
        }
        notes.forEach(note -> text.append("Note: ").append(note).append('\n'));
        text.append("Status: ").append(label(plan.status()));
        if (!plan.message().isBlank()) {
            text.append(". ").append(plan.message());
        }
        text.append('\n');

        switch (plan.status()) {
            case AWAITING_APPROVAL -> text.append("Next: reply approve | reject | change strategy | cancel\n");
            case PAUSED -> text.append("Next: reply resume | cancel\n");
            case COMPLETED -> {
                text.append("Next: send another goal\n");
                plan.salesPackage().ifPresent(result -> appendResults(text, result));
            }
            case CANCELLED -> text.append("Next: send another goal\n");
            default -> {
            }
        }
        return text.toString().stripTrailing();
    }

    private static void appendResults(StringBuilder text, SalesPackage result) {
        PriceRecommendation price = result.price();
        if (price != null) {
            text.append("Price: asking ").append(cad(price.askingPrice())).append("; walk-away floor ")
                    .append(cad(price.walkAwayFloor())).append("; retail ").append(cad(price.retail().low()))
                    .append("–").append(cad(price.retail().high())).append("; wholesale ")
                    .append(cad(price.wholesale().low())).append("–").append(cad(price.wholesale().high())).append('\n');
        }
        if (result.listing() != null) {
            text.append("Listing: ").append(result.listing().title()).append('\n')
                    .append(result.listing().description()).append('\n');
        }
        for (ExportedListing exported : result.exports()) {
            text.append("---- ").append(exported.profile().platform().displayName()).append(" ----\n")
                    .append(exported.text()).append("\n----\n");
        }
    }

    private static String label(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static String cad(Money money) {
        long dollars = Math.round(money.toDouble());
        return (dollars < 0 ? "-$" : "$") + String.format(Locale.ROOT, "%,d", Math.abs(dollars));
    }
}
