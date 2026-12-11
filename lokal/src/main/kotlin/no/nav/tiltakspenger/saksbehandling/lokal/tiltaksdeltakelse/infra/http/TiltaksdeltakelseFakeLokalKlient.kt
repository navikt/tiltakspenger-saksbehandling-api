@file:Suppress("UnusedImport")

package no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.http

import arrow.core.Either
import arrow.core.right
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.persistering.infra.PostgresSessionFactory
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelser
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.infra.http.tiltakshistorikk.KunneIkkeHenteTiltakshistorikk
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.lokal.søknad.infra.repo.LokalSøknadOppslag
import no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.LokalTiltaksdeltakelse
import no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.repo.LokalTiltaksdeltakelsePostgresRepo
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.objectmothers.toTiltak
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseMedArrangørnavn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.TiltaksdeltakelseKlient
import java.util.UUID
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse as LibsTiltaksdeltakelse

/**
 * Fake for lokal kjøring.
 * Deltakelser fra lagrede søknader og et standardtiltak kombineres med deltakelser satt via dev-endepunktet.
 * Satte deltakelser overstyrer søknadsdeltakelser og standardtiltak med samme eksterne id.
 * Deltakelsene fra søknader hentes fra personens lagrede søknader.
 * Testene bruker [TiltaksdeltakelseFakeTestKlient].
 */
class TiltaksdeltakelseFakeLokalKlient(
    private val hentSatteTiltaksdeltakelser: (Fnr) -> List<LokalTiltaksdeltakelse>,
    private val hentTiltaksdeltakelserFraSøknader: (Fnr) -> List<TiltaksdeltakelseIntern>,
) : TiltaksdeltakelseKlient {

    constructor(sessionFactory: PostgresSessionFactory) : this(
        hentSatteTiltaksdeltakelser = { fnr ->
            sessionFactory.withSession(disableSessionCounter = true) { session ->
                LokalTiltaksdeltakelsePostgresRepo.hentForFnr(fnr, session)
            }
        },
        hentTiltaksdeltakelserFraSøknader = { fnr ->
            LokalSøknadOppslag(sessionFactory).hentSøknaderForFnr(fnr)
                .sortedByDescending { it.opprettet }
                .mapNotNull { it.tiltak?.toTiltak() }
                .distinctBy { it.eksternDeltakelseId }
        },
    )

    override suspend fun hentTiltaksdeltakelser(
        fnr: Fnr,
        tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, Tiltaksdeltakelser> {
        return Tiltaksdeltakelser(hentLokaleTiltaksdeltakelser(fnr).map { it.tilLibsDeltakelse() }).right()
    }

    override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
        fnr: Fnr,
        harAdressebeskyttelse: Boolean,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
        return hentLokaleTiltaksdeltakelser(fnr)
            .map { it.tilTiltaksdeltakelseMedArrangørnavn() }
            .right()
    }

    override suspend fun hentAlleTiltaksdeltakelser(
        fnr: Fnr,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, List<LibsTiltaksdeltakelse>> {
        return hentLokaleTiltaksdeltakelser(fnr).map { it.tilLibsDeltakelse() }.right()
    }

    override suspend fun hentTiltaksdeltakelse(
        fnr: Fnr,
        eksternDeltakerId: String,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, LibsTiltaksdeltakelse?> {
        return hentLokaleTiltaksdeltakelser(fnr)
            .find { it.eksternDeltakelseId == eksternDeltakerId }
            ?.tilLibsDeltakelse()
            .right()
    }

    /**
     * Henter deltakelser fra søknader, satte deltakelser og et standardtiltak.
     * Satte deltakelser overstyrer andre deltakelser med samme eksterne id.
     */
    fun hentLokaleTiltaksdeltakelser(fnr: Fnr): List<LokalTiltaksdeltakelse> {
        val satte = hentSatteTiltaksdeltakelser(fnr).associateBy { it.eksternDeltakelseId }
        val standard = standardTiltaksdeltakelse(fnr)
        val fraSøknader = hentTiltaksdeltakelserFraSøknader(fnr)
            .distinctBy { it.eksternDeltakelseId }
        val fraSøknaderIder = fraSøknader.map { it.eksternDeltakelseId }.toSet()
        val fraSøknaderOgStandard = fraSøknader.map {
            satte[it.eksternDeltakelseId]
                ?: if (it.eksternDeltakelseId == standard.eksternDeltakelseId) standard else lagDeltakelseFraSøknad(it)
        }
        val inkluderteIder = fraSøknaderIder + satte.keys
        return fraSøknaderOgStandard +
            satte.values.filterNot { it.eksternDeltakelseId in fraSøknaderIder } +
            listOfNotNull(standard.takeIf { it.eksternDeltakelseId !in inkluderteIder })
    }

    /**
     * Lager standardtiltaket med en stabil ekstern id for personen.
     */
    fun standardTiltaksdeltakelse(fnr: Fnr): LokalTiltaksdeltakelse.GirRett {
        val eksternId = UUID.nameUUIDFromBytes("lokal-standard-tiltaksdeltakelse:${fnr.verdi}".toByteArray()).toString()
        return LokalTiltaksdeltakelse.GirRett(
            deltakelse = ObjectMother.tiltaksdeltakelse(eksternTiltaksdeltakelseId = eksternId),
            tittel = "Arbeidsmarkedsoppfølging gruppe hos Testarrangør med geolokaliserende navn",
            gjennomføringsnavn = "Arbeidsmarkedsoppfølging gruppe, Lokalveien",
        )
    }

    private fun lagDeltakelseFraSøknad(deltakelse: TiltaksdeltakelseIntern) = LokalTiltaksdeltakelse.GirRett(
        deltakelse,
        tittel = "${deltakelse.typeNavn} hos Lokal arrangør AS",
        gjennomføringsnavn = "${deltakelse.typeNavn}, Lokalveien",
    )
}
