package com.opsfactor.community.capability.supplyplanning.supplyplan.domain;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes.TipoPlano;
import lombok.*;

import jakarta.annotation.Nullable;
import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.function.DoubleUnaryOperator;

/**
 * Linha de demanda direta considerada pelo Supply Planning Community.
 *
 * <p>O Community alimenta o canal `PLANO_DEMANDA` a partir do Demand Plan e
 * deixa `CARTEIRA` zerado. Os campos de valores permanecem por compatibilidade
 * de schema e para overlay Enterprise, mas nao entram em calculo financeiro no
 * runtime Community.</p>
 */
@EqualsAndHashCode(of="demandaDiretaConsideradaLinhaCompositeKey")
@AllArgsConstructor
@NoArgsConstructor
@RequiredArgsConstructor
@Getter
@Setter
@Builder
@Entity
@Table(indexes = @Index(columnList = "supply_plan_id, data_referencia, location_id, material_id", unique = true))
public class ConsideredDirectDemandItem {

    @EmbeddedId
    @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
    private ConsideredDirectDemandItem.DemandaDiretaConsideradaLinhaCompositeKey demandaDiretaConsideradaLinhaCompositeKey;

    @NoArgsConstructor
    @RequiredArgsConstructor
    @Embeddable
    @Getter 
    @Setter
    @EqualsAndHashCode
    public static class DemandaDiretaConsideradaLinhaCompositeKey implements Serializable {
        
        @ManyToOne(optional = false, fetch = FetchType.LAZY)
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private SupplyPlan supplyPlan;
        
        @ManyToOne(optional = false, fetch = FetchType.LAZY) // lazy para evitar N+1 onde produto busca precoCogsPadrao
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private Location location;
        
        @ManyToOne(optional = false, fetch = FetchType.LAZY) // lazy para evitar N+1 onde produto busca precoCogsPadrao
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private Material material;
        /**
         * A data de referência indica qual o período para o qual se está estimando a venda.
         * Pode representar uma data / semana / mês
         */
        @NonNull // torna campo obrigatório e parâmetro do construtor gerado pelo @Data (lombok)
        private LocalDateTime dataReferencia;
        
    }
    
    @Getter(AccessLevel.NONE)
    @ManyToOne
    private UnitOfMeasure unidadeMedida;
    
    // --------------------- DADOS ORIGINAIS, SEM APLICAR MAJORAÇÃO DP/CARTEIRA -------------------
    // QUANTIDADE PARA:
    // 1) PLANO DEMANDA NA PRÓPRIA LOCATION
    // 2) CARTEIRA COM DESTINO = ESTA LOCATION (CLIENTE FINAL)
    // 3) CARTEIRA SEM DESTINO COM ORIGEM NESTA LOCATION
    private Double quantidadePlanoDemandaOriginal;
    private Double quantidadeCarteiraOriginal;

    // QUANTIDADE PARA:
    // 1) PLANO DE DEMANDA PROPAGADO PARA LOCATION INTERNA
    // 2) CARTEIRA COM ORIGEM OU DESTINO = LOCATION CLIENTE FINAL PROPAGADO PARA LOCATION INTERNA
    // usados nos casos em que o perfil de execução determina a consolidação da demanda no nível location interna
    // a demanda é propagada de lead time até as locations internas -----------------------------
    private Double quantidadePlanoDemandaOriginalPropagadaLocationInterna;
    private Double quantidadeCarteiraOriginalPropagadaLocationInterna;

    // FATURAMENTO E CUSTOS PARA:
    // 1) PLANO DEMANDA NA PRÓPRIA LOCATION
    // 2) CARTEIRA COM DESTINO = ESTA LOCATION (CLIENTE FINAL)
    // 3) CARTEIRA SEM DESTINO COM ORIGEM NESTA LOCATION
    private Double grossSalesPlanoDemandaOriginal;
    private Double custoFretePlanoDemandaOriginal;
    private Double custoImpostosPlanoDemandaOriginal;
    private Double grossSalesCarteiraOriginal;
    private Double custoFreteCarteiraOriginal;
    private Double custoImpostosCarteiraOriginal;

    // FATURAMENTO E CUSTOS PARA:
    // 1) PLANO DE DEMANDA PROPAGADO PARA LOCATION INTERNA
    // 2) CARTEIRA COM ORIGEM OU DESTINO = LOCATION CLIENTE FINAL PROPAGADO PARA LOCATION INTERNA
    // (apenas se perfil de execução
    // indicar consolidação em locations internas)
    private Double grossSalesPlanoDemandaOriginalPropagadaLocationInterna;
    private Double custoFretePlanoDemandaOriginalPropagadaLocationInterna;
    private Double custoImpostosPlanoDemandaOriginalPropagadaLocationInterna;
    private Double grossSalesCarteiraOriginalPropagadaLocationInterna;
    private Double custoFreteCarteiraOriginalPropagadaLocationInterna;
    private Double custoImpostosCarteiraOriginalPropagadaLocationInterna;

    // ------------ DADOS COM MAJORAÇÃO DP/CARTEIRA PARA USO NO SUPPLY PLAN  -------------------
    // DEMANDA DIRETA (CONSIDERADA EFETIVAMENTE NO SUPPLY PLAN) PARA PROJEÇÃO DE ESTOQUES
    // incorpora a regra de majoração da demanda (DP vs carteira)
    private Double quantidadeDemandaDiretaPlanoDemandaIrrestrita;
    private Double grossSalesDemandaDiretaPlanoDemandaIrrestrita;
    private Double custoFreteDemandaDiretaPlanoDemandaIrrestrita;
    private Double custoImpostosDemandaDiretaPlanoDemandaIrrestrita;
    private Double quantidadeDemandaDiretaCarteiraIrrestrita;
    private Double grossSalesDemandaDiretaCarteiraIrrestrita;
    private Double custoFreteDemandaDiretaCarteiraIrrestrita;
    private Double custoImpostosDemandaDiretaCarteiraIrrestrita;

    private Double quantidadeDemandaDiretaPlanoDemandaRestrita;
    private Double grossSalesDemandaDiretaPlanoDemandaRestrita;
    private Double custoFreteDemandaDiretaPlanoDemandaRestrita;
    private Double custoImpostosDemandaDiretaPlanoDemandaRestrita;
    private Double quantidadeDemandaDiretaCarteiraRestrita;

    /** Open orders split by whether the quantity has entered picking. Null identifies historical plans. */
    private Double quantidadeSaldoSemRemessa;
    private Double quantidadeRemessaEmSeparacao;
    private Double quantidadeSaldoSemRemessaAtendidaRestrita;
    private Double quantidadeRemessaEmSeparacaoAtendidaRestrita;

    /** Volumes de remessas no período da saída física ou projetada, fora das medidas do motor. */
    private Double quantidadeRemessaSaidaSolicitada;
    private Double quantidadeRemessaSaidaAtendida;

    /** Saldo atendido de venda local que ainda não entrou em uma remessa. */
    private Double quantidadeSaldoLocalSemRemessaAtendido;


    /** Attributes available units to picked shipments first in a heuristic result. */
    public void registraAtendimentoHeuristico(double quantidadeAtendida) {

        if (quantidadeRemessaEmSeparacao == null) {
            return;
        }
        quantidadeRemessaEmSeparacaoAtendidaRestrita = Math.min(quantidadeAtendida, quantidadeRemessaEmSeparacao);
        quantidadeSaldoSemRemessaAtendidaRestrita = Math.max(0, quantidadeAtendida - quantidadeRemessaEmSeparacaoAtendidaRestrita);

    }

    /** Accumulates a disjoint quantity from a single open-order snapshot. */
    public synchronized void adicionaParcelaDaOrdem(double quantidade, boolean remessaEmSeparacao) {

        double semRemessa = quantidadeSaldoSemRemessa == null ? 0 : quantidadeSaldoSemRemessa;
        double emSeparacao = quantidadeRemessaEmSeparacao == null ? 0 : quantidadeRemessaEmSeparacao;
        quantidadeSaldoSemRemessa = semRemessa + (remessaEmSeparacao ? 0 : quantidade);
        quantidadeRemessaEmSeparacao = emSeparacao + (remessaEmSeparacao ? quantidade : 0);

    }

    private Double grossSalesDemandaDiretaCarteiraRestrita;
    private Double custoFreteDemandaDiretaCarteiraRestrita;
    private Double custoImpostosDemandaDiretaCarteiraRestrita;

    // DEMANDA DIRETA PARA CÁLCULO DOS SAFETY STOCKS (PODE USAR OUTRO MODELO DE MAJORAÇÃO DP/CARTEIRA) : SEMPRE IRRESTRITO
    // incorpora a regra de majoração da demanda (DP vs carteira)
    private Double quantidadeDemandaDiretaEstoqueSeguranca;

    // Importante : os valores em R$ deverão ser obtidos através do cruzamento com o demand plan com o pricing plan

    public Location getLocation() {
        return demandaDiretaConsideradaLinhaCompositeKey.getLocation();
    }
    
    public Material getMaterial(){
        return demandaDiretaConsideradaLinhaCompositeKey.getMaterial();
    }
   
    public UnitOfMeasure getUnidadeMedidaCadastrado() {
        return unidadeMedida;
    }
    public UnitOfMeasure getUnidadeMedida(GlobalParameters parametrosGlobais) {
        return (unidadeMedida == null) ? parametrosGlobais.getUnidadeMedidaPadraoSNP() : unidadeMedida;
    }

    public SupplyPlan getSupplyPlan() {
        return demandaDiretaConsideradaLinhaCompositeKey.getSupplyPlan();
    }

    public LocalDateTime getDataReferencia(){
        return demandaDiretaConsideradaLinhaCompositeKey.getDataReferencia();
    }

    // GETTERS - QUANTIDADE SELLOUT
    public double getQuantidadePlanoDemandaOriginal() {
        return getQuantidadeDemandaDiretaOuZero(
                quantidadePlanoDemandaOriginal,
                "original demand plan",
                true);
    }
    public double getQuantidadeCarteiraOriginal() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeCarteiraOriginal,
                "original customer orders");
    }
    public double getQuantidadePlanoDemandaOriginalPropagadaLocationInterna() {
        return getQuantidadeDemandaDiretaOuZero(
                quantidadePlanoDemandaOriginalPropagadaLocationInterna,
                "propagated original demand plan",
                true);
    }
    public double getQuantidadeCarteiraOriginalPropagadaLocationInterna() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeCarteiraOriginalPropagadaLocationInterna,
                "propagated original customer orders");
    }
    public double getGrossSalesPlanoDemandaOriginal() {
        return (grossSalesPlanoDemandaOriginal == null) ? 0 : grossSalesPlanoDemandaOriginal;
    }
    public double getCustoFretePlanoDemandaOriginal() {
        return (custoFretePlanoDemandaOriginal == null) ? 0 : custoFretePlanoDemandaOriginal;
    }
    public double getCustoImpostosPlanoDemandaOriginal() {
        return (custoImpostosPlanoDemandaOriginal == null) ? 0 : custoImpostosPlanoDemandaOriginal;
    }
    public double getGrossSalesCarteiraOriginal() {
        return (grossSalesCarteiraOriginal == null) ? 0 : grossSalesCarteiraOriginal;
    }
    public double getCustoFreteCarteiraOriginal() {
        return (custoFreteCarteiraOriginal == null) ? 0 : custoFreteCarteiraOriginal;
    }
    public double getCustoImpostosCarteiraOriginal() {
        return (custoImpostosCarteiraOriginal == null) ? 0 : custoImpostosCarteiraOriginal;
    }
    public double getGrossSalesPlanoDemandaOriginalPropagadaLocationInterna() {
        return (grossSalesPlanoDemandaOriginalPropagadaLocationInterna == null) ? 0 : grossSalesPlanoDemandaOriginalPropagadaLocationInterna;
    }
    public double getCustoFretePlanoDemandaOriginalPropagadaLocationInterna() {
        return (custoFretePlanoDemandaOriginalPropagadaLocationInterna == null) ? 0 : custoFretePlanoDemandaOriginalPropagadaLocationInterna;
    }
    public double getCustoImpostosPlanoDemandaOriginalPropagadaLocationInterna() {
        return (custoImpostosPlanoDemandaOriginalPropagadaLocationInterna == null) ? 0 : custoImpostosPlanoDemandaOriginalPropagadaLocationInterna;
    }
    public double getGrossSalesCarteiraOriginalPropagadaLocationInterna() {
        return (grossSalesCarteiraOriginalPropagadaLocationInterna == null) ? 0 : grossSalesCarteiraOriginalPropagadaLocationInterna;
    }
    public double getCustoFreteCarteiraOriginalPropagadaLocationInterna() {
        return (custoFreteCarteiraOriginalPropagadaLocationInterna == null) ? 0 : custoFreteCarteiraOriginalPropagadaLocationInterna;
    }
    public double getCustoImpostosCarteiraOriginalPropagadaLocationInterna() {
        return (custoImpostosCarteiraOriginalPropagadaLocationInterna == null) ? 0 : custoImpostosCarteiraOriginalPropagadaLocationInterna;
    }
    public double getQuantidadeDemandaDiretaIrrestrita() {
        return getQuantidadeDemandaDiretaTotalIrrestrita();
    }
    public double getGrossSalesDemandaDiretaIrrestrita() {
        return getGrossSalesDemandaDiretaTotalIrrestrita();
    }
    public double getCustoImpostosDemandaDiretaIrrestrita() {
        return getCustoImpostosDemandaDiretaTotalIrrestrita();
    }
    public double getCustoFreteDemandaDiretaIrrestrita() {
        return getCustoFreteDemandaDiretaTotalIrrestrita();
    }
    public double getQuantidadeDemandaDiretaPlanoDemandaIrrestrita() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeDemandaDiretaPlanoDemandaIrrestrita,
                "unrestricted demand plan direct demand");
    }
    public double getGrossSalesDemandaDiretaPlanoDemandaIrrestrita() {
        return (grossSalesDemandaDiretaPlanoDemandaIrrestrita == null) ? 0 : grossSalesDemandaDiretaPlanoDemandaIrrestrita;
    }
    public double getCustoImpostosDemandaDiretaPlanoDemandaIrrestrita() {
        return (custoImpostosDemandaDiretaPlanoDemandaIrrestrita == null) ? 0 : custoImpostosDemandaDiretaPlanoDemandaIrrestrita;
    }
    public double getCustoFreteDemandaDiretaPlanoDemandaIrrestrita() {
        return (custoFreteDemandaDiretaPlanoDemandaIrrestrita == null) ? 0 : custoFreteDemandaDiretaPlanoDemandaIrrestrita;
    }
    public double getQuantidadeDemandaDiretaCarteiraIrrestrita() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeDemandaDiretaCarteiraIrrestrita,
                "unrestricted customer orders direct demand");
    }
    public double getGrossSalesDemandaDiretaCarteiraIrrestrita() {
        return (grossSalesDemandaDiretaCarteiraIrrestrita == null) ? 0 : grossSalesDemandaDiretaCarteiraIrrestrita;
    }
    public double getCustoImpostosDemandaDiretaCarteiraIrrestrita() {
        return (custoImpostosDemandaDiretaCarteiraIrrestrita == null) ? 0 : custoImpostosDemandaDiretaCarteiraIrrestrita;
    }
    public double getCustoFreteDemandaDiretaCarteiraIrrestrita() {
        return (custoFreteDemandaDiretaCarteiraIrrestrita == null) ? 0 : custoFreteDemandaDiretaCarteiraIrrestrita;
    }
    public double getQuantidadeDemandaDiretaRestrita() {
        return getQuantidadeDemandaDiretaTotalRestrita();
    }
    public double getGrossSalesDemandaDiretaRestrita() {
        return getGrossSalesDemandaDiretaTotalRestrita();
    }
    public double getCustoImpostosDemandaDiretaRestrita() {
        return getCustoImpostosDemandaDiretaTotalRestrita();
    }
    public double getCustoFreteDemandaDiretaRestrita() {
        return getCustoFreteDemandaDiretaTotalRestrita();
    }
    public double getQuantidadeDemandaDiretaPlanoDemandaRestrita() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeDemandaDiretaPlanoDemandaRestrita,
                "restricted demand plan direct demand");
    }
    public double getGrossSalesDemandaDiretaPlanoDemandaRestrita() {
        return (grossSalesDemandaDiretaPlanoDemandaRestrita == null) ? 0 : grossSalesDemandaDiretaPlanoDemandaRestrita;
    }
    public double getCustoImpostosDemandaDiretaPlanoDemandaRestrita() {
        return (custoImpostosDemandaDiretaPlanoDemandaRestrita == null) ? 0 : custoImpostosDemandaDiretaPlanoDemandaRestrita;
    }
    public double getCustoFreteDemandaDiretaPlanoDemandaRestrita() {
        return (custoFreteDemandaDiretaPlanoDemandaRestrita == null) ? 0 : custoFreteDemandaDiretaPlanoDemandaRestrita;
    }
    public double getQuantidadeDemandaDiretaCarteiraRestrita() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeDemandaDiretaCarteiraRestrita,
                "restricted customer orders direct demand");
    }
    public double getGrossSalesDemandaDiretaCarteiraRestrita() {
        return (grossSalesDemandaDiretaCarteiraRestrita == null) ? 0 : grossSalesDemandaDiretaCarteiraRestrita;
    }
    public double getCustoImpostosDemandaDiretaCarteiraRestrita() {
        return (custoImpostosDemandaDiretaCarteiraRestrita == null) ? 0 : custoImpostosDemandaDiretaCarteiraRestrita;
    }
    public double getCustoFreteDemandaDiretaCarteiraRestrita() {
        return (custoFreteDemandaDiretaCarteiraRestrita == null) ? 0 : custoFreteDemandaDiretaCarteiraRestrita;
    }
    public double getQuantidadeDemandaDiretaEstoqueSeguranca() {
        return getQuantidadeDemandaDiretaNaoNegativaOuZero(
                quantidadeDemandaDiretaEstoqueSeguranca,
                "safety stock direct demand");
    }

    private double getQuantidadeDemandaDiretaNaoNegativaOuZero(
            Number quantidadeDemandaDireta,
            String nomeCampoQuantidade) {

        return getQuantidadeDemandaDiretaOuZero(quantidadeDemandaDireta, nomeCampoQuantidade, false);

    }

    /**
     * Quantidade ausente vale zero. O plano de demanda original preserva o
     * sinal dos ajustes locais e propagados; carteira e quantidades físicas
     * consideradas no Supply Plan devem ser não negativas.
     */
    private double getQuantidadeDemandaDiretaOuZero(
            Number quantidadeDemandaDireta,
            String nomeCampoQuantidade,
            boolean aceitaNegativo) {

        if (quantidadeDemandaDireta == null) {
            return 0.0d;
        }

        double valorQuantidadeDemandaDireta = quantidadeDemandaDireta.doubleValue();
        if (!Double.isFinite(valorQuantidadeDemandaDireta)
                || (!aceitaNegativo && valorQuantidadeDemandaDireta < 0.0d)) {
            throw new IllegalStateException(
                    "Direct demand quantity "
                            + nomeCampoQuantidade
                            + (aceitaNegativo ? " must be finite for " : " must be finite and non-negative for ")
                            + getContextoLinhaParaMensagem()
                            + ": "
                            + valorQuantidadeDemandaDireta
                            + ".");
        }
        return valorQuantidadeDemandaDireta;

    }

    private String getContextoLinhaParaMensagem() {

        return "material "
                + getMaterialIdParaMensagem()
                + " / location "
                + getLocationIdParaMensagem()
                + " / reference date "
                + getDataReferenciaParaMensagem();

    }

    private String getMaterialIdParaMensagem() {

        Material material = demandaDiretaConsideradaLinhaCompositeKey == null
                ? null
                : demandaDiretaConsideradaLinhaCompositeKey.getMaterial();
        return material == null ? "<null>" : String.valueOf(material.getId());

    }

    private String getLocationIdParaMensagem() {

        Location location = demandaDiretaConsideradaLinhaCompositeKey == null
                ? null
                : demandaDiretaConsideradaLinhaCompositeKey.getLocation();
        return location == null ? "<null>" : String.valueOf(location.getId());

    }

    private String getDataReferenciaParaMensagem() {

        LocalDateTime dataReferencia = demandaDiretaConsideradaLinhaCompositeKey == null
                ? null
                : demandaDiretaConsideradaLinhaCompositeKey.getDataReferencia();
        return dataReferencia == null ? "<null>" : String.valueOf(dataReferencia);

    }

    public double getQuantidadeDemandaDiretaTotalIrrestrita() {
        return getQuantidadeDemandaDiretaPlanoDemandaIrrestrita() + getQuantidadeDemandaDiretaCarteiraIrrestrita();
    }

    public double getQuantidadeDemandaDiretaTotalRestrita() {
        return getQuantidadeDemandaDiretaPlanoDemandaRestrita() + getQuantidadeDemandaDiretaCarteiraRestrita();
    }

    public double getGrossSalesDemandaDiretaTotalIrrestrita() {
        return getGrossSalesDemandaDiretaPlanoDemandaIrrestrita() + getGrossSalesDemandaDiretaCarteiraIrrestrita();
    }

    public double getGrossSalesDemandaDiretaTotalRestrita() {
        return getGrossSalesDemandaDiretaPlanoDemandaRestrita() + getGrossSalesDemandaDiretaCarteiraRestrita();
    }

    public double getCustoImpostosDemandaDiretaTotalIrrestrita() {
        return getCustoImpostosDemandaDiretaPlanoDemandaIrrestrita() + getCustoImpostosDemandaDiretaCarteiraIrrestrita();
    }

    public double getCustoImpostosDemandaDiretaTotalRestrita() {
        return getCustoImpostosDemandaDiretaPlanoDemandaRestrita() + getCustoImpostosDemandaDiretaCarteiraRestrita();
    }

    public double getCustoFreteDemandaDiretaTotalIrrestrita() {
        return getCustoFreteDemandaDiretaPlanoDemandaIrrestrita() + getCustoFreteDemandaDiretaCarteiraIrrestrita();
    }

    public double getCustoFreteDemandaDiretaTotalRestrita() {
        return getCustoFreteDemandaDiretaPlanoDemandaRestrita() + getCustoFreteDemandaDiretaCarteiraRestrita();
    }

    // GETTER GERAL PARA TODAS AS COMBINACOES DE TIPO DE DEMANDA DIRETA, VALOR DA DEMANDA DIRETA, CANAL DA DEMANDA DIRETA
    public enum TipoDemandaDireta {
        PLANO_DEMANDA, CARTEIRA, TOTAL
    }
    public enum ValorDemandaDireta {
        GROSS, IMPOSTOS, FRETE
    }
    public enum PropagacaoDemandaDireta {
        NAO_PROPAGADA, PROPAGADA, TOTAL
    }
    public enum UsoDemandaDireta {
        PROJECAO_ESTOQUE, ESTOQUE_SEGURANCA
    }

    public double getQuantidadeConsideradaSupplyPlan(
            UsoDemandaDireta usoDemandaDireta,
            TipoPlano tipoPlano,
            UnitOfMeasure unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        return getQuantidadeConsideradaSupplyPlan(
                usoDemandaDireta,
                TipoDemandaDireta.TOTAL,
                tipoPlano,
                unidadeMedidaTarget,
                unidadeMedidaProjection);
    }

    /**
     *
     * @param usoDemandaDireta PROJECAO_ESTOQUE ou ESTOQUE_SEGURANCA
     * @param tipoDemandaDireta para usoDemandaDireta = PROJECAO_ESTOQUE : PLANO_DEMANDA, CARTEIRA, TOTAL. para usoDemandaDireta = ESTOQUE_SEGURANÇA : APENAS TOTAL (não há segregação entre demanda para safety stock carteira ou plano demanda)
     * @param tipoPlano
     * @param unidadeMedidaTarget
     * @param unidadeMedidaProjection
     * @return
     */
    public double getQuantidadeConsideradaSupplyPlan(
            UsoDemandaDireta usoDemandaDireta,
            TipoDemandaDireta tipoDemandaDireta,
            TipoPlano tipoPlano,
            UnitOfMeasure unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        double quantidade;

        switch (usoDemandaDireta) {
            case PROJECAO_ESTOQUE:
                quantidade = getQuantidadeDemandaDiretaConsideradaSegregada(tipoDemandaDireta, tipoPlano);
                break;
            case ESTOQUE_SEGURANCA:
                if (!tipoDemandaDireta.equals(TipoDemandaDireta.TOTAL)) {
                    throw unsupportedCombination("getQuantidadeConsideradaSupplyPlan", usoDemandaDireta, tipoDemandaDireta);
                }
                quantidade = getQuantidadeDemandaDiretaEstoqueSeguranca();
                break;
            default:
                throw unsupportedCombination("getQuantidadeConsideradaSupplyPlan", usoDemandaDireta);
        }

        GlobalParameters parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        return quantidade * unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getMaterial(),
                getUnidadeMedida(parametrosGlobais),
                unidadeMedidaTarget);

    }

    public double getQuantidadeDemandaDiretaConsideradaSegregada(
            TipoDemandaDireta tipoDemandaDireta,
            TipoPlano tipoPlano) {
        switch (tipoPlano) {
            case PLANO_IRRESTRITO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        return getQuantidadeDemandaDiretaPlanoDemandaIrrestrita();
                    case CARTEIRA:
                        return getQuantidadeDemandaDiretaCarteiraIrrestrita();
                    case TOTAL:
                        return getQuantidadeDemandaDiretaIrrestrita();
                    default:
                        throw unsupportedCombination("getQuantidadeDemandaDiretaConsideradaSegregada", tipoPlano, tipoDemandaDireta);
                }
            case PLANO_RESTRITO:
            case PLANO_TRABALHO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        return getQuantidadeDemandaDiretaPlanoDemandaRestrita();
                    case CARTEIRA:
                        return getQuantidadeDemandaDiretaCarteiraRestrita();
                    case TOTAL:
                        return getQuantidadeDemandaDiretaRestrita();
                    default:
                        throw unsupportedCombination("getQuantidadeDemandaDiretaConsideradaSegregada", tipoPlano, tipoDemandaDireta);
                }
            default:
                throw unsupportedTipoPlano("getQuantidadeDemandaDiretaConsideradaSegregada", tipoPlano);
        }
    }

    public void setQuantidadeDemandaDiretaConsideradaSegregada(
            double quantidade,
            TipoDemandaDireta tipoDemandaDireta,
            TipoPlano tipoPlano) {
        switch (tipoPlano) {
            case PLANO_IRRESTRITO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        setQuantidadeDemandaDiretaPlanoDemandaIrrestrita(quantidade);
                        return;
                    case CARTEIRA:
                        setQuantidadeDemandaDiretaCarteiraIrrestrita(quantidade);
                        return;
                    case TOTAL:
                        throw SupplyPlanningDataContract.unsupportedTotalWrite(
                                ConsideredDirectDemandItem.class,
                                "setQuantidadeDemandaDiretaConsideradaSegregada");
                    default:
                        throw unsupportedCombination("setQuantidadeDemandaDiretaConsideradaSegregada", tipoPlano, tipoDemandaDireta);
                }
            case PLANO_RESTRITO:
            case PLANO_TRABALHO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        setQuantidadeDemandaDiretaPlanoDemandaRestrita(quantidade);
                        return;
                    case CARTEIRA:
                        setQuantidadeDemandaDiretaCarteiraRestrita(quantidade);
                        return;
                    case TOTAL:
                        throw SupplyPlanningDataContract.unsupportedTotalWrite(
                                ConsideredDirectDemandItem.class,
                                "setQuantidadeDemandaDiretaConsideradaSegregada");
                    default:
                        throw unsupportedCombination("setQuantidadeDemandaDiretaConsideradaSegregada", tipoPlano, tipoDemandaDireta);
                }
            default:
                throw unsupportedTipoPlano("setQuantidadeDemandaDiretaConsideradaSegregada", tipoPlano);
        }
    }

    /**
     * Atualiza um segmento fisico da demanda direta considerada.
     *
     * <p>Projection e heuristico passam a quantidade na unidade em que estao
     * trabalhando. A entidade armazena o valor em sua unidade propria, por isso
     * a atualizacao converte a unidade antes de gravar o segmento
     * `PLANO_DEMANDA` ou `CARTEIRA`.</p>
     */
    public void updateQuantidadeDemandaDiretaConsideradaSegregada(
            DoubleUnaryOperator funcaoAtualizacaoQuantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            TipoDemandaDireta tipoDemandaDireta,
            TipoPlano tipoPlano,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        GlobalParameters parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeDemandaDiretaConsiderada = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getMaterial(),
                unidadeMedidaQuantidade,
                getUnidadeMedida(parametrosGlobais));
        double quantidadeAtual = getQuantidadeDemandaDiretaConsideradaSegregada(tipoDemandaDireta, tipoPlano);

        setQuantidadeDemandaDiretaConsideradaSegregada(
                funcaoAtualizacaoQuantidade.applyAsDouble(quantidadeAtual) * conversaoParaUnidadeDemandaDiretaConsiderada,
                tipoDemandaDireta,
                tipoPlano);

    }

    /**
     * Inicializa o plano irrestrito Community a partir do Demand Plan.
     *
     * <p>O runtime aberto nao possui carteira/sales orders como fonte de
     * demanda. A demanda direta irrestrita no segmento `PLANO_DEMANDA` usa o
     * saldo positivo da soma das quantidades local e propagada de clientes.
     * O segmento `CARTEIRA` fica zerado.</p>
     */
    public void atualizaPlanoIrrestritoCommunityComPlanoDemanda() {

        setQuantidadeDemandaDiretaPlanoDemandaIrrestrita(Math.max(0.0d, getQuantidadePlanoDemandaTotal()));
        setQuantidadeDemandaDiretaCarteiraIrrestrita(0.0);

    }

    public void updateQuantidadeConsideradaSupplyPlan(
            DoubleUnaryOperator funcaoAtualizacaoQuantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            UsoDemandaDireta usoDemandaDireta,
            TipoPlano tipoPlano,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        GlobalParameters parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeDemandaDiretaConsiderada = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getMaterial(),
                unidadeMedidaQuantidade,
                getUnidadeMedida(parametrosGlobais));

        switch (usoDemandaDireta) {
            case PROJECAO_ESTOQUE:
                throw SupplyPlanningDataContract.unsupportedTotalWrite(ConsideredDirectDemandItem.class, "updateQuantidadeConsideradaSupplyPlan");
            case ESTOQUE_SEGURANCA:
                setQuantidadeDemandaDiretaEstoqueSeguranca(
                        funcaoAtualizacaoQuantidade.applyAsDouble(getQuantidadeDemandaDiretaEstoqueSeguranca())
                                * conversaoParaUnidadeDemandaDiretaConsiderada);
                return;
            default:
                throw unsupportedCombination("updateQuantidadeConsideradaSupplyPlan", usoDemandaDireta);
        }

    }

    public void setQuantidadeConsideradaSupplyPlan(
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            UsoDemandaDireta usoDemandaDireta,
            TipoPlano tipoPlano,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        updateQuantidadeConsideradaSupplyPlan(
                quantidadeAtualNoObjeto -> quantidade,
                unidadeMedidaQuantidade, usoDemandaDireta, tipoPlano, unidadeMedidaProjection);

    }

    public double getValorConsideradoSupplyPlan(
            ValorDemandaDireta valorDemandaDireta,
            TipoPlano tipoPlano) {

        return getValorConsideradoSupplyPlan(TipoDemandaDireta.TOTAL, valorDemandaDireta, tipoPlano);
    }

    public double getValorConsideradoSupplyPlan(
            TipoDemandaDireta tipoDemandaDireta,
            ValorDemandaDireta valorDemandaDireta,
            TipoPlano tipoPlano) {

        switch (tipoPlano) {
            case PLANO_IRRESTRITO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesDemandaDiretaPlanoDemandaIrrestrita();
                            case IMPOSTOS:
                                return getCustoImpostosDemandaDiretaPlanoDemandaIrrestrita();
                            case FRETE:
                                return getCustoFreteDemandaDiretaPlanoDemandaIrrestrita();
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case CARTEIRA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesDemandaDiretaCarteiraIrrestrita();
                            case IMPOSTOS:
                                return getCustoImpostosDemandaDiretaCarteiraIrrestrita();
                            case FRETE:
                                return getCustoFreteDemandaDiretaCarteiraIrrestrita();
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case TOTAL:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesDemandaDiretaIrrestrita();
                            case IMPOSTOS:
                                return getCustoImpostosDemandaDiretaIrrestrita();
                            case FRETE:
                                return getCustoFreteDemandaDiretaIrrestrita();
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    default:
                        throw unsupportedCombination("directDemandSegment", tipoPlano, tipoDemandaDireta);
                }
            case PLANO_RESTRITO:
            case PLANO_TRABALHO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesDemandaDiretaPlanoDemandaRestrita();
                            case IMPOSTOS:
                                return getCustoImpostosDemandaDiretaPlanoDemandaRestrita();
                            case FRETE:
                                return getCustoFreteDemandaDiretaPlanoDemandaRestrita();
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case CARTEIRA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesDemandaDiretaCarteiraRestrita();
                            case IMPOSTOS:
                                return getCustoImpostosDemandaDiretaCarteiraRestrita();
                            case FRETE:
                                return getCustoFreteDemandaDiretaCarteiraRestrita();
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case TOTAL:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesDemandaDiretaRestrita();
                            case IMPOSTOS:
                                return getCustoImpostosDemandaDiretaRestrita();
                            case FRETE:
                                return getCustoFreteDemandaDiretaRestrita();
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    default:
                        throw unsupportedCombination("directDemandSegment", tipoPlano, tipoDemandaDireta);
                }
            default:
                throw unsupportedTipoPlano("directDemandPlan", tipoPlano);
        }
    }

    public void setValorConsideradoSupplyPlan(
            double novoValor,
            ValorDemandaDireta valorDemandaDireta,
            TipoPlano tipoPlano) {
        setValorConsideradoSupplyPlan(novoValor, TipoDemandaDireta.TOTAL, valorDemandaDireta, tipoPlano);
    }

    public void setValorConsideradoSupplyPlan(
            double novoValor,
            TipoDemandaDireta tipoDemandaDireta,
            ValorDemandaDireta valorDemandaDireta,
            TipoPlano tipoPlano) {
        updateValorConsideradoSupplyPlan(valorOriginal -> novoValor, tipoDemandaDireta, valorDemandaDireta, tipoPlano);
    }
    public void updateValorConsideradoSupplyPlan(
            DoubleUnaryOperator funcaoAtualizacaoValor,
            ValorDemandaDireta valorDemandaDireta,
            TipoPlano tipoPlano) {

        updateValorConsideradoSupplyPlan(funcaoAtualizacaoValor, TipoDemandaDireta.TOTAL, valorDemandaDireta, tipoPlano);
    }

    public void updateValorConsideradoSupplyPlan(
            DoubleUnaryOperator funcaoAtualizacaoValor,
            TipoDemandaDireta tipoDemandaDireta,
            ValorDemandaDireta valorDemandaDireta,
            TipoPlano tipoPlano) {

        double valorAtual = getValorConsideradoSupplyPlan(tipoDemandaDireta, valorDemandaDireta, tipoPlano);
        double novoValor = funcaoAtualizacaoValor.applyAsDouble(valorAtual);

        switch (tipoPlano) {
            case PLANO_IRRESTRITO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesDemandaDiretaPlanoDemandaIrrestrita(novoValor);
                                return;
                            case IMPOSTOS:
                                setCustoImpostosDemandaDiretaPlanoDemandaIrrestrita(novoValor);
                                return;
                            case FRETE:
                                setCustoFreteDemandaDiretaPlanoDemandaIrrestrita(novoValor);
                                return;
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case CARTEIRA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesDemandaDiretaCarteiraIrrestrita(novoValor);
                                return;
                            case IMPOSTOS:
                                setCustoImpostosDemandaDiretaCarteiraIrrestrita(novoValor);
                                return;
                            case FRETE:
                                setCustoFreteDemandaDiretaCarteiraIrrestrita(novoValor);
                                return;
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case TOTAL:
                        throw SupplyPlanningDataContract.unsupportedTotalWrite(ConsideredDirectDemandItem.class, "updateValorConsideradoSupplyPlan");
                    default:
                        throw unsupportedCombination("directDemandSegment", tipoPlano, tipoDemandaDireta);
                }
            case PLANO_RESTRITO:
            case PLANO_TRABALHO:
                switch (tipoDemandaDireta) {
                    case PLANO_DEMANDA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesDemandaDiretaPlanoDemandaRestrita(novoValor);
                                return;
                            case IMPOSTOS:
                                setCustoImpostosDemandaDiretaPlanoDemandaRestrita(novoValor);
                                return;
                            case FRETE:
                                setCustoFreteDemandaDiretaPlanoDemandaRestrita(novoValor);
                                return;
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case CARTEIRA:
                        switch (valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesDemandaDiretaCarteiraRestrita(novoValor);
                                return;
                            case IMPOSTOS:
                                setCustoImpostosDemandaDiretaCarteiraRestrita(novoValor);
                                return;
                            case FRETE:
                                setCustoFreteDemandaDiretaCarteiraRestrita(novoValor);
                                return;
                            default:
                                throw unsupportedCombination("directDemandValue", tipoPlano, tipoDemandaDireta, valorDemandaDireta);
                        }
                    case TOTAL:
                        throw SupplyPlanningDataContract.unsupportedTotalWrite(ConsideredDirectDemandItem.class, "updateValorConsideradoSupplyPlan");
                    default:
                        throw unsupportedCombination("directDemandSegment", tipoPlano, tipoDemandaDireta);
                }
            default:
                throw unsupportedTipoPlano("directDemandPlan", tipoPlano);
        }

    }

    public double getValorOriginal(
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            ValorDemandaDireta valorDemandaDireta) {
        switch (tipoDemandaDireta) {
            case PLANO_DEMANDA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesPlanoDemandaOriginal();
                            case IMPOSTOS:
                                return getCustoImpostosPlanoDemandaOriginal();
                            case FRETE:
                                return getCustoFretePlanoDemandaOriginal();
                            default:
                                throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, valorDemandaDireta);
                        }
                    case PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesPlanoDemandaOriginalPropagadaLocationInterna();
                            case IMPOSTOS:
                                return getCustoImpostosPlanoDemandaOriginalPropagadaLocationInterna();
                            case FRETE:
                                return getCustoFretePlanoDemandaOriginalPropagadaLocationInterna();
                            default:
                                throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, valorDemandaDireta);
                        }
                    case TOTAL:
                        return getValorOriginal(tipoDemandaDireta, PropagacaoDemandaDireta.NAO_PROPAGADA, valorDemandaDireta)
                                + getValorOriginal(tipoDemandaDireta, PropagacaoDemandaDireta.PROPAGADA, valorDemandaDireta);
                    default:
                        throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
            case CARTEIRA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesCarteiraOriginal();
                            case IMPOSTOS:
                                return getCustoImpostosCarteiraOriginal();
                            case FRETE:
                                return getCustoFreteCarteiraOriginal();
                            default:
                                throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, valorDemandaDireta);
                        }
                    case PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                return getGrossSalesCarteiraOriginalPropagadaLocationInterna();
                            case IMPOSTOS:
                                return getCustoImpostosCarteiraOriginalPropagadaLocationInterna();
                            case FRETE:
                                return getCustoFreteCarteiraOriginalPropagadaLocationInterna();
                            default:
                                throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, valorDemandaDireta);
                        }
                    case TOTAL:
                        return getValorOriginal(tipoDemandaDireta, PropagacaoDemandaDireta.NAO_PROPAGADA, valorDemandaDireta)
                                + getValorOriginal(tipoDemandaDireta, PropagacaoDemandaDireta.PROPAGADA, valorDemandaDireta);
                    default:
                        throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
            case TOTAL:
                return getValorOriginal(TipoDemandaDireta.PLANO_DEMANDA, propagacaoDemandaDireta, valorDemandaDireta)
                        + getValorOriginal(TipoDemandaDireta.CARTEIRA, propagacaoDemandaDireta, valorDemandaDireta);
            default:
                throw unsupportedCombination("getValorOriginal", tipoDemandaDireta);
        }
    }

    public double getQuantidadeOriginal(
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            UnitOfMeasure unidadeMedidaTarget,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        // Somar as parcelas originais antes da conversão evita aplicar o fator a cada nível de TOTAL.
        double quantidade = quantidadeOriginalNaUnidadeDaLinha(tipoDemandaDireta, propagacaoDemandaDireta);
        GlobalParameters parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        return quantidade * unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getMaterial(),
                getUnidadeMedida(parametrosGlobais),
                unidadeMedidaTarget);

    }

    /** Soma canais e propagação na unidade em que as quantidades estão gravadas. */
    private double quantidadeOriginalNaUnidadeDaLinha(
            TipoDemandaDireta tipoDemandaDireta, PropagacaoDemandaDireta propagacaoDemandaDireta) {

        double quantidade = 0;
        switch (tipoDemandaDireta) {
            case PLANO_DEMANDA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        quantidade = getQuantidadePlanoDemandaOriginal();
                        break;
                    case PROPAGADA:
                        quantidade = getQuantidadePlanoDemandaOriginalPropagadaLocationInterna();
                        break;
                    case TOTAL:
                        quantidade = quantidadeOriginalNaUnidadeDaLinha(tipoDemandaDireta, PropagacaoDemandaDireta.NAO_PROPAGADA)
                                + quantidadeOriginalNaUnidadeDaLinha(tipoDemandaDireta, PropagacaoDemandaDireta.PROPAGADA);
                        break;
                    default:
                        throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
                break;
            case CARTEIRA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        quantidade = getQuantidadeCarteiraOriginal();
                        break;
                    case PROPAGADA:
                        quantidade = getQuantidadeCarteiraOriginalPropagadaLocationInterna();
                        break;
                    case TOTAL:
                        quantidade = quantidadeOriginalNaUnidadeDaLinha(tipoDemandaDireta, PropagacaoDemandaDireta.NAO_PROPAGADA)
                                + quantidadeOriginalNaUnidadeDaLinha(tipoDemandaDireta, PropagacaoDemandaDireta.PROPAGADA);
                        break;
                    default:
                        throw unsupportedCombination("getValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
                break;
            case TOTAL:
                quantidade = quantidadeOriginalNaUnidadeDaLinha(TipoDemandaDireta.PLANO_DEMANDA, propagacaoDemandaDireta)
                        + quantidadeOriginalNaUnidadeDaLinha(TipoDemandaDireta.CARTEIRA, propagacaoDemandaDireta);
                break;
            default:
                throw unsupportedCombination("getQuantidadeOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
        }

        return quantidade;

    }

    public void setQuantidadeOriginal(
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            UnidadeMedidaProjection unidadeMedidaProjection) {
        updateQuantidadeOriginal(
                valorAnterior -> quantidade,
                unidadeMedidaQuantidade,
                tipoDemandaDireta,
                propagacaoDemandaDireta,
                unidadeMedidaProjection);
    }

    public void addQuantidadeOriginal(
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            UnidadeMedidaProjection unidadeMedidaProjection) {
        updateQuantidadeOriginal(
                valorAnterior -> valorAnterior + quantidade,
                unidadeMedidaQuantidade,
                tipoDemandaDireta,
                propagacaoDemandaDireta,
                unidadeMedidaProjection);
    }

    public synchronized void updateQuantidadeOriginal(
            DoubleUnaryOperator funcaoAtualizacaoQuantidadeAtual,
            UnitOfMeasure unidadeMedidaAjuste,
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            UnidadeMedidaProjection unidadeMedidaProjection) {

        GlobalParameters parametrosGlobais = unidadeMedidaProjection.getParametrosGlobais();
        double conversaoParaUnidadeDemandaDiretaConsiderada = unidadeMedidaProjection.getConversaoParaUnidadeDestino(
                getMaterial(),
                unidadeMedidaAjuste,
                getUnidadeMedida(parametrosGlobais));

        switch (tipoDemandaDireta) {
            case PLANO_DEMANDA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        setQuantidadePlanoDemandaOriginal(
                                funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getQuantidadePlanoDemandaOriginal())
                                * conversaoParaUnidadeDemandaDiretaConsiderada);
                        return;
                    case PROPAGADA:
                        setQuantidadePlanoDemandaOriginalPropagadaLocationInterna(
                                funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getQuantidadePlanoDemandaOriginalPropagadaLocationInterna())
                                * conversaoParaUnidadeDemandaDiretaConsiderada);
                        return;
                    default:
                        throw unsupportedCombination("setQuantidadeOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
            case CARTEIRA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        setQuantidadeCarteiraOriginal(
                                funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getQuantidadeCarteiraOriginal())
                                * conversaoParaUnidadeDemandaDiretaConsiderada);
                        return;
                    case PROPAGADA:
                        setQuantidadeCarteiraOriginalPropagadaLocationInterna(
                                funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getQuantidadeCarteiraOriginalPropagadaLocationInterna())
                                * conversaoParaUnidadeDemandaDiretaConsiderada);
                        return;
                    default:
                        throw unsupportedCombination("setQuantidadeOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
            default:
                throw unsupportedCombination("setQuantidadeOriginal", tipoDemandaDireta);
        }

    }

    public void setValorOriginal(
            double valor,
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            ValorDemandaDireta valorDemandaDireta) {
        updateValorOriginal(
                valorAnterior -> valor,
                tipoDemandaDireta,
                propagacaoDemandaDireta,
                valorDemandaDireta);
    }

    public void addValorOriginal(
            double valor,
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            ValorDemandaDireta valorDemandaDiretao) {
        updateValorOriginal(
                valorAnterior -> valorAnterior + valor,
                tipoDemandaDireta,
                propagacaoDemandaDireta,
                valorDemandaDiretao);
    }

    public synchronized void updateValorOriginal(
            DoubleUnaryOperator funcaoAtualizacaoQuantidadeAtual,
            TipoDemandaDireta tipoDemandaDireta,
            PropagacaoDemandaDireta propagacaoDemandaDireta,
            ValorDemandaDireta valorDemandaDireta) {
        switch (tipoDemandaDireta) {
            case PLANO_DEMANDA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesPlanoDemandaOriginal(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getGrossSalesPlanoDemandaOriginal()));
                                return;
                            case IMPOSTOS:
                                setCustoImpostosPlanoDemandaOriginal(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoImpostosPlanoDemandaOriginal()));
                                return;
                            case FRETE:
                                setCustoFretePlanoDemandaOriginal(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoFretePlanoDemandaOriginal()));
                                return;
                            default:
                                throw unsupportedCombination("setValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta, valorDemandaDireta);
                        }
                    case PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesPlanoDemandaOriginalPropagadaLocationInterna(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getGrossSalesPlanoDemandaOriginalPropagadaLocationInterna()));
                                return;
                            case IMPOSTOS:
                                setCustoImpostosPlanoDemandaOriginalPropagadaLocationInterna(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoImpostosPlanoDemandaOriginalPropagadaLocationInterna()));
                                return;
                            case FRETE:
                                setCustoFretePlanoDemandaOriginalPropagadaLocationInterna(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoFretePlanoDemandaOriginalPropagadaLocationInterna()));
                                return;
                            default:
                                throw unsupportedCombination("setValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta, valorDemandaDireta);
                        }
                }
            case CARTEIRA:
                switch (propagacaoDemandaDireta) {
                    case NAO_PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesCarteiraOriginal(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getGrossSalesCarteiraOriginal()));
                                return;
                            case IMPOSTOS:
                                setCustoImpostosCarteiraOriginal(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoImpostosCarteiraOriginal()));
                                return;
                            case FRETE:
                                setCustoFreteCarteiraOriginal(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoFreteCarteiraOriginal()));
                                return;
                            default:
                                throw unsupportedCombination("setValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta, valorDemandaDireta);
                        }
                    case PROPAGADA:
                        switch(valorDemandaDireta) {
                            case GROSS:
                                setGrossSalesCarteiraOriginalPropagadaLocationInterna(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getGrossSalesCarteiraOriginalPropagadaLocationInterna()));
                                return;
                            case IMPOSTOS:
                                setCustoImpostosCarteiraOriginalPropagadaLocationInterna(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoImpostosCarteiraOriginalPropagadaLocationInterna()));
                                return;
                            case FRETE:
                                setCustoFreteCarteiraOriginalPropagadaLocationInterna(
                                        funcaoAtualizacaoQuantidadeAtual.applyAsDouble(getCustoFreteCarteiraOriginalPropagadaLocationInterna()));
                                return;
                            default:
                                throw unsupportedCombination("setValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta, valorDemandaDireta);
                        }
                    default:
                        throw unsupportedCombination("setValorOriginal", tipoDemandaDireta, propagacaoDemandaDireta);
                }
            default:
                throw unsupportedCombination("setValorOriginal", tipoDemandaDireta);
        }
    }

    /** Soma a previsão local e a propagada com os sinais originais. */
    private double getQuantidadePlanoDemandaTotal() {

        double quantidadePlanoDemanda = getQuantidadePlanoDemandaOriginal()
                + getQuantidadePlanoDemandaOriginalPropagadaLocationInterna();
        return getQuantidadeDemandaDiretaOuZero(quantidadePlanoDemanda, "total original demand plan", true);

    }

    private double getQuantidadeCarteiraTotal() {
        return getQuantidadeCarteiraOriginal() + getQuantidadeCarteiraOriginalPropagadaLocationInterna();
    }

    private double getValorPlanoDemandaTotal(ValorDemandaDireta valorDemandaDireta) {
        return getValorOriginal(TipoDemandaDireta.PLANO_DEMANDA, PropagacaoDemandaDireta.TOTAL, valorDemandaDireta);
    }

    private double getValorCarteiraTotal(ValorDemandaDireta valorDemandaDireta) {
        return getValorOriginal(TipoDemandaDireta.CARTEIRA, PropagacaoDemandaDireta.TOTAL, valorDemandaDireta);
    }

    private boolean verificaSePeriodoDaLinhaEPeriodoPresente(Calendario calendario) {
        int posicaoPeriodoPresente = calendario.getPosicaoPeriodoPresente();
        int posicaoPeriodoLinha = calendario.getPosicaoPeriodo(getDataReferencia());
        return posicaoPeriodoLinha == posicaoPeriodoPresente;
    }

    private double getQuantidadeCarteiraNoPeriodoPresente(Calendario calendario) {
        return verificaSePeriodoDaLinhaEPeriodoPresente(calendario) ? getQuantidadeCarteiraTotal() : 0.0;
    }

    private double getValorCarteiraNoPeriodoPresente(ValorDemandaDireta valorDemandaDireta, Calendario calendario) {
        return verificaSePeriodoDaLinhaEPeriodoPresente(calendario) ? getValorCarteiraTotal(valorDemandaDireta) : 0.0;
    }

    private void atualizaDemandaDiretaIrrestritaComComponentes(
            double quantidadePlanoDemandaOriginal,
            double quantidadeCarteiraOriginal,
            double grossPlanoDemanda,
            double grossCarteira,
            double impostosPlanoDemanda,
            double impostosCarteira,
            double fretePlanoDemanda,
            double freteCarteira) {

        boolean previsaoNegativa = quantidadePlanoDemandaOriginal < 0.0d;
        double quantidadeCarteiraIrrestrita = previsaoNegativa
                ? Math.max(0.0d, quantidadePlanoDemandaOriginal + quantidadeCarteiraOriginal)
                : quantidadeCarteiraOriginal;

        // O Legado limita o total pelo saldo líquido e rateia a carteira pela
        // quantidade original. Como o Enterprise rateia pela quantidade
        // irrestrita, a base econômica deve cair na mesma proporção do volume.
        double fracaoCarteiraIrrestrita = quantidadeCarteiraIrrestrita < quantidadeCarteiraOriginal
                ? quantidadeCarteiraIrrestrita / quantidadeCarteiraOriginal
                : 1.0d;
        setQuantidadeDemandaDiretaPlanoDemandaIrrestrita(Math.max(0.0d, quantidadePlanoDemandaOriginal));
        setQuantidadeDemandaDiretaCarteiraIrrestrita(quantidadeCarteiraIrrestrita);
        setGrossSalesDemandaDiretaPlanoDemandaIrrestrita(previsaoNegativa ? 0.0d : grossPlanoDemanda);
        setGrossSalesDemandaDiretaCarteiraIrrestrita(grossCarteira * fracaoCarteiraIrrestrita);
        setCustoImpostosDemandaDiretaPlanoDemandaIrrestrita(previsaoNegativa ? 0.0d : impostosPlanoDemanda);
        setCustoImpostosDemandaDiretaCarteiraIrrestrita(impostosCarteira * fracaoCarteiraIrrestrita);
        setCustoFreteDemandaDiretaPlanoDemandaIrrestrita(previsaoNegativa ? 0.0d : fretePlanoDemanda);
        setCustoFreteDemandaDiretaCarteiraIrrestrita(freteCarteira * fracaoCarteiraIrrestrita);
    }

    private void atualizaDemandaDiretaIrrestritaComPlanoDemanda() {
        atualizaDemandaDiretaIrrestritaComComponentes(
                getQuantidadePlanoDemandaTotal(),
                0.0,
                getValorPlanoDemandaTotal(ValorDemandaDireta.GROSS),
                0.0,
                getValorPlanoDemandaTotal(ValorDemandaDireta.IMPOSTOS),
                0.0,
                getValorPlanoDemandaTotal(ValorDemandaDireta.FRETE),
                0.0);
    }

    private void atualizaDemandaDiretaIrrestritaComCarteira() {
        atualizaDemandaDiretaIrrestritaComComponentes(
                0.0,
                getQuantidadeCarteiraTotal(),
                0.0,
                getValorCarteiraTotal(ValorDemandaDireta.GROSS),
                0.0,
                getValorCarteiraTotal(ValorDemandaDireta.IMPOSTOS),
                0.0,
                getValorCarteiraTotal(ValorDemandaDireta.FRETE));
    }

    private void atualizaDemandaDiretaIrrestritaComPlanoDemandaEMaisCarteiraBacklog(Calendario calendario) {
        atualizaDemandaDiretaIrrestritaComComponentes(
                getQuantidadePlanoDemandaTotal(),
                getQuantidadeCarteiraNoPeriodoPresente(calendario),
                getValorPlanoDemandaTotal(ValorDemandaDireta.GROSS),
                getValorCarteiraNoPeriodoPresente(ValorDemandaDireta.GROSS,
                        calendario),
                getValorPlanoDemandaTotal(ValorDemandaDireta.IMPOSTOS),
                getValorCarteiraNoPeriodoPresente(ValorDemandaDireta.IMPOSTOS,
                        calendario),
                getValorPlanoDemandaTotal(ValorDemandaDireta.FRETE),
                getValorCarteiraNoPeriodoPresente(ValorDemandaDireta.FRETE,
                        calendario));
    }

    private void atualizaDemandaDiretaIrrestritaComPlanoDemandaEMaisCarteira() {
        atualizaDemandaDiretaIrrestritaComComponentes(
                getQuantidadePlanoDemandaTotal(),
                getQuantidadeCarteiraTotal(),
                getValorPlanoDemandaTotal(ValorDemandaDireta.GROSS),
                getValorCarteiraTotal(ValorDemandaDireta.GROSS),
                getValorPlanoDemandaTotal(ValorDemandaDireta.IMPOSTOS),
                getValorCarteiraTotal(ValorDemandaDireta.IMPOSTOS),
                getValorPlanoDemandaTotal(ValorDemandaDireta.FRETE),
                getValorCarteiraTotal(ValorDemandaDireta.FRETE));
    }

    private void atualizaDemandaDiretaEstoqueSegurancaComPlanoDemanda() {
        setQuantidadeDemandaDiretaEstoqueSeguranca(Math.max(0.0d, getQuantidadePlanoDemandaTotal()));
    }

    private void atualizaDemandaDiretaEstoqueSegurancaComCarteira() {
        setQuantidadeDemandaDiretaEstoqueSeguranca(getQuantidadeCarteiraTotal());
    }

    private void atualizaDemandaDiretaEstoqueSegurancaComPlanoDemandaEMaisCarteiraBacklog(
            Calendario calendario) {
        setQuantidadeDemandaDiretaEstoqueSeguranca(
                Math.max(0.0d, getQuantidadePlanoDemandaTotal() + getQuantidadeCarteiraNoPeriodoPresente(calendario)));
    }

    private void atualizaDemandaDiretaEstoqueSegurancaComPlanoDemandaEMaisCarteira() {
        setQuantidadeDemandaDiretaEstoqueSeguranca(
                Math.max(0.0d, getQuantidadePlanoDemandaTotal() + getQuantidadeCarteiraTotal()));
    }

    public void atualizaPlanoIrrestritoComQuantidadesOriginaisEMajoracaoPerfilExecucao(
            SupplyPlanExecutionProfile.ModeloMajoracaoDemandaDireta modeloMajoracaoDemandaDiretaProjecaoEstoques,
            SupplyPlanExecutionProfile.ModeloMajoracaoDemandaDireta modeloMajoracaoDemandaDiretaEstoqueSeguranca,
            Calendario calendario,
            @Nullable Integer periodoFinalCarteiraEmHorizonteFixo) {

        switch (modeloMajoracaoDemandaDiretaProjecaoEstoques) {
            case SOMENTE_FORECAST:
                atualizaDemandaDiretaIrrestritaComPlanoDemanda();
                break;
            case SOMENTE_PEDIDOS_CLIENTES:
                atualizaDemandaDiretaIrrestritaComCarteira();
                break;
            case MAIOR_POR_PERIODO:
                if (getQuantidadePlanoDemandaTotal() > getQuantidadeCarteiraTotal()) {
                    atualizaDemandaDiretaIrrestritaComPlanoDemanda();
                } else {
                    atualizaDemandaDiretaIrrestritaComCarteira();
                }
                break;
            case CARTEIRA_EM_HORIZONTE_FIXO:
                // usa o forecast
                if (periodoFinalCarteiraEmHorizonteFixo == null || calendario.getPosicaoPeriodo(getDataReferencia()) > periodoFinalCarteiraEmHorizonteFixo) {
                    atualizaDemandaDiretaIrrestritaComPlanoDemanda();
                    // usa a carteira
                } else {
                    atualizaDemandaDiretaIrrestritaComCarteira();
                }
                break;
            case PLANO_DEMANDA_MAIS_CARTEIRA:
                atualizaDemandaDiretaIrrestritaComPlanoDemandaEMaisCarteira();
                break;
            default:
                throw unsupportedCombination(
                        "atualizaDemandaDiretaIrrestritaEEstoqueSeguranca",
                        modeloMajoracaoDemandaDiretaProjecaoEstoques);
        }

        switch (modeloMajoracaoDemandaDiretaEstoqueSeguranca) {
            case SOMENTE_FORECAST:
                atualizaDemandaDiretaEstoqueSegurancaComPlanoDemanda();
                break;
            case SOMENTE_PEDIDOS_CLIENTES:
                atualizaDemandaDiretaEstoqueSegurancaComCarteira();
                break;
            case MAIOR_POR_PERIODO:
                if (getQuantidadePlanoDemandaTotal() > getQuantidadeCarteiraTotal()) {
                    atualizaDemandaDiretaEstoqueSegurancaComPlanoDemanda();
                } else {
                    atualizaDemandaDiretaEstoqueSegurancaComCarteira();
                }
                break;
            case CARTEIRA_EM_HORIZONTE_FIXO:
                // usa o forecast
                if (periodoFinalCarteiraEmHorizonteFixo == null || calendario.getPosicaoPeriodo(getDataReferencia()) > periodoFinalCarteiraEmHorizonteFixo) {
                    atualizaDemandaDiretaEstoqueSegurancaComPlanoDemanda();
                    // usa a carteira
                } else {
                    atualizaDemandaDiretaEstoqueSegurancaComCarteira();
                }
                break;
            case PLANO_DEMANDA_MAIS_CARTEIRA:
                atualizaDemandaDiretaEstoqueSegurancaComPlanoDemandaEMaisCarteira();
                break;
            default:
                throw unsupportedCombination(
                        "atualizaDemandaDiretaIrrestritaEEstoqueSeguranca",
                        modeloMajoracaoDemandaDiretaEstoqueSeguranca);
        }

    }

    private IllegalArgumentException unsupportedTipoPlano(
            String operationName,
            TipoPlano tipoPlano) {

        return SupplyPlanningDataContract.unsupportedTipoPlano(
                ConsideredDirectDemandItem.class,
                operationName,
                tipoPlano,
                TipoPlano.PLANO_IRRESTRITO,
                TipoPlano.PLANO_RESTRITO,
                TipoPlano.PLANO_TRABALHO);

    }

    private IllegalArgumentException unsupportedCombination(
            String operationName,
            Object... receivedValueArray) {

        return SupplyPlanningDataContract.unsupportedEnumValue(
                ConsideredDirectDemandItem.class,
                operationName,
                "combination",
                Arrays.toString(receivedValueArray),
                "valid Community direct-demand combinations",
                "Community stores Demand Plan and client-orders segments explicitly; TOTAL is derived and unsupported enum branches must fail before mutating the line.");

    }

}
