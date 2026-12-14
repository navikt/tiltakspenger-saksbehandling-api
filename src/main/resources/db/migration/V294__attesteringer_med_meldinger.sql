-- Attesteringene får saksbehandlers sending til beslutning, med en valgfri melding til beslutter.
-- Beslutters begrunnelse blir meldingTilSaksbehandler og beslutter blir utførtAv.
-- Sendinger til beslutning før denne migreringen er ikke lagret, så de eldre attesteringene er bare beslutters.
UPDATE behandling
SET attesteringer = jsonb_build_object(
        'attesteringer',
        COALESCE(
                (SELECT jsonb_agg(
                                jsonb_build_object(
                                        'id', a ->> 'id',
                                        'status', a ->> 'status',
                                        'tidspunkt', a -> 'tidspunkt',
                                        'utførtAv', a ->> 'beslutter',
                                        'meldingTilBeslutter', NULL,
                                        'meldingTilSaksbehandler', a -> 'begrunnelse'
                                ) ORDER BY rekkefølge
                        )
                 FROM jsonb_array_elements(attesteringer -> 'attesteringer') WITH ORDINALITY AS t(a, rekkefølge)),
                '[]'::jsonb
        )
                    )
WHERE attesteringer IS NOT NULL;

UPDATE meldekortbehandling
SET attesteringer = jsonb_build_object(
        'attesteringer',
        COALESCE(
                (SELECT jsonb_agg(
                                jsonb_build_object(
                                        'id', a ->> 'id',
                                        'status', a ->> 'status',
                                        'tidspunkt', a -> 'tidspunkt',
                                        'utførtAv', a ->> 'beslutter',
                                        'meldingTilBeslutter', NULL,
                                        'meldingTilSaksbehandler', a -> 'begrunnelse'
                                ) ORDER BY rekkefølge
                        )
                 FROM jsonb_array_elements(attesteringer -> 'attesteringer') WITH ORDINALITY AS t(a, rekkefølge)),
                '[]'::jsonb
        )
                    )
WHERE attesteringer IS NOT NULL;
