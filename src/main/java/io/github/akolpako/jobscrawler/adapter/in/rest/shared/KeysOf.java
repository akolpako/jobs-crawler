package io.github.akolpako.jobscrawler.adapter.in.rest.shared;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The keys a string carries on the wire, for the OpenAPI document of the API: either all constants of {@link #value()}
 * as {@link ApiKeys#of} writes them, or the explicit {@link #values()} when the wire carries only some of them or keys
 * of no enum. On a {@code List<String>} it describes the elements; on a {@code Map<String, V>} its keys, and the server
 * then writes every key.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface KeysOf {

    /** The enum whose every constant is a key; {@code KeysOf.class} when {@link #values()} lists the keys. */
    Class<?> value() default KeysOf.class;

    /** The keys themselves, when they are not all constants of one enum. */
    String[] values() default {};
}
