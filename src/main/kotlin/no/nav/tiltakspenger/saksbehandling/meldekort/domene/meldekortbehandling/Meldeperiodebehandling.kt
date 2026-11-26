package no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldekortbehandling

import no.nav.tiltakspenger.libs.common.MeldekortId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeId
import no.nav.tiltakspenger.libs.meldekort.MeldeperiodeKjedeId
import no.nav.tiltakspenger.libs.periode.Periode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.UtfyltMeldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.brukersmeldekort.BrukersMeldekort
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.meldeperiode.Meldeperiode
import no.nav.tiltakspenger.saksbehandling.meldekort.domene.tilUtfyltMeldeperiode
import java.time.LocalDate

data class Meldeperiodebehandling(
    val dager: UtfyltMeldeperiode,
    /**
     * Meldekortene fra bruker som denne meldeperiodebehandlingen behandler, sortert eldst først.
     * En manuell behandling knyttes til de ubehandlede meldekortene på kjeden når den opprettes og lagres, se [ubehandledeBrukersMeldekort].
     * Når behandlingen iverksettes eller avbrytes, markeres meldekortene som behandlet av den, se [BrukersMeldekort.behandlingId].
     * Saksbehandler kan velge å avbryte uten å markere dem, og da fjernes de fra behandlingen, se [fjernBrukersMeldekort].
     * Tom liste betyr at behandlingen ikke er knyttet til noe meldekort fra bruker.
     */
    val brukersMeldekort: List<BrukersMeldekort>,
    val type: MeldeperiodebehandlingType,
    val meldekortbehandlingId: MeldekortId,
) {
    val meldeperiode: Meldeperiode = dager.meldeperiode

    val meldeperiodeId: MeldeperiodeId = meldeperiode.id
    val kjedeId: MeldeperiodeKjedeId = meldeperiode.kjedeId

    val periode: Periode = meldeperiode.periode

    val fraOgMed: LocalDate = periode.fraOgMed
    val tilOgMed: LocalDate = periode.tilOgMed

    val erKorrigering: Boolean = type == MeldeperiodebehandlingType.KORRIGERING

    val erFullstendigUtfylt: Boolean by lazy { dager.erFullstendigUtfylt }

    fun markerBrukersMeldekortSomBehandlet(): Meldeperiodebehandling {
        return copy(brukersMeldekort = brukersMeldekort.map { it.markerSomBehandlet(meldekortbehandlingId) })
    }

    fun fjernBrukersMeldekort(): Meldeperiodebehandling {
        return copy(brukersMeldekort = emptyList())
    }

    init {
        brukersMeldekort.forEach {
            require(kjedeId == it.kjedeId) {
                "Brukers meldekort må tilhøre samme meldeperiodekjede som behandlingen - forventet $kjedeId, fant ${it.kjedeId}"
            }
        }
        require(brukersMeldekort.map { it.id }.distinct().size == brukersMeldekort.size) {
            "Samme meldekort fra bruker kan ikke behandles flere ganger i én meldeperiodebehandling - fant ${brukersMeldekort.map { it.id }}"
        }
    }
}

fun Meldeperiode.tilMeldeperiodebehandling(
    type: MeldeperiodebehandlingType,
    meldekortbehandlingId: MeldekortId,
    brukersMeldekort: List<BrukersMeldekort>,
): Meldeperiodebehandling {
    return Meldeperiodebehandling(
        dager = this.tilUtfyltMeldeperiode(),
        brukersMeldekort = brukersMeldekort,
        type = type,
        meldekortbehandlingId = meldekortbehandlingId,
    )
}

/**
 * Meldekortet fra bruker er grunnlaget for meldeperiodebehandlingen.
 * @param erstattede eldre ubehandlede meldekort på kjeden, sortert eldst først, som behandlingen også knyttes til uten at de er grunnlag for den.
 */
fun BrukersMeldekort.tilMeldeperiodebehandling(
    type: MeldeperiodebehandlingType,
    meldekortbehandlingId: MeldekortId,
    erstattede: List<BrukersMeldekort> = emptyList(),
): Meldeperiodebehandling {
    return Meldeperiodebehandling(
        dager = this.tilUtfyltMeldeperiode(),
        brukersMeldekort = erstattede + this,
        type = type,
        meldekortbehandlingId = meldekortbehandlingId,
    )
}
