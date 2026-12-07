@file:Suppress("UnusedImport")

package no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.http

import arrow.atomic.Atomic
import arrow.core.Either
import arrow.core.right
import no.nav.tiltakspenger.libs.common.CorrelationId
import no.nav.tiltakspenger.libs.common.personopplysning.Fnr
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelser
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.infra.http.tiltakshistorikk.KunneIkkeHenteTiltakshistorikk
import no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger.TiltaksdeltakelserDetErSøktTiltakspengerFor
import no.nav.tiltakspenger.saksbehandling.objectmothers.ObjectMother
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseIntern
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakelseMedArrangørnavn
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.infra.TiltaksdeltakelseKlient
import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.tilLibsDeltakelse
import no.nav.tiltakspenger.libs.tiltaksdeltakelse.Tiltaksdeltakelse as LibsTiltaksdeltakelse

/**
 * Fake for testene.
 * Tiltaksdeltakelsene seedes eksplisitt per fnr via [lagre]; et fnr uten seedede deltakelser har ingen.
 * Deltakelser som fratar rett seedes separat via [lagreTiltaksdeltakelseSomFratarRett], siden de ikke kan uttrykkes som [TiltaksdeltakelseIntern].
 * Lokal kjøring bruker [no.nav.tiltakspenger.saksbehandling.lokal.tiltaksdeltakelse.infra.http.TiltaksdeltakelseFakeLokalKlient].
 */
class TiltaksdeltakelseFakeTestKlient : TiltaksdeltakelseKlient {
    private val data = Atomic(mutableMapOf<Fnr, List<LibsTiltaksdeltakelse.GirRett>>())
    private val fratarRett = Atomic(mutableMapOf<Fnr, List<LibsTiltaksdeltakelse.FratarRett>>())

    /** Registrerer kall til [hentTiltaksdeltakelse] som (fnr, eksternDeltakerId), slik at tester kan verifisere at jobben slo opp nå-tilstanden. */
    val hentTiltaksdeltakelseKall = Atomic(mutableListOf<Pair<Fnr, String>>())

    override suspend fun hentTiltaksdeltakelser(
        fnr: Fnr,
        tiltaksdeltakelserDetErSøktTiltakspengerFor: TiltaksdeltakelserDetErSøktTiltakspengerFor,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, Tiltaksdeltakelser> {
        return Tiltaksdeltakelser((data.get()[fnr] ?: emptyList()) + (fratarRett.get()[fnr] ?: emptyList())).right()
    }

    override suspend fun hentTiltaksdeltakelserMedArrangørnavn(
        fnr: Fnr,
        harAdressebeskyttelse: Boolean,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, List<TiltaksdeltakelseMedArrangørnavn>> {
        val fratarRettMedArrangørnavn = (fratarRett.get()[fnr] ?: emptyList()).map {
            ObjectMother.tiltaksdeltakelseMedArrangørnavn(
                eksternTiltaksdeltakelseId = it.id.verdi,
                tiltakstype = null,
                typeNavn = it.tiltakstypenavn,
                fom = it.fraOgMed,
                tom = it.tilOgMed,
                harAdressebeskyttelse = harAdressebeskyttelse,
            )
        }
        return (listOf(ObjectMother.tiltaksdeltakelseMedArrangørnavn()) + fratarRettMedArrangørnavn).right()
    }

    override suspend fun hentAlleTiltaksdeltakelser(
        fnr: Fnr,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, List<LibsTiltaksdeltakelse>> {
        return ((data.get()[fnr] ?: emptyList()) + (fratarRett.get()[fnr] ?: emptyList())).right()
    }

    override suspend fun hentTiltaksdeltakelse(
        fnr: Fnr,
        eksternDeltakerId: String,
        correlationId: CorrelationId,
    ): Either<KunneIkkeHenteTiltakshistorikk, LibsTiltaksdeltakelse?> {
        hentTiltaksdeltakelseKall.get().add(fnr to eksternDeltakerId)
        val alle = (data.get()[fnr] ?: emptyList()) + (fratarRett.get()[fnr] ?: emptyList())
        return alle.find { it.id.verdi == eksternDeltakerId }.right()
    }

    /** Lagrer eller erstatter deltakelsen som fratar rett. */
    fun lagreTiltaksdeltakelseSomFratarRett(
        fnr: Fnr,
        deltakelse: LibsTiltaksdeltakelse.FratarRett,
    ) {
        val current = fratarRett.get()[fnr] ?: emptyList()
        fratarRett.get()[fnr] = current.filterNot { it.id == deltakelse.id } + deltakelse
    }

    /**
     * Lagrer eller erstatter deltakelsen, eller fjerner alle deltakelsene til [fnr] når [tiltaksdeltakelse] er null.
     * [tittel] er hele tiltaksnavnet og [gjennomføringsnavn] navnet på gjennomføringen fra kilden, som vi ikke lagrer selv.
     */
    fun lagre(
        fnr: Fnr,
        tiltaksdeltakelse: TiltaksdeltakelseIntern?,
        tittel: String? = null,
        gjennomføringsnavn: String? = null,
    ) {
        val current = data.get()[fnr]
        if (tiltaksdeltakelse == null) {
            data.get().remove(fnr)
            return
        }
        val deltakelse = tiltaksdeltakelse.tilLibsDeltakelse(tittel, gjennomføringsnavn)
        if (current == null) {
            data.get()[fnr] = listOf(deltakelse)
            return
        }
        data.get()[fnr] = if (current.any { it.id == deltakelse.id }) {
            current.map { if (it.id == deltakelse.id) deltakelse else it }
        } else {
            current + deltakelse
        }
    }
}
