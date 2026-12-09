package no.nav.tiltakspenger.saksbehandling.tilbakekreving.infra.kafka

import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.TilbakekrevingHendelseRepo
import no.nav.tiltakspenger.saksbehandling.tilbakekreving.domene.hendelser.TilbakekrevinghendelseId
import java.time.Clock

/**
 * Testhjelper rundt [TilbakekrevingHendelseMottaker.konsumer].
 *
 * Testene bryr seg ikke om loggingen ved deserialiseringsfeil.
 * Verdien settes derfor her i testkoden, og ikke som default i produksjonssignaturen, se «Ingen defaults i prod for testenes skyld» i AGENTS-backend.md.
 */
fun konsumerTilbakekrevingshendelse(
    key: String,
    value: String?,
    tilbakekrevingHendelseRepo: TilbakekrevingHendelseRepo,
    clock: Clock,
): TilbakekrevinghendelseId? = TilbakekrevingHendelseMottaker(
    tilbakekrevingHendelseRepo = tilbakekrevingHendelseRepo,
    clock = clock,
    loggDeserialiseringsfeilSomError = true,
).konsumer(key = key, value = value)
