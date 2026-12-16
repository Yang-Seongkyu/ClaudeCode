package db;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Every migration in db/migration (H2) needs a twin in db/mysql (MySQL / TiDB, the mysql profile) with the
 * same file name, so the two databases always reach the same schema version.
 */
class MigrationTwinsTest {

    @Test
    void everyMigrationHasAMysqlTwin() throws IOException {
        assertThat(namesIn("db/mysql")).isEqualTo(namesIn("db/migration"));
    }

    /** File names of the SQL and Java (compiled class) migrations in a classpath folder. */
    private static Set<String> namesIn(String folder) throws IOException {
        Resource[] found = new PathMatchingResourcePatternResolver().getResources("classpath*:" + folder + "/V*__*");
        return Arrays.stream(found)
                .map(Resource::getFilename)
                .map(name -> name.replaceFirst("\\.(sql|class)$", ""))
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
