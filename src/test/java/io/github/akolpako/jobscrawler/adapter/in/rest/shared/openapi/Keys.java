package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.swagger.v3.oas.models.media.Schema;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies {@link KeysOf} to the schema of a string, of a list of strings or of a map keyed by strings. The keys of an
 * enum become a named schema of the enum's name, which every use refers to; explicit keys stay inline.
 */
final class Keys {

    private Keys() {}

    static Schema<?> describe(Schema<?> schema, KeysOf keys, String where, Models models) {
        if (isType(schema, "array")) {
            schema.setItems(keySchema(keys, where, models));
            return schema;
        }
        if (isType(schema, "object")) {
            return mapWithKeys(schema, keys, where);
        }
        if (isType(schema, "string")) {
            Schema<?> key = keySchema(keys, where, models);
            Object fallback = schema.getDefault();
            if (fallback != null) {
                key.setDefault(fallback);
            }
            return key;
        }
        throw new IllegalStateException("@KeysOf on " + where + " which is neither a string, a list nor a map");
    }

    private static Schema<?> keySchema(KeysOf keys, String where, Models models) {
        if (keys.value() == KeysOf.class) {
            if (keys.values().length == 0) {
                throw new IllegalStateException("@KeysOf on " + where + " names no keys");
            }
            return inline(List.of(keys.values()));
        }
        if (!keys.value().isEnum() || keys.values().length > 0) {
            throw new IllegalStateException("@KeysOf on " + where + " needs an enum or explicit keys, not both");
        }
        String name = enumName(keys.value());
        Schema<?> named = inline(enumKeys(keys.value()));
        models.find(name)
                .ifPresentOrElse(
                        existing -> {
                            if (!named.equals(existing)) {
                                throw new IllegalStateException(
                                        "The keys of " + keys.value().getName() + " clash with the schema " + name
                                                + " in the document");
                            }
                        },
                        () -> models.define(name, named));
        return new Schema<>().$ref(Schemas.ref(name));
    }

    private static Schema<?> mapWithKeys(Schema<?> map, KeysOf keys, String where) {
        Object values = map.getAdditionalProperties();
        if (!(values instanceof Schema<?> valueSchema)) {
            throw new IllegalStateException("@KeysOf on " + where + " which is not a map of values");
        }
        List<String> all = keys.value() == KeysOf.class ? List.of(keys.values()) : enumKeys(keys.value());
        Map<String, Schema> properties = new LinkedHashMap<>();
        all.forEach(key -> properties.put(key, valueSchema));
        Schema<?> object = new Schema<>();
        object.addType("object");
        object.setProperties(properties);
        object.setRequired(all);
        return object;
    }

    private static Schema<?> inline(List<String> values) {
        Schema<String> schema = new Schema<>();
        schema.addType("string");
        schema.setEnum(values);
        return schema;
    }

    private static List<String> enumKeys(Class<?> type) {
        return Arrays.stream(type.getEnumConstants())
                .map(constant -> ApiKeys.of((Enum<?>) constant))
                .toList();
    }

    private static String enumName(Class<?> type) {
        Class<?> outer = type.getEnclosingClass();
        return outer == null ? type.getSimpleName() : outer.getSimpleName() + type.getSimpleName();
    }

    private static boolean isType(Schema<?> schema, String type) {
        return type.equals(schema.getType())
                || (schema.getTypes() != null && schema.getTypes().contains(type));
    }
}
