package no.nav.tiltakspenger.saksbehandling.meldekort.service

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.persistering.domene.SessionFactory
import no.nav.tiltakspenger.saksbehandling.behandling.domene.loggkontekst
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.MeldekortbehandlingManuell
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.tilBeslutter.KanIkkeSendeMeldekortbehandlingTilBeslutter
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.tilBeslutter.SendMeldekortbehandlingTilBeslutterKommando
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.StatistikkService
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.StatistikkhendelseType
import no.nav.tiltakspenger.saksbehandling.statistikk.saksstatistikk.meldekortbehandling.genererSaksstatistikk
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.KanIkkeIverksetteUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.logg
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.validerKanIverksetteUtbetaling
import java.time.Clock

/**
 * Har ansvar for å sende et meldekort til beslutter og evt. lagre dager/begrunnelse dersom det sendes med.
 */
class SendMeldekortbehandlingTilBeslutterService(
    private val meldekortbehandlingRepo: MeldekortbehandlingRepo,
    private val sakService: SakService,
    private val oppdaterBeregningOgSimuleringMeldekortService: OppdaterBeregningOgSimuleringMeldekortService,
    private val erProd: Boolean,
    private val sessionFactory: SessionFactory,
    private val statistikkService: StatistikkService,
) {
    private val logger = KotlinLogging.logger {}

    suspend fun sendMeldekortTilBeslutter(
        kommando: SendMeldekortbehandlingTilBeslutterKommando,
        clock: Clock,
    ): Either<KanIkkeSendeMeldekortbehandlingTilBeslutter, Pair<Sak, MeldekortbehandlingManuell>> {
        val sak = sakService.hentForSakId(kommando.sakId)

        val meldekortbehandling = sak.hentMeldekortbehandling(kommando.meldekortId)!!

        val meldeperioder = meldekortbehandling.meldeperioder ?: run {
            logger.warn { "Behandlingen må ha minst én meldeperiode før send til beslutning - ${meldekortbehandling.loggkontekst(kommando.correlationId)}" }
            return KanIkkeSendeMeldekortbehandlingTilBeslutter.IngenMeldeperioder.left()
        }

        if (!meldeperioder.erFullstendigUtfylt) {
            logger.warn { "Meldeperiodene må være fullstendig utfylt før send til beslutning - ${meldekortbehandling.loggkontekst(kommando.correlationId)}" }
            return KanIkkeSendeMeldekortbehandlingTilBeslutter.MeldeperiodeneErIkkeFullstendigUtfylt.left()
        }

        if (!sak.harSisteMeldeperiodeVersjoner(kommando.meldekortId)) {
            logger.warn { "Meldeperiodene må være siste versjon ved send til beslutning - ${meldekortbehandling.loggkontekst(kommando.correlationId)}" }
            return KanIkkeSendeMeldekortbehandlingTilBeslutter.MeldeperiodeneErIkkeSisteVersjon.left()
        }

        val (sakMedKontroll, behandlingMedKontroll) = oppdaterBeregningOgSimuleringMeldekortService.oppdaterUtbetalingskontroll(
            sak = sak,
            meldekortId = kommando.meldekortId,
            saksbehandlerEllerBeslutter = kommando.saksbehandler,
        ).getOrElse {
            it.logg(logger, "Kontrollsimulering feilet ved send til beslutter - ${meldekortbehandling.loggkontekst(kommando.correlationId)}")
            return KanIkkeSendeMeldekortbehandlingTilBeslutter.SimuleringFeil(it).left()
        }

        return sakMedKontroll.meldekortbehandlinger.sendTilBeslutter(
            kommando = kommando,
            clock = clock,
        ).map { (meldekortbehandlinger, meldekort) ->
            val oppdatertSak = sakMedKontroll.oppdaterMeldekortbehandlinger(meldekortbehandlinger)

            meldekort.validerKanIverksetteUtbetaling().onLeft {
                if (it == KanIkkeIverksetteUtbetaling.SimuleringMangler && !erProd) {
                    return@onLeft
                }

                it.logg(logger) { "Utbetaling på meldekortbehandlingen har et resultat som ikke kan sendes til beslutter - ${meldekort.loggkontekst(kommando.correlationId)}" }

                // Lagrer kontrollen slik at saksbehandler ser hva som avviker, selv om behandlingen blir stående under behandling.
                meldekortbehandlingRepo.oppdater(behandlingMedKontroll)

                return KanIkkeSendeMeldekortbehandlingTilBeslutter.UtbetalingStøttesIkke(it, sakMedKontroll).left()
            }

            val statistikk = statistikkService.generer(
                oppdatertSak.genererSaksstatistikk(meldekort, StatistikkhendelseType.SENDT_TIL_BESLUTTER),
            )
            sessionFactory.withTransactionContext { tx ->
                meldekortbehandlingRepo.oppdater(meldekort, tx)
                statistikkService.lagre(statistikk, tx)
            }
            logger.info { "Meldekortbehandling sendt til beslutter - ${meldekort.loggkontekst(kommando.correlationId)}" }
            Pair(oppdatertSak, meldekort)
        }
    }
}
