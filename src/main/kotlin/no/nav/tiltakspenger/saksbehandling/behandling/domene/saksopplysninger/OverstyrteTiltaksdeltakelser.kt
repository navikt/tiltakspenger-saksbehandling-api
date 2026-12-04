package no.nav.tiltakspenger.saksbehandling.behandling.domene.saksopplysninger

import no.nav.tiltakspenger.saksbehandling.tiltaksdeltakelse.TiltaksdeltakerId

/**
 * Ingen, én eller flere overstyringer av tiltaksdeltakelser ved siden av registeropplysningene.
 * Samlingen kan inneholde høyst én overstyring per tiltaksdeltakelse.
 */
data class OverstyrteTiltaksdeltakelser(
    val value: List<OverstyrtTiltaksdeltakelse>,
) : List<OverstyrtTiltaksdeltakelse> by value {

    constructor(value: OverstyrtTiltaksdeltakelse) : this(listOf(value))

    init {
        value.map { it.internDeltakelseId }.also {
            require(it.size == it.distinct().size) {
                "internDeltakelseId kan ikke ha duplikater, men hadde: $it"
            }
        }
    }

    fun hent(internDeltakelseId: TiltaksdeltakerId): OverstyrtTiltaksdeltakelse? {
        return this.find { it.internDeltakelseId == internDeltakelseId }
    }

    companion object {
        fun empty() = OverstyrteTiltaksdeltakelser(emptyList())
    }
}
