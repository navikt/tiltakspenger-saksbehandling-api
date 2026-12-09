package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.service

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.fixedClock
import no.nav.tiltakspenger.libs.common.getOrFail
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.dato.desember
import no.nav.tiltakspenger.libs.dato.februar
import no.nav.tiltakspenger.libs.dato.januar
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.infra.http.tiltakshistorikk.KunneIkkeHenteTiltakshistorikk
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.behandling.service.person.PersonService
import no.nav.tiltakspenger.saksbehandling.common.TestApplicationContextMedInMemoryDb
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.person.Adressebeskyttelse
import no.nav.tiltakspenger.saksbehandling.person.EnkelPerson
import no.nav.tiltakspenger.saksbehandling.person.PersonKlient
import no.nav.tiltakspenger.saksbehandling.person.infra.http.PersonFakeKlient
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseMedArrangørnavn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.TiltaksdeltakelseKlient
import no.nav.tiltakspenger.saksbehandling.utbetaling.domene.Oppdragsversjon
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TiltaksdeltakelseServiceTest {
    @Nested
    inner class HentTiltaksdeltakelserForSak {
        val sak = ObjectMother.nySak()
        val person = ObjectMother.personopplysningKjedeligFyr(fnr = sak.fnr)

        private fun nyTiltaksdeltakelseService(
            personopplysning: EnkelPerson = person,
            feilVedPdl: Boolean = false,
            tiltaksdeltakelseSvar: (Fnr, Boolean) -> Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> = { _, _ ->
                error("Skal ikke kalles")
            },
        ): TiltaksdeltakelseService {
            val tac = TestApplicationContextMedInMemoryDb()
            tac.sakContext.sakRepo.opprettSak(sak, Oppdragsversjon.V2)
            val personKlient = PersonFakeKlient(fixedClock).apply {
                leggTilPersonopplysning(sak.fnr, personopplysning)
            }
            val personService = PersonService(
                personRepo = tac.personContext.personRepo,
                personClient = if (feilVedPdl) {
                    object : PersonKlient by personKlient {
                        override suspend fun hentEnkelPerson(fnr: Fnr): EnkelPerson = throw RuntimeException("PDL feilet")
                    }
                } else {
                    personKlient
                },
            )
            val tiltaksdeltakelseKlient = object : TiltaksdeltakelseKlient {
                override suspend fun hentTiltaksdeltakelser(
                    fnr: Fnr,
                    tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
                    correlationId: CorrelationId,
                ) = error("Skal ikke kalles")

                override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
                    fnr: Fnr,
                    harAdressebeskyttelse: Boolean,
                    correlationId: CorrelationId,
                ) = tiltaksdeltakelseSvar(fnr, harAdressebeskyttelse)

                override suspend fun hentAlleTiltaksdeltakelser(fnr: Fnr, correlationId: CorrelationId) = error("Skal ikke kalles")

                override suspend fun hentTiltaksdeltakelse(fnr: Fnr, eksternDeltakerId: String, correlationId: CorrelationId) =
                    error("Skal ikke kalles")
            }
            return TiltaksdeltakelseService(
                tac.sakContext.sakService,
                personService,
                tiltaksdeltakelseKlient,
            )
        }

        @Test
        fun `Får tiltaksdeltakelser som overlapper med periode`() = runTest {
            val oppslagsperiode = Periode(
                fraOgMed = 1.januar(2025),
                tilOgMed = 31.januar(2025),
            )
            val tiltaksdeltakelser = listOf(
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 1.januar(2025),
                    tom = 31.januar(2025),
                ),
            )
            val tiltaksdeltakelseService = nyTiltaksdeltakelseService { fnr, _ ->
                fnr shouldBe sak.fnr
                tiltaksdeltakelser.right()
            }

            val tiltaksdeltakelserForPeriode = tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = oppslagsperiode.fraOgMed,
                tilOgMed = oppslagsperiode.tilOgMed,
                correlationId = CorrelationId.generate(),
            )

            tiltaksdeltakelserForPeriode.getOrFail().size shouldBe 1
            tiltaksdeltakelserForPeriode.getOrFail().all {
                it.lukketPeriode?.overlapperMed(oppslagsperiode) == true shouldBe true
            }
        }

        @Test
        fun `Får tiltaksdeltakelser som delvis overlapper med periode`() = runTest {
            val oppslagsperiode = Periode(
                fraOgMed = 1.januar(2025),
                tilOgMed = 31.januar(2025),
            )
            val tiltaksdeltakelser = listOf(
                // Overlapper ikke
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 14.desember(2024),
                    tom = 1.januar(2025),
                ),
                // Overlapper
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 1.januar(2025),
                    tom = 31.januar(2025),
                ),
                // Overlapper ikke
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 31.januar(2025),
                    tom = 14.februar(2025),
                ),
            )
            val tiltaksdeltakelseService = nyTiltaksdeltakelseService { fnr, _ ->
                fnr shouldBe sak.fnr
                tiltaksdeltakelser.right()
            }

            val tiltaksdeltakelserForPeriode = tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = oppslagsperiode.fraOgMed,
                tilOgMed = oppslagsperiode.tilOgMed,
                correlationId = CorrelationId.generate(),
            )

            tiltaksdeltakelserForPeriode.getOrFail().size shouldBe 3
            tiltaksdeltakelserForPeriode.getOrFail().all {
                it.lukketPeriode?.overlapperMed(oppslagsperiode) == true shouldBe true
            }
        }

        @Test
        fun `Får ikke tiltaksdeltakelser som ikke overlapper med periode`() = runTest {
            val oppslagsperiode = Periode(
                fraOgMed = 1.januar(2025),
                tilOgMed = 31.januar(2025),
            )
            val tiltaksdeltakelser = listOf(
                // Overlapper ikke
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 1.desember(2024),
                    tom = 31.desember(2024),
                ),
                // Overlapper
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 1.januar(2025),
                    tom = 31.januar(2025),
                ),
                // Overlapper ikke
                ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                    fom = 1.februar(2025),
                    tom = 28.februar(2025),
                ),
            )
            val tiltaksdeltakelseService = nyTiltaksdeltakelseService { fnr, _ ->
                fnr shouldBe sak.fnr
                tiltaksdeltakelser.right()
            }

            val tiltaksdeltakelserForPeriode = tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = oppslagsperiode.fraOgMed,
                tilOgMed = oppslagsperiode.tilOgMed,
                correlationId = CorrelationId.generate(),
            )

            tiltaksdeltakelserForPeriode.getOrFail().size shouldBe 1
            tiltaksdeltakelserForPeriode.getOrFail().all {
                it.lukketPeriode?.overlapperMed(oppslagsperiode) == true shouldBe true
            }
        }

        @Test
        fun `Feiler hvis oppslagsperiode ikke er satt`() = runTest {
            val tiltaksdeltakelseService = nyTiltaksdeltakelseService()
            tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = null,
                tilOgMed = null,
                correlationId = CorrelationId.generate(),
            ) shouldBe KunneIkkeHenteTiltaksdeltakelser.OppslagsperiodeMangler.left()

            tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = 1.januar(2025),
                tilOgMed = null,
                correlationId = CorrelationId.generate(),
            ) shouldBe KunneIkkeHenteTiltaksdeltakelser.OppslagsperiodeMangler.left()

            tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = null,
                tilOgMed = 1.januar(2025),
                correlationId = CorrelationId.generate(),
            ) shouldBe KunneIkkeHenteTiltaksdeltakelser.OppslagsperiodeMangler.left()
        }

        @Test
        fun `Feiler for negativ oppslagsperiode`() = runTest {
            val tiltaksdeltakelseService = nyTiltaksdeltakelseService()
            tiltaksdeltakelseService.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = 31.januar(2025),
                tilOgMed = 1.januar(2025),
                correlationId = CorrelationId.generate(),
            ) shouldBe KunneIkkeHenteTiltaksdeltakelser.NegativOppslagsperiode.left()
        }

        @Test
        fun `Feil mot PDL gir FeilVedKallMotPdl uten å spørre tiltakshistorikk`() = runTest {
            var kalteTiltak = false
            val service = nyTiltaksdeltakelseService(feilVedPdl = true) { _, _ ->
                kalteTiltak = true
                emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
            }

            service.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = 1.januar(2025),
                tilOgMed = 31.januar(2025),
                correlationId = CorrelationId.generate(),
            ) shouldBe KunneIkkeHenteTiltaksdeltakelser.FeilVedKallMotPdl.left()

            kalteTiltak shouldBe false
        }

        @Test
        fun `Feil mot tiltakshistorikk gir FeilVedKallMotTiltak`() = runTest {
            val service = nyTiltaksdeltakelseService { fnr, harAdressebeskyttelse ->
                fnr shouldBe sak.fnr
                harAdressebeskyttelse shouldBe false
                KunneIkkeHenteTiltakshistorikk.KallFeilet(ObjectMother.httpKlientUventetStatus()).left()
            }

            service.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = 1.januar(2025),
                tilOgMed = 31.januar(2025),
                correlationId = CorrelationId.generate(),
            ) shouldBe KunneIkkeHenteTiltaksdeltakelser.FeilVedKallMotTiltak.left()
        }

        @ParameterizedTest
        @CsvSource(
            "FORTROLIG",
            "STRENGT_FORTROLIG",
            "STRENGT_FORTROLIG_UTLAND",
        )
        fun `Adressebeskyttelse sendes videre til tiltakshistorikk`(
            adressebeskyttelse: Adressebeskyttelse,
        ) = runTest {
            val beskyttetPerson = ObjectMother.personopplysningKjedeligFyr(
                fnr = sak.fnr,
                adressebeskyttelse = adressebeskyttelse,
            )
            var mottattAdressebeskyttelse: Boolean? = null
            val service = nyTiltaksdeltakelseService(personopplysning = beskyttetPerson) { fnr, harAdressebeskyttelse ->
                fnr shouldBe sak.fnr
                mottattAdressebeskyttelse = harAdressebeskyttelse
                emptyList<TiltaksdeltakelseMedArrangørnavn>().right()
            }

            service.hentTiltaksdeltakelserForSak(
                sakId = sak.id,
                fraOgMed = 1.januar(2025),
                tilOgMed = 31.januar(2025),
                correlationId = CorrelationId.generate(),
            ).getOrFail() shouldBe emptyList()

            mottattAdressebeskyttelse shouldBe true
        }
    }
}
