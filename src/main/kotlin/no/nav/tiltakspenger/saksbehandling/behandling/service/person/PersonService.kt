package no.nav.tiltakspenger.saksbehandling.behandling.service.person

import arrow.core.Either
import io.github.oshai.kotlinlogging.KotlinLogging
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.RammebehandlingId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.libs.common.Saksnummer
import no.nav.tiltakspenger.libs.common.SøknadId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.logging.Sikkerlogg
import no.nav.tiltakspenger.libs.logging.maskert
import no.nav.tiltakspenger.libs.personklient.infra.pdl.dto.ForelderBarnRelasjon
import no.nav.tiltakspenger.saksbehandling.behandling.domene.PersonRepo
import no.nav.tiltakspenger.saksbehandling.felles.exceptions.IkkeFunnetException
import no.nav.tiltakspenger.saksbehandling.person.EnkelPerson
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.Navn
import no.nav.tiltakspenger.saksbehandling.person.PersonKlient

class PersonService(
    private val personRepo: PersonRepo,
    private val personClient: PersonKlient,
) {
    val logger = KotlinLogging.logger {}

    fun hentFnrForRammebehandlingId(behandlingId: RammebehandlingId): Fnr = personRepo.hentFnrForRammebehandlingId(behandlingId)

    fun hentFnrForSakId(sakId: SakId): Fnr {
        return personRepo.hentFnrForSakId(sakId)
            ?: throw IkkeFunnetException("Fant ikke fnr på sakId: $sakId")
    }

    fun hentFnrForSaksnummer(saksnummer: Saksnummer): Fnr {
        return personRepo.hentFnrForSaksnummer(saksnummer)
            ?: throw IkkeFunnetException("Fant ikke fnr for saksnummer: $saksnummer")
    }

    fun hentFnrForMeldekortId(meldekortId: MeldekortId): Fnr {
        return personRepo.hentFnrForMeldekortId(meldekortId)
            ?: throw IkkeFunnetException("Fant ikke fnr på meldekortId: $meldekortId")
    }

    fun hentFnrForSøknadId(søknadId: SøknadId): Fnr {
        return personRepo.hentFnrForSøknadId(søknadId)
            ?: throw IkkeFunnetException("Fant ikke fnr på søknadId: søknadId")
    }

    /**
     * Merk at denne ikke skal gjøre noen tilgangskontroll.
     */
    suspend fun hentEnkelPersonFnr(fnr: Fnr): Either<KunneIkkeHenteEnkelPerson, EnkelPerson> {
        // TODO post-mvp jah: Her burde klienten logget feilen og gitt en Left.
        return Either.catch {
            personClient.hentEnkelPerson(fnr)
        }.mapLeft {
            logger.error(it.maskert()) { "Feil ved kall mot PDL. Se sikkerlogg for mer kontekst." }
            Sikkerlogg.error(it) { "Feil ved kall mot PDL for fnr: $fnr." }
            KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl
        }
    }

    suspend fun hentForeldrerBarnRelasjoner(fnr: Fnr): Either<KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl, List<ForelderBarnRelasjon>> {
        return Either.catch {
            personClient.hentPersonSineForelderBarnRelasjoner(fnr)
        }.mapLeft {
            logger.error(it.maskert()) { "Feil ved kall mot PDL. Se sikkerlogg for mer kontekst." }
            Sikkerlogg.error(it) { "Feil ved kall mot PDL for fnr: $fnr." }
            KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl
        }
    }

    suspend fun hentPersoner(fnrs: List<Fnr>): Either<KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl, List<EnkelPerson>> {
        return Either.catch {
            personClient.hentPersonBolk(fnrs = fnrs)
        }.mapLeft {
            logger.error(it.maskert()) { "Feil ved kall mot PDL. Se sikkerlogg for mer kontekst." }
            Sikkerlogg.error(it) { "Feil ved kall mot PDL for fnr: $fnrs." }
            KunneIkkeHenteEnkelPerson.FeilVedKallMotPdl
        }
    }

    suspend fun hentNavn(fnr: Fnr): Navn {
        personClient.hentEnkelPerson(fnr).let {
            return Navn(it.fornavn, it.mellomnavn, it.etternavn)
        }
    }

    suspend fun hentPersonopplysninger(fnr: Fnr): EnkelPerson = personClient.hentEnkelPerson(fnr)

    suspend fun hentNåværendeOgHistoriskeFnr(fnr: Fnr): Either<KunneIkkeHenteFødselsnumre, Fødselsnumre> = personClient.hentNåværendeOgHistoriskeFnr(fnr)

    suspend fun hentGjeldendeFnr(fnr: Fnr): Either<KunneIkkeHenteFødselsnumre, Fnr?> = personClient.hentGjeldendeFnr(fnr)
}
