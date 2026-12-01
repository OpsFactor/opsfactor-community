package com.opsfactor.community.capability.planningbook.keyfigure.domain;

import java.time.LocalDateTime;
import java.util.Map;

/** Linha transitória do Supply Planning Book, com a mesma agregação da série original. */
public record SupplyReferenceKeyFigure(
        KeyFigureInterface<?> source,
        Map<LocalDateTime, String> unavailablePeriods)
        implements KeyFigureInterface<SupplyReferenceKeyFigure> {

    private static final String LABEL_SUFFIX = " (Reference Plan)";

    @Override
    public String getId() {

        return source.getId() + LABEL_SUFFIX;

    }

    @Override
    public String getDescricao() {

        return source.getDescricao() + LABEL_SUFFIX;

    }

    @Override
    public TipoKeyFigure getTipoKeyFigure() {

        return source.getTipoKeyFigure();

    }

    @Override
    public boolean getPadraoPermiteEdicao() {

        return false;

    }

    @Override
    public EditMode getEditModePadrao() {

        return EditMode.NOEDIT;

    }

    @Override
    public ModeloAgregacaoKeyFigure getModeloAgregacaoKeyFigure() {

        return source.getModeloAgregacaoKeyFigure();

    }

    // A disponibilidade é metadado da grade. A identidade da série depende apenas da série de origem.
    @Override
    public boolean equals(Object other) {

        return other instanceof SupplyReferenceKeyFigure reference && getId().equals(reference.getId());

    }

    @Override
    public int hashCode() {

        return getId().hashCode();

    }
}
