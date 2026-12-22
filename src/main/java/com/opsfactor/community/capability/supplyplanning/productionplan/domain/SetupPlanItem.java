package com.opsfactor.community.capability.supplyplanning.productionplan.domain;

import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Output Enterprise de setup planejado por supply plan, recurso, roteiro/BOM e
 * periodo.
 *
 * <p>O Community preserva o plano produtivo basico, mas setup e sequenciamento
 * pertencem ao overlay Enterprise de optimizer/line scheduling. Esta entidade
 * reabre somente a leitura do snapshot ja persistido para exportacao de
 * ocupacao produtiva; ela nao implementa o calculo nem a edicao do Gantt.</p>
 */
@Getter
@Setter
@EqualsAndHashCode(of = "setupPlanLinhaCompositeKey")
@NoArgsConstructor
@RequiredArgsConstructor
@Entity
@Table(indexes = @Index(columnList = "supply_plan_id, data_referencia, lista_tecnica_id, recurso_produtivo_id, roteiro_id, "
                + "versao_producao_id", unique = true))
public class SetupPlanItem implements Serializable {

    /**
     * Chave funcional do setup calculado para um periodo e recurso produtivo.
     */
    @EmbeddedId
    @NonNull
    private SetupPlanLinhaCompositeKey setupPlanLinhaCompositeKey;

    /**
     * Modo de sequenciamento que originou a linha de setup.
     */
    @Enumerated(EnumType.ORDINAL)
    private SupplyPlanExecutionProfile.OtimizadorInteligenciaArtificial tipoSequenciamentoLinha;

    /**
     * Horas de setup alocadas ao periodo no modo SNP scheduling.
     */
    private Double numeroHorasSetupSequenciamentoSNP;

    /**
     * Posicao da alocacao de setup dentro do periodo no modo SNP scheduling.
     */
    private Integer posicaoSequenciaPeriodoSequenciamentoSNP;

    /**
     * Chave composta do output de setup.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @RequiredArgsConstructor
    @Embeddable
    @EqualsAndHashCode
    public static class SetupPlanLinhaCompositeKey implements Serializable {

        /**
         * Supply plan que gerou o setup.
         */
        @ManyToOne(optional = false)
        @NonNull
        private SupplyPlan supplyPlan;

        /**
         * Recurso produtivo ocupado pelo setup.
         */
        @ManyToOne(optional = false)
        @NonNull
        private ProductionResource recursoProdutivo;

        /**
         * Versao de producao associada ao setup.
         */
        @ManyToOne(optional = false)
        @NonNull
        private ProductionVersion versaoProducao;

        /**
         * Roteiro associado ao setup.
         */
        @ManyToOne(optional = false)
        @NonNull
        private Routing roteiro;

        /**
         * Lista tecnica associada ao setup.
         */
        @ManyToOne(optional = false)
        @NonNull
        private BillOfMaterials listaTecnica;

        /**
         * Periodo de referencia do setup.
         */
        @NonNull
        private LocalDateTime dataReferencia;

    }

    public SupplyPlan getSupplyPlan() {

        return setupPlanLinhaCompositeKey.getSupplyPlan();

    }

    public ProductionResource getRecursoProdutivo() {

        return setupPlanLinhaCompositeKey.getRecursoProdutivo();

    }

    public ProductionVersion getVersaoProducaoCadastrada() {

        return setupPlanLinhaCompositeKey.getVersaoProducao();

    }

    public ProductionVersion getVersaoProducaoAlocadaOuNulaSeInexistente() {

        return getVersaoProducaoCadastrada().isVersaoProducaoInexistente()
                ? null
                : getVersaoProducaoCadastrada();

    }

    public Routing getRoteiro() {

        return setupPlanLinhaCompositeKey.getRoteiro();

    }

    public BillOfMaterials getListaTecnica() {

        return setupPlanLinhaCompositeKey.getListaTecnica();

    }

    public LocalDateTime getDataReferencia() {

        return setupPlanLinhaCompositeKey.getDataReferencia();

    }

    public SupplyPlanExecutionProfile.OtimizadorInteligenciaArtificial getTipoSequenciamentoLinha() {

        return tipoSequenciamentoLinha == null
                ? SupplyPlanExecutionProfile.OtimizadorInteligenciaArtificial.DESABILITADO
                : tipoSequenciamentoLinha;

    }

    public Double getNumeroHorasSetupSequenciamentoSNP() {

        return numeroHorasSetupSequenciamentoSNP == null
                ? 0.0d
                : numeroHorasSetupSequenciamentoSNP;

    }

}
