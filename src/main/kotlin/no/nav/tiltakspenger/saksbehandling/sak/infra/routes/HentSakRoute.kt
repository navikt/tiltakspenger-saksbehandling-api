package no.nav.tiltakspenger.saksbehandling.sak.infra.routes

import arrow.core.Either
import arrow.core.getOrElse
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.ktor.common.respond400BadRequest
import no.nav.tiltakspenger.libs.ktor.common.respond404NotFound
import no.nav.tiltakspenger.libs.ktor.common.respondJson
import no.nav.tiltakspenger.libs.ktor.common.withBody
import no.nav.tiltakspenger.libs.texas.TexasPrincipalInternal
import no.nav.tiltakspenger.libs.texas.saksbehandler
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.infra.autoriserteBrukerroller
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.infra.route.Standardfeil
import no.nav.tiltakspenger.saksbehandling.infra.route.correlationId
import no.nav.tiltakspenger.saksbehandling.infra.route.harPersoninnsyn
import no.nav.tiltakspenger.saksbehandling.infra.route.loggOgSvarFeil
import no.nav.tiltakspenger.saksbehandling.person.infra.route.FnrDTO
import no.nav.tiltakspenger.saksbehandling.sak.Sak

/**
 * Brukes i hovedsak til å slå opp sak på fnr fra frontend, men vi støtter også søk på saksnummer eller sak-id.
 * Svaret er bare saksnummeret, som frontend bruker til å hente saken.
 * Søk på et historisk fnr gir saken som ligger på personens gjeldende fnr i PDL, og da er [SakSøketreffDTO.treffPåHistoriskFnr] true.
 * Hver søketype har sin egen feilkode når saken ikke finnes, og en søketekst som ikke er noen av dem gir 400.
 */
fun Route.søkFnrSaksnummerOgSakIdRoute(
    sakService: SakService,
    auditService: AuditService,
    tilgangskontrollService: TilgangskontrollService,
) {
    val logger = KotlinLogging.logger {}

    post(SAK_PATH) {
        logger.debug { "Mottatt post-request på $SAK_PATH" }
        val token = call.principal<TexasPrincipalInternal>()?.token ?: return@post
        val saksbehandler = call.saksbehandler(autoriserteBrukerroller()) ?: return@post
        call.withBody<FnrDTO> { body ->
            val søk = body.fnr.tilSøk()

            val sak: Sak = when (søk) {
                null -> {
                    call.respond400BadRequest(
                        melding = "Søket må være et fødselsnummer (11 siffer), et saksnummer eller en sak-id",
                        kode = "ugyldig_søk",
                    )
                    return@withBody
                }

                is Søk.PåFnr -> {
                    if (!harPersoninnsyn(saksbehandler)) {
                        call.respond400BadRequest(
                            melding = "Rollen din har ikke innsyn i personopplysninger, og skal ikke kunne søke opp fødselsnummer. Bruk saksnummer eller sak-id for å hente sak.",
                            kode = "mangler_tilgang_personinnsyn",
                        )
                        return@withBody
                    }
                    val funnet = sakService.hentForFnrInkludertHistoriske(søk.fnr).getOrElse { feil ->
                        call.loggOgSvarFeil(
                            logger = logger,
                            operasjon = "Søk på sak med fødselsnummer",
                            feil = feil,
                            statusOgErrorJson = HttpStatusCode.InternalServerError to Standardfeil.serverfeil(),
                            kontekst = "correlationId: ${call.correlationId()}",
                        )
                        return@withBody
                    }
                    if (funnet == null) {
                        call.respond404NotFound(melding = "Fant ingen sak for fødselsnummeret", kode = "fant_ikke_sak_for_fnr")
                        return@withBody
                    }
                    funnet
                }

                is Søk.PåSakId -> Either.catchOrThrow<IkkeFunnetException, Sak> { sakService.hentForSakId(søk.sakId) }.getOrElse {
                    call.respond404NotFound(melding = "Fant ingen sak med sak-id'en", kode = "fant_ikke_sak_id")
                    return@withBody
                }

                is Søk.PåSaksnummer -> Either.catchOrThrow<IkkeFunnetException, Sak> { sakService.hentForSaksnummer(søk.saksnummer) }.getOrElse {
                    call.respond404NotFound(melding = "Fant ingen sak med saksnummeret", kode = "fant_ikke_saksnummer")
                    return@withBody
                }
            }

            val correlationId = call.correlationId()
            val fnr = sak.fnr

            tilgangskontrollService.harTilgangTilPerson(fnr, token, saksbehandler)

            auditService.logMedBrukerId(
                brukerId = fnr,
                navIdent = saksbehandler.navIdent,
                action = AuditLogEvent.Action.SEARCH,
                contextMessage = "Søker opp alle sakene til brukeren",
                correlationId = correlationId,
            )

            call.respondJson(
                value = SakSøketreffDTO(
                    saksnummer = sak.saksnummer.verdi,
                    treffPåHistoriskFnr = søk is Søk.PåFnr && søk.fnr != sak.fnr,
                ),
            )
        }
    }
}

private sealed interface Søk {
    data class PåFnr(val fnr: Fnr) : Søk

    data class PåSakId(val sakId: SakId) : Søk

    data class PåSaksnummer(val saksnummer: Saksnummer) : Søk
}

/** Gir null når søketeksten verken er et fødselsnummer, en sak-id eller et saksnummer. */
private fun String.tilSøk(): Søk? =
    Either.catch { Søk.PåFnr(Fnr.fromString(this)) }.getOrNull()
        ?: Either.catch { Søk.PåSakId(SakId.fromString(this)) }.getOrNull()
        ?: Either.catch { Søk.PåSaksnummer(Saksnummer(this)) }.getOrNull()
