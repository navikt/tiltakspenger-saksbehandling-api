package no.nav.tiltakspenger.saksbehandling.dev.person

import no.nav.tiltakspenger.libs.common.personopplysning.Fnr

/**
 * En ident regnes som syntetisk i dev når sifrene for måned er 32 eller høyere.
 * [Fnr] har allerede nøyaktig 11 siffer, så sifrene kan leses direkte.
 */
fun Fnr.erSyntetisk(): Boolean = verdi.substring(2, 4).toInt() >= 32
