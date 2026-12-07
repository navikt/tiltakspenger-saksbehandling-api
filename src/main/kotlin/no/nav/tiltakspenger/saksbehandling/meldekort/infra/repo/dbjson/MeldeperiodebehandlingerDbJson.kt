package no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson

import arrow.core.toNonEmptyListOrNull
import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.json.deserializeList
import no.nav.tiltakspenger.libs.json.serialize
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeId
import no.nav.tiltakspenger.saksbehandling.beregning.Beregning
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.MeldekortDag
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.UtfyltMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandling
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling.Meldeperiodebehandlinger
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.Meldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.infra.repo.dbjson.MeldeperiodebehandlingDbJson.MeldekortDagDbJson
import java.time.LocalDate

/**
 * JSON-representasjon av én [Meldeperiodebehandling] i kolonnen `meldekortbehandling.meldeperioder`.
 *
 * Domenet håndhever foreløpig at vi kun har én meldeperiodebehandling per meldekortbehandling, men kolonnen lagres som en jsonb-array slik at vi kan utvide til flere uten ny migrering.
 */
private data class MeldeperiodebehandlingDbJson(
    val meldeperiodeId: String,
    val kjedeId: String,
    val brukersMeldekortIder: List<String>,
    val type: String,
    val dager: List<MeldekortDagDbJson>,
) {

    fun tilDomene(
        hentMeldeperiode: (MeldeperiodeId) -> Meldeperiode,
        hentBrukersMeldekort: (MeldekortId) -> BrukersMeldekort?,
        meldekortbehandlingId: MeldekortId,
    ): Meldeperiodebehandling {
        val meldeperiode = hentMeldeperiode(MeldeperiodeId.fromString(this.meldeperiodeId))
        val brukersMeldekort = this.brukersMeldekortIder.map {
            val brukersMeldekortId = MeldekortId.fromString(it)
            requireNotNull(hentBrukersMeldekort(brukersMeldekortId)) {
                "Fant ikke brukers meldekort $brukersMeldekortId for meldekortbehandling $meldekortbehandlingId"
            }
        }

        return Meldeperiodebehandling(
            dager = UtfyltMeldeperiode(
                dager = this.dager.map { it.tilDomene() },
                meldeperiode = meldeperiode,
            ),
            brukersMeldekort = brukersMeldekort,
            type = this.type.tilMeldeperiodebehandlingType(),
            meldekortbehandlingId = meldekortbehandlingId,
        )
    }

    data class MeldekortDagDbJson(
        val dato: LocalDate,
        val status: MeldekortDagStatusDb,
    ) {

        fun tilDomene(): MeldekortDag {
            return MeldekortDag(dato = dato, status = status.toMeldekortDagStatus())
        }
    }
}

/** En behandling uten meldeperioder lagres som en tom liste. */
fun Meldeperiodebehandlinger?.tilDbJson(): String {
    val meldeperioder = when (this) {
        null -> emptyList()
        else -> this.meldeperioder.map { it.tilDbJson() }
    }
    return serialize(meldeperioder)
}

fun String.tilMeldeperiodebehandlinger(
    beregning: Beregning?,
    hentMeldeperiode: (MeldeperiodeId) -> Meldeperiode,
    hentBrukersMeldekort: (MeldekortId) -> BrukersMeldekort?,
    meldekortbehandlingId: MeldekortId,
): Meldeperiodebehandlinger? {
    val meldeperioder = deserializeList<MeldeperiodebehandlingDbJson>(this).map {
        it.tilDomene(
            hentMeldeperiode = hentMeldeperiode,
            hentBrukersMeldekort = hentBrukersMeldekort,
            meldekortbehandlingId = meldekortbehandlingId,
        )
    }
    // En tom liste betyr at behandlingen ikke har noen meldeperioder.
    return meldeperioder.toNonEmptyListOrNull()?.let {
        Meldeperiodebehandlinger(
            meldeperioder = it,
            beregning = beregning,
        )
    }
}

private fun Meldeperiodebehandling.tilDbJson(): MeldeperiodebehandlingDbJson {
    return MeldeperiodebehandlingDbJson(
        meldeperiodeId = meldeperiode.id.toString(),
        kjedeId = meldeperiode.kjedeId.toString(),
        brukersMeldekortIder = brukersMeldekort.map { it.id.toString() },
        type = type.tilDb(),
        dager = dager.map { MeldekortDagDbJson(dato = it.dato, status = it.status.toDb()) },
    )
}
