package no.nav.tiltakspenger.saksbehandling.dev.utbetaling.service

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.Saksbehandler
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditLogEvent
import no.nav.tiltakspenger.saksbehandling.auditlog.AuditService
import no.nav.tiltakspenger.saksbehandling.auth.tilgangskontroll.TilgangskontrollService
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.behandling.service.sak.SakService
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.felles.loggFeil
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.KunneIkkeHenteUtbetalingsoversikt
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Oppslagsperiodetype
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.RegistrertUtbetaling
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Utbetalingsoversiktgrunnlag
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.Utbetalingsoversiktklient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.utbetalingsoversikt.utbetalinger

/**
 * Henter utbetaldata for en sak i dev.
 * Persontilgangen kontrolleres og oppslaget auditeres på sakens fnr før identene hentes fra PDL.
 * Sakens fnr og alle historiske identer må være syntetiske før utbetaldata hentes, ellers avvises hele oppslaget.
 * Oppslaget filtrerer på posteringsdato i den forespurte perioden og avgrenser ytelsene til sakens behandlingsgrunnlagsperioder.
 */
class UtbetaldataService(
    private val sakService: SakService,
    private val auditService: AuditService,
    private val personService: PersonService,
    private val utbetalingsoversiktklient: Utbetalingsoversiktklient,
    private val tilgangskontrollService: TilgangskontrollService,
) {
    private val logger = KotlinLogging.logger {}

    /** Den som gjør oppslaget, med identen auditloggen bruker. */
    sealed interface Aktør {
        val auditIdent: String

        /** Applikasjonen auditeres med klient-ID-en fra det verifiserte tokenet. */
        data class Applikasjon(val klientId: String) : Aktør {
            override val auditIdent: String get() = klientId
        }

        /** Saksbehandlerens eget verifiserte token brukes til å kontrollere persontilgang. */
        class Saksbehandleraktør(val saksbehandler: Saksbehandler, val token: String) : Aktør {
            override val auditIdent: String get() = saksbehandler.navIdent
        }
    }

    sealed interface Feil {
        data object SakIkkeFunnet : Feil

        /** Minst én av identene er ikke syntetisk, og identen skal ikke vises i logg eller feilsvar. */
        data object IkkeSyntetiskIdent : Feil

        data class KunneIkkeHenteIdenter(val årsak: KunneIkkeHenteFødselsnumre) : Feil

        data class KunneIkkeHenteUtbetaldata(val årsak: KunneIkkeHenteUtbetalingsoversikt) : Feil
    }

    data class Resultat(val periodetype: Oppslagsperiodetype, val utbetalinger: List<RegistrertUtbetaling>)

    suspend fun hent(
        saksnummer: Saksnummer,
        aktør: Aktør,
        periode: Periode,
        correlationId: CorrelationId,
    ): Either<Feil, Resultat> {
        val sak = try {
            sakService.hentForSaksnummer(saksnummer)
        } catch (_: IkkeFunnetException) {
            return Feil.SakIkkeFunnet.left()
        }
        if (aktør is Aktør.Saksbehandleraktør) {
            tilgangskontrollService.harTilgangTilPerson(sak.fnr, aktør.token, aktør.saksbehandler)
        }
        auditService.logMedBrukerId(
            brukerId = sak.fnr,
            navIdent = aktør.auditIdent,
            action = AuditLogEvent.Action.ACCESS,
            contextMessage = "Henter utbetaldata for saken",
            correlationId = correlationId,
        )
        if (!sak.fnr.erSyntetisk()) {
            return Feil.IkkeSyntetiskIdent.left()
        }
        val fødselsnumre = personService.hentNåværendeOgHistoriskeFnr(sak.fnr).getOrElse { feil ->
            feil.loggFeil(logger, Sikkerlogg, "Ved henting av identer til oppslag av utbetaldata i dev")
            return Feil.KunneIkkeHenteIdenter(feil).left()
        }
        if (fødselsnumre.alle.any { !it.erSyntetisk() }) {
            return Feil.IkkeSyntetiskIdent.left()
        }
        val periodetype = Oppslagsperiodetype.UTBETALINGSPERIODE
        if (sak.behandlingsgrunnlagsperioder == null) {
            return Resultat(periodetype, emptyList()).right()
        }
        val oversikt = utbetalingsoversiktklient.hent(
            Utbetalingsoversiktgrunnlag.forSak(sak, fødselsnumre),
            periode,
            periodetype,
            correlationId,
        ).getOrElse { feil ->
            feil.loggFeil(logger, Sikkerlogg, "Ved oppslag av utbetaldata i dev")
            return Feil.KunneIkkeHenteUtbetaldata(feil).left()
        }
        return Resultat(periodetype, oversikt.utbetalinger).right()
    }
}

/**
 * En ident regnes som syntetisk i dev når sifrene for måned er 32 eller høyere.
 * [Fnr] har allerede nøyaktig 11 siffer, så sifrene kan leses direkte.
 */
private fun Fnr.erSyntetisk(): Boolean = verdi.substring(2, 4).toInt() >= 32
