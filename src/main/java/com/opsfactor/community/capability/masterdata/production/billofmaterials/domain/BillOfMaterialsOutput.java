package com.opsfactor.community.capability.masterdata.production.billofmaterials.domain;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

/** Quantidade-base e unidade de um output individual de lista técnica múltipla. */
@Entity
@Table(name = "bill_of_materials_output")
@Data
@ToString(of = "listaTecnicaMultiploOutputCompositeKey")
@EqualsAndHashCode(of = "listaTecnicaMultiploOutputCompositeKey")
@NoArgsConstructor
public class BillOfMaterialsOutput {

    @EmbeddedId
    @NonNull
    private ListaTecnicaMultiploOutputCompositeKey listaTecnicaMultiploOutputCompositeKey;

    private Double quantidadeBase;

    @lombok.Getter(AccessLevel.NONE)
    @ManyToOne(fetch = FetchType.LAZY)
    private UnitOfMeasure unidadeMedida;

    public BillOfMaterialsOutput(MultiOutputBillOfMaterials listaTecnicaMultiplo, Material materialOutput) {

        this.listaTecnicaMultiploOutputCompositeKey = new ListaTecnicaMultiploOutputCompositeKey(
                listaTecnicaMultiplo,
                materialOutput);

    }

    public MultiOutputBillOfMaterials getListaTecnicaMultiplo() {

        return listaTecnicaMultiploOutputCompositeKey.getListaTecnicaMultiplo();

    }

    public Material getMaterialOutput() {

        return listaTecnicaMultiploOutputCompositeKey.getMaterialOutput();

    }

    public double getQuantidadeBase() {

        if (quantidadeBase == null || !Double.isFinite(quantidadeBase) || quantidadeBase <= 0d) {
            throw new IllegalStateException("Multiple BOM output base quantity must be finite and positive");
        }
        return quantidadeBase;

    }

    public UnitOfMeasure getUnidadeMedida(GlobalParameters parametrosGlobais) {

        return unidadeMedida == null ? parametrosGlobais.getUnidadeMedidaPadraoSNP() : unidadeMedida;

    }

    public void valida() {

        getQuantidadeBase();

    }

    @Data
    @NoArgsConstructor
    @RequiredArgsConstructor
    @Embeddable
    @EqualsAndHashCode
    public static class ListaTecnicaMultiploOutputCompositeKey implements Serializable {

        @NonNull
        @ManyToOne(optional = false, fetch = FetchType.LAZY)
        private MultiOutputBillOfMaterials listaTecnicaMultiplo;

        @NonNull
        @ManyToOne(optional = false, fetch = FetchType.LAZY)
        private Material materialOutput;
    }
}
