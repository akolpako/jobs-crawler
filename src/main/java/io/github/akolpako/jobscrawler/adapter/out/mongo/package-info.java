/**
 * MongoDB repositories. One package past 30 files on purpose: the documents, repositories and indexes share
 * package-private helpers ({@code Versioned}, {@code Keys}, the document classes the indexes and legacy steps name),
 * which a split by resource would have to make public.
 */
@NullMarked
package io.github.akolpako.jobscrawler.adapter.out.mongo;

import org.jspecify.annotations.NullMarked;
