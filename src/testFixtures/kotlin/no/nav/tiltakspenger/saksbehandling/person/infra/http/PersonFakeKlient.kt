@file:Suppress("UnusedImport")

package no.nav.tiltakspenger.saksbehandling.person.infra.http

import arrow.atomic.Atomic
import arrow.core.Either
import arrow.core.right
import io.github.serpro69.kfaker.faker
import no.nav.tiltakspenger.libs.common.nå
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.personklient.infra.pdl.dto.EndringsMetadata
import no.nav.tiltakspenger.libs.personklient.infra.pdl.dto.ForelderBarnRelasjon
import no.nav.tiltakspenger.libs.personklient.infra.pdl.dto.ForelderBarnRelasjonRolle
import no.nav.tiltakspenger.saksbehandling.person.Adressebeskyttelse
import no.nav.tiltakspenger.saksbehandling.person.EnkelPerson
import no.nav.tiltakspenger.saksbehandling.person.Fødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteAdressebeskyttelseEllerSkjerming
import no.nav.tiltakspenger.saksbehandling.person.KunneIkkeHenteFødselsnumre
import no.nav.tiltakspenger.saksbehandling.person.PersonKlient
import no.nav.tiltakspenger.saksbehandling.person.Personident
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

class PersonFakeKlient(private val clock: Clock) : PersonKlient {
    private val data = Atomic(mutableMapOf<Fnr, EnkelPerson>())

    /** Barna som er gitt ut som barn av en forelder, slik at [hentEnkelPerson] kan gi dem barnealder. */
    private val kjenteBarn = ConcurrentHashMap.newKeySet<Fnr>()

    private val kall = Atomic(mutableListOf<Fnr>())
    val antallKall: Int get() = kall.get().size
    val alleKall: List<Fnr> get() = kall.get().toList()

    override suspend fun hentEnkelPerson(fnr: Fnr): EnkelPerson =
        data.get()[fnr] ?: if (fnr in kjenteBarn) enkelPersonFake(fnr) else personopplysningerSøkerFake(fnr)

    override suspend fun hentPersonSineForelderBarnRelasjoner(fnr: Fnr): List<ForelderBarnRelasjon> {
        return barnAv(fnr).map { forelderBarnRelasjonFake(it) }
    }

    /**
     * Barna til en forelder er de samme for hvert kall, også etter omstart, siden de utledes av forelderens fnr.
     * Prefiksene gir barna adressebeskyttelse via [enkelPersonFake]: 1 ugradert, 2 fortrolig og 3 strengt fortrolig.
     */
    fun barnAv(forelder: Fnr): List<Fnr> {
        val random = Random(forelder.verdi.toLong())
        return listOf('1', '2', '3')
            .map { prefiks -> Fnr.fromString("$prefiks${random.nextLong(10_000_000_000L).toString().padStart(10, '0')}") }
            .also { kjenteBarn.addAll(it) }
    }

    override suspend fun hentPersonBolk(fnrs: List<Fnr>): List<EnkelPerson> =
        fnrs.map { fnr -> hentEnkelPerson(fnr) }

    /** Graderingen utledes av de samme personopplysningene som [hentEnkelPerson] gir. */
    override suspend fun hentAdressebeskyttelse(
        fnrs: List<Fnr>,
    ): Either<KunneIkkeHenteAdressebeskyttelseEllerSkjerming.FeilVedKallMotPdl, Map<Fnr, Adressebeskyttelse>> =
        fnrs.associateWith { fnr -> hentEnkelPerson(fnr).adressebeskyttelse }.right()

    override suspend fun hentIdenter(aktorId: String): List<Personident> {
        return emptyList()
    }

    /**
     * Historisk fnr mot gjeldende fnr.
     * Alle andre fnr regnes som gjeldende.
     */
    private val gjeldendeForHistorisk = ConcurrentHashMap<Fnr, Fnr>()

    /** Gjør [historisk] til et tidligere fnr for personen med [gjeldende]. */
    fun leggTilHistoriskFnr(historisk: Fnr, gjeldende: Fnr) {
        gjeldendeForHistorisk[historisk] = gjeldende
    }

    override suspend fun hentNåværendeOgHistoriskeFnr(fnr: Fnr): Either<KunneIkkeHenteFødselsnumre, Fødselsnumre> =
        Fødselsnumre(fnr, gjeldendeForHistorisk.filterValues { it == fnr }.keys.toList()).right()

    override suspend fun hentGjeldendeFnr(fnr: Fnr): Either<KunneIkkeHenteFødselsnumre, Fnr?> =
        (gjeldendeForHistorisk[fnr] ?: fnr).right()

    /**
     * Denne bør kalles av testoppsettet før vi lager en søknad.
     * Overskriver eksisterende personopplysninger for personen.
     */
    fun leggTilPersonopplysning(
        fnr: Fnr,
        personopplysninger: EnkelPerson,
    ) {
        data.get()[fnr] = personopplysninger
    }

    /**
     * Fnr-prefikset styrer adressebeskyttelsen: 2 gir fortrolig, 3 strengt fortrolig og 4 strengt fortrolig utland.
     * [no.nav.tiltakspenger.saksbehandling.lokal.auth.tilgangskontroll.infra.TilgangsmaskinFakeLokalClient] avviser på samme grunnlag.
     */
    private fun enkelPersonFake(fnr: Fnr): EnkelPerson {
        val faker = faker {
            fakerConfig {
                randomSeed = fnr.verdi.toLong()
                locale = "nb-NO"
            }
        }

        return EnkelPerson(
            fnr = fnr,
            fornavn = faker.name.firstName(),
            fødselsdato = tilfeldigFødselsdato0Til16År(clock, fnr),
            mellomnavn = null,
            etternavn = faker.name.lastName(),
            adressebeskyttelse = when (fnr.verdi.first()) {
                '2' -> Adressebeskyttelse.FORTROLIG
                '3' -> Adressebeskyttelse.STRENGT_FORTROLIG
                '4' -> Adressebeskyttelse.STRENGT_FORTROLIG_UTLAND
                else -> Adressebeskyttelse.UGRADERT
            },
            dødsdato = null,
        )
    }

    private fun forelderBarnRelasjonFake(barn: Fnr): ForelderBarnRelasjon {
        return ForelderBarnRelasjon(
            relatertPersonsIdent = barn.verdi,
            relatertPersonsRolle = ForelderBarnRelasjonRolle.BARN,
            minRolleForPerson = ForelderBarnRelasjonRolle.MOR,
            relatertPersonUtenFolkeregisteridentifikator = null,
            folkeregistermetadata = null,
            metadata = EndringsMetadata(emptyList(), "Jungeltelegrafen"),
        )
    }

    private fun personopplysningerSøkerFake(fnr: Fnr): EnkelPerson {
        val person = enkelPersonFake(fnr)

        return EnkelPerson(
            fnr = fnr,
            fødselsdato = nå(clock).toLocalDate().minusYears(20),
            fornavn = person.fornavn,
            mellomnavn = person.mellomnavn,
            etternavn = person.etternavn,
            adressebeskyttelse = person.adressebeskyttelse,
            dødsdato = null,
        )
    }

    private fun tilfeldigFødselsdato0Til16År(clock: Clock, seed: Fnr): LocalDate {
        val slutt = LocalDate.now(clock)
        val start = slutt.minusYears(16)
        val dager = ChronoUnit.DAYS.between(start, slutt)
        val rnd = Random(seed.verdi.toLong())
        val offset = rnd.nextLong(dager + 1)
        return start.plusDays(offset)
    }
}
