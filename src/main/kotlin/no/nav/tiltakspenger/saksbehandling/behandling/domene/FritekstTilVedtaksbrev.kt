package no.nav.tiltakspenger.saksbehandling.behandling.domene

import no.nav.tiltakspenger.libs.common.NonBlankString
import no.nav.tiltakspenger.libs.common.SaniterStringForPdfgen.saniterBeholdNewline
import no.nav.tiltakspenger.libs.common.personopplysning.Personopplysning

/** Maskerer friteksten i [toString] fordi fritekst til vedtaksbrev kan inneholde personopplysninger. */
@JvmInline
value class FritekstTilVedtaksbrev private constructor(
    private val nonBlankString: NonBlankString,
) : Personopplysning {
    val verdi: String get() = nonBlankString.value

    override fun begrunnelse(): String =
        "Fritekst til vedtaksbrev fra saksbehandler kan inneholde personopplysninger om bruker."

    /** Kan inneholde sensitiv informasjon, så vi ønsker ikke at denne havner tilfeldigvis i loggene. */
    override fun toString(): String {
        return "*****"
    }

    companion object {
        /** @return null dersom strengen er blank */
        fun create(verdi: String): FritekstTilVedtaksbrev? {
            if (verdi.isBlank()) return null
            return FritekstTilVedtaksbrev(NonBlankString.create(saniterBeholdNewline(verdi)))
        }

        /** @return null dersom strengen er blank */
        fun String.toFritekstTilVedtaksbrev(): FritekstTilVedtaksbrev? = create(this)
    }
}
