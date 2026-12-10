package no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto

import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.periode.PeriodeDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.PrioriteringDTO
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekort
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortInnsendingstype
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortKategori
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkMeldekortType
import no.nav.tiltakspenger.saksbehandling.benk.domene.finnGyldigeKommandoer
import no.nav.tiltakspenger.saksbehandling.infra.route.SladdbarVerdi
import no.nav.tiltakspenger.saksbehandling.infra.route.ikkeSladdet
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommandoDTO
import no.nav.tiltakspenger.saksbehandling.saksbehandler.tilDTO

/**
 * Filterverdien for kategorien i meldekortfanen.
 * Til forskjell fra [BenkBehandlingstypeDTO], som er radens type ut, skiller filteret bare ut meldekortene til etterkontroll.
 * TODO: Fjernes sammen med [BenkMeldekortKategori].
 */
enum class BenkMeldekortKategoriDTO {
    MELDEKORT_OG_BEHANDLINGER,
    MELDEKORT_TIL_ETTERKONTROLL,
}

/** Filterverdien for om raden har meldeperioder som er første innsending eller korrigering. */
enum class BenkMeldekortInnsendingstypeDTO {
    FØRSTE_INNSENDING,
    KORRIGERING,
}

data class BenkMeldekortDTO(
    override val type: BenkBehandlingstypeDTO,
    override val id: String,
    override val sakId: SladdbarVerdi<String>,
    override val fnr: SladdbarVerdi<String>,
    override val saksnummer: SladdbarVerdi<String>,
    override val startet: String,
    override val sistEndret: String,
    override val saksbehandler: String?,
    override val beslutter: String?,
    override val erUnderkjent: Boolean,
    override val ventestatus: BenkVentestatusDTO,
    override val tilgang: BenkTilgangDTO,
    override val personmarkører: BenkPersonmarkørerDTO,
    val status: BenkBehandlingsstatusDTO,
    /** Antallet meldeperioder på raden som er første innsending, se [BenkMeldekort.antallFørsteInnsendinger]. */
    val antallFørsteInnsendinger: Int,
    /** Antallet meldeperioder på raden som er korrigering, se [BenkMeldekort.antallKorrigeringer]. */
    val antallKorrigeringer: Int,
    val meldeperioder: List<PeriodeDTO>,
    /** null når behandlingen ikke er prioritert. */
    val prioritering: PrioriteringDTO?,
    val gyldigeKommandoer: List<SaksbehandlerBehandlingKommandoDTO>,
) : BenkBehandlingDTO

fun BenkMeldekort.toDTO(
    saksbehandler: Saksbehandler,
    tilgang: BenkTilgangDTO,
    personmarkører: BenkPersonmarkørerDTO,
): BenkMeldekortDTO = BenkMeldekortDTO(
    id = id.toString(),
    sakId = felles.sakId.toString().ikkeSladdet(),
    fnr = felles.fnr.verdi.ikkeSladdet(),
    saksnummer = felles.saksnummer.verdi.ikkeSladdet(),
    startet = felles.startet.toString(),
    sistEndret = felles.sistEndret.toString(),
    saksbehandler = felles.saksbehandler,
    beslutter = felles.beslutter,
    erUnderkjent = felles.erUnderkjent,
    ventestatus = felles.ventestatus.toDTO(),
    tilgang = tilgang,
    personmarkører = personmarkører,
    status = status.toDTO(),
    type = type.toDTO(),
    antallFørsteInnsendinger = antallFørsteInnsendinger,
    antallKorrigeringer = antallKorrigeringer,
    meldeperioder = meldeperioder.map { PeriodeDTO(it.fraOgMed.toString(), it.tilOgMed.toString()) },
    prioritering = prioritering?.toDTO(),
    gyldigeKommandoer = finnGyldigeKommandoer(saksbehandler).tilDTO(),
)

private fun BenkMeldekortType.toDTO(): BenkBehandlingstypeDTO = when (this) {
    BenkMeldekortType.MELDEKORTBEHANDLING -> BenkBehandlingstypeDTO.MELDEKORTBEHANDLING
    BenkMeldekortType.UBEHANDLET_MELDEKORT -> BenkBehandlingstypeDTO.UBEHANDLET_MELDEKORT
    BenkMeldekortType.MELDEKORT_TIL_ETTERKONTROLL -> BenkBehandlingstypeDTO.MELDEKORT_TIL_ETTERKONTROLL
}

fun BenkMeldekortKategoriDTO.tilDomene(): BenkMeldekortKategori = when (this) {
    BenkMeldekortKategoriDTO.MELDEKORT_OG_BEHANDLINGER -> BenkMeldekortKategori.MELDEKORT_OG_BEHANDLINGER
    BenkMeldekortKategoriDTO.MELDEKORT_TIL_ETTERKONTROLL -> BenkMeldekortKategori.MELDEKORT_TIL_ETTERKONTROLL
}

fun BenkMeldekortInnsendingstypeDTO.tilDomene(): BenkMeldekortInnsendingstype = when (this) {
    BenkMeldekortInnsendingstypeDTO.FØRSTE_INNSENDING -> BenkMeldekortInnsendingstype.FØRSTE_INNSENDING
    BenkMeldekortInnsendingstypeDTO.KORRIGERING -> BenkMeldekortInnsendingstype.KORRIGERING
}
