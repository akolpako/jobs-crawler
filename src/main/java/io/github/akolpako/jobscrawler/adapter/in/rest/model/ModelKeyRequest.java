package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import org.jspecify.annotations.Nullable;

/** @param key from 20 to 300 printable ASCII characters without spaces */
record ModelKeyRequest(@Nullable String key) {

    ApiKey toDomain() {
        return new ApiKey(Requests.required(key, "key"));
    }

    /** The record's own text would hold the key. */
    @Override
    public String toString() {
        return "ModelKeyRequest[key=…]";
    }
}
