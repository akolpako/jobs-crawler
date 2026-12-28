package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.application.model.TaskModel;
import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.GuidePart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefCall;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.BriefReply;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Writes one brief of a company with a real model and its web search, by the call the server makes, and shows what it
 * took. Started by hand with a key of the developer's own, as {@link FilterMeasurement}. It does not correct a brief the
 * server would not take.
 */
public final class BriefMeasurement {

    static final String USAGE = "Nothing was measured: the arguments are <key file> --company=<name> [--city=<name>]"
            + " [--provider=anthropic|openai|gemini] [--model=<id of the table, needed for openai and gemini, not with --tier>]"
            + " [--tier=economy|balanced|quality] [--limit=0.50].";

    private static final String COMPANY = "--company=";
    private static final String CITY = "--city=";
    private static final Measurement.Defaults DEFAULTS =
            new Measurement.Defaults(1, new BigDecimal("0.50"), true, List.of(), USAGE);

    private BriefMeasurement() {}

    public static void main(String[] args) {
        Measurement.print(() -> report(List.of(args), MeasuredModel::live));
    }

    static List<String> report(List<String> args, BiFunction<ProviderKind, MeasuredModel.Purse, MeasuredModel> models) {
        Optional<String> company = value(args, COMPANY);
        String city = value(args, CITY).orElse(null);
        List<String> others = args.stream()
                .filter(argument -> !argument.startsWith(COMPANY) && !argument.startsWith(CITY))
                .toList();
        return Measurement.report(
                others,
                DEFAULTS,
                order -> company.map(name -> write(order, name, city, models)).orElse(List.of(USAGE)));
    }

    private static List<String> write(
            Measurement.Order order,
            String company,
            @Nullable String city,
            BiFunction<ProviderKind, MeasuredModel.Purse, MeasuredModel> models) {
        TaskModel.Ready model = order.access().model(AiTask.COMPANY_BRIEFS);
        ModelTarget target =
                order.access().models().target(model, order.access().access(), () -> false);
        BriefCall call = new BriefCall(
                target,
                new EvaluationGuides().part(GuidePart.BRIEF),
                MainLanguage.EN,
                company,
                List.of(),
                city,
                List.of());
        List<String> answer;
        try {
            answer = lines(
                    models.apply(order.provider(), order.purse()).evaluation().brief(call));
        } catch (ProviderException e) {
            answer = List.of("No answer: " + e.failure().name());
        }
        return Stream.of(
                        List.of("Model " + target.model(), ""),
                        answer,
                        List.of(""),
                        order.purse().lines())
                .flatMap(List::stream)
                .toList();
    }

    private static List<String> lines(BriefReply reply) {
        return switch (reply) {
            case BriefReply.Written written -> lines(written.brief());
            case BriefReply.Refused refused ->
                List.of("The server would ask for a correction: " + refused.problem(), refused.answer());
            case BriefReply.NotWritten notWritten -> List.of("No brief: " + notWritten.problem());
        };
    }

    private static List<String> lines(BriefUpdate brief) {
        return Stream.of(
                        Stream.of(brief.text(), ""),
                        Stream.of("Red flags: " + brief.redFlags(), "Employer rating: " + brief.rating()),
                        Stream.of("Sources: " + brief.sources().size()),
                        brief.sources().stream().map(page -> "  " + page.url()))
                .flatMap(Function.identity())
                .toList();
    }

    private static Optional<String> value(List<String> args, String option) {
        return args.stream()
                .filter(argument -> argument.startsWith(option))
                .map(argument -> argument.substring(option.length()).strip())
                .filter(found -> !found.isEmpty())
                .findFirst();
    }
}
