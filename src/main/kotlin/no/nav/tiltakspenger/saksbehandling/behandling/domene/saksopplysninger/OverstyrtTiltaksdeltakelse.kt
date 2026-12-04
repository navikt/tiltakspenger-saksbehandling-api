package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.felles.Begrunnelse
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId

/**
 * Overstyring av én tiltaksdeltakelse som ligger ved siden av registeropplysningene og aldri endrer det som kommer fra registeret.
 * [periode] overstyrer perioden for tiltaksdeltakelsen når den er satt.
 * Når [periode] er null, brukes perioden fra registeret uendret.
 * [bekreftetDeltatt] angir om saksbehandler har bekreftet at brukeren har deltatt på tiltaket.
 */
data class OverstyrtTiltaksdeltakelse(
    val internDeltakelseId: TiltaksdeltakerId,
    val periode: Periode?,
    val bekreftetDeltatt: Boolean,
    val begrunnelse: Begrunnelse,
) {
    init {
        require(periode != null || bekreftetDeltatt) {
            "Overstyring av tiltaksdeltakelse $internDeltakelseId må enten overstyre periode eller bekrefte deltakelse"
        }
    }
}
