package no.nav.tiltakspenger.saksbehandling.benk.infra.routes.dto

import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.periode.PeriodeDTO
import no.nav.tiltakspenger.libs.periode.toDTO
import no.nav.tiltakspenger.saksbehandling.behandling.infra.route.dto.PrioriteringDTO
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurdering
import no.nav.tiltakspenger.saksbehandling.benk.domene.BenkRevurderingResultat
import no.nav.tiltakspenger.saksbehandling.benk.domene.finnGyldigeKommandoer
import no.nav.tiltakspenger.saksbehandling.infra.route.SladdbarVerdi
import no.nav.tiltakspenger.saksbehandling.infra.route.ikkeSladdet
import no.nav.tiltakspenger.saksbehandling.saksbehandler.SaksbehandlerBehandlingKommandoDTO
import no.nav.tiltakspenger.saksbehandling.saksbehandler.tilDTO

enum class BenkRevurderingResultatDTO {
    STANS,
    REVURDERING_INNVILGELSE,
    OMGJØRING,
    OMGJØRING_OPPHØR,
    OMGJØRING_IKKE_VALGT,
    FORLENGELSE,
    UBESTEMT,
}

data class BenkRevurderingDTO(
    override val type: BenkBehandlingstypeDTO = BenkBehandlingstypeDTO.REVURDERING,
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
    val resultat: BenkRevurderingResultatDTO?,
    /** null fram til saksbehandler har valgt vedtaksperioden. */
    val vedtaksperiode: PeriodeDTO?,
    /** null når behandlingen ikke er prioritert. */
    val prioritering: PrioriteringDTO?,
    val gyldigeKommandoer: List<SaksbehandlerBehandlingKommandoDTO>,
) : BenkBehandlingDTO

fun BenkRevurdering.toDTO(
    saksbehandler: Saksbehandler,
    tilgang: BenkTilgangDTO,
    personmarkører: BenkPersonmarkørerDTO,
): BenkRevurderingDTO = BenkRevurderingDTO(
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
    resultat = resultat?.toDTO(),
    vedtaksperiode = vedtaksperiode?.toDTO(),
    prioritering = prioritering?.toDTO(),
    gyldigeKommandoer = finnGyldigeKommandoer(saksbehandler).tilDTO(),
)

private fun BenkRevurderingResultat.toDTO(): BenkRevurderingResultatDTO = when (this) {
    BenkRevurderingResultat.STANS -> BenkRevurderingResultatDTO.STANS
    BenkRevurderingResultat.REVURDERING_INNVILGELSE -> BenkRevurderingResultatDTO.REVURDERING_INNVILGELSE
    BenkRevurderingResultat.OMGJØRING -> BenkRevurderingResultatDTO.OMGJØRING
    BenkRevurderingResultat.OMGJØRING_OPPHØR -> BenkRevurderingResultatDTO.OMGJØRING_OPPHØR
    BenkRevurderingResultat.OMGJØRING_IKKE_VALGT -> BenkRevurderingResultatDTO.OMGJØRING_IKKE_VALGT
    BenkRevurderingResultat.FORLENGELSE -> BenkRevurderingResultatDTO.FORLENGELSE
    BenkRevurderingResultat.UBESTEMT -> BenkRevurderingResultatDTO.UBESTEMT
}

fun BenkRevurderingResultatDTO.tilDomene(): BenkRevurderingResultat = when (this) {
    BenkRevurderingResultatDTO.STANS -> BenkRevurderingResultat.STANS
    BenkRevurderingResultatDTO.REVURDERING_INNVILGELSE -> BenkRevurderingResultat.REVURDERING_INNVILGELSE
    BenkRevurderingResultatDTO.OMGJØRING -> BenkRevurderingResultat.OMGJØRING
    BenkRevurderingResultatDTO.OMGJØRING_OPPHØR -> BenkRevurderingResultat.OMGJØRING_OPPHØR
    BenkRevurderingResultatDTO.OMGJØRING_IKKE_VALGT -> BenkRevurderingResultat.OMGJØRING_IKKE_VALGT
    BenkRevurderingResultatDTO.FORLENGELSE -> BenkRevurderingResultat.FORLENGELSE
    BenkRevurderingResultatDTO.UBESTEMT -> BenkRevurderingResultat.UBESTEMT
}
