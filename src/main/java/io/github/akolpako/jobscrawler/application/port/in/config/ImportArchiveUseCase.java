package io.github.akolpako.jobscrawler.application.port.in.config;

import java.nio.file.Path;

/**
 * Brings an archive into the database: a {@code full} one in place of the whole database, a {@code config} one in
 * place of the configuration. The user sees a preview first and sends the archive again to import it.
 */
public interface ImportArchiveUseCase {

    /**
     * Reads and checks the whole archive as an import would, without writing anything.
     *
     * @param archive directory of the unpacked archive
     * @throws io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException when the archive
     *         cannot be imported
     */
    ImportPreview preview(Path archive);

    /**
     * A {@code full} archive replaces every collection of data, a collection the archive leaves out ends up empty;
     * then the database goes through the schema steps from the archive's schema on, as at start. A {@code config}
     * archive replaces the settings and the sources it holds, saves its criteria as a new version with reevaluation
     * and adds the companies the database knows by none of their names; vacancies stay as they are.
     *
     * @param archive directory of the unpacked archive
     * @throws io.github.akolpako.jobscrawler.application.port.out.config.InvalidArchiveException when the archive
     *         cannot be imported; nothing is replaced then
     * @throws io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException when a
     *         {@code full} archive meets a collection in progress
     */
    ArchiveImport importArchive(Path archive);
}
