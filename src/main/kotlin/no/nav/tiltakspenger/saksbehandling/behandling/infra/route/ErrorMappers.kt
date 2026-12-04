package no.nav.tiltakspenger.saksbehandling.behandling.infra.route

import io.ktor.http.HttpStatusCode
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.saksbehandling.behandling.domene.UgyldigInnvilgelsesperiode
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeForlenge
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeOppdatereBehandling
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeOppdatereOmgjøring
import no.nav.tiltakspenger.saksbehandling.behandling.domene.oppdater.KanIkkeReversereOpphør
import no.nav.tiltakspenger.saksbehandling.infra.route.Standardfeil

/**
 * Feilresponsen til saksbehandler når et annet vedtak har omgjort de samme periodene etter at omgjøringen sist ble oppdatert.
 * Saksbehandler eier behandlingen på dette steget og kan rette vedtaksperioden selv.
 */
val omgjøringsgrunnlagetErEndretForSaksbehandler: Pair<HttpStatusCode, ErrorJson> = HttpStatusCode.BadRequest to ErrorJson(
    "Et annet vedtak har endret grunnlaget for omgjøringen. Vedtaksperioden må oppdateres før behandlingen kan sendes til beslutning.",
    "omgjøringsgrunnlaget_er_endret",
)

/**
 * Samme feil sett fra beslutter ved iverksetting.
 * Beslutter kan ikke endre vedtaksperioden selv og må sende behandlingen tilbake.
 */
val omgjøringsgrunnlagetErEndretForBeslutter: Pair<HttpStatusCode, ErrorJson> = HttpStatusCode.BadRequest to ErrorJson(
    "Et annet vedtak har endret grunnlaget for omgjøringen. Behandlingen må sendes tilbake til saksbehandler for oppdatering av vedtaksperioden.",
    "omgjøringsgrunnlaget_er_endret",
)

fun KanIkkeOppdatereBehandling.tilStatusOgErrorJson(): Pair<HttpStatusCode, ErrorJson> = when (this) {
    is KanIkkeOppdatereBehandling.BehandlingenEiesAvAnnenSaksbehandler -> HttpStatusCode.BadRequest to Standardfeil.behandlingenEiesAvAnnenSaksbehandler(
        this.eiesAvSaksbehandler,
    )

    KanIkkeOppdatereBehandling.MåVæreUnderBehandling -> HttpStatusCode.BadRequest to ErrorJson(
        "Behandlingen er ikke i status 'UNDER_BEHANDLING' for å utføre handlingen",
        "behandlingen_er_ikke_i_status_under_behandling",
    )

    KanIkkeOppdatereBehandling.InnvilgelsesperiodenOverlapperMedUtbetaltPeriode -> HttpStatusCode.BadRequest to ErrorJson(
        "Innvilgelsesperioden overlapper med en eller flere utbetalingsperioder",
        "innvilgelsesperioden_overlapper_med_utbetalingsperiode",
    )

    KanIkkeOppdatereBehandling.ErPaVent -> HttpStatusCode.BadRequest to ErrorJson(
        "Behandlingen er satt på vent",
        "behandlingen_er_pa_vent",
    )

    KanIkkeOppdatereBehandling.FeilResultattype -> HttpStatusCode.BadRequest to ErrorJson(
        "Behandlingen kan ikke oppdateres med dette resultatet",
        "feil_resultattype",
    )

    KanIkkeOppdatereBehandling.KanIkkeOpphøre -> HttpStatusCode.BadRequest to ErrorJson(
        "Denne behandlingstypen støtter ikke opphør",
        "kan_ikke_opphøre",
    )

    is KanIkkeOppdatereBehandling.UgyldigPeriodeForStans -> HttpStatusCode.BadRequest to ErrorJson(
        "Ugyldig periode for stans: ${this.årsak}",
        "ugyldig_periode_for_stans",
    )

    KanIkkeOppdatereOmgjøring.MåOmgjøreMinstEttVedtak -> HttpStatusCode.BadRequest to ErrorJson(
        "Må omgjøre minst ett vedtak",
        "må_omgjøre_minst_ett_vedtak",
    )

    KanIkkeOppdatereOmgjøring.VedtaksperiodeMåInneholdeInnvilgelsesperiodene -> HttpStatusCode.BadRequest to ErrorJson(
        "Vedtaksperioden må inneholde alle innvilgelsesperiodene",
        "vedtaksperiode_må_inneholde_innvilgelsesperiodene",
    )

    is KanIkkeOppdatereOmgjøring.UgyldigPeriodeForOpphør -> HttpStatusCode.BadRequest to ErrorJson(
        "Ugyldig periode for opphør: ${this.årsak}",
        "ugyldig_periode_for_opphør",
    )

    is KanIkkeOppdatereOmgjøring.MåHaFritekstForValgteHjemler -> HttpStatusCode.BadRequest to ErrorJson(
        "For valgt hjemmel må vedtaket begrunnes med fritekst: ${this.hjemler}",
        "valgte_hjemler_krever_fritekst",
    )

    KanIkkeForlenge.VedtaketKanIkkeLengerForlenges -> HttpStatusCode.Conflict to ErrorJson(
        "Vedtaket som forlenges, kan ikke lenger forlenges fra samme dato. Forlengelsen må avbrytes og startes på nytt.",
        "vedtaket_kan_ikke_lenger_forlenges",
    )

    is KanIkkeForlenge.MåStarte -> HttpStatusCode.BadRequest to ErrorJson(
        "Forlengelsen må starte ${this.fraOgMed}, som er den første dagen som forlenges",
        "forlengelse_må_starte_første_dag_som_forlenges",
    )

    is KanIkkeForlenge.MåForlengesSammenhengendeFra -> HttpStatusCode.BadRequest to ErrorJson(
        "Tiltaksdeltakelsen ${this.tiltaksdeltakerId} må forlenges sammenhengende fra ${this.forlengesFraOgMed}, som er dagen etter at den sist var innvilget i vedtaket",
        "tiltaksdeltakelsen_må_forlenges_sammenhengende",
    )

    is KanIkkeForlenge.MåVidereføreVedtaket -> HttpStatusCode.BadRequest to ErrorJson(
        "Forlengelsen må videreføre innvilgelsen av tiltaksdeltakelsen ${this.tiltaksdeltakerId} i ${this.periode} fra vedtaket som forlenges",
        "forlengelse_må_videreføre_vedtaket",
    )

    is KanIkkeForlenge.MåVidereføreBarnetillegget -> HttpStatusCode.BadRequest to ErrorJson(
        "Forlengelsen må videreføre barnetillegget i ${this.periode} fra vedtaket som forlenges",
        "forlengelse_må_videreføre_barnetillegget",
    )

    is KanIkkeForlenge.KanIkkeHaHull -> HttpStatusCode.BadRequest to ErrorJson(
        "Forlengelsen ${this.forlengelsesperiode} kan ikke ha hull",
        "forlengelse_kan_ikke_ha_hull",
    )

    KanIkkeForlenge.KanIkkeHaReversertOpphør -> HttpStatusCode.BadRequest to ErrorJson(
        "En forlengelse kan ikke ha reversert opphør",
        "forlengelse_kan_ikke_ha_reversert_opphør",
    )

    is KanIkkeForlenge.OverlapperAndreVedtak -> HttpStatusCode.BadRequest to ErrorJson(
        "Forlengelsen ${this.forlengelsesperiode} overlapper andre vedtak",
        "forlengelse_overlapper_andre_vedtak",
    )

    is KanIkkeForlenge.TiltaksdeltakelsenKanIkkeForlenges -> HttpStatusCode.BadRequest to ErrorJson(
        "Vedtaket kan ikke forlenges for tiltaksdeltakelsen ${this.tiltaksdeltakerId}",
        "tiltaksdeltakelsen_kan_ikke_forlenges",
    )

    is KanIkkeForlenge.TiltaksdeltakelsenDekkerIkkeForlengelsen -> HttpStatusCode.BadRequest to ErrorJson(
        "Tiltaksdeltakelsen dekker ikke hele perioden ${this.periode} den forlenges for",
        "tiltaksdeltakelsen_dekker_ikke_forlengelsen",
    )

    is KanIkkeForlenge.UgyldigBarnetillegg -> HttpStatusCode.BadRequest to Standardfeil.ugyldigBarnetillegg(this.feil.melding)

    KanIkkeOppdatereBehandling.UgyldigeMeldeperioderHelg -> HttpStatusCode.Conflict to ErrorJson(
        "Behandlingen har meldeperioder med kun rett i helg, men saken er ikke markert for melding på helgedager",
        "ugyldige_meldeperioder_for_helg",
    )

    KanIkkeOppdatereBehandling.InnvilgelsesperiodeHarIngenOverlappMedTiltaksdeltakelserFraSaksopplysninger -> HttpStatusCode.BadRequest to ErrorJson(
        "Innvilgelsesperiode har ingen overlapp med tiltaksdeltakelser fra saksopplysninger",
        "innvilgelsesperiode_har_ingen_overlapp_med_tiltaksdeltakelser_fra_saksopplysninger",
    )

    is KanIkkeOppdatereBehandling.InnvilgelsenPasserIkkeMedTiltaksdeltakelsene -> HttpStatusCode.BadRequest to innvilgelsenPasserIkkeMedTiltaksdeltakelsene(this.ugyldigePerioder)

    KanIkkeReversereOpphør.KunVedOmgjøring -> HttpStatusCode.BadRequest to ErrorJson(
        "Reversert opphør kan bare innvilges ved omgjøring",
        "reversert_opphør_kun_ved_omgjøring",
    )

    is KanIkkeReversereOpphør.PeriodeneKanIkkeReverseres -> HttpStatusCode.BadRequest to ErrorJson(
        "Periodene er ikke innenfor den opphørte delen av en tidligere innvilgelse for tiltaksdeltakelsen: ${
            this.perioder.joinToString("; ") { "${it.periode} (${it.internDeltakelseId})" }
        }",
        "perioden_kan_ikke_reverseres",
    )
}

fun innvilgelsenPasserIkkeMedTiltaksdeltakelsene(ugyldigePerioder: List<UgyldigInnvilgelsesperiode>) = ErrorJson(
    "Innvilgelsen passer ikke med tiltaksdeltakelsene i saksopplysningene: ${ugyldigePerioder.joinToString("; ") { it.beskrivelse() }}",
    "innvilgelsen_passer_ikke_med_tiltaksdeltakelsene",
)
