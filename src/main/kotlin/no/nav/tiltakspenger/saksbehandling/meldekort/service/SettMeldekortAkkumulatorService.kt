package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.KanIkkeSetteMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortUnderBehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldekortbehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.SattMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.SettMeldekortAkkumulatorKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.settMeldekortAkkumulator
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import java.time.Clock

class SettMeldekortAkkumulatorService(
    private val meldekortbehandlingRepo: MeldekortbehandlingRepo,
    private val sakService: SakService,
    private val sessionFactory: SessionFactory,
    private val clock: Clock,
) {
    private val logger = KotlinLogging.logger {}

    /**
     * Lagrer endringen under sakens lås, slik at den ikke kolliderer med at automatisk behandling oppretter en akkumulator samtidig.
     * Ved påslåing sjekkes det på nytt at saken ikke har fått en annen åpen akkumulator i mellomtiden.
     */
    suspend fun settMeldekortAkkumulator(
        kommando: SettMeldekortAkkumulatorKommando,
    ): Either<KanIkkeSetteMeldekortAkkumulator, Pair<Sak, MeldekortUnderBehandling>> {
        val sak = sakService.hentForSakId(kommando.sakId)
        val resultat = sak.settMeldekortAkkumulator(kommando, clock).getOrElse { return it.left() }
        val (oppdatertSak, behandling) = when (resultat) {
            is SattMeldekortAkkumulator.Uendret -> return (resultat.sak to resultat.behandling).right()
            is SattMeldekortAkkumulator.Endret -> resultat.sak to resultat.behandling
        }

        val lagret = sessionFactory.withTransactionContext { tx ->
            meldekortbehandlingRepo.låsKjedeendringer(sak.id, tx)
            if (kommando.erAkkumulator) {
                val lagrede = meldekortbehandlingRepo.hentForSakId(sak.id, tx) ?: Meldekortbehandlinger.empty()
                if (lagrede.åpenAkkumulator.let { it != null && it.id != behandling.id }) {
                    return@withTransactionContext false
                }
            }
            meldekortbehandlingRepo.oppdaterErAkkumulator(behandling, tx)
        }
        if (!lagret) {
            return KanIkkeSetteMeldekortAkkumulator.BehandlingenErEndretSamtidig.left()
        }
        logger.info { "Satt erAkkumulator=${kommando.erAkkumulator} på meldekortbehandling ${behandling.id} på sak ${sak.id}. Saksbehandler: ${kommando.saksbehandler.navIdent}" }
        return (oppdatertSak to behandling).right()
    }
}
