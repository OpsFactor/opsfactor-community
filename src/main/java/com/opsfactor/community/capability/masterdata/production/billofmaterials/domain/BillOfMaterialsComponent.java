package com.opsfactor.community.capability.masterdata.production.billofmaterials.domain;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import java.io.Serializable;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

/**
 * Componente de uma lista tecnica Community.
 *
 * <p>A chave composta fixa a combinacao lista tecnica/material componente. A
 * linha informa quantidade e unidade de medida fisica consumida pelo Supply
 * Planning heuristico, sem carregar custos ou restricoes Enterprise.</p>
 */
@Entity
@Data
@ToString(of="listaTecnicaComponenteCompositeKey")
@EqualsAndHashCode(of = "listaTecnicaComponenteCompositeKey")
@NoArgsConstructor
@RequiredArgsConstructor
public class BillOfMaterialsComponent {

    @EmbeddedId
    @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
    private ListaTecnicaComponenteCompositeKey listaTecnicaComponenteCompositeKey;

    @Data // lombok: @ToString, @EqualsAndHashCode, @Getter on all fields @Setter on all non-final fields, and @RequiredArgsConstructor
    @NoArgsConstructor
    @RequiredArgsConstructor
    @Embeddable
    @EqualsAndHashCode
    public static class ListaTecnicaComponenteCompositeKey implements Serializable {

        @ManyToOne(optional = false, fetch = FetchType.LAZY)
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private BillOfMaterials listaTecnica;
        
        @ManyToOne(optional = false, fetch = FetchType.LAZY)
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private Material materialComponente;
                
    }
        
    @Getter(AccessLevel.NONE)
    @ManyToOne
    private UnitOfMeasure unidadeMedidaMaterialComponente;
    
    private Double quantidade;
    
    public BillOfMaterials getListaTecnica() {
        return listaTecnicaComponenteCompositeKey.getListaTecnica();
    }
    
    public Material getMaterialComponente() {
        return listaTecnicaComponenteCompositeKey.getMaterialComponente();
    }
    
    public UnitOfMeasure getUnidadeMedidaMaterialComponenteCadastrada() {
        return unidadeMedidaMaterialComponente;
    }

    public UnitOfMeasure getUnidadeMedidaMaterialComponente(GlobalParameters parametrosGlobais) {
        return (unidadeMedidaMaterialComponente == null) ? parametrosGlobais.getUnidadeMedidaPadraoSNP() : unidadeMedidaMaterialComponente;
    }
    
    /** Effective component consumption; absence retains the historical unitary default. */
    public Double getQuantidade() {

        if (quantidade == null) {
            return 1d;
        }
        if (!Double.isFinite(quantidade) || quantidade <= 0d) {
            throw new IllegalStateException("BOM component " + getListaTecnica().getId()
                    + "/" + getMaterialComponente().getId()
                    + " quantity must be finite and positive; received " + quantidade);
        }
        return quantidade;

    }
    
    /** Returns the persisted quantity without applying the calculation default. */
    public Double getQuantidadeCadastrada() {

        return quantidade;

    }

    public Material getMaterial() {
        return getListaTecnicaComponenteCompositeKey().getMaterialComponente();
    }
        
}
