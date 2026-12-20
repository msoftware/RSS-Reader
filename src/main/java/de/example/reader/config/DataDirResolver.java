package de.example.reader.config;

import java.nio.file.Path;
import java.util.Map;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Löst {@code reader.data-dir} vor dem Start in einen absoluten Pfad auf. H2 lehnt implizit relative
 * Pfade wie {@code data} ab (nur {@code ./data} wäre erlaubt), und Datenbank und Suchindex sollen
 * unabhängig von der Schreibweise im selben Ordner landen. Registriert in
 * {@code META-INF/spring.factories}.
 */
public class DataDirResolver implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

    static final String PROPERTY = "reader.data-dir";

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        ConfigurableEnvironment environment = event.getEnvironment();
        String dir = environment.getProperty(PROPERTY);
        if (dir == null || dir.isBlank()) {
            return;
        }
        environment.getPropertySources()
                .addFirst(new MapPropertySource("readerDataDir", Map.of(PROPERTY, absolute(dir))));
    }

    static String absolute(String dir) {
        return Path.of(dir).toAbsolutePath().normalize().toString().replace('\\', '/');
    }

    @Override
    public int getOrder() {
        // Nach dem Laden von application.yml und Profilen
        return Ordered.LOWEST_PRECEDENCE;
    }
}
