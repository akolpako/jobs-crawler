package io.github.akolpako.jobscrawler.adapter.in.rest.shared.openapi;

import io.swagger.v3.oas.models.media.Schema;
import java.util.Optional;

/** The named schemas of a document, while it is being built or once it is. */
interface Models {

    Optional<Schema<?>> find(String name);

    void define(String name, Schema<?> schema);
}
