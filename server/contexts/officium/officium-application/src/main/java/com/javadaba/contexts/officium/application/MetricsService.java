package com.javadaba.contexts.officium.application;

import com.javadaba.contexts.officium.domain.AssignmentReport;
import com.javadaba.contexts.officium.domain.Card;
import com.javadaba.contexts.officium.domain.CardTimeEntry;
import com.javadaba.contexts.officium.domain.DeliveryFlow;
import com.javadaba.contexts.officium.domain.ExecutionPointReport;
import com.javadaba.contexts.officium.domain.ModelPrices;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.ProductProgress;
import com.javadaba.contexts.officium.domain.ProfileRecommendationSettings;
import com.javadaba.contexts.officium.domain.ProfileTally;
import com.javadaba.contexts.officium.domain.RejectionTally;
import com.javadaba.contexts.officium.domain.ReviewReturn;
import com.javadaba.contexts.officium.domain.ReviewThroughput;
import com.javadaba.contexts.officium.domain.HoldoutTally;
import com.javadaba.contexts.officium.domain.ports.ProtectedPathsRepository;
import com.javadaba.contexts.officium.domain.ports.SpendCapRepository;
import com.javadaba.contexts.officium.domain.ports.SpendStopRepository;
import com.javadaba.contexts.officium.domain.ReviewReturnTally;
import com.javadaba.contexts.officium.domain.Sprint;
import com.javadaba.contexts.officium.domain.TokenCoverage;
import com.javadaba.contexts.officium.domain.TokenUsage;
import com.javadaba.contexts.officium.domain.ports.ActivityRepository;
import com.javadaba.contexts.officium.domain.ports.CardRepository;
import com.javadaba.contexts.officium.domain.ports.CardReviewReturnRepository;
import com.javadaba.contexts.officium.domain.ports.CardTimeEntryRepository;
import com.javadaba.contexts.officium.domain.ports.QualitySettingsRepository;
import com.javadaba.contexts.officium.domain.ports.SprintRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Contributions (JAVA-55, contract §8.3): what a project delivered in a period, who did it, how long
 * it took. Computed here, from the activity log and the time entries, so the web and an agent
 * ({@code metrics.get}) read the same numbers. The flow rules live in {@link DeliveryFlow}.
 */
@ApplicationScoped
public class MetricsService {

    /** The {@code groupBy} that keys each review by its builder and reviewer pair (card://JAVA-2964). */
    private static final String ASSIGNMENT = "assignment";

    private final ProjectAccessGuard guard;
    private final CardRepository cards;
    private final CardTimeEntryRepository entries;
    private final ActivityRepository activity;
    private final SprintRepository sprints;
    private final CardReviewReturnRepository reviewReturns;
    private final QualityLedger quality;
    private final ValueService valueReport;
    private final ModelPriceTable modelPrices;
    private final QualitySettingsRepository qualitySettings;
    private final QuotaShareReport quota;
    private final StartContextReport startContext;
    private final SpendCapRepository spendCaps;
    private final SpendStopRepository spendStops;
    private final ProtectedPathsRepository protectedPaths;
    private final Clock clock;

    @Inject
    public MetricsService(ProjectAccessGuard guard, CardRepository cards, CardTimeEntryRepository entries,
            ActivityRepository activity, SprintRepository sprints, CardReviewReturnRepository reviewReturns,
            QualityLedger quality, ValueService valueReport, ModelPriceTable modelPrices,
            QualitySettingsRepository qualitySettings, QuotaShareReport quota, StartContextReport startContext,
            SpendCapRepository spendCaps, SpendStopRepository spendStops, ProtectedPathsRepository protectedPaths) {
        this(guard, cards, entries, activity, sprints, reviewReturns, quality, valueReport, modelPrices,
                qualitySettings, quota, startContext, spendCaps, spendStops, protectedPaths, Clock.systemUTC());
    }

    MetricsService(ProjectAccessGuard guard, CardRepository cards, CardTimeEntryRepository entries,
            ActivityRepository activity, SprintRepository sprints, CardReviewReturnRepository reviewReturns,
            QualityLedger quality, ValueService valueReport, ModelPriceTable modelPrices,
            QualitySettingsRepository qualitySettings, QuotaShareReport quota, StartContextReport startContext,
            SpendCapRepository spendCaps, SpendStopRepository spendStops, ProtectedPathsRepository protectedPaths,
            Clock clock) {
        this.protectedPaths = protectedPaths;
        this.spendCaps = spendCaps;
        this.spendStops = spendStops;
        this.guard = guard;
        this.cards = cards;
        this.entries = entries;
        this.activity = activity;
        this.sprints = sprints;
        this.reviewReturns = reviewReturns;
        this.quality = quality;
        this.valueReport = valueReport;
        this.modelPrices = modelPrices;
        this.qualitySettings = qualitySettings;
        this.quota = quota;
        this.startContext = startContext;
        this.clock = clock;
    }

    /** The start contexts and canary alarms of a window (card://JAVA-1854), reached from here for the same reason. */
    public StartContextReport.View startContext(UUID accountId, UUID projectId, String machine, String kind,
            LocalDate from, LocalDate to) {
        return startContext.view(accountId, projectId, machine, kind, from, to);
    }

    /** The value report of a month (card://JAVA-1047), reached from here so the MCP registry keeps its size. */
    public ValueService.View value(UUID accountId, UUID projectId, YearMonth month) {
        return valueReport.report(accountId, projectId, month);
    }

    /** A period by dates ({@code from}/{@code to}, inclusive), or a sprint's: from when it started to
     *  when it closed, or to now while it's active. */
    public MetricsView metrics(UUID accountId, UUID projectId, LocalDate from, LocalDate to, UUID sprintId) {
        return metrics(accountId, projectId, from, to, sprintId, null);
    }

    /** {@code groupBy}: a dimension of the execution point (card://JAVA-2193); adds the {@code executionPoints} block. */
    public MetricsView metrics(UUID accountId, UUID projectId, LocalDate from, LocalDate to, UUID sprintId,
            String groupBy) {
        guard.requireAccess(projectId, accountId);
        Instant now = Instant.now(clock);
        Instant start;
        Instant end;
        if (sprintId != null) {
            Sprint sprint = sprints.findById(projectId, sprintId)
                    .orElseThrow(() -> OfficiumException.notFound("sprint_not_found", "No such sprint"));
            if (sprint.startedAt() == null) {
                throw OfficiumException.conflict("sprint_not_started", "A planned sprint has no period yet");
            }
            start = sprint.startedAt();
            end = sprint.closedAt() == null ? now : sprint.closedAt();
        } else {
            if (from == null || to == null) {
                throw OfficiumException.badRequest("period_required", "Give from and to, or a sprintId");
            }
            if (to.isBefore(from)) {
                throw OfficiumException.badRequest("invalid_period", "to is before from");
            }
            start = from.atStartOfDay(ZoneOffset.UTC).toInstant();
            end = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        LocalDate fromDate = start.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate toDate = (sprintId == null ? end.minusNanos(1) : end).atZone(ZoneOffset.UTC).toLocalDate();

        Map<UUID, Card> byId = cards.findAllByProject(projectId).stream()
                .collect(Collectors.toMap(Card::id, Function.identity()));
        List<DeliveryFlow.Move> moves = activity.listByOperation(projectId, "card.moved").stream()
                .map(DeliveryFlow::moveOf).flatMap(Optional::stream).toList();
        List<DeliveryFlow.Delivery> delivered = DeliveryFlow.deliveries(moves).stream()
                .filter(d -> !d.deliveredAt().isBefore(start) && d.deliveredAt().isBefore(end))
                .filter(d -> byId.containsKey(d.cardId()))
                .toList();
        List<CardTimeEntry> timeInPeriod = entries.listByProjectAndRange(projectId, fromDate, toDate, null);
        Map<UUID, TokenUsage> recorded = entries.tokensByCard(projectId);
        List<UUID> deliveredCards = delivered.stream().map(DeliveryFlow.Delivery::cardId).toList();
        TokenCoverage.Result coverage = TokenCoverage.of(deliveredCards, recorded, timeInPeriod);
        Map<UUID, Instant> lastArrivals = DeliveryFlow.lastArrivals(moves);
        List<ReviewReturn> returns = reviewReturns.listByProject(projectId);

        ModelPrices prices = modelPrices.prices();
        ProfileTally.Input profileInput = ProfileInputs.of(quality, projectId, byId, returns, timeInPeriod, start, end,
                recorded.keySet());
        ReviewThroughput throughput = ReviewThroughput.of(profileInput.outcomes(), moves, timeInPeriod, start, end);
        return new MetricsView(new MetricsView.Period(fromDate, toDate, sprintId), delivered.size(),
                MetricsSections.hours(timeInPeriod), MetricsTokens.tokens(timeInPeriod, coverage.perDelivery(), prices),
                coverage.view(), MetricsTokens.contributions(delivered, timeInPeriod, prices),
                delivered.isEmpty()
                        ? List.of()
                        : MetricsSections.byCategory(delivered, byId, entries.totalHoursByCard(projectId)),
                MetricsSections.longestOpen(byId.values(), lastArrivals, now),
                MetricsSections.rejected(RejectionTally.of(byId.values(), lastArrivals, start, end)),
                MetricsSections.reviewReturns(ReviewReturnTally.of(byId, returns, moves, start, end)),
                ProfileTally.of(profileInput, qualitySettings.profileRecommendations(projectId)
                        .orElse(ProfileRecommendationSettings.DEFAULTS)),
                quota.of(projectId, start, end, timeInPeriod, deliveredCards, byId, prices),
                quality.holdoutEnabled(projectId)
                        ? HoldoutTally.of(quality.holdout().listVerdictsBetween(projectId, start, end))
                        : null,
                MetricsSpendCaps.of(projectId, spendCaps, spendStops, byId, start, end),
                MetricsProtectedPaths.of(projectId, protectedPaths, byId, start, end),
                groupBy == null || ASSIGNMENT.equals(groupBy)
                        ? null
                        : ExecutionPointReport.of(ProfileInputs.withPeriodRuns(profileInput, quality, projectId),
                                groupBy),
                ASSIGNMENT.equals(groupBy)
                        ? AssignmentReport.of(ProfileInputs.withDefectHistory(
                                ProfileInputs.withPeriodRuns(profileInput, quality, projectId), quality),
                                DeliveryFlow.approvals(moves), prices)
                        : null,
                throughput.approvals(), throughput.approvalsPerSlotHour(), round(throughput.loopAgentHours()),
                throughput.rounds(),
                ProductProgress.of(byId, lastArrivals, recorded, profileInput.defects(), start, end));
    }

    static double round(double hours) {
        return Math.round(hours * 100) / 100.0;
    }

    /** Wire shape (contract §8.3). {@code profiles}: by AI work profile (card://JAVA-1527). {@code approvals}: cards
     *  whose first arrival at deploy or done falls in the period; {@code approvalsPerSlotHour}: per loop agent hour
     *  ({@code loopAgentHours}), null with none; {@code rounds}: reviews, approvals and send-backs of the card's 1st,
     *  2nd and 3rd-or-later review (card://JAVA-2844). */
    public record MetricsView(Period period, int delivered, Hours hours, Tokens tokens,
            TokenCoverage.View tokenCoverage, List<Contribution> contributions, List<CategoryStat> byCategory,
            List<OpenCard> longestOpen,
            Rejected rejected, ReviewReturns reviewReturns, ProfileTally.View profiles,
            QuotaShareReport.View quotaShare,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) HoldoutTally.Counts holdoutChecks,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) MetricsSpendCaps spendCaps,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) MetricsProtectedPaths protectedPaths,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) ExecutionPointReport.View executionPoints,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) AssignmentReport.View assignments,
            int approvals, Double approvalsPerSlotHour, double loopAgentHours, List<ReviewThroughput.Round> rounds,
            ProductProgress productProgress) {

        public record Period(LocalDate from, LocalDate to, UUID sprintId) {
        }

        public record Hours(double total, double imputed, double manual, double refine, double test,
                double work) {
        }

        /** {@code perDelivery}: the average over the covered deliveries, null when none is covered. {@code cost}: the
         *  estimate at API list prices (card://JAVA-1777). */
        public record Tokens(long tokensIn, long cachedTokensIn, long reasoningTokens, long tokensOut,
                List<ModelTokens> byModel, TokenUsage perDelivery, Cost cost) {
        }

        /** {@code usd}: the estimate at API list prices, null when no row of the model could be priced. */
        public record ModelTokens(String model, long tokensIn, long cachedTokensIn, long reasoningTokens,
                long tokensOut, Double usd) {
        }

        public record Cost(Double usd, int unpricedRows, List<String> unpricedModels) {
        }

        public record Contribution(String who, String kind, int delivered, double hours, Double usd,
                int unpricedRows) {
        }

        public record CategoryStat(String category, int delivered, Double meanCycleHours, Double meanLoggedHours) {
        }

        public record OpenCard(String key, String title, String status, String category, double ageHours,
                double inStatusHours) {
        }

        public record Rejected(int total, List<ReasonCount> byReason, List<CategoryCount> byCategory) {
        }

        public record ReviewReturns(int total, List<ReasonCount> byReason, List<CategoryCount> byCategory,
                FirstTimePass firstTimePass) {
        }

        public record FirstTimePass(int passed, int firstTime, Double share) {
        }

        public record ReasonCount(String reason, int count) {
        }

        public record CategoryCount(String category, int count) {
        }
    }
}
