package no.nav.tiltakspenger.saksbehandling.behandling.infra.jobb

import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.jobber.TaskResultat
import no.nav.tiltakspenger.libs.ktor.common.oppstart.Task
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Omgjøringsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskForlengelseService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskOmgjøringService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.DelautomatiskStansService
import no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling.ØkonomisystemetErStengtException
import no.nav.tiltakspenger.saksbehandling.felles.Korrelasjon
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.ØkonomisystemÅpningstider.Kjøreutfall
import java.time.Clock

/**
 * Plukker opp revurderinger under automatisk behandling og forsøker å behandle dem.
 * Stanser behandles av [DelautomatiskStansService.forsøkAutomatiskStans], og forlengelser av [DelautomatiskForlengelseService.forsøkAutomatiskForlengelse].
 * Omgjøringer behandles av [DelautomatiskOmgjøringService.forsøkAutomatiskOmgjøring].
 * Feiler en revurdering, logges feilen, og revurderingen forsøkes på nytt neste gang jobben kjører.
 *
 * Revurderingene simuleres, så jobben følger økonomisystemets åpningstid og deler pause med automatisk behandling av meldekort, se [ØkonomisystemÅpningstider.kjørNårØkonomisystemetKanVæreÅpent].
 */
class DelautomatiskRevurderingJobb(
    private val rammebehandlingRepo: RammebehandlingRepo,
    private val delautomatiskStansService: DelautomatiskStansService,
    private val delautomatiskForlengelseService: DelautomatiskForlengelseService,
    private val delautomatiskOmgjøringService: DelautomatiskOmgjøringService,
    private val korrelasjon: Korrelasjon,
    private val økonomisystemÅpningstider: ØkonomisystemÅpningstider,
    private val clock: Clock,
) {
    private val log = KotlinLogging.logger {}

    suspend fun automatiskBehandleRevurderinger() = automatiskBehandleRevurderinger(clock)

    /** Tar egen [clock] for tester som må styre åpningsstatusen til økonomisystemet. */
    suspend fun automatiskBehandleRevurderinger(clock: Clock) {
        økonomisystemÅpningstider.kjørNårØkonomisystemetKanVæreÅpent(
            jobb = "automatisk behandling av revurderinger",
            clock = clock,
        ) kjøring@{ pauseVedStengt ->
            val revurderingIder = rammebehandlingRepo.hentAutomatiskeRevurderingIder(limit = 10)
            log.debug { "Fant ${revurderingIder.size} revurderinger under automatisk behandling" }
            revurderingIder.forEach { revurderingId ->
                // Simuleringen vil svare stengt for resten av revurderingene også, så vi setter jobbene på pause.
                if (automatiskBehandleRevurdering(revurderingId, pauseVedStengt) == Utfall.ØKONOMISYSTEMET_ER_STENGT) {
                    return@kjøring Kjøreutfall.ØKONOMISYSTEMET_ER_STENGT
                }
            }
            Kjøreutfall.FULLFØRT
        }
    }

    /** Behandler én revurdering uavhengig av åpningstid, og regner et stengt-svar fra simuleringen som en vanlig feil. */
    suspend fun automatiskBehandleRevurdering(revurderingId: RammebehandlingId) {
        automatiskBehandleRevurdering(revurderingId, pauseVedStengt = false)
    }

    private suspend fun automatiskBehandleRevurdering(revurderingId: RammebehandlingId, pauseVedStengt: Boolean): Utfall {
        return korrelasjon.medNyCorrelationId { correlationId ->
            try {
                val revurdering = rammebehandlingRepo.hent(revurderingId)
                when (revurdering.resultat) {
                    is Revurderingsresultat.Stans -> delautomatiskStansService.forsøkAutomatiskStans(revurdering.sakId, revurdering.id, correlationId)

                    is Revurderingsresultat.Forlengelse,
                    is Revurderingsresultat.Innvilgelse,
                    -> delautomatiskForlengelseService.forsøkAutomatiskForlengelse(revurdering.sakId, revurdering.id, correlationId)

                    is Omgjøringsresultat -> delautomatiskOmgjøringService.forsøkAutomatiskOmgjøring(revurdering.sakId, revurdering.id, correlationId)

                    else -> log.error { "Revurdering med id $revurderingId og resultat ${revurdering.resultat::class.simpleName} støttes ikke av automatisk behandling, correlationId $correlationId" }
                }
                Utfall.FERDIG
            } catch (e: ØkonomisystemetErStengtException) {
                if (pauseVedStengt) {
                    Utfall.ØKONOMISYSTEMET_ER_STENGT
                } else {
                    log.error(e) { "Økonomisystemet svarte stengt i antatt åpningstid ved automatisk behandling av revurdering med id $revurderingId, correlationId $correlationId" }
                    Utfall.FERDIG
                }
            } catch (e: Exception) {
                log.error(e) { "Noe gikk galt ved automatisk behandling av revurdering med id $revurderingId, correlationId $correlationId" }
                Utfall.FERDIG
            }
        }
    }

    private enum class Utfall {
        FERDIG,
        ØKONOMISYSTEMET_ER_STENGT,
    }
}

fun (() -> DelautomatiskRevurderingJobb).tasks(): List<Task> {
    return listOf(
        Task(
            navn = "saksbehandling-jobb-behandle-automatiske-revurderinger",
            utfør = { _ ->
                this().automatiskBehandleRevurderinger()
                TaskResultat.Ferdig
            },
        ),
    )
}
