package no.nav.tiltakspenger.saksbehandling.infra.repo

import com.zaxxer.hikari.HikariDataSource
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.SessionCounter
import no.nav.tiltakspenger.saksbehandling.sak.IdGenerators
import org.flywaydb.core.Flyway
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager
import java.time.Clock
import java.util.concurrent.ArrayBlockingQueue

/**
 * Eier testsuitens eneste databasecontainer.
 *
 * Containeren har én database som parallelle tester deler, og [ANTALL_ISOLERTE_DATABASER] databaser for tester med `runIsolated`.
 * Alle databasene kopieres fra en mal som migreres én gang, slik at Flyway bare kjører én gang per testkjøring.
 *
 * En isolert test låner en ledig isolert database, tømmer den og har den for seg selv til testen er ferdig.
 * Flere isolerte tester kan derfor kjøre samtidig, så lenge de bruker hver sin database.
 * [no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest] sørger for at JUnit aldri kjører flere isolerte tester samtidig enn det finnes databaser.
 * Køen av ledige databaser gir samme garanti i koden, også når testene kjøres uten JUnit-parallellitet.
 */
class TestDatabaseManager {
    private val log = KotlinLogging.logger {}

    private val postgres = PostgreSQLContainer("postgres:17-alpine").apply {
        // Migreringene lager en publication og en logisk replication slot, som krever wal_level=logical.
        withCommand("postgres", "-c", "wal_level=logical", "-c", "max_connections=200")
        start()
    }

    private val tabeller: List<String>

    init {
        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { admin ->
            admin.createStatement().use { it.execute("CREATE DATABASE $MAL") }
            Flyway
                .configure()
                .loggers("slf4j")
                .encoding("UTF-8")
                .locations("db/migration")
                .dataSource(jdbcUrl(MAL), postgres.username, postgres.password)
                .load()
                .migrate()
            // Malen kan bare kopieres når ingen er koblet til den, så Flyway er ferdig og har lukket koblingene sine her.
            admin.createStatement().use { statement ->
                statement.execute("CREATE DATABASE $PARALLELL TEMPLATE $MAL")
                repeat(ANTALL_ISOLERTE_DATABASER) { statement.execute("CREATE DATABASE ${isolertDatabasenavn(it)} TEMPLATE $MAL") }
            }
        }
        tabeller = DriverManager.getConnection(jdbcUrl(MAL), postgres.username, postgres.password).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(
                    "SELECT tablename FROM pg_tables WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'",
                ).use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
            }
        }
    }

    val sessionFactory: SessionFactory = sessionFactory(PARALLELL)

    private val ledigeIsolerteDatabaser = ArrayBlockingQueue<Isolertdatabase>(ANTALL_ISOLERTE_DATABASER).apply {
        repeat(ANTALL_ISOLERTE_DATABASER) { add(Isolertdatabase(dataSource(isolertDatabasenavn(it)))) }
    }

    private val idGenerators: IdGenerators = IdGenerators()

    /**
     * @param runIsolated Gir testen en tømt database for seg selv.
     * Brukes når man gjør operasjoner på tvers av saker.
     * Testen skal da markeres med [no.nav.tiltakspenger.saksbehandling.common.IsolatedDatabaseTest].
     */
    fun withMigratedDb(
        runIsolated: Boolean = false,
        clock: TikkendeKlokke = TikkendeKlokke(),
        test: (SessionFactory, IdGenerators, Clock) -> Unit,
    ) {
        if (!runIsolated) {
            test(sessionFactory, idGenerators, clock)
            return
        }
        val database = ledigeIsolerteDatabaser.take()
        try {
            tøm(database.dataSource)
            test(database.sessionFactory, idGenerators, clock)
        } finally {
            ledigeIsolerteDatabaser.put(database)
        }
    }

    /**
     * Sletter alle rader i databasen, unntatt Flyways historikk.
     *
     * Bruker `DELETE` i stedet for `TRUNCATE`, fordi `TRUNCATE` tar en eksklusiv lås som må vente på autovacuum og kunne bruke over ett sekund.
     * Bare tabeller som faktisk har rader slettes, og fremmednøklene slås av for transaksjonen slik at rekkefølgen ikke spiller noen rolle.
     */
    private fun tøm(dataSource: HikariDataSource) {
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            connection.createStatement().use { statement ->
                val tabellerMedRader = statement.executeQuery(
                    tabeller.joinToString(" UNION ALL ") { "SELECT '$it' WHERE EXISTS (SELECT 1 FROM \"$it\")" },
                ).use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
                if (tabellerMedRader.isNotEmpty()) {
                    statement.execute(
                        "SET LOCAL session_replication_role = replica; " + tabellerMedRader.joinToString("; ") { "DELETE FROM \"$it\"" },
                    )
                }
            }
            connection.commit()
        }
    }

    private fun sessionFactory(database: String): SessionFactory = PostgresSessionFactory(dataSource(database), SessionCounter(log))

    private fun dataSource(database: String): HikariDataSource = HikariDataSource().apply {
        jdbcUrl = jdbcUrl(database)
        username = postgres.username
        password = postgres.password
        maximumPoolSize = 15
        minimumIdle = 1
        idleTimeout = 10001
        connectionTimeout = 3000
        maxLifetime = 30001
        initializationFailTimeout = 5000
    }

    private fun jdbcUrl(database: String): String =
        "jdbc:postgresql://${postgres.host}:${postgres.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT)}/$database"

    private inner class Isolertdatabase(val dataSource: HikariDataSource) {
        val sessionFactory: SessionFactory = PostgresSessionFactory(dataSource, SessionCounter(log))
    }

    companion object {
        /**
         * Hvor mange isolerte tester som kan kjøre samtidig.
         * Isolerte tester bruker lite CPU hver for seg, så de kjørte tidligere én og én i en lang hale etter de parallelle testene.
         */
        const val ANTALL_ISOLERTE_DATABASER = 4

        private const val MAL = "mal"
        private const val PARALLELL = "parallell"

        private fun isolertDatabasenavn(nummer: Int) = "isolert_$nummer"
    }
}
