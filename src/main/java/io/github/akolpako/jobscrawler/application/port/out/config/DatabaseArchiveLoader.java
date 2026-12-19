package io.github.akolpako.jobscrawler.application.port.out.config;

import io.github.akolpako.jobscrawler.application.port.in.config.ArchiveScope;
import java.nio.file.Path;
import java.util.SequencedMap;

/**
 * Brings the documents of a {@code full} archive into the database as they are stored, past the mapping, through
 * collections of its own: the stored ones are replaced only once the whole archive is in and matches its manifest.
 */
public interface DatabaseArchiveLoader {

    /**
     * @param archive directory of the unpacked archive
     * @throws InvalidArchiveException when the manifest is missing, malformed, of an unknown scope or of a schema
     *                                 newer than the server's
     */
    ArchiveManifest manifest(Path archive);

    /**
     * Reads every file of a {@code full} archive as {@link #stage} does, without writing anything.
     *
     * @throws InvalidArchiveException when a file is of an unknown collection, a line is not a document with an
     *                                 {@code _id}, or a file does not hold the number of documents its manifest counts
     */
    void check(Path archive, ArchiveManifest manifest);

    /**
     * The switches of a {@code full} archive, read from its documents as they are stored: a document of an older
     * schema is not mapped, so none that an import takes is refused here.
     *
     * @throws InvalidArchiveException as {@link #check} does, for the files of the sources and the settings
     */
    ArchivedSwitches switches(Path archive, ArchiveManifest manifest);

    /** Documents in the database now, by collection of the scope, in the order of the archive. */
    SequencedMap<String, Long> storedCounts(ArchiveScope scope);

    /**
     * Writes a {@code full} archive into collections of its own, after dropping what an import cut short left. An
     * archive of this server's schema gets the indexes of the store there, so that a document breaking a unique index
     * refuses the archive before anything is replaced.
     *
     * @throws InvalidArchiveException as {@link #check} does, and when two documents share an {@code _id} or the key
     *                                 of a unique index
     */
    void stage(Path archive, ArchiveManifest manifest);

    /**
     * Puts each staged collection in place of the stored one, with its indexes; a collection the archive leaves out
     * ends up empty. One collection after the other: the replacement is not one moment.
     */
    void replace();

    /** Creates the indexes of the store the collections lack, as the start does after the schema steps. */
    void createIndexes();

    /** Drops what is staged; nothing when nothing is. */
    void discard();
}
