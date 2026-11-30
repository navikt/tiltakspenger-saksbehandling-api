package no.nav.tiltakspenger.saksbehandling.dev.person

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.felles.loggFeil
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre

/**
 * Sperre i dev som bare slipper gjennom et oppslag når alle identene i det er syntetiske.
 * Sakens ident kontrolleres før PDL kalles, slik at en ekte ident aldri sendes videre.
 * Deretter må sakens nåværende og alle historiske identer fra PDL være syntetiske, siden lagrede opplysninger kan stamme fra en historisk ident.
 * Vanlige logger og feilsvar inneholder ingen identer.
 */
class SyntetiskIdentSperre(private val personService: PersonService) {
    private val logger = KotlinLogging.logger {}

    sealed interface Feil {
        /** Minst én av identene er ikke syntetisk. */
        data object IkkeSyntetiskIdent : Feil

        /** Identene kunne ikke hentes fra PDL, og oppslaget skal stanses. */
        class KunneIkkeHenteIdenter(val årsak: KunneIkkeHenteFødselsnumre) : Feil
    }

    /**
     * @param saksident Fødselsnummeret saken står på, og som historikken hentes for.
     * @param loggkontekst Beskriver oppslaget i loggen når PDL feiler.
     * @return Sakens nåværende og historiske identer når alle er syntetiske.
     */
    suspend fun kontroller(saksident: Fnr, loggkontekst: String): Either<Feil, Fødselsnumre> {
        if (!saksident.erSyntetisk()) {
            return Feil.IkkeSyntetiskIdent.left()
        }
        val fødselsnumre = personService.hentNåværendeOgHistoriskeFnr(saksident).getOrElse { feil ->
            feil.loggFeil(logger, Sikkerlogg, loggkontekst)
            return Feil.KunneIkkeHenteIdenter(feil).left()
        }
        if (fødselsnumre.alle.any { !it.erSyntetisk() }) {
            return Feil.IkkeSyntetiskIdent.left()
        }
        return fødselsnumre.right()
    }
}

/**
 * En ident regnes som syntetisk i dev når sifrene for måned er 32 eller høyere.
 * [Fnr] har allerede nøyaktig 11 siffer, så sifrene kan leses direkte.
 */
fun Fnr.erSyntetisk(): Boolean = verdi.substring(2, 4).toInt() >= 32
