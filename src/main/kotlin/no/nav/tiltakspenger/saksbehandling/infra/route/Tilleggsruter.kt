package no.nav.tiltakspenger.saksbehandling.infra.route

import io.ktor.server.routing.Route

/** Ruter et image registrerer i tillegg til de felles rutene, for eksempel utviklingsimaget. */
interface Tilleggsruter {
    fun registrer(route: Route)
}
