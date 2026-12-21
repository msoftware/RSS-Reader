package de.example.reader.search;

import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiSettingsService;
import de.example.reader.domain.ArticleEmbedding;
import org.hibernate.search.engine.backend.types.VectorSimilarity;
import org.hibernate.search.mapper.orm.mapping.HibernateOrmMappingConfigurationContext;
import org.hibernate.search.mapper.orm.mapping.HibernateOrmSearchMappingConfigurer;
import org.hibernate.search.mapper.pojo.bridge.ValueBridge;
import org.hibernate.search.mapper.pojo.bridge.runtime.ValueBridgeToIndexedValueContext;
import org.hibernate.search.mapper.pojo.mapping.definition.programmatic.TypeMappingStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.hibernate.search.mapper.orm.cfg.HibernateOrmMapperSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Bildet {@link ArticleEmbedding} in den Vektorindex ab (FA-K.2). Hibernate Search legt die Dimension
 * eines Vektorfelds beim Start fest, deshalb liest diese Klasse sie vor dem Aufbau des Mappings aus den
 * Einstellungen. Der Index heißt nach der Dimension, so dass ein Wechsel nach dem Neustart in einem
 * frischen Index landet. Vektoren anderer Länge werden bis dahin nicht indiziert.
 */
@Component
public class VectorMappingConfigurer implements HibernateOrmSearchMappingConfigurer {

    public static final String VECTOR_FIELD = "vector";
    private static final Logger log = LoggerFactory.getLogger(VectorMappingConfigurer.class);

    private final DataSource dataSource;
    private volatile int dimension;

    public VectorMappingConfigurer(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Hängt sich in die Hibernate-Konfiguration; so gibt es ihn genau einmal und mit Datenbankzugriff. */
    @Bean
    static HibernatePropertiesCustomizer vectorMappingCustomizer(VectorMappingConfigurer configurer) {
        return properties -> properties.put(HibernateOrmMapperSettings.MAPPING_CONFIGURER, configurer);
    }

    /** Dimension des Vektorfelds seit dem Start. */
    public int dimension() {
        if (dimension == 0) {
            dimension = readDimension(dataSource);
        }
        return dimension;
    }

    @Override
    public void configure(HibernateOrmMappingConfigurationContext context) {
        // Läuft beim Aufbau der EntityManagerFactory, also nach den Flyway-Migrationen
        dimension = readDimension(dataSource);
        TypeMappingStep type = context.programmaticMapping().type(ArticleEmbedding.class);
        type.indexed().index("article_vector_" + dimension);
        type.property("feedId").genericField();
        type.property("publishedAt").genericField();
        type.property("vector").vectorField(dimension, VECTOR_FIELD)
                .vectorSimilarity(VectorSimilarity.DOT_PRODUCT)
                .valueBridge(new DimensionBridge(dimension));
    }

    private static int readDimension(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("select setting_value from setting where setting_key = ?")) {
            statement.setString(1, AiSettingsService.EMB_DIMENSIONS);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    int value = Integer.parseInt(rs.getString(1));
                    if (value > 0 && value <= AiSettingsService.MAX_DIMENSIONS) {
                        return value;
                    }
                }
            }
        } catch (SQLException | NumberFormatException e) {
            log.warn("Embedding-Dimension nicht lesbar, verwende {}: {}", AiSettings.DEFAULT_DIMENSIONS, e.getMessage());
        }
        return AiSettings.DEFAULT_DIMENSIONS;
    }

    /** Lässt Vektoren mit anderer Länge aus, statt die Indizierung scheitern zu lassen. */
    static final class DimensionBridge implements ValueBridge<float[], float[]> {

        private final int dimension;

        DimensionBridge(int dimension) {
            this.dimension = dimension;
        }

        @Override
        public float[] toIndexedValue(float[] value, ValueBridgeToIndexedValueContext context) {
            return value != null && value.length == dimension ? value : null;
        }

        @Override
        public boolean isCompatibleWith(ValueBridge<?, ?> other) {
            return other instanceof DimensionBridge o && o.dimension == dimension;
        }
    }
}
