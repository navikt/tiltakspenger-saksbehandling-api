package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.NonEmptySet
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import arrow.core.toNonEmptySetOrThrow
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.libs.persistering.domene.TransactionContext
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingStatus
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.ta.KanIkkeTaMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.ta.taMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.service.TaMeldekortbehandlingerKommando.MeldekortbehandlingMedSakId
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkDTO
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkhendelseType
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.meldekortbehandling.genererSaksstatistikk
import java.time.Clock

class TaMeldekortbehandlingService(
    private val meldekortbehandlingRepo: MeldekortbehandlingRepo,
    private val sakService: SakService,
    private val clock: Clock,
    private val sessionFactory: SessionFactory,
    private val statistikkService: StatistikkService,
) {
    private val logger = KotlinLogging.logger { }

    suspend fun taMeldekortbehandling(
        sakId: SakId,
        meldekortId: MeldekortId,
        saksbehandler: Saksbehandler,
    ): Either<KanIkkeTaMeldekortbehandling, Pair<Sak, Meldekortbehandling>> {
        return taMeldekortbehandlinger(
            TaMeldekortbehandlingerKommando(
                saksbehandler = saksbehandler,
                behandlinger = nonEmptyListOf(MeldekortbehandlingMedSakId(meldekortId = meldekortId, sakId = sakId)),
            ),
        ).map { it.single() }
    }

    /**
     * Tar alle meldekortbehandlingene, eller ingen av dem: kan én ikke tas, lagres ingenting.
     * Om behandlingen tas som saksbehandler eller beslutter avgjøres av statusen til hver enkelt behandling.
     * Behandlingene lagres i fast rekkefølge, så samtidige forespørsler med de samme behandlingene ikke venter på hverandre i ring.
     */
    suspend fun taMeldekortbehandlinger(
        kommando: TaMeldekortbehandlingerKommando,
    ): Either<KanIkkeTaMeldekortbehandling, List<Pair<Sak, Meldekortbehandling>>> {
        val tatte = kommando.behandlinger.map { (meldekortId, sakId) ->
            val sak = sakService.hentForSakId(sakId)
            val meldekortbehandling = sak.hentMeldekortbehandling(meldekortId)
                ?: return KanIkkeTaMeldekortbehandling.MeldekortbehandlingFinnesIkke.left()

            val oppdatert = meldekortbehandling.taMeldekortbehandling(kommando.saksbehandler, clock)
                .getOrElse { return it.left() }

            val statistikk = statistikkService.generer(
                sak.genererSaksstatistikk(oppdatert, StatistikkhendelseType.OPPDATERT_SAKSBEHANDLER_BESLUTTER),
            )
            TattBehandling(sak.oppdaterMeldekortbehandling(oppdatert), oppdatert, statistikk)
        }

        sessionFactory.withTransactionContext { tx ->
            tatte.sortedBy { it.behandling.id.toString() }.forEach { lagre(it, kommando.saksbehandler, tx) }
        }

        tatte.forEach {
            logger.info { "Saksbehandler/beslutter ${kommando.saksbehandler.navIdent} tok meldekortbehandling ${it.behandling.id}" }
        }

        return tatte.map { it.sak to it.behandling }.right()
    }

    private fun lagre(
        tatt: TattBehandling,
        saksbehandler: Saksbehandler,
        tx: TransactionContext,
    ) {
        val behandling = tatt.behandling
        val harOvertatt = when (behandling.status) {
            MeldekortbehandlingStatus.UNDER_BEHANDLING -> meldekortbehandlingRepo.taBehandlingSaksbehandler(
                behandling,
                tx,
            )

            MeldekortbehandlingStatus.UNDER_BESLUTNING -> meldekortbehandlingRepo.taBehandlingBeslutter(
                behandling.id,
                saksbehandler,
                behandling.status,
                behandling.sistEndret,
                tx,
            )

            else -> throw IllegalStateException("Meldekortbehandlingen er i en ugyldig status etter ta: ${behandling.status}")
        }

        require(harOvertatt) {
            "Oppdatering av saksbehandler i db feilet ved ta meldekortbehandling for ${behandling.id}"
        }
        statistikkService.lagre(tatt.statistikk, tx)
    }

    private data class TattBehandling(
        val sak: Sak,
        val behandling: Meldekortbehandling,
        val statistikk: StatistikkDTO,
    )
}

data class TaMeldekortbehandlingerKommando(
    val saksbehandler: Saksbehandler,
    val behandlinger: NonEmptyList<MeldekortbehandlingMedSakId>,
) {
    fun hentSakIder(): NonEmptySet<SakId> = behandlinger.map { it.sakId }.toNonEmptySetOrThrow()

    data class MeldekortbehandlingMedSakId(
        val meldekortId: MeldekortId,
        val sakId: SakId,
    )
}
