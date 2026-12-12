package com.javadaba.contexts.officium.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.javadaba.contexts.officium.domain.CapabilityInvalid.Error;
import com.javadaba.contexts.officium.domain.ports.RoleCatalog;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Bundled schemas have local references only: validation performs no network or filesystem lookup. */
@ApplicationScoped
public class CapabilityManifestValidator {
    private final JsonSchema schema;
    private final ObjectMapper json = new ObjectMapper();

    public CapabilityManifestValidator() {
        try {
            ObjectNode capability = (ObjectNode) resource("capability.schema.json");
            String local = capability.toString().replace("common.schema.json#/$defs/", "#/$defs/");
            capability = (ObjectNode) json.readTree(local);
            capability.set("$defs", resource("common.schema.json").get("$defs"));
            capability.remove("$id");
            schema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012).getSchema(capability,
                    com.networknt.schema.SchemaValidatorsConfig.builder()
                            .pathType(com.networknt.schema.PathType.JSON_POINTER)
                            .locale(java.util.Locale.US).build());
        } catch (IOException failure) {
            throw new IllegalStateException("Could not load bundled capability schemas", failure);
        }
    }

    private JsonNode resource(String name) throws IOException {
        try (var input = getClass().getResourceAsStream("/capabilities/" + name)) {
            if (input == null) {
                throw new IOException("Missing capability schema " + name);
            }
            return json.readTree(input);
        }
    }

    public List<Error> errors(JsonNode manifest, RoleCatalog catalog) {
        JsonNode value = manifest == null ? json.nullNode() : manifest;
        List<Error> errors = new ArrayList<>();
        schema.validate(value).forEach(error -> {
            String path = error.getInstanceLocation().toString();
            // networknt locates required and extra properties on their parent object.
            if ("required".equals(error.getType()) || "additionalProperties".equals(error.getType())) {
                path += "/" + error.getArguments()[0].toString().replace("~", "~0").replace("/", "~1");
            }
            errors.add(new Error(path, error.getMessage()));
        });
        JsonNode roles = value.path("roles");
        if (roles.isArray()) {
            for (int i = 0; i < roles.size(); i++) {
                if (roles.get(i).isTextual() && catalog.find(roles.get(i).textValue()).isEmpty()) {
                    errors.add(new Error("/roles/" + i, "Unknown role ID"));
                }
            }
        }
        JsonNode os = value.path("os");
        JsonNode unavailable = value.path("unavailableOn");
        if (os.isArray() && unavailable.isArray()) {
            for (int i = 0; i < os.size(); i++) {
                for (JsonNode excluded : unavailable) {
                    if (os.get(i).equals(excluded)) {
                        errors.add(new Error("/os/" + i, "Operating system is also listed in unavailableOn"));
                    }
                }
            }
        }
        return errors.stream().distinct().sorted(Comparator.comparing(Error::path).thenComparing(Error::message))
                .toList();
    }
}
