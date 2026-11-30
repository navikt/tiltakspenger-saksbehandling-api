package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.common.SakId
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortbehandlingRepo

/**
 * Henter sakens eneste meldekortbehandling, og sjekker at den er en akkumulator som venter på saksbehandler.
 * Meldekortene fra bruker som akkumulatoren skal behandle, må være nøyaktig [brukersMeldekortIder].
 */
fun MeldekortbehandlingRepo.skalHaAkkumulatorKlarTilBehandling(
    sakId: SakId,
    vararg brukersMeldekortIder: MeldekortId,
): MeldekortUnderBehandling {
    val akkumulator = hentForSakId(sakId)!!.single().shouldBeInstanceOf<MeldekortUnderBehandling>()
    akkumulator.erAkkumulator shouldBe true
    akkumulator.status shouldBe MeldekortbehandlingStatus.KLAR_TIL_BEHANDLING
    akkumulator.saksbehandler shouldBe null
    akkumulator.meldeperioder!!.flatMap { it.brukersMeldekort }.map { it.id } shouldContainExactlyInAnyOrder brukersMeldekortIder.toList()
    return akkumulator
}
