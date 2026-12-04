package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.parameters.Parameter;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.ParameterCustomizer;
import org.springframework.core.MethodParameter;

/**
 * {@link KeysOf} on a request parameter. The customizer of one parameter cannot reach the named schemas of the
 * document, so it marks the parameter, and {@link #describe} turns the mark into keys once the document is built.
 */
final class ParameterKeys implements ParameterCustomizer {

    private static final String MARK = "x-keys-of";

    @Override
    public Parameter customize(Parameter parameter, MethodParameter methodParameter) {
        KeysOf keys = keysOf(methodParameter);
        if (parameter != null && keys != null) {
            parameter.addExtension(MARK, keys);
        }
        return parameter;
    }

    /**
     * The annotation of a request parameter, or of the record component behind a query parameter of a flattened
     * parameter object: springdoc hands those over as the component's accessor, which does not carry it.
     */
    private static @Nullable KeysOf keysOf(MethodParameter methodParameter) {
        KeysOf keys = methodParameter.getParameterAnnotation(KeysOf.class);
        Method method = methodParameter.getMethod();
        if (keys != null || method == null || methodParameter.getParameterIndex() != -1) {
            return keys;
        }
        Class<?> owner = method.getDeclaringClass();
        if (!owner.isRecord()) {
            return null;
        }
        return Arrays.stream(owner.getRecordComponents())
                .filter(component -> component.getAccessor().equals(method))
                .findFirst()
                .map(component -> component.getAnnotation(KeysOf.class))
                .orElse(null);
    }

    static void describe(OpenAPI openApi) {
        Models models = new ComponentModels(openApi.getComponents());
        Operations.all(openApi).forEach((where, operation) -> describe(where, operation, models));
    }

    private static void describe(String where, Operation operation, Models models) {
        if (operation.getParameters() == null) {
            return;
        }
        operation.getParameters().forEach(parameter -> {
            Map<String, Object> extensions = parameter.getExtensions();
            if (extensions == null || !extensions.containsKey(MARK)) {
                return;
            }
            KeysOf keys = (KeysOf) Objects.requireNonNull(extensions.remove(MARK));
            if (extensions.isEmpty()) {
                parameter.setExtensions(null);
            }
            parameter.setSchema(Keys.describe(parameter.getSchema(), keys, where + " " + parameter.getName(), models));
        });
    }
}
