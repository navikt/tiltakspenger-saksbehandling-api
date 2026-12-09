package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.NonEmptySet
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import arrow.core.toNonEmptyListOrThrow
import arrow.core.toNonEmptySetOrThrow
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.BehandlingId
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.logging.maskert
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.opprettManuellMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.oppfølgingsenhet.NavkontorService
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkDTO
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

    /** Uten [kjedeIder] opprettes en tom behandling, som saksbehandler legger til meldeperioder i etterpå. */
    data class OpprettMeldekortbehandlingKommando(
        val sakId: SakId,
        val kjedeIder: List<MeldeperiodeKjedeId>,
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
            kjedeIder = listOf(kjedeId),
            saksbehandler = saksbehandler,
            klagebehandlingId = klagebehandlingId,
            correlationId = correlationId,
        )
    }

    suspend fun opprettBehandling(
        kommando: OpprettMeldekortbehandlingKommando,
    ): Either<KanIkkeOppretteMeldekortbehandling, Pair<Sak, Meldekortbehandling>> {
        val opprettet = forberedBehandling(
            sakId = kommando.sakId,
            kjedeIder = kommando.kjedeIder,
            saksbehandler = kommando.saksbehandler,
            klagebehandlingId = kommando.klagebehandlingId,
        ).getOrElse { return it.left() }

        lagre(listOf(opprettet)).getOrElse { return it.left() }

        return (opprettet.oppdatertSak to opprettet.behandling).right()
    }

    /**
     * Oppretter én meldekortbehandling per sak, der meldeperiodekjedene på samme sak samles i samme behandling.
     * Alle behandlingene opprettes, eller ingen av dem: feiler én sak, lagres ingenting.
     */
    suspend fun opprettBehandlinger(
        kommando: OpprettMeldekortbehandlingerKommando,
    ): Either<KanIkkeOppretteMeldekortbehandling, List<Pair<Sak, Meldekortbehandling>>> {
        val opprettede = kommando.kjedeIderPerSak().map { (sakId, kjedeIder) ->
            forberedBehandling(
                sakId = sakId,
                kjedeIder = kjedeIder,
                saksbehandler = kommando.saksbehandler,
                klagebehandlingId = null,
            ).getOrElse { return it.left() }
        }

        lagre(opprettede).getOrElse { return it.left() }

        return opprettede.map { it.oppdatertSak to it.behandling }.right()
    }

    private suspend fun forberedBehandling(
        sakId: SakId,
        kjedeIder: List<MeldeperiodeKjedeId>,
        saksbehandler: Saksbehandler,
        klagebehandlingId: KlagebehandlingId?,
    ): Either<KanIkkeOppretteMeldekortbehandling, OpprettetBehandling> {
        val sak = sakService.hentForSakId(sakId)

        val navkontor = Either.catch {
            navkontorService.hentNavkontor(
                fnr = sak.fnr,
                loggkontekst = "sakId: ${sak.id}, saksnummer: ${sak.saksnummer.verdi}",
            )
        }.getOrElse {
            with("Kunne ikke hente navkontor for sak $sakId") {
                logger.error(it.maskert()) { this }
                Sikkerlogg.error(it) { "$this - fnr ${sak.fnr.verdi}" }
            }
            return KanIkkeOppretteMeldekortbehandling.HenteNavKontorFeilet.left()
        }

        val (oppdatertSak, meldekortbehandling) = sak.opprettManuellMeldekortbehandling(
            kjedeIder = kjedeIder,
            navkontor = navkontor,
            saksbehandler = saksbehandler,
            clock = clock,
            klagebehandlingId = klagebehandlingId,
        ).getOrElse {
            return it.left()
        }

        val statistikk = statistikkService.generer(
            oppdatertSak.genererSaksstatistikk(meldekortbehandling, StatistikkhendelseType.OPPRETTET_BEHANDLING),
        )
        return OpprettetBehandling(sak, oppdatertSak, meldekortbehandling, statistikk).right()
    }

    /**
     * Lagrer behandlingene i én transaksjon, etter å ha låst og sjekket kjedene på hver sak.
     * Sakene låses i fast rekkefølge, så samtidige opprettelser på flere saker ikke venter på hverandre i ring.
     * Har en annen behandling tatt kjeder på én av sakene i mellomtiden, lagres ingen av behandlingene.
     */
    private fun lagre(opprettede: List<OpprettetBehandling>): Either<KanIkkeOppretteMeldekortbehandling, Unit> {
        val tatteKjeder = sessionFactory.withTransactionContext { tx ->
            val tattePerSak = opprettede.sortedBy { it.sak.id.toString() }.associate {
                meldekortbehandlingRepo.låsKjedeendringer(it.sak.id, tx)
                val lagrede = meldekortbehandlingRepo.hentForSakId(it.sak.id, tx) ?: Meldekortbehandlinger.empty()
                it.sak.id to it.sak.meldekortbehandlinger.kjederTattAvAndreBehandlinger(lagrede, it.behandling.kjedeIder)
            }.filterValues { it.isNotEmpty() }

            if (tattePerSak.isEmpty()) {
                opprettede.forEach {
                    meldekortbehandlingRepo.lagre(it.behandling, null, tx)
                    statistikkService.lagre(it.statistikk, tx)
                }
            }
            tattePerSak
        }
        tatteKjeder.entries.firstOrNull()?.let { (sakId, kjedeIder) ->
            logger.warn { "Kunne ikke opprette meldekortbehandling på sak $sakId, siden kjedene $kjedeIder ble tatt av en annen behandling samtidig" }
            return KanIkkeOppretteMeldekortbehandling.KjedeBleTattSamtidig(kjedeIder).left()
        }

        opprettede.forEach {
            logger.info { "Opprettet behandling ${it.behandling.id} på meldeperiodekjedene ${it.behandling.kjedeIder} for sak ${it.sak.id}" }
        }
        return Unit.right()
    }

    /** [sak] er saken behandlingen ble opprettet fra, og brukes som øyeblikksbildet kjedene sjekkes mot ved lagring. */
    private data class OpprettetBehandling(
        val sak: Sak,
        val oppdatertSak: Sak,
        val behandling: MeldekortUnderBehandling,
        val statistikk: StatistikkDTO,
    )
}

/** Meldeperiodekjeder fra en eller flere saker, som det skal opprettes meldekortbehandlinger for. */
data class OpprettMeldekortbehandlingerKommando(
    val saksbehandler: Saksbehandler,
    val kjeder: NonEmptyList<MeldeperiodeKjedeMedSakId>,
) {
    fun hentSakIder(): NonEmptySet<SakId> = kjeder.map { it.sakId }.toNonEmptySetOrThrow()

    /** Kjedene gruppert per sak, i rekkefølgen sakene først forekommer. */
    fun kjedeIderPerSak(): Map<SakId, NonEmptyList<MeldeperiodeKjedeId>> =
        kjeder.groupBy { it.sakId }.mapValues { (_, kjeder) -> kjeder.map { it.kjedeId }.toNonEmptyListOrThrow() }

    data class MeldeperiodeKjedeMedSakId(
        val sakId: SakId,
        val kjedeId: MeldeperiodeKjedeId,
    )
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
