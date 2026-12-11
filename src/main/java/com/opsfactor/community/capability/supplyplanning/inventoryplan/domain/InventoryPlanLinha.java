package com.opsfactor.community.capability.supplyplanning.inventoryplan.domain;

import com.opsfactor.community.capability.configuration.domain.ParametrosGlobais;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Produto;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnidadeMedida;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlanningDataContract;
import com.opsfactor.community.platform.utility.Constantes;
import lombok.*;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Linha de estoque projetado, safety stock e estoque maximo do Supply Plan.
 *
 * <p>O saldo livre de fechamento é gravado nas versões irrestrita, restrita
 * e de trabalho. As posições de bloqueio e empenho e suas movimentações vêm
 * da fotografia transacional compartilhada entre as três versões.</p>
 */
@Data // lombok: @ToString, @EqualsAndHashCode, @Getter on all fields @Setter on all non-final fields, and @RequiredArgsConstructor
@EqualsAndHashCode(of="inventoryPlanLinhaCompositeKey")
@NoArgsConstructor
@RequiredArgsConstructor
@Entity
@Table(indexes = @Index(columnList = "supply_plan_id, data_referencia, location_id, produto_id", unique = true))
public class InventoryPlanLinha {

    /**
     * Chave composta de ReplenishmentPlan
     */
    @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
    @EmbeddedId
    private InventoryPlanLinhaCompositeKey inventoryPlanLinhaCompositeKey;

    /**
     * Chave composta de ReplenishmentPlanLinha
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @RequiredArgsConstructor
    @Embeddable
    @EqualsAndHashCode
    public static class InventoryPlanLinhaCompositeKey implements Serializable {

        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        @ManyToOne(optional = false)
        private SupplyPlan supplyPlan;

        /**
         * Location do estoque
         */
        @ManyToOne(optional = false)
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private Location location;
                        
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        @ManyToOne(optional = false)
        private Produto produto;
        
        /**
         * Último segundo do período
         */
        @NonNull // null check pelo lombok : também usado para definir campos obrigatórios no construtor lombok
        private LocalDateTime dataReferencia;
        
    }
    
    @Getter(AccessLevel.NONE)
    @ManyToOne
    private UnidadeMedida unidadeMedida;
    
    // estoque de segurança e estoque máximo : irrestrito
    private Double quantidadeEstoqueSegurancaIrrestrito;

    private Double quantidadeEstoqueMaximoIrrestrito;

    // estoque de segurança : restrito
    private Double quantidadeEstoqueSegurancaRestrito;

    private Double quantidadeEstoqueMaximoRestrito;

    // estoque projetado
    private Double quantidadeEstoqueLivreProjetadoIrrestrito;

    // estoque projetado com as restrições de abastecimento ao longo da cadeia
    private Double quantidadeEstoqueLivreProjetadoRestrito;

    // estoque da versão de trabalho do plano
    private Double quantidadeEstoqueLivreProjetadoTrabalho;

    // valor derivado de remessas em aberto. não deduz o estoque da origem, 
    // portanto não é salvo no distribution plan linha
    // CONSIDERADO NOS CÁLCULOS COMO ENTRADA BASELINE, NÃO COMO ESTOQUE
    private Double quantidadeEstoqueTransitoInbound;

    /** Posição retida no fim do bucket; null em resultados sem essa fotografia. */
    private Double quantidadeEstoqueBloqueado;

    /** Entrada no estoque livre devido à liberação de lotes no bucket. */
    private Double quantidadeLiberacaoEstoqueBloqueado;
    
    /** Posição comercial de fechamento, incluindo a abertura técnica em P−1. */
    private Double quantidadeEstoqueEmpenhado;

    /** Saída de estoque empenhado ao longo do período. */
    private Double quantidadeSaidaEstoqueEmpenhado;

    /** Salva apenas a posição e a movimentação com quantidade. */
    public void registraEstoqueEmpenhado(double saldo, double saida) {

        quantidadeEstoqueEmpenhado = saldo == 0.0 ? null : saldo;
        quantidadeSaidaEstoqueEmpenhado = saida == 0.0 ? null : saida;

    }

    /** Reconcilia livre, bloqueado e empenhado medidos no mesmo fechamento. */
    public double getQuantidadeEstoqueFisicoProjetado(Constantes.TipoPlano tipoPlano) {

        return getQuantidadeEstoqueProjetado(tipoPlano)
                + (quantidadeEstoqueBloqueado == null ? 0.0 : quantidadeEstoqueBloqueado)
                + (quantidadeEstoqueEmpenhado == null ? 0.0 : quantidadeEstoqueEmpenhado);

    }

    /** Indica se as posições ou os movimentos segregados precisam de uma linha. */
    public boolean possuiEstoqueSegregado() {

        return (quantidadeEstoqueBloqueado != null && quantidadeEstoqueBloqueado != 0.0)
                || (quantidadeLiberacaoEstoqueBloqueado != null && quantidadeLiberacaoEstoqueBloqueado != 0.0)
                || (quantidadeEstoqueEmpenhado != null && quantidadeEstoqueEmpenhado != 0.0)
                || (quantidadeSaidaEstoqueEmpenhado != null && quantidadeSaidaEstoqueEmpenhado != 0.0);

    }

    public Location getLocation() {
        return inventoryPlanLinhaCompositeKey.getLocation();
    }
    
    public Produto getProduto() {
        return inventoryPlanLinhaCompositeKey.getProduto();
    }
    
    /** Unit recorded on this physical inventory line, before applying any default. */
    public UnidadeMedida getUnidadeMedidaCadastrada() {

        return unidadeMedida;

    }

    public UnidadeMedida getUnidadeMedida(ParametrosGlobais parametrosGlobais) {
        return (unidadeMedida == null) ? parametrosGlobais.getUnidadeMedidaPadraoSNP() : unidadeMedida;
    }
    
    public SupplyPlan getSupplyPlan() {
        return inventoryPlanLinhaCompositeKey.getSupplyPlan();
    }
    
    public LocalDateTime getDataReferencia() {
        return inventoryPlanLinhaCompositeKey.getDataReferencia();
    }


    public double getEstoqueMaximoIrrestrito() {

        return Math.max(getQuantidadeEstoqueMaximoIrrestrito(), getQuantidadeEstoqueSegurancaIrrestrito());

    }

    public double getEstoqueMaximoRestrito() {

        return Math.max(getQuantidadeEstoqueMaximoRestrito(), getQuantidadeEstoqueSegurancaRestrito());

    }

    /** Define o saldo livre gravado para a versão correspondente. */
    public void setQuantidadeEstoqueProjetadoIrrestrito(Double quantidade) {

        quantidadeEstoqueLivreProjetadoIrrestrito = quantidade;

    }

    public double getQuantidadeEstoqueProjetadoIrrestrito() {
        return quantidadeEstoqueLivreProjetadoIrrestrito == null ? 0.0 : quantidadeEstoqueLivreProjetadoIrrestrito;
    }

    /** Define o saldo livre gravado para a versão correspondente. */
    public void setQuantidadeEstoqueProjetadoTrabalho(Double quantidade) {

        quantidadeEstoqueLivreProjetadoTrabalho = quantidade;

    }

    public double getQuantidadeEstoqueProjetadoTrabalho() {
        return quantidadeEstoqueLivreProjetadoTrabalho == null ? 0.0 : quantidadeEstoqueLivreProjetadoTrabalho;
    }

    /** Define o saldo livre gravado para a versão correspondente. */
    public void setQuantidadeEstoqueProjetadoRestrito(Double quantidade) {

        quantidadeEstoqueLivreProjetadoRestrito = quantidade;

    }

    public double getQuantidadeEstoqueProjetadoRestrito() {
        return quantidadeEstoqueLivreProjetadoRestrito == null ? 0.0 : quantidadeEstoqueLivreProjetadoRestrito;
    }

    public double getQuantidadeEstoqueSegurancaIrrestrito() {
        return getQuantidadeInventoryPlanNaoNegativaOuZero(quantidadeEstoqueSegurancaIrrestrito,
                "unrestricted safety stock");
    }

    public double getQuantidadeEstoqueSegurancaRestrito() {
        return getQuantidadeInventoryPlanNaoNegativaOuZero(quantidadeEstoqueSegurancaRestrito,
                "restricted safety stock");
    }

    public double getQuantidadeEstoqueMaximoIrrestrito() {
        return getQuantidadeInventoryPlanNaoNegativaOuZero(
                quantidadeEstoqueMaximoIrrestrito,
                "unrestricted maximum stock");
    }

    public double getQuantidadeEstoqueMaximoRestrito() {
        return getQuantidadeInventoryPlanNaoNegativaOuZero(
                quantidadeEstoqueMaximoRestrito,
                "restricted maximum stock");
    }

    public double getQuantidadeEstoqueTransitoInbound() {
        return getQuantidadeInventoryPlanNaoNegativaOuZero(
                quantidadeEstoqueTransitoInbound,
                "inbound transit stock");
    }

    /**
     * Valida quantidades auxiliares persistidas no Inventory Plan antes de
     * conversoes de unidade ou exposicao
     * para Planning Book.
     *
     * <p>Null continua ausencia operacional zero. Valor presente negativo ou
     * nao finito em safety stock, estoque maximo ou estoque em transito indica
     * snapshot fisico quebrado e nao deve virar zero silencioso.</p>
     */
    private double getQuantidadeInventoryPlanNaoNegativaOuZero(
            Number quantidadeInventoryPlan,
            String nomeCampoQuantidade) {

        if (quantidadeInventoryPlan == null) {
            return 0.0d;
        }

        double valorQuantidadeInventoryPlan = quantidadeInventoryPlan.doubleValue();
        if (!Double.isFinite(valorQuantidadeInventoryPlan)
                || valorQuantidadeInventoryPlan < 0.0d) {
            throw new IllegalStateException(
                    "Inventory plan quantity "
                            + nomeCampoQuantidade
                            + " must be finite and non-negative for "
                            + getContextoLinhaParaMensagem()
                            + ": "
                            + valorQuantidadeInventoryPlan
                            + ".");
        }
        return valorQuantidadeInventoryPlan;

    }

    private String getContextoLinhaParaMensagem() {

        return "material "
                + getProdutoIdParaMensagem()
                + " / location "
                + getLocationIdParaMensagem()
                + " / reference date "
                + getDataReferenciaParaMensagem();

    }

    private String getProdutoIdParaMensagem() {

        if (inventoryPlanLinhaCompositeKey == null
                || inventoryPlanLinhaCompositeKey.getProduto() == null
                || inventoryPlanLinhaCompositeKey.getProduto().getId() == null) {
            return "<sem-material>";
        }
        return inventoryPlanLinhaCompositeKey.getProduto().getId();

    }

    private String getLocationIdParaMensagem() {

        if (inventoryPlanLinhaCompositeKey == null
                || inventoryPlanLinhaCompositeKey.getLocation() == null
                || inventoryPlanLinhaCompositeKey.getLocation().getId() == null) {
            return "<sem-location>";
        }
        return inventoryPlanLinhaCompositeKey.getLocation().getId();

    }

    private String getDataReferenciaParaMensagem() {

        if (inventoryPlanLinhaCompositeKey == null
                || inventoryPlanLinhaCompositeKey.getDataReferencia() == null) {
            return "<sem-data>";
        }
        return inventoryPlanLinhaCompositeKey.getDataReferencia().toString();

    }

    public double getQuantidadeEstoqueProjetado(Constantes.TipoPlano tipoPlano) {

        switch(tipoPlano) {
            case PLANO_IRRESTRITO:
                return getQuantidadeEstoqueProjetadoIrrestrito();
            case PLANO_RESTRITO:
                return getQuantidadeEstoqueProjetadoRestrito();
            case PLANO_TRABALHO:
                return getQuantidadeEstoqueProjetadoTrabalho();
            default:
                throw unsupportedTipoPlano("getQuantidadeEstoqueProjetado", tipoPlano);
        }

    }

    public void setQuantidadeEstoqueProjetado(
            double valor,
            Constantes.TipoPlano tipoPlano) {

        switch(tipoPlano) {
            case PLANO_IRRESTRITO:
                setQuantidadeEstoqueProjetadoIrrestrito(valor);
                return;
            case PLANO_RESTRITO:
                setQuantidadeEstoqueProjetadoRestrito(valor);
                return;
            case PLANO_TRABALHO:
                setQuantidadeEstoqueProjetadoTrabalho(valor);
                return;
            default:
                throw unsupportedTipoPlano("setQuantidadeEstoqueProjetado", tipoPlano);
        }

    }

    public void setQuantidadeEstoqueProjetadoEmUnidadeMedida(
            double valor,
            UnidadeMedida unidadeMedidaValor,
            Constantes.TipoPlano tipoPlano,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaInventoryPlanLinha = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                unidadeMedidaValor,
                getUnidadeMedida(parametrosGlobais));

        setQuantidadeEstoqueProjetado(valor * conversaoParaUnidadeMedidaInventoryPlanLinha, tipoPlano);

    }

    public double getQuantidadeEstoqueProjetadoNaUnidadeTarget(
            Constantes.TipoPlano tipoPlano,
            UnidadeMedida unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaTarget = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                getUnidadeMedida(parametrosGlobais),
                unidadeMedidaTarget);

        return getQuantidadeEstoqueProjetado(tipoPlano) * conversaoParaUnidadeMedidaTarget;

    }

    /**
     * Retorna o estoque de segurança (minimo) em quantidade na unidade de medida target
     * No caso de modelo kanban se retorna o estoque target kanban
     */
    public double getQuantidadeEstoqueSeguranca(Constantes.TipoPlano tipoPlano) {

        switch(tipoPlano) {
            case PLANO_IRRESTRITO:
                return getQuantidadeEstoqueSegurancaIrrestrito();
            case PLANO_RESTRITO:
                return getQuantidadeEstoqueSegurancaRestrito();
            case PLANO_TRABALHO:
                return getQuantidadeEstoqueSegurancaIrrestrito(); // retorna o plano irrestrito
            default:
                throw unsupportedTipoPlano("getQuantidadeEstoqueSeguranca", tipoPlano);
        }

    }

    /**
     * Retorna o estoque de segurança (minimo) em quantidade na unidade de medida target
     * No caso de modelo kanban se retorna o estoque target kanban
     */
    public double getQuantidadeEstoqueSegurancaNaUnidadeTarget(
            Constantes.TipoPlano tipoPlano,
            UnidadeMedida unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaTarget = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                getUnidadeMedida(parametrosGlobais),
                unidadeMedidaTarget);

        return getQuantidadeEstoqueSeguranca(tipoPlano) * conversaoParaUnidadeMedidaTarget;

    }

    public void setQuantidadeEstoqueSeguranca(
            double valor,
            Constantes.TipoPlano tipoPlano) {

        switch(tipoPlano) {
            case PLANO_IRRESTRITO:
                setQuantidadeEstoqueSegurancaIrrestrito(valor);
                return;
            case PLANO_RESTRITO:
                setQuantidadeEstoqueSegurancaRestrito(valor);
                return;
            case PLANO_TRABALHO:
                // O work plan reutiliza a mesma coluna persistida de safety stock usada no irrestrito.
                setQuantidadeEstoqueSegurancaIrrestrito(valor);
                return;
            default:
                throw unsupportedTipoPlano("setQuantidadeEstoqueSeguranca", tipoPlano);
        }

    }

    public void setQuantidadeEstoqueSegurancaEmUnidadeMedida(
            double valor,
            UnidadeMedida unidadeMedidaValor,
            Constantes.TipoPlano tipoPlano,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaInventoryPlanLinha = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                unidadeMedidaValor,
                getUnidadeMedida(parametrosGlobais));

        setQuantidadeEstoqueSeguranca(valor * conversaoParaUnidadeMedidaInventoryPlanLinha, tipoPlano);

    }

    /** Distingue o máximo zero materializado da posição que não tem esse cálculo salvo. */
    public boolean possuiEstoqueMaximoGravado(Constantes.TipoPlano tipoPlano) {

        return switch (tipoPlano) {
            case PLANO_RESTRITO -> quantidadeEstoqueMaximoRestrito != null;
            case PLANO_IRRESTRITO, PLANO_TRABALHO -> quantidadeEstoqueMaximoIrrestrito != null;
            default -> throw unsupportedTipoPlano("possuiEstoqueMaximoGravado", tipoPlano);
        };

    }

    public double getQuantidadeEstoqueMaximo(Constantes.TipoPlano tipoPlano) {

        switch(tipoPlano) {
            case PLANO_IRRESTRITO:
                return getEstoqueMaximoIrrestrito();
            case PLANO_RESTRITO:
                return getQuantidadeEstoqueMaximoRestrito();
            case PLANO_TRABALHO:
                return getEstoqueMaximoIrrestrito(); // retorna o plano irrestrito
            default:
                throw unsupportedTipoPlano("getQuantidadeEstoqueMaximo", tipoPlano);
        }

    }

    /**
     * Retorna o estoque maximo em quantidade na unidade de medida target
     * Caso o estoque máximo não exista (ex. não cadastrado ou modelo kanban) se retorna o estoque de segurança
     */
    public double getQuantidadeEstoqueMaximoNaUnidadeTarget(
            Constantes.TipoPlano tipoPlano,
            UnidadeMedida unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaTarget = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                getUnidadeMedida(parametrosGlobais),
                unidadeMedidaTarget);

        return getQuantidadeEstoqueMaximo(tipoPlano) * conversaoParaUnidadeMedidaTarget;

    }

    public void setQuantidadeEstoqueMaximo(
            double valor,
            Constantes.TipoPlano tipoPlano) {

        switch(tipoPlano) {
            case PLANO_IRRESTRITO:
                setQuantidadeEstoqueMaximoIrrestrito(valor);
                return;
            case PLANO_RESTRITO:
                setQuantidadeEstoqueMaximoRestrito(valor);
                return;
            case PLANO_TRABALHO:
                // O work plan reutiliza a mesma coluna persistida de estoque maximo usada no irrestrito.
                setQuantidadeEstoqueMaximoIrrestrito(valor);
                return;
            default:
                throw unsupportedTipoPlano("setQuantidadeEstoqueMaximo", tipoPlano);
        }

    }

    public void setQuantidadeEstoqueMaximoEmUnidadeMedida(
            double valor,
            UnidadeMedida unidadeMedidaValor,
            Constantes.TipoPlano tipoPlano,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaInventoryPlanLinha = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                unidadeMedidaValor,
                getUnidadeMedida(parametrosGlobais));

        setQuantidadeEstoqueMaximo(valor * conversaoParaUnidadeMedidaInventoryPlanLinha, tipoPlano);

    }

    public double getQuantidadeEstoqueTransitoInboundNaUnidadeTarget(
            UnidadeMedida unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaTarget = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                getUnidadeMedida(parametrosGlobais),
                unidadeMedidaTarget);

        return getQuantidadeEstoqueTransitoInbound() * conversaoParaUnidadeMedidaTarget;

    }

    public void setQuantidadeEstoqueTransitoInboundEmUnidadeMedida(
            double valor,
            UnidadeMedida unidadeMedidaValor,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        ParametrosGlobais parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeMedidaInventoryPlanLinha = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getProduto(),
                unidadeMedidaValor,
                getUnidadeMedida(parametrosGlobais));

        setQuantidadeEstoqueTransitoInbound(valor * conversaoParaUnidadeMedidaInventoryPlanLinha);

    }

    private IllegalArgumentException unsupportedTipoPlano(
            String operationName,
            Constantes.TipoPlano tipoPlano) {

        return SupplyPlanningDataContract.unsupportedTipoPlano(
                InventoryPlanLinha.class,
                operationName,
                tipoPlano,
                Constantes.TipoPlano.PLANO_IRRESTRITO,
                Constantes.TipoPlano.PLANO_RESTRITO,
                Constantes.TipoPlano.PLANO_TRABALHO);

    }

}
