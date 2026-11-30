package no.nav.tiltakspenger.saksbehandling.dev.person.infra.route

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.server.application.ApplicationCall
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.ktor.common.respond403Forbidden
import no.nav.tiltakspenger.libs.ktor.common.respond500InternalServerError
import no.nav.tiltakspenger.saksbehandling.dev.person.SyntetiskIdentSperre
import no.nav.tiltakspenger.saksbehandling.dev.person.erSyntetisk
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId

private val logger = KotlinLogging.logger {}

/**
 * Kjører [SyntetiskIdentSperre] for et oppslag i dev og svarer selv når sperren slår til.
 * Feilsvarene er de samme som på utbetaldataruten: 403 når en ident ikke er syntetisk og 500 når PDL feiler, uten identer i logg eller svar.
 *
 * @param operasjon Navnet på oppslaget i loggen.
 * @return true når oppslaget kan svare, og false når kallet allerede er besvart.
 */
suspend fun ApplicationCall.kontrollerSyntetiskeIdenter(
    sperre: SyntetiskIdentSperre,
    saksident: Fnr,
    operasjon: String,
): Boolean {
    val feil = sperre.kontroller(saksident, "Ved henting av identer til $operasjon i dev").leftOrNull() ?: return true
    when (feil) {
        SyntetiskIdentSperre.Feil.IkkeSyntetiskIdent -> avvisIkkeSyntetiskIdent(operasjon)

        is SyntetiskIdentSperre.Feil.KunneIkkeHenteIdenter -> {
            respond500InternalServerError(melding = "Feil ved kall mot PDL", kode = "feil_ved_kall_mot_pdl")
        }
    }
    return false
}

/**
 * Kontrollerer at [fnr] er syntetisk før sak eller PDL slås opp, og svarer med samme 403 som [kontrollerSyntetiskeIdenter] ved brudd.
 *
 * @param operasjon Navnet på oppslaget i loggen.
 * @return true når oppslaget kan fortsette, og false når kallet allerede er besvart.
 */
suspend fun ApplicationCall.kontrollerSyntetiskFnr(
    fnr: Fnr,
    operasjon: String,
): Boolean {
    if (fnr.erSyntetisk()) return true
    avvisIkkeSyntetiskIdent(operasjon)
    return false
}

private suspend fun ApplicationCall.avvisIkkeSyntetiskIdent(operasjon: String) {
    logger.warn { "Avviste $operasjon fordi minst én ident ikke er syntetisk, correlationId=${correlationId()}" }
    respond403Forbidden(
        melding = "Oppslaget krever at sakens fødselsnummer og alle historiske identer er syntetiske.",
        kode = "ikke_syntetisk_ident",
    )
}
