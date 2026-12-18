package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

/**
 * Svaret på søk etter sak.
 * Inneholder bare det frontend trenger for å navigere til saken, som hentes med eget kall.
 * Saksnummeret er ikke en personopplysning, så svaret trenger ingen sladding.
 *
 * @property treffPåHistoriskFnr True når det ble søkt på et historisk fødselsnummer, og saken ligger på personens gjeldende.
 * Bare søk på fødselsnummer kan gi true, og det krever personinnsyn.
 */
data class SakSøketreffDTO(
    val saksnummer: String,
    val treffPåHistoriskFnr: Boolean,
)
