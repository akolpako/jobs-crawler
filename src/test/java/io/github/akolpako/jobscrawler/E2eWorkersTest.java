package io.github.akolpako.jobscrawler;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class E2eWorkersTest {

    @TempDir
    private Path builtUi;

    @Test
    void main_withoutMongoServer_refuses() {
        assertThatThrownBy(() -> E2eWorkers.main(new String[] {"2", builtUi.toString()}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Arguments: <workers> <folder of the built UI> <MongoDB server>");
    }

    @Test
    void main_mongoServerWithDatabase_refuses() throws IOException {
        Files.writeString(builtUi.resolve("index.html"), "<html></html>");

        assertThatThrownBy(
                        () -> E2eWorkers.main(new String[] {"2", builtUi.toString(), "mongodb://127.0.0.1:27017/jobs"}))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The MongoDB server without a database, not mongodb://127.0.0.1:27017/jobs");
    }
}
