package io.github.akolpako.jobscrawler.adapter.out.mongo;

import org.bson.types.Binary;

/**
 * The encrypted key inside a {@link ModelKeyDocument}.
 *
 * @param v     the number of the format: what was encrypted how
 * @param nonce random and new at every write
 * @param text  the ciphertext with its authentication tag
 */
public record SealedKeyDocument(int v, Binary nonce, Binary text) {}
