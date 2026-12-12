package com.javadaba.contexts.officium.infrastructure.adapters.inbound;

import com.javadaba.contexts.officium.application.CapabilityRuleSettings;
import com.javadaba.contexts.officium.domain.DocFrontmatterRefusedException;
import com.javadaba.contexts.officium.domain.DocPathTaken;
import com.javadaba.contexts.officium.domain.JqlInvalid;
import com.javadaba.contexts.officium.domain.OfficiumException;
import com.javadaba.contexts.officium.domain.PrecedenceInvalidException;
import com.javadaba.contexts.officium.domain.StorageQuotaExceeded;
import com.javadaba.contexts.officium.domain.VersionConflict;
import com.javadaba.contexts.officium.domain.WakeReasons;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Maps every {@link OfficiumException} to the {@code httpStatus} set at its throw site (same
 * pattern as {@code FluxorExceptionMapper}). A {@link VersionConflict} adds {@code current} to the
 * body (contract §1.3: {@code 409 {error:"version_conflict", message, current}}) without knowing
 * the concrete entity type -- {@code CardVersionConflictException}/
 * {@code ProjectVersionConflictException} (officium-application) are the only implementers today.
 * A {@link JqlInvalid} (JDB-270) adds {@code at}, the character offset the query failed to parse
 * at (contract: {@code 400 {error:"jql_invalid", message, at}}).
 */
@Provider
public class OfficiumExceptionMapper implements ExceptionMapper<OfficiumException> {

    @Override
    public Response toResponse(OfficiumException exception) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", exception.code());
        body.put("message", exception.getMessage() == null ? exception.code() : exception.getMessage());
        if (exception instanceof com.javadaba.contexts.officium.domain.CapabilityInvalid invalid) {
            body.put("type", "https://javadaba.com/problems/officium/capability-invalid");
            body.put("title", "Invalid capability manifest");
            body.put("status", 400);
            body.put("detail", exception.getMessage());
            body.put("errors", invalid.errors());
        }
        if (exception instanceof VersionConflict conflict) {
            body.put("current", conflict.current());
        }
        if (exception instanceof WakeReasons.RequiredException required) {
            body.put("reasons", required.reasons());
        }
        if (exception instanceof DocPathTaken taken) {
            body.put("paths", taken.paths());
        }
        if (exception instanceof DocFrontmatterRefusedException refused) {
            body.put("findings", refused.findings());
        }
        if (exception instanceof JqlInvalid invalid) {
            body.put("at", invalid.at());
        }
        if (exception instanceof PrecedenceInvalidException invalid) {
            body.put("ruleIndex", invalid.refusal().ruleIndex());
            body.put("field", invalid.refusal().field());
        }
        if (exception instanceof StorageQuotaExceeded quota) {
            body.put("storage", Map.of("usedBytes", quota.usedBytes(), "limitBytes", quota.limitBytes(),
                    "neededBytes", quota.neededBytes(), "hasPlan", quota.hasPlan()));
        }
        if (exception.code().startsWith("capability_") || exception instanceof CapabilityRuleSettings.Conflict) {
            body.put("type", "https://javadaba.com/problems/officium/" + exception.code().replace('_', '-'));
            body.put("title", "Capability rule request refused");
            body.put("status", exception.httpStatus());
            body.put("detail", body.get("message"));
            return Response.status(exception.httpStatus()).type("application/problem+json").entity(body).build();
        }
        return Response.status(exception.httpStatus()).entity(body).build();
    }
}
