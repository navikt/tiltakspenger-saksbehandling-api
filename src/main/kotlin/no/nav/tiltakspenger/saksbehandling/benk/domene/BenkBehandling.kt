package no.nav.tiltakspenger.saksbehandling.benk.domene

import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.klage.domene.KlagebehandlingId
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingId
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Ventestatusen slik benken viser den: er den satt på vent, og i så fall hvorfor og til når.
 *
 * @param frist Fristen saksbehandler har satt.
 * Den er bare til informasjon og styrer ikke når behandlingen tas opp igjen.
 * @param venterTil Tidspunktet en behandling under automatisk behandling venter til, før jobben tar den opp igjen.
 * Finnes bare for rammebehandlinger som er satt på vent.
 */
data class BenkVentestatus(
    val erSattPåVent: Boolean,
    val begrunnelse: String?,
    val frist: LocalDate?,
    val venterTil: LocalDateTime?,
)

/**
 * Prioriteringen av en rammebehandling eller meldekortbehandling slik benken viser den.
 * Prioriterte rader ligger alltid øverst i fanen, uavhengig av valgt sortering.
 */
data class BenkPrioritering(
    val begrunnelse: String,
)

/**
 * Fellesfeltene alle rader i benken har, uavhengig av fane.
 */
data class BenkBehandlingsfelles(
    val sakId: SakId,
    val fnr: Fnr,
    val saksnummer: Saksnummer,
    val startet: LocalDateTime,
    val sistEndret: LocalDateTime,
    val saksbehandler: String?,
    val beslutter: String?,
    val erUnderkjent: Boolean,
    val ventestatus: BenkVentestatus,
)

/**
 * En rad i benken.
 * Hver fane har sin egen radtype, fordi kolonnene fanene viser er ulike.
 */
sealed interface BenkBehandling {
    val felles: BenkBehandlingsfelles

    val fnr: Fnr get() = felles.fnr
}

data class BenkSøknadsbehandling(
    override val felles: BenkBehandlingsfelles,
    val id: RammebehandlingId,
    val status: BenkBehandlingsstatus,
    val søknadstype: BenkSøknadstype,
    val kravtidspunkt: LocalDateTime,
    val resultat: BenkSøknadsbehandlingResultat,
    val vedtaksperiode: Periode?,
    val prioritering: BenkPrioritering?,
) : BenkBehandling

data class BenkRevurdering(
    override val felles: BenkBehandlingsfelles,
    val id: RammebehandlingId,
    val status: BenkBehandlingsstatus,
    val resultat: BenkRevurderingResultat?,
    val vedtaksperiode: Periode?,
    val prioritering: BenkPrioritering?,
) : BenkBehandling

data class BenkMeldekort(
    override val felles: BenkBehandlingsfelles,
    /**
     * Både meldekortbehandlinger og brukers meldekort har [MeldekortId] — brukers meldekort får id-en sin fra meldekort-api.
     * Brukers meldekort samles på én rad per sak, og raden har id-en til det sist mottatte.
     */
    val id: MeldekortId,
    val status: BenkBehandlingsstatus,
    val type: BenkMeldekortType,
    /**
     * Antallet meldeperioder raden dekker som er første innsending.
     * For brukers meldekort er det kjedene der bruker ikke har sendt inn et meldekort før.
     * For meldekortbehandlinger er det meldeperiodene som behandles for første gang.
     */
    val antallFørsteInnsendinger: Int,
    /**
     * Antallet meldeperioder raden dekker som er korrigering.
     * For brukers meldekort er det kjedene der bruker har sendt inn et meldekort før.
     * For meldekortbehandlinger er det meldeperiodene som er behandlet før.
     */
    val antallKorrigeringer: Int,
    /**
     * Kjedene raden dekker, i kronologisk rekkefølge.
     * For brukers meldekort er det alle kjedene i saken med meldekort som venter på behandling.
     * For meldekortbehandlinger er det kjedene behandlingen dekker.
     */
    val meldeperioder: List<Periode>,
    /**
     * null når behandlingen ikke er prioritert.
     * Brukers meldekort er prioritert når det er en korrigering som ikke kunne behandles automatisk, og som må behandles raskt for å rekke utbetalingen.
     */
    val prioritering: BenkPrioritering?,
) : BenkBehandling

data class BenkKlagebehandling(
    override val felles: BenkBehandlingsfelles,
    val id: KlagebehandlingId,
    val status: BenkKlagebehandlingStatus,
    val kravtidspunkt: LocalDateTime,
    val resultat: BenkKlagebehandlingResultat?,
) : BenkBehandling

data class BenkTilbakekreving(
    override val felles: BenkBehandlingsfelles,
    val id: TilbakekrevingId,
    val status: BenkTilbakekrevingStatus,
    val beløp: BigDecimal,
    val kilde: BenkTilbakekrevingKilde,
    val kravgrunnlagPeriode: Periode,
    /** Lenke til behandlingen i tilbakekrevingsløsningen, slik personoversikten bruker den. */
    val url: String,
) : BenkBehandling
