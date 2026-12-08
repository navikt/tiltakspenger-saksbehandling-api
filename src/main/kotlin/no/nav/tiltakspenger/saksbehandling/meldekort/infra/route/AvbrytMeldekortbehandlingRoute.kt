package no.nav.tiltakspenger.saksbehandling.meldekort.infra.route

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.NonBlankString.Companion.toNonBlankString
import no.nav.tiltakspenger.libs.ktor.common.ErrorJson
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.ktor.common.withMeldekortId
import no.nav.tiltakspenger.libs.ktor.common.withSakId
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.felles.krevSaksbehandlerRolle
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt.AvbrytMeldekortbehandlingKommando
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.avbryt.KanIkkeAvbryteMeldekortbehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.service.AvbrytMeldekortbehandlingService
import no.nav.tiltakspenger.saksbehandling.sak.infra.routes.toSakDTO
import java.time.Clock

private const val AVBRYT_MELDEKORTBEHANDLING_PATH = "/sak/{sakId}/meldekort/{meldekortId}/avbryt"

/**
 * @param markerMeldekortSomBehandlet Standardverdien `true` gir samme oppførsel som før flagget fantes.
 */
data class AvbrytMeldekortbehandlingBody(
    val begrunnelse: String,
    val markerMeldekortSomBehandlet: Boolean = true,
)

fun Route.avbrytMeldekortbehandlingRoute(
    auditService: AuditService,
    avbrytMeldekortbehandlingService: AvbrytMeldekortbehandlingService,
    tilgangskontrollService: TilgangskontrollService,
    clock: Clock,
) {
    val logger = KotlinLogging.logger {}
    post(AVBRYT_MELDEKORTBEHANDLING_PATH) {
        logger.debug { "Mottatt post-request på '$AVBRYT_MELDEKORTBEHANDLING_PATH' - avbryter meldekortbehandlingen." }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post
        call.withSakId { sakId ->
            call.withMeldekortId { meldekortId ->
                call.withBody<AvbrytMeldekortbehandlingBody> { body ->
                    val correlationId = call.correlationId()
                    krevSaksbehandlerRolle(saksbehandler)
                    tilgangskontrollService.harTilgangTilPersonForSakId(sakId, saksbehandler, token)
                    avbrytMeldekortbehandlingService.avbryt(
                        AvbrytMeldekortbehandlingKommando(
                            sakId = sakId,
                            meldekortId = meldekortId,
                            saksbehandler = saksbehandler,
                            correlationId = correlationId,
                            begrunnelse = body.begrunnelse.toNonBlankString(),
                            markerMeldekortSomBehandlet = body.markerMeldekortSomBehandlet,
                        ),
                    ).fold(
                        {
                            call.respondJson(statusAndValue = it.tilStatusOgErrorJson())
                        },
                        { (sak, behandling) ->
                            auditService.logMedMeldekortId(
                                meldekortId = meldekortId,
                                navIdent = saksbehandler.navIdent,
                                action = AuditLogEvent.Action.UPDATE,
                                contextMessage = "Saksbehandler avbryter meldekortbehandlingen",
                                correlationId = correlationId,
                            )

                            call.respondJson(
                                value = sak.toSakDTO(
                                    saksbehandler = saksbehandler,
                                    clock = clock,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun KanIkkeAvbryteMeldekortbehandling.tilStatusOgErrorJson(): Pair<HttpStatusCode, ErrorJson> {
    return when (this) {
        KanIkkeAvbryteMeldekortbehandling.MåVæreSaksbehandlerForMeldekortet -> HttpStatusCode.BadRequest to ErrorJson(
            "Meldekortbehandlingen tilhører en annen saksbehandler. Overta behandlingen og prøv igjen.",
            "behandlingen_tildelt_annen_saksbehandler",
        )

        KanIkkeAvbryteMeldekortbehandling.MåVæreBeslutterForMeldekortet -> HttpStatusCode.BadRequest to ErrorJson(
            "Meldekortbehandlingen tilhører en annen beslutter. Overta behandlingen og prøv igjen.",
            "behandlingen_tildelt_annen_beslutter",
        )

        is KanIkkeAvbryteMeldekortbehandling.UgyldigStatus -> HttpStatusCode.Conflict to ErrorJson(
            "Meldekortbehandlingen er allerede avsluttet",
            "behandlingen_ikke_under_behandling",
        )
    }
}
