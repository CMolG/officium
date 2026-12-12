package com.javadaba.apps.api.officium;

import com.javadaba.apps.api.account.AccountSession;
import com.javadaba.apps.api.account.AccountSessionCodec;
import com.javadaba.contexts.officium.application.CapabilityRuleSettings;
import com.javadaba.contexts.officium.domain.CapabilityRule;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/** Project capability rules: members read, the owner replaces the list under its version. */
@Path("/officium/v1/projects/{projectId}/capability-rules")
@Produces(MediaType.APPLICATION_JSON)
public class OfficiumCapabilityRulesResource {

    private final CapabilityRuleSettings settings;
    private final AccountSessionCodec codec;

    public OfficiumCapabilityRulesResource(CapabilityRuleSettings settings, AccountSessionCodec codec) {
        this.settings = settings;
        this.codec = codec;
    }

    @GET
    @Operation(summary = "Read optional project capability rules", description = "Members read an empty list and version zero when no rules are saved.")
    public CapabilityRuleSettings.View get(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId) {
        return settings.get(OfficiumSession.require(codec, session).accountId(), projectId);
    }

    @PUT
    @Operation(summary = "Replace project capability rules", description = "Owner only. Replaces at expectedVersion. A stale version returns 409 and the current list. Invalid rules return 422.")
    @Consumes(MediaType.APPLICATION_JSON)
    public CapabilityRuleSettings.View set(@CookieParam(OfficiumSession.COOKIE) String session,
            @PathParam("projectId") UUID projectId, RuleRequest request) {
        AccountSession account = OfficiumSession.require(codec, session);
        if (request == null || request.rules() != null && request.rules().contains(null)) {
            throw CapabilityRule.invalid("rules", "Supply a list of rules without null items");
        }
        return settings.set(account.accountId(), projectId,
                request.rules() == null ? null : request.rules().stream().map(RuleInput::rule).toList(),
                request.expectedVersion(),
                OfficiumSession.actorOf(account));
    }

    public record RuleRequest(int expectedVersion, @Schema(maxItems = 50) java.util.List<RuleInput> rules) {
    }
    public record RuleInput(@Schema(maxLength = 120, description = "Unique rule name") String name,
            @Schema(enumeration = {
                    "refine", "action", "ready", "review", "deploy"}) String phase,
            @Schema(description = "Select exactly one category or signal") String category, String signal,
            @Schema(description = "Key from the capability catalog") String capability){
        CapabilityRule rule() {
            return new CapabilityRule(name, phase, category, signal, capability);
        }
    }
}
