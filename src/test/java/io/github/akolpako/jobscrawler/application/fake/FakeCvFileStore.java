package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFileStore;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class FakeCvFileStore implements CvFileStore {

    private final Map<String, StoredFile> files = new HashMap<>();

    @Override
    public void insert(String cvId, byte[] bytes, Instant at) {
        if (files.containsKey(cvId)) {
            throw new IllegalStateException("File " + cvId + " is stored already");
        }
        files.put(cvId, new StoredFile(bytes.clone(), at));
    }

    @Override
    public Optional<byte[]> find(String cvId) {
        return Optional.ofNullable(files.get(cvId)).map(file -> file.bytes().clone());
    }

    @Override
    public void delete(String cvId) {
        files.remove(cvId);
    }

    @Override
    public long deleteOrphans(String keep, Instant before) {
        Set<String> orphans = files.entrySet().stream()
                .filter(entry -> !Objects.equals(entry.getKey(), keep))
                .filter(entry -> entry.getValue().at().isBefore(before))
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        orphans.forEach(files::remove);
        return orphans.size();
    }

    /** The ids of every stored file. */
    public Set<String> ids() {
        return Set.copyOf(files.keySet());
    }

    private record StoredFile(byte[] bytes, Instant at) {}
}
