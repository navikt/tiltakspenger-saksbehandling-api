package no.nav.tiltakspenger.saksbehandling.behandling.service.behandling

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.RammebehandlingRepo
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.loggkontekst
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.tilBeslutter.KanIkkeSendeRammebehandlingTilBeslutter
import no.nav.tiltakspenger.saksbehandling.behandling.domene.tilBeslutter.SendBehandlingTilBeslutningKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.tilBeslutter.tilBeslutning
import no.nav.tiltakspenger.saksbehandling.behandling.domene.validerOmgjøringsgrunnlag
import no.nav.tiltakspenger.saksbehandling.behandling.service.OppdaterBeregningOgSimuleringRammebehandlingService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.meldeperioderErGyldigeForHelg
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelser
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkhendelseType
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.rammebehandling.genererSaksstatistikk
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.logg
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.validerKanIverksetteUtbetaling
import java.time.Clock

class SendRammebehandlingTilBeslutningService(
    private val sakService: SakService,
    private val oppdaterBeregningOgSimuleringRammebehandlingService: OppdaterBeregningOgSimuleringRammebehandlingService,
    private val rammebehandlingRepo: RammebehandlingRepo,
    private val clock: Clock,
    private val statistikkService: StatistikkService,
    private val sessionFactory: SessionFactory,
) {
    private val logger = KotlinLogging.logger { }

    suspend fun sendTilBeslutning(
        kommando: SendBehandlingTilBeslutningKommando,
    ): Either<KanIkkeSendeRammebehandlingTilBeslutter, Pair<Sak, Rammebehandling>> {
        val behandlingId = kommando.behandlingId

        val sak = sakService.hentForSakId(kommando.sakId)
        val behandling = sak.hentRammebehandling(behandlingId)!!

        if (behandling.saksbehandler != kommando.saksbehandler.navIdent) {
            return KanIkkeSendeRammebehandlingTilBeslutter.BehandlingenEiesAvAnnenSaksbehandler(eiesAvSaksbehandler = behandling.saksbehandler)
                .left()
        }

        val (_, behandlingMedUtbetalingskontroll) = oppdaterBeregningOgSimuleringRammebehandlingService.oppdaterUtbetalingskontroll(
            sak,
            behandlingId,
            kommando.saksbehandler,
        ).getOrElse {
            return KanIkkeSendeRammebehandlingTilBeslutter.SimuleringFeil(it).left()
        }

        behandlingMedUtbetalingskontroll.validerKanIverksetteUtbetaling().onLeft {
            it.logg(logger) { "Utbetaling på behandlingen har et resultat som ikke kan sendes til beslutning - ${behandlingMedUtbetalingskontroll.loggkontekst(kommando.correlationId)}" }

            rammebehandlingRepo.lagre(behandlingMedUtbetalingskontroll)

            val oppdaterSak = sak.oppdaterRammebehandling(behandlingMedUtbetalingskontroll)

            return KanIkkeSendeRammebehandlingTilBeslutter.UtbetalingFeil(
                it,
                oppdaterSak,
                behandlingMedUtbetalingskontroll,
            ).left()
        }

        if (behandling is Revurdering) {
            behandling.validerOmgjøringsgrunnlag { sak.vedtaksliste.finnRammevedtakSomOmgjøres(it) }.onLeft {
                logger.warn { "Kan ikke sende omgjøringen til beslutning. $it - ${behandling.loggkontekst(kommando.correlationId)}" }
                return KanIkkeSendeRammebehandlingTilBeslutter.OmgjøringsgrunnlagetErEndret(it).left()
            }

            val resultat = behandling.resultat
            if (resultat is Revurderingsresultat.Forlengelse && !sak.rammevedtaksliste.kanFortsattForlenges(resultat)) {
                logger.warn { "Kan ikke sende forlengelsen til beslutning, vedtaket kan ikke lenger forlenges fra ${resultat.forlenger.forlengesFraOgMed}, eller ${resultat.vedtaksperiode} omgjør ikke lenger det samme som ${resultat.omgjørRammevedtak.rammevedtakIDer} - ${behandling.loggkontekst(kommando.correlationId)}" }
                return KanIkkeSendeRammebehandlingTilBeslutter.ForlengelsesgrunnlagetErEndret.left()
            }
        }

        if (!sak.meldeperioderErGyldigeForHelg(behandlingId, clock)) {
            return KanIkkeSendeRammebehandlingTilBeslutter.UgyldigeMeldeperioderHelg.left()
        }

        return behandlingMedUtbetalingskontroll.tilBeslutning(
            kommando = kommando,
            clock = clock,
        ).onLeft {
            logger.warn { "Kan ikke sende behandlingen til beslutning: $it - ${behandlingMedUtbetalingskontroll.loggkontekst(kommando.correlationId)}" }
        }.map {
            val oppdaterSak = sak.oppdaterRammebehandling(it)

            val statistikkDTO = statistikkService.generer(
                Statistikkhendelser(
                    it.genererSaksstatistikk(StatistikkhendelseType.SENDT_TIL_BESLUTTER),
                ),
            )

            sessionFactory.withTransactionContext { tx ->
                rammebehandlingRepo.lagre(it, tx)
                statistikkService.lagre(statistikkDTO, tx)
            }

            oppdaterSak to it
        }
    }
}
