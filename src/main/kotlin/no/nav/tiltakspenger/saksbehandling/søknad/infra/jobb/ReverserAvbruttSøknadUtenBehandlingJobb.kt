package no.nav.tiltakspenger.saksbehandling.søknad.infra.jobb

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.jobber.TaskResultat
import no.nav.tiltakspenger.libs.ktor.common.oppstart.Task
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.saksbehandling.søknad.domene.IkkeInnvilgbarSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.InnvilgbarSøknad
import no.nav.tiltakspenger.saksbehandling.søknad.domene.Søknadshendelser
import no.nav.tiltakspenger.saksbehandling.søknad.infra.repo.AvbruttSøknadUtenBehandlingPostgresRepo

/**
 * Engangsjobb som reverserer avbrudd av søknader som ble avbrutt uten en søknadsbehandling.
 * En søknad avbrytes alltid gjennom en søknadsbehandling, men tidlig i prod ble en søknad avbrutt uten.
 *
 * Jobben lagrer en kopi av søknaden uten avbruddet.
 * Da plukker [no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb.DelautomatiskSøknadsbehandlingJobb] den opp og oppretter en søknadsbehandling.
 * En saksbehandler avbryter så behandlingen, og søknaden blir avbrutt gjennom behandlingen slik modellen krever.
 *
 * Bare innvilgbare søknader reverseres, fordi det er dem den automatiske søknadsbehandlingen plukker opp.
 * TODO: Slett jobben og [AvbruttSøknadUtenBehandlingPostgresRepo] når søknadene er avbrutt på nytt gjennom en behandling.
 */
class ReverserAvbruttSøknadUtenBehandlingJobb(
    private val sessionFactory: PostgresSessionFactory,
) {
    private val log = KotlinLogging.logger { }

    fun reverser() {
        val søknader = sessionFactory.withSession {
            AvbruttSøknadUtenBehandlingPostgresRepo.hentAvbrutteSøknaderUtenBehandling(it)
        }
        søknader.forEach { søknad ->
            try {
                when (søknad) {
                    is InnvilgbarSøknad -> {
                        val utenAvbrudd = søknad.copy(avbrutt = Søknadshendelser.empty())
                        sessionFactory.withTransaction { tx ->
                            AvbruttSøknadUtenBehandlingPostgresRepo.lagreSøknadUtenAvbrudd(utenAvbrudd, tx)
                        }
                        log.info { "Reverserte avbrudd av søknad ${søknad.id} på sak ${søknad.sakId}, som ble avbrutt uten behandling" }
                    }

                    is IkkeInnvilgbarSøknad -> log.warn {
                        "Søknad ${søknad.id} på sak ${søknad.sakId} er avbrutt uten behandling, men er ikke innvilgbar og reverseres ikke"
                    }
                }
            } catch (e: Exception) {
                log.error(e) { "Kunne ikke reversere avbrudd av søknad ${søknad.id} på sak ${søknad.sakId}" }
            }
        }
    }
}

fun (() -> ReverserAvbruttSøknadUtenBehandlingJobb).tasks(): List<Task> {
    return listOf(
        Task(
            navn = "saksbehandling-jobb-reverser-avbrutt-søknad-uten-behandling",
            utfør = { _ ->
                this().reverser()
                TaskResultat.Ferdig
            },
        ),
    )
}
