package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.BehandlingId
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.opprettManuellMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkhendelseType
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.meldekortbehandling.genererSaksstatistikk
import java.time.Clock

class OpprettMeldekortbehandlingService(
    val sakService: SakService,
    val meldekortbehandlingRepo: MeldekortbehandlingRepo,
    val navkontorService: NavkontorService,
    val sessionFactory: SessionFactory,
    private val clock: Clock,
    private val statistikkService: StatistikkService,
) {
    private val logger = KotlinLogging.logger {}

    data class OpprettMeldekortbehandlingKommando(
        val sakId: SakId,
        val kjedeIder: NonEmptyList<MeldeperiodeKjedeId>,
        val saksbehandler: Saksbehandler,
        val klagebehandlingId: KlagebehandlingId? = null,
        val correlationId: CorrelationId = CorrelationId.generate(),
    ) {
        constructor(
            sakId: SakId,
            kjedeId: MeldeperiodeKjedeId,
            saksbehandler: Saksbehandler,
            klagebehandlingId: KlagebehandlingId? = null,
            correlationId: CorrelationId = CorrelationId.generate(),
        ) : this(
            sakId = sakId,
            kjedeIder = nonEmptyListOf(kjedeId),
            saksbehandler = saksbehandler,
            klagebehandlingId = klagebehandlingId,
            correlationId = correlationId,
        )
    }

    suspend fun opprettBehandling(
        kommando: OpprettMeldekortbehandlingKommando,
    ): Either<KanIkkeOppretteMeldekortbehandling, Pair<Sak, Meldekortbehandling>> {
        val sak = sakService.hentForSakId(kommando.sakId)

        val navkontor = Either.catch {
            navkontorService.hentNavkontor(
                fnr = sak.fnr,
                loggkontekst = "sakId: ${sak.id}, saksnummer: ${sak.saksnummer.verdi}",
            )
        }.getOrElse {
            with("Kunne ikke hente navkontor for sak ${kommando.sakId}") {
                logger.error(it) { this }
                Sikkerlogg.error(it) { "$this - fnr ${sak.fnr.verdi}" }
            }
            return KanIkkeOppretteMeldekortbehandling.HenteNavKontorFeilet.left()
        }

        val (oppdatertSak, meldekortbehandling) = sak.opprettManuellMeldekortbehandling(
            kjedeIder = kommando.kjedeIder,
            navkontor = navkontor,
            saksbehandler = kommando.saksbehandler,
            clock = clock,
            klagebehandlingId = kommando.klagebehandlingId,
        ).getOrElse {
            return it.left()
        }

        val statistikk = statistikkService.generer(
            oppdatertSak.genererSaksstatistikk(meldekortbehandling, StatistikkhendelseType.OPPRETTET_BEHANDLING),
        )
        val tatteKjeder = sessionFactory.withTransactionContext { tx ->
            meldekortbehandlingRepo.låsKjedeendringer(sak.id, tx)
            val lagrede = meldekortbehandlingRepo.hentForSakId(sak.id, tx) ?: Meldekortbehandlinger.empty()
            sak.meldekortbehandlinger.kjederTattAvAndreBehandlinger(lagrede, meldekortbehandling.kjedeIder).also {
                if (it.isEmpty()) {
                    meldekortbehandlingRepo.lagre(meldekortbehandling, null, tx)
                    statistikkService.lagre(statistikk, tx)
                }
            }
        }
        if (tatteKjeder.isNotEmpty()) {
            logger.warn { "Kunne ikke opprette meldekortbehandling på sak ${sak.id}, siden kjedene $tatteKjeder ble tatt av en annen behandling samtidig" }
            return KanIkkeOppretteMeldekortbehandling.KjedeBleTattSamtidig(tatteKjeder).left()
        }

        logger.info { "Opprettet behandling ${meldekortbehandling.id} på meldeperiodekjedene ${kommando.kjedeIder} for sak ${kommando.sakId}" }

        return (oppdatertSak to meldekortbehandling).right()
    }
}

sealed interface KanIkkeOppretteMeldekortbehandling {
    data object HenteNavKontorFeilet : KanIkkeOppretteMeldekortbehandling

    data class SaksbehandlerMismatch(
        val forventetSaksbehandler: String?,
        val faktiskSaksbehandler: String,
    ) : KanIkkeOppretteMeldekortbehandling

    data class FinnesÅpenBehandling(
        val behandlingId: BehandlingId,
    ) : KanIkkeOppretteMeldekortbehandling

    data class DuplikateKjeder(
        val kjedeIder: Set<MeldeperiodeKjedeId>,
    ) : KanIkkeOppretteMeldekortbehandling

    /** En meldeperiodekjede kan bare være omfattet av én åpen meldekortbehandling om gangen. */
    data class KjedeErUnderBehandling(
        val kjedeIder: Set<MeldeperiodeKjedeId>,
    ) : KanIkkeOppretteMeldekortbehandling

    /** En annen behandling tok kjedene mens behandlingen ble opprettet, så den bygger på et utdatert bilde av saken. */
    data class KjedeBleTattSamtidig(
        val kjedeIder: Set<MeldeperiodeKjedeId>,
    ) : KanIkkeOppretteMeldekortbehandling
}
