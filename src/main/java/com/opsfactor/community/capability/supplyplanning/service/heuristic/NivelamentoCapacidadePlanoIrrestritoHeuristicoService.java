package com.opsfactor.community.capability.supplyplanning.service.heuristic;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.lowlevelcode.engine.LowLevelCode;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLane;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem.DistributionPlanItemKey;
import com.opsfactor.community.capability.supplyplanning.inventoryplan.domain.InventoryPlanItem;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanItem;
import com.opsfactor.community.capability.supplyplanning.productionplan.domain.ProductionPlanItem.ProductionPlanLinhaCompositeKey;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.production.productionresource.projection.BIProjectionCapacidadeProdutiva;
import com.opsfactor.community.capability.masterdata.production.productionresource.projection.BIProjectionCapacidadeProdutiva.MasterOrPlanningData;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningBiProjection;
import com.opsfactor.community.capability.supplyplanning.supplyplan.projection.SupplyPlanningProjection;
import com.opsfactor.community.capability.supplyplanning.engine.SupplyPlanning;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.utility.Constantes;
import lombok.extern.slf4j.Slf4j;
import org.javatuples.Pair;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.time.LocalDateTime;

/**
 * Nivela a produção planejada do heurístico no low-level code corrente.
 *
 * <p>A decisão é deliberadamente greedy: usa somente a capacidade produtiva
 * conhecida no nível atual e não consulta a viabilidade dos componentes que
 * ainda serão gerados. Uma origem remota só pode receber o mesmo material se
 * sua DFU estiver em low-level code estritamente posterior, evitando reabrir
 * uma posição topológica já processada.</p>
 */
@Slf4j
@Service
public class NivelamentoCapacidadePlanoIrrestritoHeuristicoService {

    private static final double EPSILON = 0.00001;

    @Transactional
    public boolean aplica(
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanningBiProjection supplyPlanningBiProjection) {

        return aplicaQuantidadesPlanejadas(
                supplyPlan,
                perfilExecucaoSupplyPlan,
                calendario,
                supplyNetworkProjection,
                biProjectionCapacidadeProdutiva,
                supplyPlanningBiProjection,
                null,
                Constantes.TipoPlano.PLANO_IRRESTRITO,
                true,
                null,
                null);

    }

    /**
     * Aplica o ledger ao plano informado. No restrito, o residual sem
     * capacidade não volta à origem primária, permanecendo como demanda não
     * atendida para que toda a cadeia dependente seja dimensionada pelo volume
     * fisicamente viável.
     */
    @Transactional
    public boolean aplica(
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano,
            boolean mantemResidualNaOrigemPrimaria) {

        return aplicaQuantidadesPlanejadas(
                supplyPlan,
                perfilExecucaoSupplyPlan,
                calendario,
                supplyNetworkProjection,
                biProjectionCapacidadeProdutiva,
                supplyPlanningBiProjection,
                null,
                tipoPlano,
                mantemResidualNaOrigemPrimaria,
                null,
                null);

    }

    /**
     * Captura as quantidades planejadas do plano irrestrito antes de uma nova
     * propagação por low level code. A fotografia permite identificar somente
     * os incrementos criados pela cadeia dependente pós-leveling.
     */
    public FotografiaPlanoIrrestrito capturaFotografiaPlanoIrrestrito(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyPlanningBiProjection supplyPlanningBiProjection) {

        return capturaFotografiaPlano(
                supplyNetworkProjection,
                supplyPlanningBiProjection,
                Constantes.TipoPlano.PLANO_IRRESTRITO);

    }

    /** Captura produção e inbound planejados do tipo de plano informado. */
    public FotografiaPlanoIrrestrito capturaFotografiaPlano(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano) {

        CadastroEParametrosProjection cadastroEParametrosProjection =
                supplyNetworkProjection.getCadastroEParametrosProjection();
        UnidadeMedidaProjection unidadeMedidaProjection =
                supplyNetworkProjection.getConversaoUnidadeMedidaProjection();
        Map<ProductionPlanLinhaCompositeKey, Double> producaoPlanejadaPorChave = new LinkedHashMap<>();
        for (ProductionPlanItem productionPlanLinha : supplyPlanningBiProjection.getTodosProductionPlanLinhas()) {
            UnitOfMeasure unidadeMedidaPadrao = cadastroEParametrosProjection.getSNPUnidadeMedidaPadrao(
                    productionPlanLinha.getMaterialOutput(),
                    productionPlanLinha.getLocation());
            producaoPlanejadaPorChave.put(
                    productionPlanLinha.getProductionPlanLinhaCompositeKey(),
                    productionPlanLinha.getQuantidade(
                            tipoPlano,
                            Constantes.FirmePlanejado.PLANEJADO,
                            unidadeMedidaPadrao,
                            unidadeMedidaProjection));
        }

        Map<DistributionPlanItemKey, Double> inboundPlanejadoPorChave = new LinkedHashMap<>();
        for (DistributionPlanItem distributionPlanItem :
                supplyPlanningBiProjection.getTodosDistributionPlanItems()) {
            inboundPlanejadoPorChave.put(
                    distributionPlanItem.getKey(),
                    distributionPlanItem.getQuantidade(
                            Constantes.FirmePlanejado.PLANEJADO,
                            tipoPlano));
        }

        return new FotografiaPlanoIrrestrito(
                producaoPlanejadaPorChave,
                inboundPlanejadoPorChave);

    }

    /**
     * Reinicia compras planejadas cuja origem é um fornecedor externo antes
     * de recalcular a cadeia dependente pós-leveling.
     *
     * <p>Essas entradas são folhas da malha: não criam nova produção nem outra
     * transferência a montante. Se a compra da passagem anterior permanecer
     * no estoque projetado, o DRP alterna entre excesso e falta e nunca atinge
     * um ponto fixo. Transferências internas permanecem intactas, inclusive a
     * realocação de acabado criada pelo capacity leveling.</p>
     */
    public void reiniciaComprasPlanejadasDeFornecedores(
            SupplyPlanningBiProjection supplyPlanningBiProjection) {

        reiniciaComprasPlanejadasDeFornecedores(
                supplyPlanningBiProjection,
                Constantes.TipoPlano.PLANO_IRRESTRITO);

    }

    /** Zera somente compras planejadas do tipo de plano em processamento. */
    public void reiniciaComprasPlanejadasDeFornecedores(
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano) {

        supplyPlanningBiProjection.getTodosDistributionPlanItems().stream()
                .filter(distributionPlanItem -> distributionPlanItem.getKey()
                        .getLocationOrigem()
                        .getTipoLocation()
                        .equals(Location.TipoLocation.FORNECEDOR))
                .forEach(distributionPlanItem -> {
                    distributionPlanItem.setQuantidade(
                            0.0,
                            Constantes.FirmePlanejado.PLANEJADO,
                            tipoPlano);
                    distributionPlanItem.setParcelaParaAtendimentoDemandaDireta(
                            0.0,
                            Constantes.FirmePlanejado.PLANEJADO,
                            tipoPlano);
                });

    }

    /**
     * Verifica no ledger de capacidade somente a produção acrescentada desde
     * a fotografia anterior. Produção já nivelada permanece comprometendo
     * capacidade e somente o novo residual pode mudar para inbound.
     */
    @Transactional
    public boolean aplicaIncrementosGeradosApos(
            FotografiaPlanoIrrestrito fotografiaAnterior,
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanningBiProjection supplyPlanningBiProjection) {

        return aplicaIncrementosGeradosApos(
                fotografiaAnterior,
                supplyPlan,
                perfilExecucaoSupplyPlan,
                calendario,
                supplyNetworkProjection,
                biProjectionCapacidadeProdutiva,
                supplyPlanningBiProjection,
                Constantes.TipoPlano.PLANO_IRRESTRITO,
                true);

    }

    /** Aplica capacidade somente ao delta criado depois da fotografia. */
    @Transactional
    public boolean aplicaIncrementosGeradosApos(
            FotografiaPlanoIrrestrito fotografiaAnterior,
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano,
            boolean mantemResidualNaOrigemPrimaria) {

        return aplicaIncrementosGeradosApos(
                fotografiaAnterior,
                supplyPlan,
                perfilExecucaoSupplyPlan,
                calendario,
                supplyNetworkProjection,
                biProjectionCapacidadeProdutiva,
                supplyPlanningBiProjection,
                tipoPlano,
                mantemResidualNaOrigemPrimaria,
                null,
                null);

    }

    /**
     * Aplica capacidade ao delta de um nível e permite rebalanceamento remoto
     * somente para DFUs ainda não processadas na ordenação topológica.
     */
    @Transactional
    public boolean aplicaIncrementosGeradosApos(
            FotografiaPlanoIrrestrito fotografiaAnterior,
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano,
            boolean mantemResidualNaOrigemPrimaria,
            LowLevelCode lowLevelCode,
            Integer posicaoLowLevelCodeAtual) {

        Map<ProductionPlanItem, Double> incrementoPlanejadoPorLinha =
                getIncrementoPlanejadoPorLinha(
                        fotografiaAnterior,
                        supplyNetworkProjection,
                        supplyPlanningBiProjection,
                        tipoPlano);
        if (incrementoPlanejadoPorLinha.isEmpty()) {
            return false;
        }

        return aplicaQuantidadesPlanejadas(
                supplyPlan,
                perfilExecucaoSupplyPlan,
                calendario,
                supplyNetworkProjection,
                biProjectionCapacidadeProdutiva,
                supplyPlanningBiProjection,
                incrementoPlanejadoPorLinha,
                tipoPlano,
                mantemResidualNaOrigemPrimaria,
                lowLevelCode,
                posicaoLowLevelCodeAtual);

    }

    /** Retorna se produção ou inbound planejado mudou entre duas passagens. */
    public boolean possuiAlteracoes(
            FotografiaPlanoIrrestrito fotografiaAnterior,
            FotografiaPlanoIrrestrito fotografiaAtual) {

        return possuiDiferenca(fotografiaAnterior.producaoPlanejadaPorChave(),
                fotografiaAtual.producaoPlanejadaPorChave())
                || possuiDiferenca(fotografiaAnterior.inboundPlanejadoPorChave(),
                fotografiaAtual.inboundPlanejadoPorChave());

    }

    /**
     * Reprojeta todos os estoques depois que produção, transferências e compras
     * convergiram. A última passagem LLC pode alterar um componente a montante
     * depois de sua própria vez no low level code; esta varredura final elimina
     * essa fotografia intermediária sem gerar novas ordens.
     */
    public void atualizaEstoquesDoPlano(
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano) {

        atualizaEstoques(
                perfilExecucaoSupplyPlan,
                supplyPlanningBiProjection,
                tipoPlano);

    }

    /**
     * Retira das compras externas o estoque excedente de materiais sem
     * política de estoque, período a período.
     *
     * <p>Esse fechamento é necessário depois do capacity leveling: a compra
     * calculada antes da realocação pode ainda carregar o consumo do residual
     * que existirá somente no plano irrestrito.</p>
     */
    public void reconciliaComprasPlanejadasDeFornecedoresComPlanoRestrito(
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            SupplyPlanningBiProjection supplyPlanningBiProjection) {

        if (!perfilExecucaoSupplyPlan.getSalvaInventoryPlan()) {
            return;
        }

        Map<Pair<Location, Material>, List<DistributionPlanItem>> comprasPorDestinoEMaterial =
                supplyPlanningBiProjection.getTodosDistributionPlanItems().stream()
                        .filter(distributionPlanItem -> distributionPlanItem.getLocationOrigem()
                                .getTipoLocation()
                                .equals(Location.TipoLocation.FORNECEDOR))
                        .filter(distributionPlanItem -> distributionPlanItem.getQuantidade(
                                Constantes.FirmePlanejado.PLANEJADO,
                                Constantes.TipoPlano.PLANO_RESTRITO) > EPSILON)
                        .collect(Collectors.groupingBy(
                                distributionPlanItem -> Pair.with(
                                        distributionPlanItem.getLocationDestino(),
                                        distributionPlanItem.getProduto()),
                                LinkedHashMap::new,
                                Collectors.toCollection(ArrayList::new)));

        UnidadeMedidaProjection unidadeMedidaProjection =
                supplyPlanningBiProjection.getConversaoUnidadeMedidaProjection();
        GlobalParameters parametrosGlobais = supplyPlanningBiProjection
                .getCadastroEParametrosProjection()
                .getParametrosGlobais();

        for (Map.Entry<Pair<Location, Material>, List<DistributionPlanItem>> entry :
                comprasPorDestinoEMaterial.entrySet()) {
            Location locationDestino = entry.getKey().getValue0();
            Material material = entry.getKey().getValue1();
            List<InventoryPlanItem> estoquesOrdenados = supplyPlanningBiProjection
                    .getTodosInventoryPlanLinhas()
                    .stream()
                    .filter(inventoryPlanLinha -> inventoryPlanLinha
                            .getInventoryPlanLinhaCompositeKey()
                            .getLocation()
                            .equals(locationDestino))
                    .filter(inventoryPlanLinha -> inventoryPlanLinha
                            .getInventoryPlanLinhaCompositeKey()
                            .getProduto()
                            .equals(material))
                    .sorted(Comparator.comparing(inventoryPlanLinha -> inventoryPlanLinha
                            .getInventoryPlanLinhaCompositeKey()
                            .getDataReferencia()))
                    .toList();
            if (estoquesOrdenados.isEmpty()) {
                continue;
            }

            if (estoquesOrdenados.stream().anyMatch(inventoryPlanLinha ->
                    inventoryPlanLinha.getQuantidadeEstoqueSeguranca(Constantes.TipoPlano.PLANO_RESTRITO) > EPSILON
                            || inventoryPlanLinha.getQuantidadeEstoqueMaximo(
                            Constantes.TipoPlano.PLANO_RESTRITO) > EPSILON)) {
                continue;
            }

            UnitOfMeasure unidadeMedidaEstoque = estoquesOrdenados.getFirst()
                    .getUnidadeMedida(parametrosGlobais);
            Map<Pair<Integer, Integer>, List<DistributionPlanItem>> comprasPorAnoEMes = entry
                    .getValue()
                    .stream()
                    .collect(Collectors.groupingBy(
                            compra -> Pair.with(
                                    compra.getKey().getDataRecebimento().getYear(),
                                    compra.getKey().getDataRecebimento().getMonthValue()),
                            LinkedHashMap::new,
                            Collectors.toCollection(ArrayList::new)));

            double reducaoAcumulada = 0;
            for (InventoryPlanItem inventoryPlanLinha : estoquesOrdenados) {
                double estoqueAjustado = inventoryPlanLinha.getQuantidadeEstoqueProjetado(
                        Constantes.TipoPlano.PLANO_RESTRITO) - reducaoAcumulada;
                double quantidadeExcedenteNoPeriodo = Math.max(0, estoqueAjustado);
                if (quantidadeExcedenteNoPeriodo <= EPSILON) {
                    continue;
                }

                LocalDateTime dataReferencia = inventoryPlanLinha
                        .getInventoryPlanLinhaCompositeKey()
                        .getDataReferencia();
                List<DistributionPlanItem> comprasNoPeriodo = comprasPorAnoEMes.getOrDefault(
                        Pair.with(dataReferencia.getYear(), dataReferencia.getMonthValue()),
                        List.of());
                for (DistributionPlanItem compra : comprasNoPeriodo) {
                    if (quantidadeExcedenteNoPeriodo <= EPSILON) {
                        break;
                    }
                    double quantidadeCompra = compra.getQuantidadeNaUnidadeMedidaTarget(
                            Constantes.FirmePlanejado.PLANEJADO,
                            Constantes.TipoPlano.PLANO_RESTRITO,
                            unidadeMedidaEstoque,
                            unidadeMedidaProjection);
                    double reducao = Math.min(quantidadeCompra, quantidadeExcedenteNoPeriodo);
                    compra.setQuantidadeEmUnidadeMedida(
                            quantidadeCompra - reducao,
                            unidadeMedidaEstoque,
                            Constantes.FirmePlanejado.PLANEJADO,
                            Constantes.TipoPlano.PLANO_RESTRITO,
                            unidadeMedidaProjection);
                    quantidadeExcedenteNoPeriodo -= reducao;
                    reducaoAcumulada += reducao;
                }
            }
        }

        atualizaEstoques(
                perfilExecucaoSupplyPlan,
                supplyPlanningBiProjection,
                Constantes.TipoPlano.PLANO_RESTRITO);

    }

    /** Executa o mesmo algoritmo para o plano completo ou para um delta. */
    private boolean aplicaQuantidadesPlanejadas(
            SupplyPlan supplyPlan,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Map<ProductionPlanItem, Double> quantidadeNivelavelPorLinha,
            Constantes.TipoPlano tipoPlano,
            boolean mantemResidualNaOrigemPrimaria,
            LowLevelCode lowLevelCode,
            Integer posicaoLowLevelCodeAtual) {

        if (!perfilExecucaoSupplyPlan.getHeuristicUnconstrainedPlanCapacityLeveling()) {
            return false;
        }
        if (!perfilExecucaoSupplyPlan.getModoExecucao().equals(SupplyPlanExecutionProfile.ModoExecucao.HEURISTICO)) {
            return false;
        }
        Set<ProductionPlanItem> productionPlanLinhas = supplyPlanningBiProjection.getTodosProductionPlanLinhas();
        if (productionPlanLinhas.isEmpty()) {
            return false;
        }

        CadastroEParametrosProjection cadastroEParametrosProjection = supplyNetworkProjection.getCadastroEParametrosProjection();
        UnidadeMedidaProjection unidadeMedidaProjection = supplyNetworkProjection.getConversaoUnidadeMedidaProjection();
        List<NecessidadeProducao> necessidades = criaNecessidadesPlanejadas(
                productionPlanLinhas,
                calendario, supplyNetworkProjection, cadastroEParametrosProjection,
                unidadeMedidaProjection, perfilExecucaoSupplyPlan, quantidadeNivelavelPorLinha, tipoPlano);
        if (necessidades.isEmpty()) {
            return false;
        }

        Map<ProductionResource, Map<Integer, Double>> capacidadeResidualPorRecursoEPeriodo = new HashMap<>();
        Map<ProductionPlanItem, Double> quantidadeEfetivamenteNivelavelPorLinha = necessidades.stream()
                .collect(Collectors.toMap(
                        NecessidadeProducao::linhaOriginal,
                        NecessidadeProducao::quantidadeOriginal,
                        Double::sum,
                        LinkedHashMap::new));
        reservaCapacidadeParaLinhasFixas(
                productionPlanLinhas,
                quantidadeEfetivamenteNivelavelPorLinha,
                capacidadeResidualPorRecursoEPeriodo,
                calendario, supplyNetworkProjection,
                biProjectionCapacidadeProdutiva, perfilExecucaoSupplyPlan, tipoPlano);
        List<AlocacaoProducao> alocacoes = new ArrayList<>();
        necessidades.sort(Comparator.comparingInt(NecessidadeProducao::posicaoPeriodoNecessidade)
                .thenComparing(necessidade -> necessidade.linhaOriginal().getLocation().getId())
                .thenComparing(necessidade -> necessidade.linhaOriginal().getMaterialOutput().getId()));

        Map<Integer, List<NecessidadeProducao>> necessidadesPorPeriodo = necessidades.stream().collect(Collectors.groupingBy(
                NecessidadeProducao::posicaoPeriodoNecessidade, LinkedHashMap::new, Collectors.toList()));
        for (List<NecessidadeProducao> necessidadesMesmoPeriodo : necessidadesPorPeriodo.values()) {
            tentaAlocarNecessidadesDoPeriodo(necessidadesMesmoPeriodo,
                    calendario, supplyNetworkProjection,
                    biProjectionCapacidadeProdutiva, perfilExecucaoSupplyPlan,
                    capacidadeResidualPorRecursoEPeriodo, alocacoes);
        }
        tentaAlocarEmOrigensAlternativas(necessidades,
                calendario, supplyNetworkProjection,
                biProjectionCapacidadeProdutiva, perfilExecucaoSupplyPlan,
                capacidadeResidualPorRecursoEPeriodo,
                alocacoes, supplyPlanningBiProjection, lowLevelCode, posicaoLowLevelCodeAtual);
        materializaAlocacoesNoPlano(productionPlanLinhas, necessidades, alocacoes,
                calendario,
                cadastroEParametrosProjection, unidadeMedidaProjection, supplyPlanningBiProjection,
                tipoPlano, mantemResidualNaOrigemPrimaria);
        atualizaEstoques(perfilExecucaoSupplyPlan, supplyPlanningBiProjection, tipoPlano);

        log.info("Capacity leveling changed {} planned production needs in {} plan {}",
                necessidades.size(), tipoPlano, supplyPlan.getId());
        return true;

    }

    private List<NecessidadeProducao> criaNecessidadesPlanejadas(
            Collection<ProductionPlanItem> productionPlanLinhas,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            CadastroEParametrosProjection cadastroEParametrosProjection,
            UnidadeMedidaProjection unidadeMedidaProjection,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Map<ProductionPlanItem, Double> quantidadeNivelavelPorLinha,
            Constantes.TipoPlano tipoPlano) {

        List<NecessidadeProducao> necessidades = new ArrayList<>();
        for (ProductionPlanItem productionPlanLinha : productionPlanLinhas) {
            if (!perfilExecucaoSupplyPlan.getConsideraRestricaoProducao(productionPlanLinha.getLocation())) {
                continue;
            }
            ProductionVersion versaoProducaoOriginal = productionPlanLinha.getVersaoProducao();
            UnitOfMeasure unidadeMedidaPadrao = cadastroEParametrosProjection.getSNPUnidadeMedidaPadrao(
                    productionPlanLinha.getMaterialOutput(), productionPlanLinha.getLocation());
            double quantidadePlanejadaTotal = productionPlanLinha.getQuantidade(
                    tipoPlano, Constantes.FirmePlanejado.PLANEJADO,
                    unidadeMedidaPadrao, unidadeMedidaProjection);
            double quantidadePlanejada = quantidadeNivelavelPorLinha == null
                    ? quantidadePlanejadaTotal
                    : Math.min(
                            quantidadePlanejadaTotal,
                            Math.max(0, quantidadeNivelavelPorLinha.getOrDefault(productionPlanLinha, 0.0)));
            if (quantidadePlanejada <= EPSILON) {
                continue;
            }
            int posicaoPeriodoNecessidade = calendario.getPosicaoPeriodo(productionPlanLinha.getDataReferencia());
            if (posicaoPeriodoNecessidade < calendario.getPosicaoPeriodoPresente()
                    || posicaoPeriodoNecessidade > calendario.getPosicaoPeriodoFinalFuturo()) {
                continue;
            }
            List<ProductionVersion> alternativasOrdenadas = getAlternativasMesmoBomOrdenadas(
                    versaoProducaoOriginal, supplyNetworkProjection);
            necessidades.add(new NecessidadeProducao(productionPlanLinha, unidadeMedidaPadrao,
                    posicaoPeriodoNecessidade, quantidadePlanejada, alternativasOrdenadas));
        }
        return necessidades;

    }

    /** Calcula os incrementos positivos de produção na UOM padrão de cada DFU. */
    private Map<ProductionPlanItem, Double> getIncrementoPlanejadoPorLinha(
            FotografiaPlanoIrrestrito fotografiaAnterior,
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            Constantes.TipoPlano tipoPlano) {

        CadastroEParametrosProjection cadastroEParametrosProjection =
                supplyNetworkProjection.getCadastroEParametrosProjection();
        UnidadeMedidaProjection unidadeMedidaProjection =
                supplyNetworkProjection.getConversaoUnidadeMedidaProjection();
        Map<ProductionPlanItem, Double> incrementoPlanejadoPorLinha = new LinkedHashMap<>();
        for (ProductionPlanItem productionPlanLinha : supplyPlanningBiProjection.getTodosProductionPlanLinhas()) {
            UnitOfMeasure unidadeMedidaPadrao = cadastroEParametrosProjection.getSNPUnidadeMedidaPadrao(
                    productionPlanLinha.getMaterialOutput(),
                    productionPlanLinha.getLocation());
            double quantidadeAtual = productionPlanLinha.getQuantidade(
                    tipoPlano,
                    Constantes.FirmePlanejado.PLANEJADO,
                    unidadeMedidaPadrao,
                    unidadeMedidaProjection);
            double quantidadeAnterior = fotografiaAnterior.producaoPlanejadaPorChave()
                    .getOrDefault(productionPlanLinha.getProductionPlanLinhaCompositeKey(), 0.0);
            double incremento = quantidadeAtual - quantidadeAnterior;
            if (incremento > EPSILON) {
                incrementoPlanejadoPorLinha.put(productionPlanLinha, incremento);
            }
        }

        return incrementoPlanejadoPorLinha;

    }

    /** Compara mapas esparsos considerando ausência equivalente a zero. */
    private <K> boolean possuiDiferenca(Map<K, Double> valoresAnteriores, Map<K, Double> valoresAtuais) {

        Set<K> chaves = new java.util.LinkedHashSet<>(valoresAnteriores.keySet());
        chaves.addAll(valoresAtuais.keySet());
        return chaves.stream().anyMatch(chave -> Math.abs(
                valoresAnteriores.getOrDefault(chave, 0.0)
                        - valoresAtuais.getOrDefault(chave, 0.0)) > EPSILON);

    }

    private List<ProductionVersion> getAlternativasMesmoBomOrdenadas(
            ProductionVersion versaoProducaoOriginal,
            SupplyNetworkProjection supplyNetworkProjection) {

        List<ProductionVersion> alternativas = supplyNetworkProjection
                .getVersoesProducaoViaveisOrdenadasPorPrioridade(
                        versaoProducaoOriginal.getLocation(), versaoProducaoOriginal.getMaterialOutput(), false, null)
                .stream()
                .filter(versaoProducao -> versaoProducao.getListaTecnica().equals(versaoProducaoOriginal.getListaTecnica()))
                .collect(Collectors.toCollection(ArrayList::new));
        alternativas.remove(versaoProducaoOriginal);
        alternativas.addFirst(versaoProducaoOriginal);
        return alternativas;

    }

    private void reservaCapacidadeParaLinhasFixas(
            Collection<ProductionPlanItem> productionPlanLinhas,
            Map<ProductionPlanItem, Double> quantidadeNivelavelPorLinha,
            Map<ProductionResource, Map<Integer, Double>> capacidadeResidualPorRecursoEPeriodo,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Constantes.TipoPlano tipoPlano) {

        Map<ProductionResource, Map<Integer, Double>> consumoFixoPorRecursoEPeriodo = new HashMap<>();
        for (ProductionPlanItem productionPlanLinha : productionPlanLinhas) {
            int posicaoPeriodo = calendario.getPosicaoPeriodo(productionPlanLinha.getDataReferencia());
            if (posicaoPeriodo < calendario.getPosicaoPeriodoPresente()
                    || posicaoPeriodo > calendario.getPosicaoPeriodoFinalFuturo()) {
                continue;
            }
            productionPlanLinha.getCapacidadeConsumidaPorRecursoProdutivoEmHorasOuQuantidade(
                            tipoPlano, Constantes.FirmePlanejado.ORDEM,
                            perfilExecucaoSupplyPlan.getTipoCapacidadeProdutiva(), supplyNetworkProjection)
                    .forEach((recursoProdutivo, consumo) -> mergeQuantidadePorRecursoEPeriodo(
                            consumoFixoPorRecursoEPeriodo,
                            recursoProdutivo,
                            posicaoPeriodo,
                            consumo));
            Map<ProductionResource, Double> consumoPlanejadoPorRecurso =
                    productionPlanLinha.getCapacidadeConsumidaPorRecursoProdutivoEmHorasOuQuantidade(
                            tipoPlano,
                            Constantes.FirmePlanejado.PLANEJADO,
                            perfilExecucaoSupplyPlan.getTipoCapacidadeProdutiva(),
                            supplyNetworkProjection);
            UnitOfMeasure unidadeMedidaPadrao = supplyNetworkProjection.getCadastroEParametrosProjection()
                    .getSNPUnidadeMedidaPadrao(
                            productionPlanLinha.getMaterialOutput(),
                            productionPlanLinha.getLocation());
            double quantidadePlanejadaTotal = productionPlanLinha.getQuantidade(
                    tipoPlano,
                    Constantes.FirmePlanejado.PLANEJADO,
                    unidadeMedidaPadrao,
                    supplyNetworkProjection.getConversaoUnidadeMedidaProjection());
            double quantidadeNivelavel = Math.min(
                    quantidadePlanejadaTotal,
                    Math.max(0, quantidadeNivelavelPorLinha.getOrDefault(productionPlanLinha, 0.0)));
            double fatorQuantidadeFixa = quantidadePlanejadaTotal > EPSILON
                    ? Math.max(0, quantidadePlanejadaTotal - quantidadeNivelavel) / quantidadePlanejadaTotal
                    : 0;
            consumoPlanejadoPorRecurso.forEach((recursoProdutivo, consumo) ->
                    mergeQuantidadePorRecursoEPeriodo(
                            consumoFixoPorRecursoEPeriodo,
                            recursoProdutivo,
                            posicaoPeriodo,
                            consumo * fatorQuantidadeFixa));
        }
        consumoFixoPorRecursoEPeriodo.forEach((recursoProdutivo, consumoFixoPorPeriodo) ->
                consumoFixoPorPeriodo.forEach((posicaoPeriodo, consumoFixo) -> {
                    double capacidade = getCapacidadeInicial(
                            recursoProdutivo,
                            posicaoPeriodo,
                            capacidadeResidualPorRecursoEPeriodo,
                            biProjectionCapacidadeProdutiva);
                    putQuantidadePorRecursoEPeriodo(
                            capacidadeResidualPorRecursoEPeriodo,
                            recursoProdutivo,
                            posicaoPeriodo,
                            Math.max(0, capacidade - consumoFixo));
                }));

    }

    private void tentaAlocarNecessidadesDoPeriodo(
            List<NecessidadeProducao> necessidadesMesmoPeriodo,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Map<ProductionResource, Map<Integer, Double>> capacidadeResidualPorRecursoEPeriodo,
            List<AlocacaoProducao> alocacoes) {

        int posicaoPeriodoNecessidade = necessidadesMesmoPeriodo.getFirst().posicaoPeriodoNecessidade();
        for (int posicaoPeriodoProducao = posicaoPeriodoNecessidade;
             posicaoPeriodoProducao >= calendario.getPosicaoPeriodoPresente()
                     && necessidadesMesmoPeriodo.stream().anyMatch(necessidade -> necessidade.quantidadeResidual() > EPSILON);
             posicaoPeriodoProducao--) {
            int numeroMaximoAlternativas = necessidadesMesmoPeriodo.stream()
                    .mapToInt(necessidade -> necessidade.alternativasOrdenadas().size()).max().orElse(0);
            for (int indiceAlternativa = 0; indiceAlternativa < numeroMaximoAlternativas; indiceAlternativa++) {
                List<CandidatoAlocacao> candidatos = new ArrayList<>();
                for (NecessidadeProducao necessidade : necessidadesMesmoPeriodo) {
                    if (necessidade.quantidadeResidual() <= EPSILON
                            || indiceAlternativa >= necessidade.alternativasOrdenadas().size()) {
                        continue;
                    }
                    ProductionVersion alternativa = necessidade.alternativasOrdenadas().get(indiceAlternativa);
                    Map<ProductionResource, Double> consumoPorUnidade = supplyNetworkProjection
                            .getConsumoCapacidadePorRecursoProdutivoEmHorasOuQuantidade(
                                    alternativa.getRoteiro(), 1, necessidade.unidadeMedidaPadrao(),
                                    perfilExecucaoSupplyPlan.getTipoCapacidadeProdutiva());
                    candidatos.add(new CandidatoAlocacao(necessidade, alternativa, posicaoPeriodoProducao,
                            null, consumoPorUnidade));
                }
                aplicaFairShare(
                        candidatos,
                        capacidadeResidualPorRecursoEPeriodo,
                        biProjectionCapacidadeProdutiva,
                        alocacoes);
            }
        }

    }

    private void tentaAlocarEmOrigensAlternativas(
            List<NecessidadeProducao> necessidades,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            SupplyPlanExecutionProfile perfilExecucaoSupplyPlan,
            Map<ProductionResource, Map<Integer, Double>> capacidadeResidualPorRecursoEPeriodo,
            List<AlocacaoProducao> alocacoes,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            LowLevelCode lowLevelCode,
            Integer posicaoLowLevelCodeAtual) {

        Map<Integer, List<NecessidadeProducao>> necessidadesPorPeriodo = necessidades.stream()
                .filter(necessidade -> necessidade.quantidadeResidual() > EPSILON)
                .collect(Collectors.groupingBy(NecessidadeProducao::posicaoPeriodoNecessidade,
                        LinkedHashMap::new, Collectors.toList()));
        for (List<NecessidadeProducao> necessidadesMesmoPeriodo : necessidadesPorPeriodo.values()) {
            Map<NecessidadeProducao, List<AlternativaOrigem>> alternativasPorNecessidade = new LinkedHashMap<>();
            TreeSet<Integer> prioridadesOrigem = new TreeSet<>();
            for (NecessidadeProducao necessidade : necessidadesMesmoPeriodo) {
                List<AlternativaOrigem> alternativasOrigem = criaAlternativasOrigem(
                        necessidade,
                        calendario,
                        supplyNetworkProjection,
                        supplyPlanningBiProjection,
                        lowLevelCode,
                        posicaoLowLevelCodeAtual);
                alternativasPorNecessidade.put(necessidade, alternativasOrigem);
                alternativasOrigem.stream().map(AlternativaOrigem::prioridade).forEach(prioridadesOrigem::add);
            }
            for (Integer prioridadeOrigem : prioridadesOrigem) {
                if (necessidadesMesmoPeriodo.stream().noneMatch(necessidade -> necessidade.quantidadeResidual() > EPSILON)) {
                    break;
                }
                int antecipacaoMaxima = alternativasPorNecessidade.values().stream().flatMap(Collection::stream)
                        .filter(alternativaOrigem -> alternativaOrigem.prioridade() == prioridadeOrigem)
                        .mapToInt(alternativaOrigem -> alternativaOrigem.posicaoPeriodoExpedicao()
                                - calendario.getPosicaoPeriodoPresente()).max().orElse(-1);
                for (int antecipacao = 0; antecipacao <= antecipacaoMaxima; antecipacao++) {
                    int antecipacaoAtual = antecipacao;
                    int numeroMaximoAlternativasProdutivas = alternativasPorNecessidade.values().stream()
                            .flatMap(Collection::stream)
                            .filter(alternativaOrigem -> alternativaOrigem.prioridade() == prioridadeOrigem)
                            .filter(alternativaOrigem -> alternativaOrigem.posicaoPeriodoExpedicao()
                                    - antecipacaoAtual >= calendario.getPosicaoPeriodoPresente())
                            .mapToInt(alternativaOrigem -> alternativaOrigem.versoesProducaoOrdenadas().size()).max().orElse(0);
                    for (int indiceVersao = 0; indiceVersao < numeroMaximoAlternativasProdutivas; indiceVersao++) {
                        List<CandidatoAlocacao> candidatos = new ArrayList<>();
                        for (NecessidadeProducao necessidade : necessidadesMesmoPeriodo) {
                            if (necessidade.quantidadeResidual() <= EPSILON) continue;
                            for (AlternativaOrigem alternativaOrigem : alternativasPorNecessidade.getOrDefault(necessidade, List.of())) {
                                if (alternativaOrigem.prioridade() != prioridadeOrigem
                                        || indiceVersao >= alternativaOrigem.versoesProducaoOrdenadas().size()) continue;
                                int posicaoPeriodoProducao = alternativaOrigem.posicaoPeriodoExpedicao() - antecipacao;
                                if (posicaoPeriodoProducao < calendario.getPosicaoPeriodoPresente()) continue;
                                ProductionVersion versaoProducao = alternativaOrigem.versoesProducaoOrdenadas().get(indiceVersao);
                                Map<ProductionResource, Double> consumoPorUnidade = perfilExecucaoSupplyPlan
                                        .getConsideraRestricaoProducao(alternativaOrigem.locationOrigem())
                                        ? supplyNetworkProjection.getConsumoCapacidadePorRecursoProdutivoEmHorasOuQuantidade(
                                                versaoProducao.getRoteiro(), 1, necessidade.unidadeMedidaPadrao(),
                                                perfilExecucaoSupplyPlan.getTipoCapacidadeProdutiva())
                                        : Map.of();
                                candidatos.add(new CandidatoAlocacao(necessidade, versaoProducao,
                                        posicaoPeriodoProducao, alternativaOrigem, consumoPorUnidade));
                            }
                        }
                        aplicaFairShare(candidatos, capacidadeResidualPorRecursoEPeriodo,
                                biProjectionCapacidadeProdutiva, alocacoes);
                    }
                }
            }
        }

    }

    private List<AlternativaOrigem> criaAlternativasOrigem(
            NecessidadeProducao necessidade,
            Calendario calendario,
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyPlanningBiProjection supplyPlanningBiProjection,
            LowLevelCode lowLevelCode,
            Integer posicaoLowLevelCodeAtual) {

        ProductionPlanItem linhaOriginal = necessidade.linhaOriginal();
        Location locationDestino = linhaOriginal.getLocation();
        Material material = linhaOriginal.getMaterialOutput();
        Set<Location> locationsNoEscopo = supplyPlanningBiProjection.getLocationProjection().getLocationsAtivas();
        List<AlternativaOrigem> alternativasOrigem = new ArrayList<>();
        for (TransportationLane linhaTransporte : supplyNetworkProjection.getLinhaTransporteInboundViavelListOrdenadaPorPrioridade(
                linhaOriginal.getSupplyPlan().getVersaoMalha(), locationDestino, material,
                linhaOriginal.getDataReferencia(), locationsNoEscopo)) {
            Location locationOrigem = linhaTransporte.getLocationOrigem();
            if (locationOrigem.equals(locationDestino)) continue;
            if (!origemAlternativaPertenceALowLevelCodePosterior(
                    lowLevelCode,
                    posicaoLowLevelCodeAtual,
                    locationOrigem,
                    material)) {
                continue;
            }
            List<ProductionVersion> versoesProducao = supplyNetworkProjection
                    .getVersoesProducaoViaveisOrdenadasPorPrioridade(locationOrigem, material, false, null).stream()
                    .collect(Collectors.toCollection(ArrayList::new));
            if (versoesProducao.isEmpty()) continue;
            Pair<Integer, Integer> periodos = DistributionPlanItem.getPosicaoPeriodosExpedicaoERecebimentoDeReferencia(
                    Constantes.ReferenciaPeriodo.DISPONIBILIZACAO_MATERIAL,
                    calendario,
                    necessidade.posicaoPeriodoNecessidade(), linhaOriginal.getSupplyPlan().getVersaoMalha(), material,
                    locationOrigem, locationDestino, supplyNetworkProjection);
            if (periodos.getValue0() < calendario.getPosicaoPeriodoPresente()) continue;
            int prioridade = supplyNetworkProjection.getParametrosLinhaTransporte(
                    linhaTransporte, material, linhaOriginal.getDataReferencia()).orElseThrow(() ->
                    new IllegalStateException("Missing transportation parameters for viable capacity-leveling lane."))
                    .getPrioridade();
            alternativasOrigem.add(new AlternativaOrigem(locationOrigem, locationDestino, prioridade,
                    periodos.getValue0(), periodos.getValue1(), versoesProducao));
        }
        return alternativasOrigem;

    }

    /**
     * Impede o algoritmo greedy de voltar para uma DFU já processada.
     *
     * <p>Low-level code igual também é rejeitado, pois a ordem de iteração das
     * locations dentro do mesmo nível não representa precedência estável.</p>
     */
    boolean origemAlternativaPertenceALowLevelCodePosterior(
            LowLevelCode lowLevelCode,
            Integer posicaoLowLevelCodeAtual,
            Location locationOrigem,
            Material material) {

        if (lowLevelCode == null || posicaoLowLevelCodeAtual == null) {
            return false;
        }
        return lowLevelCode.getLowLevelCode(locationOrigem, material)
                .filter(posicaoLowLevelCodeOrigem ->
                        posicaoLowLevelCodeOrigem > posicaoLowLevelCodeAtual)
                .isPresent();

    }

    private void aplicaFairShare(List<CandidatoAlocacao> candidatos,
            Map<ProductionResource, Map<Integer, Double>> capacidadeResidualPorRecursoEPeriodo,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva,
            List<AlocacaoProducao> alocacoes) {

        List<CandidatoAlocacao> candidatosAtivos = new ArrayList<>(candidatos);
        while (!candidatosAtivos.isEmpty()) {
            Map<NecessidadeProducao, Long> quantidadeCandidatosPorNecessidade = candidatosAtivos.stream()
                    .collect(Collectors.groupingBy(CandidatoAlocacao::necessidade, LinkedHashMap::new, Collectors.counting()));
            Map<CandidatoAlocacao, Double> quantidadeSolicitada = new LinkedHashMap<>();
            candidatosAtivos.forEach(candidato -> quantidadeSolicitada.put(candidato,
                    candidato.necessidade().quantidadeResidual() / quantidadeCandidatosPorNecessidade.get(candidato.necessidade())));
            Map<ProductionResource, Map<Integer, Double>> cargaSolicitadaPorRecursoEPeriodo = new HashMap<>();
            for (CandidatoAlocacao candidato : candidatosAtivos) {
                candidato.consumoPorUnidade().forEach((recurso, consumo) -> {
                    if (consumo > EPSILON) {
                        mergeQuantidadePorRecursoEPeriodo(
                                cargaSolicitadaPorRecursoEPeriodo,
                                recurso,
                                candidato.posicaoPeriodoProducao(),
                                quantidadeSolicitada.get(candidato) * consumo);
                    }
                });
            }
            Map<ProductionResource, Map<Integer, Double>> fatorAtendimentoPorRecursoEPeriodo = new HashMap<>();
            cargaSolicitadaPorRecursoEPeriodo.forEach((recursoProdutivo, cargaSolicitadaPorPeriodo) ->
                    cargaSolicitadaPorPeriodo.forEach((posicaoPeriodo, cargaSolicitada) ->
                            putQuantidadePorRecursoEPeriodo(
                                    fatorAtendimentoPorRecursoEPeriodo,
                                    recursoProdutivo,
                                    posicaoPeriodo,
                                    Math.min(
                                            1,
                                            getCapacidadeInicial(
                                                    recursoProdutivo,
                                                    posicaoPeriodo,
                                                    capacidadeResidualPorRecursoEPeriodo,
                                                    biProjectionCapacidadeProdutiva)
                                                    / cargaSolicitada))));
            Map<CandidatoAlocacao, Double> proposta = new LinkedHashMap<>();
            for (CandidatoAlocacao candidato : candidatosAtivos) {
                double fator = candidato.consumoPorUnidade().entrySet().stream().filter(consumo -> consumo.getValue() > EPSILON)
                        .mapToDouble(consumo -> getQuantidadePorRecursoEPeriodo(
                                fatorAtendimentoPorRecursoEPeriodo,
                                consumo.getKey(),
                                candidato.posicaoPeriodoProducao()))
                        .min()
                        .orElse(1);
                proposta.put(candidato, quantidadeSolicitada.get(candidato) * fator);
            }
            if (proposta.values().stream().noneMatch(quantidade -> quantidade > EPSILON)) return;
            proposta.forEach((candidato, quantidade) -> {
                if (quantidade <= EPSILON) return;
                candidato.consumoPorUnidade().forEach((recurso, consumo) -> {
                    putQuantidadePorRecursoEPeriodo(
                            capacidadeResidualPorRecursoEPeriodo,
                            recurso,
                            candidato.posicaoPeriodoProducao(),
                            Math.max(
                                    0,
                                    getCapacidadeInicial(
                                            recurso,
                                            candidato.posicaoPeriodoProducao(),
                                            capacidadeResidualPorRecursoEPeriodo,
                                            biProjectionCapacidadeProdutiva)
                                            - quantidade * consumo));
                });
                candidato.necessidade().reduzQuantidadeResidual(quantidade);
                alocacoes.add(new AlocacaoProducao(candidato.necessidade(), candidato.versaoProducao(),
                        candidato.posicaoPeriodoProducao(), candidato.alternativaOrigem(), quantidade));
            });
            candidatosAtivos.removeIf(candidato -> candidato.necessidade().quantidadeResidual() <= EPSILON
                    || candidato.consumoPorUnidade().entrySet().stream().anyMatch(consumo -> consumo.getValue() > EPSILON
                    && getCapacidadeInicial(
                            consumo.getKey(),
                            candidato.posicaoPeriodoProducao(),
                            capacidadeResidualPorRecursoEPeriodo,
                            biProjectionCapacidadeProdutiva) <= EPSILON));
        }

    }

    private void materializaAlocacoesNoPlano(Collection<ProductionPlanItem> productionPlanLinhas,
                                             Collection<NecessidadeProducao> necessidades, Collection<AlocacaoProducao> alocacoes,
                                             Calendario calendario, CadastroEParametrosProjection parametros, UnidadeMedidaProjection uomProjection,
                                             SupplyPlanningBiProjection snapshot, Constantes.TipoPlano tipoPlano,
                                             boolean mantemResidualNaOrigemPrimaria) {

        Map<ProductionPlanLinhaCompositeKey, ProductionPlanItem> linhasPorChave = new LinkedHashMap<>();
        productionPlanLinhas.forEach(linha -> linhasPorChave.put(linha.getProductionPlanLinhaCompositeKey(), linha));
        Map<DistributionPlanItemKey, DistributionPlanItem> distribuicoesPorChave = snapshot
                .getTodosDistributionPlanItems().stream().collect(Collectors.toMap(
                        DistributionPlanItem::getKey, linha -> linha,
                        (primeira, segunda) -> primeira, LinkedHashMap::new));
        for (NecessidadeProducao necessidade : necessidades) {
            ProductionPlanItem linhaOriginal = necessidade.linhaOriginal();
            double quantidadeAtual = linhaOriginal.getQuantidade(
                    tipoPlano,
                    Constantes.FirmePlanejado.PLANEJADO,
                    necessidade.unidadeMedidaPadrao(),
                    uomProjection);
            linhaOriginal.setQuantidade(
                    Math.max(0, quantidadeAtual - necessidade.quantidadeOriginal()),
                    tipoPlano,
                    Constantes.FirmePlanejado.PLANEJADO,
                    necessidade.unidadeMedidaPadrao(),
                    uomProjection);
        }
        for (AlocacaoProducao alocacao : alocacoes) {
            Location locationProducao = Optional.ofNullable(alocacao.alternativaOrigem()).map(AlternativaOrigem::locationOrigem)
                    .orElse(alocacao.necessidade().linhaOriginal().getLocation());
            adicionaQuantidadePlanejada(linhasPorChave, alocacao.necessidade().linhaOriginal().getSupplyPlan(),
                    locationProducao, alocacao.necessidade().linhaOriginal().getMaterialOutput(), alocacao.versaoProducao(),
                    alocacao.posicaoPeriodoProducao(), alocacao.quantidade(), alocacao.necessidade().unidadeMedidaPadrao(),
                    calendario, parametros, uomProjection, snapshot, tipoPlano);
            if (alocacao.alternativaOrigem() != null) adicionaTransferenciaPlanejada(distribuicoesPorChave,
                    alocacao.necessidade(), alocacao.alternativaOrigem(), alocacao.quantidade(),
                    calendario,
                    parametros, uomProjection, snapshot, tipoPlano);
        }
        for (NecessidadeProducao necessidade : necessidades) {
            if (mantemResidualNaOrigemPrimaria && necessidade.quantidadeResidual() > EPSILON) adicionaQuantidadePlanejada(linhasPorChave,
                    necessidade.linhaOriginal().getSupplyPlan(), necessidade.linhaOriginal().getLocation(),
                    necessidade.linhaOriginal().getMaterialOutput(), necessidade.linhaOriginal().getVersaoProducao(),
                    necessidade.posicaoPeriodoNecessidade(), necessidade.quantidadeResidual(), necessidade.unidadeMedidaPadrao(),
                    calendario, parametros, uomProjection, snapshot, tipoPlano);
        }

    }

    private void adicionaQuantidadePlanejada(Map<ProductionPlanLinhaCompositeKey, ProductionPlanItem> linhasPorChave,
            SupplyPlan supplyPlan, Location location, Material materialOutput, ProductionVersion versaoProducao,
            int posicaoPeriodo, double quantidade, UnitOfMeasure unidadeMedidaQuantidade, Calendario calendario,
            CadastroEParametrosProjection parametros, UnidadeMedidaProjection uomProjection,
            SupplyPlanningBiProjection snapshot, Constantes.TipoPlano tipoPlano) {

        ProductionPlanLinhaCompositeKey chave = new ProductionPlanLinhaCompositeKey(supplyPlan, location, versaoProducao,
                versaoProducao.getRoteiro(), versaoProducao.getListaTecnica(), calendario.getUltimoSegundoPeriodo(posicaoPeriodo));
        ProductionPlanItem linha = linhasPorChave.get(chave);
        UnitOfMeasure uomPadrao = parametros.getSNPUnidadeMedidaPadrao(materialOutput, location);
        if (linha == null) {
            linha = new ProductionPlanItem(chave, materialOutput);
            linha.setUnidadeMedida(uomPadrao);
            linhasPorChave.put(chave, linha);
            snapshot.addProductionPlanLinha(linha);
        }
        double atual = linha.getQuantidade(tipoPlano, Constantes.FirmePlanejado.PLANEJADO,
                uomPadrao, uomProjection);
        double quantidadePadrao = quantidade * uomProjection.getConversaoParaUnidadeDestino(
                materialOutput, unidadeMedidaQuantidade, uomPadrao);
        linha.setQuantidade(atual + quantidadePadrao, tipoPlano,
                Constantes.FirmePlanejado.PLANEJADO, uomPadrao, uomProjection);

    }

    private void adicionaTransferenciaPlanejada(Map<DistributionPlanItemKey, DistributionPlanItem> distribuicoesPorChave,
            NecessidadeProducao necessidade, AlternativaOrigem origem, double quantidade, Calendario calendario,
            CadastroEParametrosProjection parametros, UnidadeMedidaProjection uomProjection,
            SupplyPlanningBiProjection snapshot, Constantes.TipoPlano tipoPlano) {

        ProductionPlanItem linhaOriginal = necessidade.linhaOriginal();
        DistributionPlanItemKey chave = new DistributionPlanItemKey(linhaOriginal.getSupplyPlan(),
                origem.locationDestino(), origem.locationOrigem(), linhaOriginal.getMaterialOutput(),
                calendario.getPrimeiraDataHorarioPeriodo(origem.posicaoPeriodoExpedicao()),
                calendario.getUltimoSegundoPeriodo(origem.posicaoPeriodoRecebimento()));
        DistributionPlanItem linha = distribuicoesPorChave.get(chave);
        UnitOfMeasure uomDestino = parametros.getSNPUnidadeMedidaPadrao(linhaOriginal.getMaterialOutput(), origem.locationDestino());
        if (linha == null) {
            linha = new DistributionPlanItem(chave);
            linha.setUnidadeMedida(uomDestino);
            distribuicoesPorChave.put(chave, linha);
            snapshot.addDistributionPlanItem(linha);
        }
        double atual = linha.getQuantidadeNaUnidadeMedidaTarget(Constantes.FirmePlanejado.PLANEJADO,
                tipoPlano, uomDestino, uomProjection);
        double quantidadeDestino = quantidade * uomProjection.getConversaoParaUnidadeDestino(
                linhaOriginal.getMaterialOutput(), necessidade.unidadeMedidaPadrao(), uomDestino);
        linha.setQuantidadeEmUnidadeMedida(atual + quantidadeDestino, uomDestino, Constantes.FirmePlanejado.PLANEJADO,
                tipoPlano, uomProjection);

    }

    private void atualizaEstoques(SupplyPlanExecutionProfile perfil, SupplyPlanningBiProjection snapshot,
            Constantes.TipoPlano tipoPlano) {

        if (!perfil.getSalvaInventoryPlan()) return;
        for (Location location : snapshot.getLocationProjection().getLocationsAtivas()) {
            SupplyPlanningProjection projection = snapshot.getSupplyPlanningProjection(location, snapshot.getMaterialProjection());
            SupplyPlanning.atualizaEstoqueProjetadoSemLimitarAZero(projection, tipoPlano);
            snapshot.sincroniza(projection);
        }

    }

    private double getCapacidadeInicial(
            ProductionResource recursoProdutivo,
            int posicaoPeriodo,
            Map<ProductionResource, Map<Integer, Double>> capacidadeResidualPorRecursoEPeriodo,
            BIProjectionCapacidadeProdutiva biProjectionCapacidadeProdutiva) {

        return capacidadeResidualPorRecursoEPeriodo
                .computeIfAbsent(recursoProdutivo, ignoredResource -> new HashMap<>())
                .computeIfAbsent(
                        posicaoPeriodo,
                        ignoredPeriod -> Math.max(
                                0,
                                biProjectionCapacidadeProdutiva.getCapacidadeEmQuantidadeOuHorasEmPosicaoPeriodo(
                                        posicaoPeriodo,
                                        recursoProdutivo,
                                        MasterOrPlanningData.MASTER_DATA)));

    }

    private void mergeQuantidadePorRecursoEPeriodo(
            Map<ProductionResource, Map<Integer, Double>> quantidadePorRecursoEPeriodo,
            ProductionResource recursoProdutivo,
            int posicaoPeriodo,
            double quantidade) {

        quantidadePorRecursoEPeriodo
                .computeIfAbsent(recursoProdutivo, ignoredResource -> new HashMap<>())
                .merge(posicaoPeriodo, quantidade, Double::sum);

    }

    private void putQuantidadePorRecursoEPeriodo(
            Map<ProductionResource, Map<Integer, Double>> quantidadePorRecursoEPeriodo,
            ProductionResource recursoProdutivo,
            int posicaoPeriodo,
            double quantidade) {

        quantidadePorRecursoEPeriodo
                .computeIfAbsent(recursoProdutivo, ignoredResource -> new HashMap<>())
                .put(posicaoPeriodo, quantidade);

    }

    private double getQuantidadePorRecursoEPeriodo(
            Map<ProductionResource, Map<Integer, Double>> quantidadePorRecursoEPeriodo,
            ProductionResource recursoProdutivo,
            int posicaoPeriodo) {

        return quantidadePorRecursoEPeriodo.get(recursoProdutivo).get(posicaoPeriodo);

    }

    private static final class NecessidadeProducao {
        private final ProductionPlanItem linhaOriginal;
        private final UnitOfMeasure unidadeMedidaPadrao;
        private final int posicaoPeriodoNecessidade;
        private final double quantidadeOriginal;
        private double quantidadeResidual;
        private final List<ProductionVersion> alternativasOrdenadas;
        private NecessidadeProducao(ProductionPlanItem linhaOriginal, UnitOfMeasure unidadeMedidaPadrao,
                int posicaoPeriodoNecessidade, double quantidadeResidual, List<ProductionVersion> alternativasOrdenadas) {
            this.linhaOriginal = linhaOriginal;
            this.unidadeMedidaPadrao = unidadeMedidaPadrao;
            this.posicaoPeriodoNecessidade = posicaoPeriodoNecessidade;
            this.quantidadeOriginal = quantidadeResidual;
            this.quantidadeResidual = quantidadeResidual;
            this.alternativasOrdenadas = alternativasOrdenadas;
        }
        private ProductionPlanItem linhaOriginal() { return linhaOriginal; }
        private UnitOfMeasure unidadeMedidaPadrao() { return unidadeMedidaPadrao; }
        private int posicaoPeriodoNecessidade() { return posicaoPeriodoNecessidade; }
        private double quantidadeOriginal() { return quantidadeOriginal; }
        private double quantidadeResidual() { return quantidadeResidual; }
        private List<ProductionVersion> alternativasOrdenadas() { return alternativasOrdenadas; }
        private void reduzQuantidadeResidual(double quantidadeAlocada) { quantidadeResidual = Math.max(0, quantidadeResidual - quantidadeAlocada); }
    }
    private record AlocacaoProducao(NecessidadeProducao necessidade, ProductionVersion versaoProducao,
            int posicaoPeriodoProducao, AlternativaOrigem alternativaOrigem, double quantidade) { }
    private record AlternativaOrigem(Location locationOrigem, Location locationDestino, int prioridade,
            int posicaoPeriodoExpedicao, int posicaoPeriodoRecebimento,
            List<ProductionVersion> versoesProducaoOrdenadas) { }
    private record CandidatoAlocacao(NecessidadeProducao necessidade, ProductionVersion versaoProducao,
            int posicaoPeriodoProducao, AlternativaOrigem alternativaOrigem,
            Map<ProductionResource, Double> consumoPorUnidade) { }

    /** Fotografia esparsa usada para convergência e cálculo incremental. */
    public record FotografiaPlanoIrrestrito(
            Map<ProductionPlanLinhaCompositeKey, Double> producaoPlanejadaPorChave,
            Map<DistributionPlanItemKey, Double> inboundPlanejadoPorChave) {

        public FotografiaPlanoIrrestrito {
            producaoPlanejadaPorChave = Map.copyOf(producaoPlanejadaPorChave);
            inboundPlanejadoPorChave = Map.copyOf(inboundPlanejadoPorChave);
        }

    }

}
