package no.nav.tiltakspenger.saksbehandling.behandling.domene.konverter

import no.nav.tiltakspenger.saksbehandling.behandling.domene.Revurdering
import no.nav.tiltakspenger.saksbehandling.sak.Sak
import no.nav.tiltakspenger.saksbehandling.statistikk.Statistikkhendelser

/**
 * Resultatet av [konverterRevurdering].
 *
 * @param bleTildelt Om revurderingen var klar til behandling og ble tildelt saksbehandleren i samme handling.
 * @param statistikkhendelser Hendelsene fra tildelingen, og tom når revurderingen allerede var tildelt.
 */
data class KonvertertRevurdering(
    val sak: Sak,
    val revurdering: Revurdering,
    val statistikkhendelser: Statistikkhendelser,
    val bleTildelt: Boolean,
)
