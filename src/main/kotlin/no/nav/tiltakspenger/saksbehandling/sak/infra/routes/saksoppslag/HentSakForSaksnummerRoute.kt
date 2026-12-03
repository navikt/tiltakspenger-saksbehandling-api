package no.nav.tiltakspenger.saksbehandling.sak.infra.routes.saksoppslag

import arrow.core.getOrElse
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.infra.route.RutetilgangService
import no.nav.tiltakspenger.saksbehandling.infra.route.withSaksnummer
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.SAK_PATH

fun Route.hentSakForSaksnummerRoute(
    sakService: SakService,
    rutetilgangService: RutetilgangService,
) {
    val sti = "$SAK_PATH/{saksnummer}"
    val logger = KotlinLogging.logger {}
    get(sti) {
        logger.debug { "Mottatt get-request på $sti" }
        val aktør = rutetilgangService.saksoppslagsaktør(call).getOrElse {
            call.respondJson(statusAndValue = it)
            return@get
        }
        call.withSaksnummer { saksnummer ->
            val sak = try {
                sakService.hentForSaksnummer(saksnummer)
            } catch (_: IkkeFunnetException) {
                logger.warn { "Fant ikke sak med saksnummer $saksnummer" }
                call.respond(HttpStatusCode.NotFound, "Fant ikke sak med saksnummer $saksnummer")
                return@withSaksnummer
            }

            call.respondJson(value = rutetilgangService.saksoppslag(call, aktør, sak))
        }
    }
}
