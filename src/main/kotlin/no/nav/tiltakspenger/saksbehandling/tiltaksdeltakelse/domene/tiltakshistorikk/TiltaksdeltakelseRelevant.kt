package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.domene.tiltakshistorikk

import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Arrangør
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse

/**
 * Nå-tilstanden for en tiltaksdeltakelse fra tiltakshistorikk-tjenesten, når den er en deltakelse vi kan tolke.
 * Det er deltakelser i tiltak som gir rett til tiltakspenger, og deltakelser i tiltak som fratar retten (lønnstilskudd), med kjent kildestatus.
 * Andre deltakelser vurderes og lagres ikke.
 */
sealed interface TiltaksdeltakelseRelevant {
    val deltakelse: Tiltaksdeltakelse

    data class GirRett(override val deltakelse: Tiltaksdeltakelse.GirRett) : TiltaksdeltakelseRelevant

    data class FratarRett(override val deltakelse: Tiltaksdeltakelse.FratarRett) : TiltaksdeltakelseRelevant
}

/**
 * Er true når nå-tilstanden er endret siden [forrige] innslag i tiltakshistorikken, eller når det ikke finnes noe forrige innslag.
 * Tittel og arrangør lagres ikke i tiltakshistorikken, og regnes derfor ikke som endringer.
 */
fun TiltaksdeltakelseRelevant.erEndretFra(forrige: TiltaksdeltakelseRelevant?): Boolean =
    forrige == null || utenTittelOgArrangør() != forrige.utenTittelOgArrangør()

/** Nå-tilstanden slik den lagres i tiltakshistorikken, uten stedsinformasjonen tittel og arrangør. */
fun TiltaksdeltakelseRelevant.utenTittelOgArrangør(): TiltaksdeltakelseRelevant {
    val ukjentArrangør = Arrangør(hovedenhet = null, underenhet = null)
    return when (this) {
        is TiltaksdeltakelseRelevant.GirRett -> TiltaksdeltakelseRelevant.GirRett(
            when (val deltakelse = deltakelse) {
                is Tiltaksdeltakelse.GirRett.MedPeriode -> deltakelse.copy(tittel = null, arrangør = ukjentArrangør)
                is Tiltaksdeltakelse.GirRett.UtenPeriode -> deltakelse.copy(tittel = null, arrangør = ukjentArrangør)
            },
        )

        is TiltaksdeltakelseRelevant.FratarRett -> TiltaksdeltakelseRelevant.FratarRett(deltakelse.copy(tittel = null, arrangør = ukjentArrangør))
    }
}
