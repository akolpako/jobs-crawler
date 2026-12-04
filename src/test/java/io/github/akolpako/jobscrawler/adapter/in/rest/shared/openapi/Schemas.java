package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.media.Schema;
import java.lang.reflect.AnnotatedType;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Small steps on swagger-core schemas shared by the converters and customizers of the document. */
final class Schemas {

    static final String REF_PREFIX = "#/components/schemas/";

    private Schemas() {}

    static String name(String ref) {
        return ref.substring(ref.lastIndexOf('/') + 1);
    }

    static String ref(String name) {
        return REF_PREFIX + name;
    }

    static boolean isNullable(AnnotatedType type) {
        return type.isAnnotationPresent(Nullable.class);
    }

    /**
     * The same schema that also takes {@code null}: a reference becomes {@code oneOf [ref, null]}; a schema of no type
     * takes any value, {@code null} included, and stays as it is.
     */
    static Schema<?> nullable(Schema<?> schema) {
        if (schema.get$ref() != null) {
            return new Schema<>().oneOf(List.of(new Schema<>().$ref(schema.get$ref()), nullType()));
        }
        Set<String> types = new LinkedHashSet<>();
        if (schema.getTypes() != null) {
            types.addAll(schema.getTypes());
        } else if (schema.getType() != null) {
            types.add(schema.getType());
        }
        if (types.isEmpty()) {
            return schema;
        }
        types.add("null");
        schema.setTypes(types);
        return schema;
    }

    static Schema<?> nullType() {
        Schema<?> schema = new Schema<>();
        schema.addType("null");
        return schema;
    }

    static Schema<?> string() {
        Schema<?> schema = new Schema<>();
        schema.addType("string");
        return schema;
    }
}
