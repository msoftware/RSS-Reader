package de.example.reader.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.bootstrap.DefaultBootstrapContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.mock.env.MockEnvironment;

class DataDirResolverTest {

    private String resolve(String value) {
        MockEnvironment environment = new MockEnvironment();
        if (value != null) {
            environment.setProperty("reader.data-dir", value);
        }
        new DataDirResolver().onApplicationEvent(new ApplicationEnvironmentPreparedEvent(
                new DefaultBootstrapContext(), new SpringApplication(), new String[0], environment));
        return environment.getProperty("reader.data-dir");
    }

    @Test
    void makesRelativePathsAbsolute() {
        String expected = Path.of("data").toAbsolutePath().normalize().toString().replace('\\', '/');
        assertThat(resolve("data")).isEqualTo(expected);
        assertThat(resolve("./data")).isEqualTo(expected);
        assertThat(resolve("./x/../data")).isEqualTo(expected);
    }

    @Test
    void keepsAbsolutePathsAndIgnoresMissingValue() {
        String absolute = Path.of("abc").toAbsolutePath().toString().replace('\\', '/');
        assertThat(resolve(absolute)).isEqualTo(absolute);
        assertThat(resolve(null)).isNull();
    }
}
