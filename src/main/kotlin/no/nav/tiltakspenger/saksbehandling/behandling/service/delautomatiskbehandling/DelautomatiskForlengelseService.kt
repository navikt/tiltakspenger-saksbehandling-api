package no.nav.tiltakspenger.saksbehandling.behandling.service.delautomatiskbehandling

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.VedtakId
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.periodisering.PeriodeMedVerdi
import no.nav.tiltakspenger.libs.periodisering.SammenhengendePeriodisering
import no.nav.tiltakspenger.libs.periodisering.tilIkkeTomPeriodisering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.InnvilgelsesperiodeKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ManueltBehandlesGrunn
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.SkalJournalføreNotat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskForlengelse.AutomatiskForlengelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.automatiskForlengelse.utledAutomatiskForlengelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengedeTiltaksdeltakelser
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.ForlengetTiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.forlengelse.utledForlengelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.gjenoppta.GjenopptaRammebehandlingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.gjenoppta.gjenoppta
import no.nav.tiltakspenger.saksbehandling.behandling.domene.loggkontekst
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.OppdaterRevurderingKommando
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.oppdaterForlengelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.oppdaterInnvilgelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.startAutomatiskForlengelse
import no.nav.tiltakspenger.saksbehandling.behandling.domene.tilInnvilgelsesperioder
import no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.ForberedtRevurdering
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.beregning.beregnInnvilgelse
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelser
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.AutomatiskOpprettetRevurderingGrunn
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.SimuleringMedMetadata
import java.time.Clock

/**
 * Oppretter og behandler forlengelser som systemet starter når en tiltaksdeltakelse er forlenget.
 * Tidligere ble automatiske forlengelser opprettet som revurderinger til innvilgelse.
 * De som fortsatt er under automatisk behandling, fylles ut som innvilgelser på samme måte som før.
 *
 * [opprett] bygger forlengelsen under automatisk behandling, tildelt [AUTOMATISK_SAKSBEHANDLER].
 * [forsøkAutomatiskForlengelse] utleder verdiene for forlengelsen, fyller den ut og sender den til beslutning med en gang, uansett hvor langt frem i tid den starter.
 * Stegene som er felles med andre automatiske revurderinger, ligger i [DelautomatiskRevurderingSteg].
 *
 * Kan forlengelsen ikke behandles automatisk, overlates den til en saksbehandler med alle grunnene lagret på revurderingen.
 * Uventede feil kastes videre uten at noe er lagret.
 * Da forsøkes forlengelsen på nytt neste gang jobben kjører.
 */
class DelautomatiskForlengelseService(
    private val sakService: SakService,
    private val steg: DelautomatiskRevurderingSteg,
    private val clock: Clock,
) {
    private val log = KotlinLogging.logger {}

    /**
     * Bygger forlengelsen og statistikken uten å lagre noe.
     * Kalleren lagrer med [no.nav.tiltakspenger.saksbehandling.behandling.service.behandling.StartRevurderingService.lagre], i samme transaksjon som egne endringer.
     */
    suspend fun opprett(
        sak: Sak,
        automatiskOpprettetGrunn: AutomatiskOpprettetRevurderingGrunn,
        vedtakIdSomForlenges: VedtakId,
        correlationId: CorrelationId,
    ): ForberedtRevurdering {
        val (oppdatertSak, revurdering) = sak.startAutomatiskForlengelse(
            automatiskOpprettetGrunn = automatiskOpprettetGrunn,
            vedtakIdSomForlenges = vedtakIdSomForlenges,
            correlationId = correlationId,
            clock = clock,
            hentSaksopplysninger = steg.hentSaksopplysninger(sak),
        )
        return steg.forbered(oppdatertSak, revurdering)
    }

    suspend fun forsøkAutomatiskForlengelse(
        sakId: SakId,
        revurderingId: RammebehandlingId,
        correlationId: CorrelationId,
    ) {
        val sak = sakService.hentForSakId(sakId)
        val revurdering = steg.hentRevurderingUnderAutomatiskBehandling(sak, revurderingId, correlationId) ?: return

        val (oppdatertSak, oppdatertRevurdering) = steg.oppdaterSaksopplysninger(sak, revurdering, correlationId)

        val (gjenopptattRevurdering, statistikkhendelser) = gjenopptaHvisPåVent(oppdatertRevurdering, correlationId)

        oppdatertSak.oppdaterRammebehandling(gjenopptattRevurdering).fyllUtOgSendTilBeslutning(gjenopptattRevurdering, correlationId).fold(
            ifLeft = { grunner ->
                log.info { "Kan ikke forlenge automatisk ($grunner), overlates til saksbehandler - ${revurdering.loggkontekst(correlationId)}" }
                steg.lagreTilManuellBehandling(gjenopptattRevurdering, grunner, statistikkhendelser)
            },
            ifRight = { (sendtTilBeslutning, simuleringMedMetadata) ->
                steg.lagreSendtTilBeslutning(sendtTilBeslutning, simuleringMedMetadata, statistikkhendelser)
                log.info { "Automatisk forlengelse er fylt ut og sendt til beslutning - ${revurdering.loggkontekst(correlationId)}" }
            },
        )
    }

    /**
     * Gjenopptar forlengelsen dersom den er på vent, slik at den kan fylles ut og sendes til beslutning eller overlates til saksbehandler.
     * Systemet setter ikke lenger forlengelser på vent, men saksbehandler kan gjøre det, og forlengelser satt på vent av tidligere versjoner kan fortsatt finnes.
     * Statistikken for gjenopptakelsen lagres sammen med resultatet.
     */
    private suspend fun gjenopptaHvisPåVent(
        revurdering: Revurdering,
        correlationId: CorrelationId,
    ): Pair<Revurdering, Statistikkhendelser> {
        if (!revurdering.ventestatus.erSattPåVent) {
            return revurdering to Statistikkhendelser.empty()
        }
        val (gjenopptatt, statistikkhendelser) = revurdering.gjenoppta(
            kommando = GjenopptaRammebehandlingKommando(
                sakId = revurdering.sakId,
                rammebehandlingId = revurdering.id,
                saksbehandler = AUTOMATISK_SAKSBEHANDLER,
                correlationId = correlationId,
            ),
            clock = clock,
            // Saksopplysningene er allerede oppdatert.
            hentSaksopplysninger = null,
        ).getOrElse {
            throw IllegalStateException("Kunne ikke gjenoppta automatisk forlengelse: $it - ${revurdering.loggkontekst(correlationId)}")
        }
        log.info { "Gjenopptar forlengelsen fra vent - ${revurdering.loggkontekst(correlationId)}" }
        return (gjenopptatt as Revurdering) to statistikkhendelser
    }

    /**
     * Gir revurderingen klar for lagring som sendt til beslutning, eller alle grunnene til at den må behandles manuelt.
     */
    private suspend fun Sak.fyllUtOgSendTilBeslutning(
        revurdering: Revurdering,
        correlationId: CorrelationId,
    ): Either<NonEmptyList<ManueltBehandlesGrunn>, Pair<Revurdering, SimuleringMedMetadata?>> {
        val (utfylt, simuleringMedMetadata) = fyllUt(revurdering, correlationId).getOrElse { return it.left() }

        val sendtTilBeslutning = steg.sendTilBeslutning(this, utfylt, correlationId, GrunnerVedSendTilBeslutning.forlengelse)
            .getOrElse { return it.left() }

        return (sendtTilBeslutning to simuleringMedMetadata).right()
    }

    /**
     * Fyller ut forlengelsen med de utledede verdiene og simulerer utbetalingen, uten å lagre noe.
     * Gir alle grunnene til at forlengelsen må behandles manuelt dersom den ikke kan fylles ut.
     */
    private suspend fun Sak.fyllUt(
        revurdering: Revurdering,
        correlationId: CorrelationId,
    ): Either<NonEmptyList<ManueltBehandlesGrunn>, Pair<Revurdering, SimuleringMedMetadata?>> {
        val tiltaksdeltakerId = revurdering.automatiskOpprettetGrunn?.tiltaksdeltakerId
            ?: return steg.medAnnenÅpenBehandling(
                this,
                revurdering,
                nonEmptyListOf(ManueltBehandlesGrunn.FORLENGELSE_FANT_IKKE_TILTAKSDELTAKELSE).left(),
            )

        val automatiskForlengelse = steg.medAnnenÅpenBehandling(
            this,
            revurdering,
            utledAutomatiskForlengelse(
                tiltaksdeltakerId = tiltaksdeltakerId,
                saksopplysninger = revurdering.saksopplysninger,
            ),
        ).getOrElse { return it.left() }

        return when (revurdering.resultat) {
            is Revurderingsresultat.Forlengelse -> fyllUtForlengelse(revurdering, automatiskForlengelse, correlationId)

            is Revurderingsresultat.Innvilgelse -> fyllUtInnvilgelse(revurdering, automatiskForlengelse, correlationId)

            else -> throw IllegalStateException(
                "Automatisk forlengelse har uventet resultat ${revurdering.resultat.javaClass.simpleName} - ${revurdering.loggkontekst(correlationId)}",
            )
        }
    }

    /**
     * Fyller ut forlengelsen av vedtaket i resultatet, med ny sluttdato for deltakelsen som til og med-dato.
     * Systemet har utledet forlengelsen fra dagen etter det gjeldende vedtaket, og det må være samme dag som vedtaket i resultatet forlenges fra.
     * Ellers er det kommet et nytt vedtak siden forlengelsen ble opprettet, og den overlates til saksbehandler.
     * Vedtaksbrevet for forlengelser forklarer forlengelsen og barn som fyller 16 år, så det trengs ingen fritekst.
     */
    private suspend fun Sak.fyllUtForlengelse(
        revurdering: Revurdering,
        automatiskForlengelse: AutomatiskForlengelse,
        correlationId: CorrelationId,
    ): Either<NonEmptyList<ManueltBehandlesGrunn>, Pair<Revurdering, SimuleringMedMetadata?>> {
        val forlenger = (revurdering.resultat as Revurderingsresultat.Forlengelse).forlenger
        if (automatiskForlengelse.innvilgelsesperiode.fraOgMed != forlenger.forlengesFraOgMed) {
            log.warn { "Automatisk forlengelse starter ${automatiskForlengelse.innvilgelsesperiode.fraOgMed}, men vedtaket ${forlenger.rammevedtakId} forlenges fra ${forlenger.forlengesFraOgMed} - ${revurdering.loggkontekst(correlationId)}" }
            return nonEmptyListOf(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_FYLLES_UT).left()
        }

        val kommando = OppdaterRevurderingKommando.Forlengelse(
            sakId = id,
            behandlingId = revurdering.id,
            saksbehandler = AUTOMATISK_SAKSBEHANDLER,
            correlationId = correlationId,
            begrunnelseVilkårsvurdering = automatiskForlengelse.begrunnelse,
            fritekstTilVedtaksbrev = null,
            tiltaksdeltakelser = ForlengedeTiltaksdeltakelser(
                nonEmptyListOf(
                    ForlengetTiltaksdeltakelse(
                        tiltaksdeltakerId = automatiskForlengelse.tiltaksdeltakerId,
                        tilOgMed = automatiskForlengelse.innvilgelsesperiode.tilOgMed,
                    ),
                ),
            ),
            antallDagerPerMeldeperiode = SammenhengendePeriodisering(
                automatiskForlengelse.antallDagerPerMeldeperiode,
                automatiskForlengelse.innvilgelsesperiode,
            ),
            barnetillegg = null,
            skalSendeVedtaksbrev = true,
            prioritering = revurdering.prioritering,
            skalJournalføreNotat = SkalJournalføreNotat.INGEN,
        )

        val utledetForlengelse = utledForlengelse(
            revurdering = revurdering,
            tiltaksdeltakelser = kommando.tiltaksdeltakelser,
            antallDagerPerMeldeperiode = kommando.antallDagerPerMeldeperiode,
            barnetillegg = kommando.barnetillegg,
        ).getOrElse {
            log.warn { "Kunne ikke utlede automatisk forlengelse: $it - ${revurdering.loggkontekst(correlationId)}" }
            return nonEmptyListOf(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_FYLLES_UT).left()
        }

        val simulertUtbetaling = beregnInnvilgelse(
            behandlingId = revurdering.id,
            vedtaksperiode = utledetForlengelse.forlengelsesperiode,
            innvilgelsesperioder = utledetForlengelse.innvilgelsesperioder.tilInnvilgelsesperioder(revurdering),
            barnetilleggsperioder = utledetForlengelse.barnetilleggsperioder,
            beregningstidspunkt = nå(clock),
        )?.let { steg.simuler(this, revurdering, it) }

        val utfylt = revurdering.oppdaterForlengelse(
            kommando = kommando,
            utledetForlengelse = utledetForlengelse,
            utbetaling = simulertUtbetaling?.utbetaling,
            clock = clock,
        ).getOrElse {
            log.warn { "Kunne ikke fylle ut automatisk forlengelse: $it - ${revurdering.loggkontekst(correlationId)}" }
            return nonEmptyListOf(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_FYLLES_UT).left()
        }.oppdaterUtbetalingskontroll(
            oppdatertKontroll = simulertUtbetaling?.utbetalingskontroll,
            clock = clock,
        ) as Revurdering

        return (utfylt to simulertUtbetaling?.simuleringMedMetadata).right()
    }

    /**
     * Fyller ut en automatisk forlengelse som ble opprettet som revurdering til innvilgelse, før automatiske forlengelser fikk eget resultat.
     * Kan fjernes når ingen slike er under automatisk behandling lenger.
     */
    private suspend fun Sak.fyllUtInnvilgelse(
        revurdering: Revurdering,
        automatiskForlengelse: AutomatiskForlengelse,
        correlationId: CorrelationId,
    ): Either<NonEmptyList<ManueltBehandlesGrunn>, Pair<Revurdering, SimuleringMedMetadata?>> {
        val kommando = OppdaterRevurderingKommando.Innvilgelse(
            sakId = id,
            behandlingId = revurdering.id,
            saksbehandler = AUTOMATISK_SAKSBEHANDLER,
            correlationId = correlationId,
            begrunnelseVilkårsvurdering = automatiskForlengelse.begrunnelse,
            fritekstTilVedtaksbrev = automatiskForlengelse.fritekstTilVedtaksbrev,
            innvilgelsesperioder = listOf(
                PeriodeMedVerdi(
                    verdi = InnvilgelsesperiodeKommando(
                        periode = automatiskForlengelse.innvilgelsesperiode,
                        internDeltakelseIder = nonEmptyListOf(automatiskForlengelse.tiltaksdeltakerId),
                        antallDagerPerMeldeperiode = automatiskForlengelse.antallDagerPerMeldeperiode,
                    ),
                    periode = automatiskForlengelse.innvilgelsesperiode,
                ),
            ).tilIkkeTomPeriodisering(),
            barnetillegg = automatiskForlengelse.barnetillegg,
            skalSendeVedtaksbrev = true,
            skalJournalføreNotat = SkalJournalføreNotat.INGEN,
            prioritering = revurdering.prioritering,
        )

        val simulertUtbetaling = beregnInnvilgelse(
            behandlingId = revurdering.id,
            vedtaksperiode = kommando.innvilgelsesperioder.totalPeriode,
            innvilgelsesperioder = kommando.tilInnvilgelseperioder(revurdering),
            barnetilleggsperioder = kommando.barnetilleggsperioder,
            beregningstidspunkt = nå(clock),
        )?.let { steg.simuler(this, revurdering, it) }

        val utfylt = revurdering.oppdaterInnvilgelse(
            kommando = kommando,
            utbetaling = simulertUtbetaling?.utbetaling,
            omgjørRammevedtak = vedtaksliste.finnRammevedtakSomOmgjøres(kommando.innvilgelsesperioder.totalPeriode),
            clock = clock,
        ).getOrElse {
            log.warn { "Kunne ikke fylle ut automatisk forlengelse: $it - ${revurdering.loggkontekst(correlationId)}" }
            return nonEmptyListOf(ManueltBehandlesGrunn.FORLENGELSE_KAN_IKKE_FYLLES_UT).left()
        }.oppdaterUtbetalingskontroll(
            oppdatertKontroll = simulertUtbetaling?.utbetalingskontroll,
            clock = clock,
        ) as Revurdering

        return (utfylt to simulertUtbetaling?.simuleringMedMetadata).right()
    }
}
