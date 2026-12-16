package no.nav.tiltakspenger.saksbehandling.common

import io.ktor.server.application.Application
import io.ktor.server.routing.Route
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import no.nav.tiltakspenger.libs.common.TikkendeKlokke
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.dato.mai
import no.nav.tiltakspenger.libs.ktor.common.oppstart.Readiness
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.persistering.test.common.TestSessionFactory
import no.nav.tiltakspenger.libs.texas.client.TexasClient
import no.nav.tiltakspenger.saksbehandling.auth.infra.TexasClientFake
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.infra.TilgangsmaskinFakeTestClient
import no.nav.tiltakspenger.saksbehandling.dev.sak.infra.route.maskinoppslag.UtviklingstilgangService
import no.nav.tiltakspenger.saksbehandling.fixedClockAt
import no.nav.tiltakspenger.saksbehandling.infra.repo.TestDatabaseManager
import no.nav.tiltakspenger.saksbehandling.infra.route.Tilleggsruter
import no.nav.tiltakspenger.saksbehandling.infra.setup.ApplicationContext
import no.nav.tiltakspenger.saksbehandling.infra.setup.Configuration
import no.nav.tiltakspenger.saksbehandling.infra.setup.ktorSetup
import no.nav.tiltakspenger.saksbehandling.sak.IdGenerators
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import java.time.Clock

// Lat, slik at rene in-memory-tester aldri betaler containerstart og Flyway-migreringer.
// Dette er den eneste databasecontaineren i testsuiten; parallelle og isolerte tester bruker hver sine databaser i den.
private val dbManager: TestDatabaseManager by lazy { TestDatabaseManager() }

/**
 * Gir en migrert database uten å dra opp applikasjonen.
 * Kun for rene db-typer uten prodsti — unntak (b) i testtaksonomien, se [no.nav.tiltakspenger.saksbehandling.infra.repo.PeriodeDbTest].
 * All annen testtilstand bygges gjennom [withTestApplicationContextAndPostgres].
 */
fun withMigratedDb(
    runIsolated: Boolean = false,
    clock: TikkendeKlokke = TikkendeKlokke(),
    test: (SessionFactory, IdGenerators, Clock) -> Unit,
) {
    dbManager.withMigratedDb(runIsolated = runIsolated, clock = clock, test = test)
}

fun withTestApplicationContextAndPostgres(
    additionalConfig: Application.() -> Unit = {},
    clock: TikkendeKlokke = TikkendeKlokke(fixedClockAt(1.mai(2025))),
    texasClient: TexasClient = TexasClientFake(clock),
    tilgangsmaskinFakeClient: TilgangsmaskinFakeTestClient = TilgangsmaskinFakeTestClient(),
    runIsolated: Boolean = false,
    readiness: Readiness = Readiness(),
    oppdragsversjonForNyeSaker: Oppdragsversjon = Oppdragsversjon.V2,
    tillaterIdent: (Fnr) -> Boolean = Configuration::tillaterIdent,
    erProd: Boolean = false,
    testBlock: suspend ApplicationTestBuilder.(TestApplicationContextMedPostgres) -> Unit,
) {
    dbManager.withMigratedDb(
        runIsolated = runIsolated,
        clock = clock,
    ) { sessionFactory: SessionFactory, idGenerators: IdGenerators, _: Clock ->
        with(
            TestApplicationContextMedPostgres(
                clock = clock,
                texasClient = texasClient,
                sessionFactory = sessionFactory as PostgresSessionFactory,
                tilgangsmaskinFakeClient = tilgangsmaskinFakeClient,
                idGenerators = idGenerators,
                oppdragsversjonForNyeSaker = oppdragsversjonForNyeSaker,
                tillaterIdent = tillaterIdent,
                erProd = erProd,
            ),
        ) {
            val tac = this
            testApplication {
                application {
                    ktorSetup(applicationContext = tac, readiness = readiness)
                    additionalConfig()
                }
                testBlock(this@with)
            }
        }
    }
}

/**
 * @param clock Merk at vi ikke kan behandle et meldekort før vi har passert meldekortets første dag.
 * Derfor er det viktig at [clock] er satt til en dato etter den første meldekortdagen i testene som bruker denne.
 */
fun withTestApplicationContext(
    additionalConfig: Application.() -> Unit = {},
    clock: TikkendeKlokke = TikkendeKlokke(fixedClockAt(1.mai(2025))),
    texasClient: TexasClient = TexasClientFake(clock),
    sessionFactory: TestSessionFactory = TestSessionFactory(),
    tilgangsmaskinFakeClient: TilgangsmaskinFakeTestClient = TilgangsmaskinFakeTestClient(),
    readiness: Readiness = Readiness(),
    utviklingstilgang: Boolean = false,
    tilleggsruter: Route.(applicationContext: ApplicationContext) -> Unit = {},
    testBlock: suspend ApplicationTestBuilder.(TestApplicationContextMedInMemoryDb) -> Unit,
) {
    with(
        TestApplicationContextMedInMemoryDb(
            clock = clock,
            texasClient = texasClient,
            sessionFactory = sessionFactory,
            tilgangsmaskinFakeClient = tilgangsmaskinFakeClient,
        ),
    ) {
        val tac = this
        testApplication {
            application {
                ktorSetup(
                    applicationContext = tac,
                    readiness = readiness,
                    rutetilgangService = if (utviklingstilgang) {
                        UtviklingstilgangService(
                            saksbehandlertilgang = tac.saksbehandlertilgangService,
                            auditService = tac.personContext.auditService,
                            clock = tac.clock,
                            entraProxyClient = tac.personContext.entraProxyClient,
                            sakService = tac.sakContext.sakService,
                        )
                    } else {
                        tac.saksbehandlertilgangService
                    },
                    tilleggsruter = object : Tilleggsruter {
                        override fun registrer(route: Route) = route.tilleggsruter(tac)
                    },
                )
                additionalConfig()
            }
            testBlock(this@with)
        }
    }
}
