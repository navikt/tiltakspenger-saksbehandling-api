package no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus.KLAR_TIL_BEHANDLING
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Rammebehandlingsstatus.UNDER_BEHANDLING
import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Omgjøringsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.resultat.Revurderingsresultat
import no.nav.tiltakspenger.saksbehandling.behandling.domene.ta.taBehandling
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.omgjøring.OmgjørRammevedtak
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelser
import no.nav.tiltakspenger.saksbehandling.vedtak.forlengelseAv
import java.time.Clock

/**
 * Konverterer revurderingen i [kommando] til en annen revurderingstype.
 * Resultatet nullstilles til det en ny revurdering av typen ville startet med, og beregning og simulering fjernes.
 * Saksopplysningene, begrunnelsen og fritekst til vedtaksbrevet beholdes.
 * En ubestemt revurdering som er klar til behandling tildeles saksbehandleren i samme handling, slik at den ikke må tas først.
 * Krever at saksbehandleren har rollen saksbehandler, og kaster [no.nav.tiltakspenger.saksbehandling.felles.exceptions.TilgangException] ellers.
 * Forutsetningene håndheves av [kanKonvertere], og feilene derfra returneres som venstre-verdi.
 * Konverteringen avvises også dersom det er lagt til grunner som saksbehandler ikke fikk vist.
 */
fun Sak.konverterRevurdering(
    kommando: KonverterRevurderingKommando,
    clock: Clock,
): Either<KanIkkeKonvertereRevurdering, KonvertertRevurdering> {
    krevSaksbehandlerRolle(kommando.saksbehandler)
    val behandling = hentRammebehandling(kommando.behandlingId)!!
    behandling.kanKonvertere(kommando.saksbehandler).onLeft { return it.left() }
    behandling as Revurdering

    if (behandling.harNyeAutomatiskOpprettedeGrunner(kommando.antallVisteAutomatiskOpprettedeGrunner)) {
        return KanIkkeKonvertereRevurdering.HarNyeAutomatiskOpprettedeGrunner(
            antallViste = kommando.antallVisteAutomatiskOpprettedeGrunner,
            antall = behandling.automatiskOpprettedeGrunner!!.grunner.size,
        ).left()
    }

    if (behandling.resultat.harSammeTypeSom(kommando)) {
        return KanIkkeKonvertereRevurdering.HarAlleredeTypen.left()
    }

    val nyttResultat: Revurderingsresultat = when (kommando) {
        is KonverterRevurderingKommando.TilStans -> Revurderingsresultat.Stans.empty

        is KonverterRevurderingKommando.TilOmgjøring -> Omgjøringsresultat.OmgjøringIkkeValgt(OmgjørRammevedtak.empty)

        is KonverterRevurderingKommando.TilForlengelse -> {
            val vedtakId = kommando.vedtakIdSomForlenges
            val forlenger = rammevedtaksliste.find { it.id == vedtakId }
                ?.let { rammevedtaksliste.forlengelseAv(it.id) }
                ?: return KanIkkeKonvertereRevurdering.VedtaketKanIkkeForlenges(vedtakId).left()

            Revurderingsresultat.Forlengelse.opprett(forlenger)
        }
    }

    val bleTildelt = behandling.status == KLAR_TIL_BEHANDLING
    val (tildelt, statistikkhendelser) = if (bleTildelt) {
        behandling.taBehandling(kommando.saksbehandler, clock).getOrElse {
            throw IllegalStateException("Skal ha blitt fanget opp av kanKonvertere. Kunne ikke ta revurdering ${behandling.id}: $it")
        }
    } else {
        behandling to Statistikkhendelser.empty()
    }

    val konvertert = (tildelt as Revurdering).copy(
        resultat = nyttResultat,
        utbetaling = null,
        utbetalingskontroll = null,
        sistEndret = nå(clock),
    )
    return KonvertertRevurdering(
        sak = oppdaterRammebehandling(konvertert),
        revurdering = konvertert,
        statistikkhendelser = statistikkhendelser,
        bleTildelt = bleTildelt,
    ).right()
}

/**
 * Avgjør om [saksbehandler] kan konvertere behandlingen til en annen revurderingstype.
 * Revurderinger [UNDER_BEHANDLING] kan bare konverteres av den tildelte saksbehandleren.
 * En ubestemt revurdering som er [KLAR_TIL_BEHANDLING] uten saksbehandler kan konverteres av enhver saksbehandler, som da tildeles den.
 * En behandling som er satt på vent kan ikke konverteres, heller ikke etter at den er tatt igjen uten å være gjenopptatt.
 * Revurderinger som er knyttet til en klagebehandling kan ikke konverteres.
 * Kalles også fra DTO-mappingen for å avgjøre om kommandoen skal tilbys, og må derfor ikke kaste.
 */
fun Rammebehandling.kanKonvertere(saksbehandler: Saksbehandler): Either<KanIkkeKonvertereRevurdering, Unit> {
    val kanTildeles = status == KLAR_TIL_BEHANDLING && resultat is Revurderingsresultat.Ubestemt
    return when {
        this !is Revurdering -> KanIkkeKonvertereRevurdering.ErIkkeRevurdering.left()
        !saksbehandler.erSaksbehandler -> KanIkkeKonvertereRevurdering.MåVæreSaksbehandler.left()
        status != UNDER_BEHANDLING && !kanTildeles -> KanIkkeKonvertereRevurdering.MåVæreUnderBehandling(status).left()
        !kanTildeles && this.saksbehandler != saksbehandler.navIdent -> KanIkkeKonvertereRevurdering.EiesAvAnnenSaksbehandler(this.saksbehandler).left()
        ventestatus.erSattPåVent -> KanIkkeKonvertereRevurdering.ErSattPåVent.left()
        klagebehandling != null -> KanIkkeKonvertereRevurdering.HarKlagebehandling.left()
        else -> Unit.right()
    }
}

private fun Revurderingsresultat.harSammeTypeSom(kommando: KonverterRevurderingKommando): Boolean = when (kommando) {
    is KonverterRevurderingKommando.TilStans -> this is Revurderingsresultat.Stans
    is KonverterRevurderingKommando.TilOmgjøring -> this is Omgjøringsresultat
    is KonverterRevurderingKommando.TilForlengelse -> this is Revurderingsresultat.Forlengelse
}
