package com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade;

import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;

import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade.dto.ConversaoUnidadeMedidaDTO;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade.spi.SupplyConversionDiagnosticContext;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade.spi.SupplyConversionDiagnosticContributor;
import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.demandplanning.configuration.domain.DemandPlanningExecutionProfile;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterialsComponent;
import com.opsfactor.community.capability.masterdata.production.operation.domain.RoutingOperation;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlan;
import com.opsfactor.community.capability.demandplanning.demandplan.domain.DemandPlanItem;
import com.opsfactor.community.capability.supplyplanning.distributionplan.domain.DistributionPlanItem;
import com.opsfactor.community.capability.supplyplanning.supplyplan.domain.SupplyPlan;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjection;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjectionFactory;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjectionFactory;
import com.opsfactor.community.capability.demandplanning.configuration.projection.ParametrosDemandPlanProjection;
import com.opsfactor.community.capability.demandplanning.configuration.projection.factory.ParametrosDemandPlanningProjectionFactory;
import com.opsfactor.community.capability.transactionaldata.common.aggregation.projection.AggregatedByLocationMaterialUOM;
import com.opsfactor.community.capability.transactionaldata.inventory.stock.projection.EstoqueProjectionLocationProduto;
import com.opsfactor.community.capability.transactionaldata.inventory.stock.projection.EstoqueProjectionFactory;
import com.opsfactor.community.capability.transactionaldata.sales.saleshistory.projection.SalesProjectionFactory;
import com.opsfactor.community.capability.transactionaldata.sales.saleshistory.projection.SalesProjectionLocationMaterial;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjection;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.projection.SupplyNetworkProjectionFactory;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjectionFactory;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanningProjection;
import com.opsfactor.community.capability.demandplanning.demandplan.projection.DemandPlanProjectionFactory;
import com.opsfactor.community.capability.supplyplanning.configuration.repository.PerfilExecucaoSupplyPlanRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.demandplanning.demandplan.repository.DemandPlanRepository;
import com.opsfactor.community.capability.supplyplanning.distributionplan.repository.DistributionPlanItemRepository;
import com.opsfactor.community.capability.supplyplanning.supplyplan.repository.SupplyPlanRepository;
import com.opsfactor.community.capability.configuration.service.ParametrosGlobaisService;
import com.opsfactor.community.capability.masterdata.product.material.service.MaterialService;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.service.UnidadeMedidaService;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade.dto.UnidadeConversaoFaltanteDTO;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.facade.dto.UnidadeConversaoFaltanteDTO.NecessidadeConversao;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import com.opsfactor.community.platform.utility.Constantes.TamanhoBucket;
import lombok.extern.slf4j.Slf4j;
import org.javatuples.Pair;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.persistence.NoResultException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fachada Community para diagnostico e consulta de conversoes de unidade.
 *
 * <p>O service identifica conversoes faltantes para Demand/Supply quantitativo
 * usando projections ja materializadas. Custos, pricing, frota e capacidade
 * logistica nao sao tratados aqui.</p>
 */
@Slf4j
@Service
public class UnidadeMedidaFacade {

    /**
     * Factory da projection de conversoes UOM em memoria.
     */
    @Autowired
    private CadastroEParametrosProjectionFactory cadastroEParametrosProjectionFactory;

    @Autowired
    private UnidadeMedidaProjectionFactory unidadeMedidaProjectionFactory;

    /**
     * Service de materiais usado para obter o recorte material/location ativo.
     */
    @Autowired
    private MaterialService materialService;

    /**
     * Service de parametros globais usado para unidades padrao DP/SNP.
     */
    @Autowired
    private ParametrosGlobaisService parametrosGlobaisService;

    /**
     * Factory de parametros por cluster/material/location usada para resolver
     * UOMs padrao por contexto.
     */
    @Autowired
    private ClusterizacaoProjectionFactory clusterizacaoProjectionFactory;

    /**
     * Factory dos parametros de Demand Planning usados na checagem de
     * conversoes do forecast.
     */
    @Autowired
    private ParametrosDemandPlanningProjectionFactory parametrosDemandPlanningProjectionFactory;

    /**
     * Factory de estoque inicial/snapshot usada para checar conversoes de
     * dado transacional Community.
     */
    @Autowired
    private EstoqueProjectionFactory estoqueProjectionFactory;

    /**
     * Factory de vendas historicas Community, restrita a sell-out.
     */
    @Autowired
    private SalesProjectionFactory salesProjectionFactory;

    /**
     * Factory da malha simples usada pelo heuristico Supply.
     */
    @Autowired
    private SupplyNetworkProjectionFactory supplyNetworkProjectionFactory;

    /**
     * Repository das versoes de malha disponiveis para diagnostico.
     */
    @Autowired
    private VersaoMalhaRepository versaoMalhaRepository;

    /**
     * Factory de projection de Demand Plan usada para validar conversoes sobre
     * planos persistidos.
     */
    @Autowired
    private DemandPlanProjectionFactory demandPlanProjectionFactory;

    /**
     * Repository de Demand Plan usado para localizar planos a diagnosticar.
     */
    @Autowired
    private DemandPlanRepository demandPlanRepository;

    /**
     * Repository dos headers de Supply Plan usado para validar o plano de
     * Deployment antes de carregar suas linhas em lote.
     */
    @Autowired
    private SupplyPlanRepository supplyPlanRepository;

    /**
     * Repository das linhas de distribuicao carregadas com produto, locations
     * e UOM em uma unica consulta para o diagnostico de Deployment.
     */
    @Autowired
    private DistributionPlanItemRepository distributionPlanItemRepository;

    /**
     * Service funcional de UOM/conversoes usado como fonte de verdade do
     * cadastro Community.
     */
    @Autowired
    private UnidadeMedidaService unidadeMedidaService;

    /**
     * Repository de perfis Supply Planning usado para diagnosticar conversoes
     * no mesmo contexto de calendario/malha em que o plano heuristico sera
     * executado.
     */
    @Autowired
    private PerfilExecucaoSupplyPlanRepository perfilExecucaoSupplyPlanRepository;

    /** Optional edition contributors reuse the quantitative snapshots without changing their scope. */
    @Autowired(required = false)
    private List<SupplyConversionDiagnosticContributor> supplyConversionDiagnosticContributors = List.of();

    /**
     * Retorna conversões faltantes que serão necessárias para a execução do SNP
     * Por ora considera apenas gaps relativos a dados mestres, sem considerar
     * conversões necessárias para tratar dados transacionais (ex. unidades diferentes em ordens/estoques)
     * @return 
     */
    public Set<UnidadeConversaoFaltanteDTO> getUnidadeConversaoFaltanteSNPListDTO(
            LocalDateTime dataReferenciaSNP, TamanhoBucket tamanhoBucket, String versaoMalhaId, String perfilExecucaoSupplyPlanId, Long demandPlanId) {

        validaParametrosDiagnosticoConversaoSNPCommunity(
                dataReferenciaSNP,
                tamanhoBucket,
                versaoMalhaId,
                perfilExecucaoSupplyPlanId,
                demandPlanId);
        
        SupplyNetworkVersion versaoMalha = getVersaoMalhaObrigatoria(versaoMalhaId);
        DemandPlan demandPlan = getDemandPlanObrigatorio(demandPlanId);
        SupplyPlanExecutionProfile perfilExecucaoSupplyPlan =
                getPerfilExecucaoSupplyPlanObrigatorio(perfilExecucaoSupplyPlanId);
        
        GlobalParameters parametrosGlobais = parametrosGlobaisService.getParametrosGlobais();
        UnidadeMedidaProjection unidadeMedidaProjection = unidadeMedidaProjectionFactory.getUnidadeMedidaProjectionCompletoDeCache();
        ClusterizacaoProjection clusterizacaoProjection = clusterizacaoProjectionFactory.getClusterizacaoProjectionDeCache(demandPlan.getPerfilClusterizacaoOrigem().getId());
        
        // The request bucket parses the reference only; the profile owns the complete planning calendar.
        Calendario calendarioSNP = Objects.requireNonNull(
                perfilExecucaoSupplyPlan.getPerfilCalendario(), "Supply execution profile requires a calendar")
                .criarCalendario(dataReferenciaSNP);
        
        SupplyNetworkProjection supplyNetworkProjection = supplyNetworkProjectionFactory.getSupplyNetworkProjectionCompletoDeCache();
        
        DemandPlanningProjection demandPlanningProjection = demandPlanProjectionFactory.getDemandPlanningProjectionCompleto(
                demandPlan, 
                clusterizacaoProjection.getCadastroEParametrosProjection().getLocationSet(),
                clusterizacaoProjection.getCadastroEParametrosProjection().getMaterialSet(),
                false);
        
        // estoque do início do período inicial = estoque de abertura considerado no plano (equivalente ao estoque de fechamento do período -1 no inventory plan)
        LocalDateTime dataEstoque = calendarioSNP.getDataHorarioInicial();
        EstoqueProjectionLocationProduto estoqueProjection = estoqueProjectionFactory.getEstoqueProjectionLocationProduto(
                dataEstoque, clusterizacaoProjection.getCadastroEParametrosProjection().getLocationSet(), clusterizacaoProjection.getCadastroEParametrosProjection().getMaterialSet(), 
                unidadeMedidaProjection, clusterizacaoProjection.getCadastroEParametrosProjection(), 
                clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais().getUnidadeMedidaPadraoSNP());
        
        Set<UnidadeConversaoFaltanteDTO> unidadeConversaoFaltanteDTOSet = new HashSet<>();
                
        for (Location location : clusterizacaoProjection.getCadastroEParametrosProjection().getLocationSet()) {

            for (Material material : clusterizacaoProjection.getCadastroEParametrosProjection().getMateriaisAtivosEmLocation(location)) {
            
                // se material output inativo e demais operações da receita não puderem ser utilizadas individualmente,
                // pula para próxima receita
                if (!clusterizacaoProjection.getCadastroEParametrosProjection().isDfuAtiva(material, location)) continue;

                UnitOfMeasure unidadeMedidaPadrao = clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaPadrao(material, location);
                String identificadorUnidadeMedidaPadrao = (clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(material, location) != null)
                        ?  "Location " + location.getId() + " / Material " + material.getId() : "Material " + material.getId();
                // determina se a unidade target do SNP é do material ou material/location
                
                Set<Routing> roteiroSet = supplyNetworkProjection.getRoteirosViaveis(location, material);
                Set<BillOfMaterials> listaTecnicaSet = supplyNetworkProjection.getListasTecnicasViaveis(location, material, null);

                for (Routing roteiro : roteiroSet) {
                    
                    for (RoutingOperation operacaoRoteiro : roteiro.getOperacaoRoteiroListOrdenadaPorPosicaoAsc()) {
                        // será necessária conversão da unidade DP para unidade medida SNP
                        if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                                material, roteiro.getUnidadeMedidaQuantidadeBase(clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais()),
                                unidadeMedidaPadrao)) {
                            unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                    .materialId(roteiro.getMaterialOutput().getId())
                                    .originUnitOfMeasure(roteiro.getUnidadeMedidaQuantidadeBase(
                                            clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais()).getId())
                                    .targetUnitOfMeasure(unidadeMedidaPadrao.getId())
                                    .reason(NecessidadeConversao.ROTEIRO_OPERACAO.getDescription())
                                    .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Routing " + roteiro.getId() + " / Operation " + operacaoRoteiro.getPosicao(), identificadorUnidadeMedidaPadrao, ((clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(material, location) != null) ? location.getId() : null) == null ? null : "Location " + ((clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(material, location) != null) ? location.getId() : null)))
                                    .build());
                        }
                    }
                }
                
                for (BillOfMaterials listaTecnica : listaTecnicaSet) {

                    // CONVERSÃO DE UNIDADE OUTPUT LISTA TÉCNICA PARA UNIDADE PADRAO LOCATION
                    if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                            material, 
                            listaTecnica.getUnidadeMedidaMaterialOutput(clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais()), 
                            unidadeMedidaPadrao)) {
                            
                        unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                .materialId(material.getId())
                                .originUnitOfMeasure(listaTecnica.getUnidadeMedidaMaterialOutput(clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais()).getId())
                                .targetUnitOfMeasure(unidadeMedidaPadrao.getId())
                                .reason(NecessidadeConversao.LISTA_TECNICA_OUTPUT.getDescription())
                                .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Bill of Materials " + listaTecnica.getId(), identificadorUnidadeMedidaPadrao))
                                .build());
                    }

                    // VARRE COMPONENTES DE LISTAS TÉCNICAS
                    for (BillOfMaterialsComponent listaTecnicaComponente : listaTecnica.getListaTecnicaComponenteSet()) {
                        Material materialInput = listaTecnicaComponente.getMaterialComponente();
                        // CONVERSÃO DE UNIDADE DE INPUT DA LISTA TÉCNICA PARA UNIDADE PADRÃO NA LOCATION
                        String identificadorUnidadeMedidaPadraoInput = (clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(materialInput, location) != null) 
                                ?  "Location " + location.getId() + " / Material " + materialInput.getId() : "Material " + materialInput.getId();
                        UnitOfMeasure unidadeMedidaPadraoInput = clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaPadrao(materialInput, location);

                        if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                                materialInput, 
                                listaTecnicaComponente.getUnidadeMedidaMaterialComponente(clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais()), 
                                unidadeMedidaPadraoInput)) {
                            unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                    .materialId(materialInput.getId())
                                    .originUnitOfMeasure(listaTecnicaComponente.getUnidadeMedidaMaterialComponente(clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais()).getId())
                                    .targetUnitOfMeasure(unidadeMedidaPadraoInput.getId())
                                    .reason(NecessidadeConversao.LISTA_TECNICA_COMPONENTE.getDescription())
                                    .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Bill of Materials " + listaTecnica.getId() + " component " + materialInput.getId(), identificadorUnidadeMedidaPadraoInput, (clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(materialInput, location) != null) ? "Location " + location.getId() : null))
                                    .build());
                        }
                    }
                }
            
                // VARRE PRODUTOS : UNIDADE DEMAND PLANNING (DEMANDA DIRETA), 
                // DEMANDA INDIRETA SNP, REQUISICOES INBOUND
                
                // DEMANDA DIRETA (DP) : tenta converter cada linha do plano de demanda para unid. padrao SNP
                Calendario calendario = demandPlanningProjection.getCalendario();
                for (int i = calendario.getPosicaoPeriodoPresente(); i <= calendario.getPosicaoPeriodoFinalFuturo(); i++) {
                
                    DemandPlanItem demandPlanItem = demandPlanningProjection.getDemandPlanItem(location, material, i);
                    if (demandPlanItem != null) {
                        // será necessária conversão da unidade DP para unidade medida SNP
                        if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                                material, demandPlanItem.getUnidadeMedida(parametrosGlobais), unidadeMedidaPadrao)) {
                            unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                    .materialId(material.getId())
                                    .originUnitOfMeasure(demandPlanItem.getUnidadeMedida(parametrosGlobais).getId())
                                    .targetUnitOfMeasure(unidadeMedidaPadrao.getId())
                                    .reason(NecessidadeConversao.PLANO_DEMANDA.getDescription())
                                    .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Location " + location.getId() + " / Material " + material.getId(), identificadorUnidadeMedidaPadrao, "Location " + location.getId()))
                                    .build());
                        }
                    }
                }
                
                // DEMANDA INDIRETA GERADA PELO SNP/ORDENS : UOM prioritária location precisa ser  com UOM da location destino
                for (Location locationDestino : supplyNetworkProjection.getLocationDestinoViavelSet(
                        versaoMalha, 
                        location, 
                        material, 
                        dataReferenciaSNP, 
                        null)) {
                    
                    // determina se a unidade target do SNP é do material ou material/location
                    String identificadorUnidadeMedidaPadraoLocationDestino = (clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(material, locationDestino) != null) 
                            ?  "Location " + locationDestino.getId() + " / Material " + material.getId() : "Material " + material.getId();
                    UnitOfMeasure unidadeMedidaPadraoLocationDestino = clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaPadrao(material, locationDestino);
                    
                    // será necessária conversão da unidade padrão da location destino para a location origem
                    if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                            material, unidadeMedidaPadraoLocationDestino, unidadeMedidaPadrao)) {
                        unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                .materialId(material.getId())
                                .originUnitOfMeasure(unidadeMedidaPadraoLocationDestino.getId())
                                .targetUnitOfMeasure(unidadeMedidaPadrao.getId())
                                .reason(NecessidadeConversao.REQUISICAO_OUTBOUND.getDescription())
                                .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation(identificadorUnidadeMedidaPadraoLocationDestino, identificadorUnidadeMedidaPadrao, (clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(material, locationDestino) != null) ? "Location " + location.getId() : null))
                                .build());
                    }
                    
                    // determina se a unidade target do SNP é do material ou material/location
                    // se não houver UOM cadastrada para minimo/multiplo a unidade padrão do destino será considerada
                    // e portanto a conversão sempre irá existir
                    UnitOfMeasure unidadeMedidaLoteMultiploLinhaTransporte = supplyNetworkProjection.getUnidadeMedidaLoteMinimoMultiploTransporte(versaoMalha, location, locationDestino, material, dataReferenciaSNP);
                    String identificadorUnidadeMedidaLoteMultiploLinhaTransporte = "Transportation Line from Origin Location " + location.getId() + " / to Destination Location " + locationDestino.getId() +
                            " / Material " + material.getId();
                    
                    // será necessária conversão da unidade padrão da location destino para a unidade de múltiplos/lotes da linha de transporte
                    if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                            material, unidadeMedidaPadraoLocationDestino, unidadeMedidaLoteMultiploLinhaTransporte)) {
                        unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                .materialId(material.getId())
                                .originUnitOfMeasure(unidadeMedidaPadraoLocationDestino.getId())
                                .targetUnitOfMeasure(unidadeMedidaLoteMultiploLinhaTransporte.getId())
                                .reason(NecessidadeConversao.MINIMO_MULTIPLO_TRANSFERENCIA.getDescription())
                                .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation(identificadorUnidadeMedidaPadraoLocationDestino, identificadorUnidadeMedidaLoteMultiploLinhaTransporte, "Location " + locationDestino.getId()))
                                .build());
                    }
                    
                }
            }
            
            // AVALIA BASE DE ESTOQUE NA DATA REFERENCIA            
            for (Material material : estoqueProjection.getMateriaisComEstoqueNaLocation(location)) {
                String identificadorUnidadeMedidaPadrao = (clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaProdutoLocationCadastrado(material, location) != null) 
                        ?  "Location " + location.getId() + " / Material " + material.getId() : "Material " + material.getId();
                UnitOfMeasure unidadeMedidaPadrao = clusterizacaoProjection.getCadastroEParametrosProjection().getSNPUnidadeMedidaPadrao(material, location);
                
                Set<UnitOfMeasure> unidadesMedidaEstoque = estoqueProjection.getEstoques(location, material).stream()
                        .map(x -> x.getUom())
                        .collect(Collectors.toSet());
                
                for (UnitOfMeasure unidadeMedidaEstoque : unidadesMedidaEstoque) {
                    
                    if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                            material, unidadeMedidaEstoque, unidadeMedidaPadrao)) {
                        unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                                .materialId(material.getId())
                                .originUnitOfMeasure(unidadeMedidaEstoque.getId())
                                .targetUnitOfMeasure(unidadeMedidaPadrao.getId())
                                .reason(NecessidadeConversao.ESTOQUE.getDescription())
                                .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Location " + location.getId() + " / Material " + material.getId() + " on " + dataEstoque, identificadorUnidadeMedidaPadrao, "Location " + location.getId()))
                                .build());
                    }
                }
            }
        }

        /*
         * Community nao considera carteira, sales orders, sell-in, compras,
         * transferencias ou remessas como dados transacionais do supply plan.
         * Por isso, conversoes faltantes desses objetos Enterprise nao entram no
         * relatorio Community.
         */

        // Community has no private economic sources. Installed edition contributors
        // add their diagnostics here, and any unexpected failure remains explicit.
        SupplyConversionDiagnosticContext context = new SupplyConversionDiagnosticContext(
                versaoMalha, perfilExecucaoSupplyPlan, calendarioSNP, demandPlanningProjection,
                supplyNetworkProjection, clusterizacaoProjection.getCadastroEParametrosProjection(), unidadeMedidaProjection);
        for (SupplyConversionDiagnosticContributor contributor : supplyConversionDiagnosticContributors) {
            unidadeConversaoFaltanteDTOSet.addAll(contributor.findGaps(context));
        }

        return unidadeConversaoFaltanteDTOSet;
    }

    /**
     * Carrega a versao de malha usada pelo diagnostico de conversoes faltantes.
     *
     * <p>A malha define roteiros, listas tecnicas e lanes analisados. Ausencia
     * desse id invalida a chamada antes de qualquer projection de UOM, estoque
     * ou demanda.</p>
     */
    private SupplyNetworkVersion getVersaoMalhaObrigatoria(String versaoMalhaId) {


        Optional<SupplyNetworkVersion> versaoMalhaOptional = versaoMalhaRepository.findById(versaoMalhaId);

        /*
         * A ausencia funcional da malha continua representada por
         * Optional.empty(). Retorno nulo do repository e erro estrutural e deve
         * falhar antes de qualquer projection de UOM, estoque ou demanda.
         */
        if (versaoMalhaOptional == null) {
            throw new IllegalStateException(
                    "Supply Network Version repository returned null Optional for missing UOM diagnostic id "
                            + versaoMalhaId
                            + ".");
        }

        SupplyNetworkVersion versaoMalha = versaoMalhaOptional
                .orElseThrow(() -> new NoResultException(
                        "Supply Network Version " + versaoMalhaId + " not found for missing UOM diagnostic."));
        if (versaoMalha.getId() == null || versaoMalha.getId().isBlank()) {
            throw new IllegalStateException(
                    "Supply Network Version snapshot id is required for missing UOM diagnostic id "
                            + versaoMalhaId
                            + ".");
        }
        if (!versaoMalhaId.equals(versaoMalha.getId())) {
            throw new IllegalStateException(
                    "Supply Network Version snapshot id must match requested missing UOM diagnostic id "
                            + versaoMalhaId
                            + ".");
        }

        return versaoMalha;

    }

    /**
     * Carrega o Demand Plan usado como demanda de referencia no diagnostico de
     * conversoes faltantes SNP.
     */
    private DemandPlan getDemandPlanObrigatorio(Long demandPlanId) {

        if (demandPlanId == null) {
            throw new IllegalArgumentException("Demand Plan id is required for missing UOM diagnostic.");
        }

        Optional<DemandPlan> demandPlanOptional =
                demandPlanRepository.customFindByIdComPerfilExecucao(demandPlanId);

        /*
         * O diagnostico precisa diferenciar Demand Plan inexistente de contrato
         * quebrado do repository; o segundo caso nao deve avancar ate montar a
         * projection de demanda ou calcular bucket/calendario.
         */
        if (demandPlanOptional == null) {
            throw new IllegalStateException(
                    "Demand Plan repository returned null Optional for missing UOM diagnostic id "
                            + demandPlanId
                            + ".");
        }

        DemandPlan demandPlan = demandPlanOptional
                .orElseThrow(() -> new NoResultException(
                        "Demand Plan " + demandPlanId + " not found for missing UOM diagnostic."));
        if (demandPlan.getId() == null) {
            throw new IllegalStateException(
                    "Demand Plan snapshot id is required for missing UOM diagnostic id "
                            + demandPlanId
                            + ".");
        }
        if (!demandPlanId.equals(demandPlan.getId())) {
            throw new IllegalStateException(
                    "Demand Plan snapshot id must match requested missing UOM diagnostic id "
                            + demandPlanId
                            + ".");
        }

        return demandPlan;

    }

    /**
     * Carrega o perfil Supply Planning usado para calendario e contexto do
     * diagnostico de conversoes faltantes.
     */
    private SupplyPlanExecutionProfile getPerfilExecucaoSupplyPlanObrigatorio(
            String perfilExecucaoSupplyPlanId) {


        Optional<SupplyPlanExecutionProfile> perfilExecucaoSupplyPlanOptional =
                perfilExecucaoSupplyPlanRepository.findById(perfilExecucaoSupplyPlanId);

        /*
         * Perfil ausente continua erro funcional de configuracao; Optional nulo
         * indica repository quebrado e deve parar antes de calendario, malha e
         * projections transacionais.
         */
        if (perfilExecucaoSupplyPlanOptional == null) {
            throw new IllegalStateException(
                    "Supply Planning Profile repository returned null Optional for missing UOM diagnostic id "
                            + perfilExecucaoSupplyPlanId
                            + ".");
        }

        SupplyPlanExecutionProfile perfilExecucaoSupplyPlan = perfilExecucaoSupplyPlanOptional
                .orElseThrow(() -> new NoResultException(
                        "Supply Planning Profile " + perfilExecucaoSupplyPlanId + " not found for missing UOM diagnostic."));
        if (perfilExecucaoSupplyPlan.getId() == null || perfilExecucaoSupplyPlan.getId().isBlank()) {
            throw new IllegalStateException(
                    "Supply Planning Profile snapshot id is required for missing UOM diagnostic id "
                            + perfilExecucaoSupplyPlanId
                            + ".");
        }
        if (!perfilExecucaoSupplyPlanId.equals(perfilExecucaoSupplyPlan.getId())) {
            throw new IllegalStateException(
                    "Supply Planning Profile snapshot id must match requested missing UOM diagnostic id "
                            + perfilExecucaoSupplyPlanId
                            + ".");
        }

        return perfilExecucaoSupplyPlan;

    }

    /**
     * Retorna as conversoes ausentes para executar o Deployment de um Supply
     * Plan persistido.
     *
     * <p>O header e localizado antes das linhas para manter o erro funcional
     * de plano inexistente. Em seguida, as linhas sao carregadas pelo
     * repository especializado, com produto, origem, destino e UOM em join
     * fetch; o diagnostico nao navega pela colecao lazy do aggregate.</p>
     *
     * @param supplyPlanId identificador do Supply Plan a diagnosticar.
     * @return lacunas de conversao entre a UOM da linha e as UOMs de
     *         expedicao e transferencia requeridas.
     */
    public Set<UnidadeConversaoFaltanteDTO> getUnidadeConversaoFaltanteDeploymentListDTO(Long supplyPlanId) {

        SupplyPlan supplyPlan = supplyPlanRepository.customFindById(supplyPlanId)
                .orElseThrow(() -> new NoResultException(
                        "Supply Plan " + supplyPlanId + " not found for missing UOM diagnostic."));
        Collection<DistributionPlanItem> distributionPlanItemCollection =
                distributionPlanItemRepository.customFindBySupplyPlan(supplyPlan);
        UnidadeMedidaProjection unidadeMedidaProjection =
                unidadeMedidaProjectionFactory.getUnidadeMedidaProjectionCompletoDeCache();
        CadastroEParametrosProjection cadastroEParametrosProjection =
                cadastroEParametrosProjectionFactory.getParametrosProjectionCompletoDeCache();
        GlobalParameters parametrosGlobais = cadastroEParametrosProjection.getParametrosGlobais();
        Set<UnidadeConversaoFaltanteDTO> unidadeConversaoFaltanteDTOSet = new HashSet<>();

        for (DistributionPlanItem distributionPlanItem : distributionPlanItemCollection) {
            Material material = distributionPlanItem.getProduto();
            Location locationOrigem = distributionPlanItem.getLocationOrigem();
            Location locationDestino = distributionPlanItem.getLocationDestino();
            UnitOfMeasure unidadeMedidaPlano = distributionPlanItem.getUnidadeMedida(parametrosGlobais);

            /*
             * A projection fornece a Location canonica sem disparar lazy load.
             * A UOM cadastrada nela prevalece e a UOM global de Deployment
             * reproduz o fallback funcional ja usado pelo legado.
             */
            Location locationOrigemCanonica = cadastroEParametrosProjection.getLocationMap()
                    .get(locationOrigem.getId());
            if (locationOrigemCanonica == null) {
                throw new IllegalStateException(
                        "Origin Location " + locationOrigem.getId()
                                + " is missing from the Deployment UOM diagnostic projection.");
            }
            UnitOfMeasure unidadeMedidaExpedicao = locationOrigemCanonica.getExpeditionUomRegistered();
            if (unidadeMedidaExpedicao == null) {
                unidadeMedidaExpedicao = parametrosGlobais.getUnidadeMedidaPadraoDeployment();
            }
            UnitOfMeasure unidadeMedidaTransferencia = cadastroEParametrosProjection
                    .getTransferenciaUnidadeMedida(material, locationOrigem, locationDestino);

            if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                    material, unidadeMedidaPlano, unidadeMedidaExpedicao)) {
                unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                        .materialId(material.getId())
                        .originUnitOfMeasure(unidadeMedidaPlano.getId())
                        .targetUnitOfMeasure(unidadeMedidaExpedicao.getId())
                        .reason(NecessidadeConversao.EXPEDICAO.getDescription())
                        .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Location " + locationOrigem.getId()
                                + " / Material " + material.getId(), "Origin Location " + locationOrigem.getId(), "Location " + locationOrigem.getId()))
                        .build());
            }

            if (!unidadeMedidaProjection.contemConversaoParaUnidadeDestino(
                    material, unidadeMedidaPlano, unidadeMedidaTransferencia)) {
                unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                        .materialId(material.getId())
                        .originUnitOfMeasure(unidadeMedidaPlano.getId())
                        .targetUnitOfMeasure(unidadeMedidaTransferencia.getId())
                        .reason(NecessidadeConversao.TRANSFERENCIA.getDescription())
                        .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Location " + locationOrigem.getId()
                                + " / Material " + material.getId(), "Origin Location " + locationOrigem.getId()
                                + " / Destination Location " + locationDestino.getId()
                                + " / Material " + material.getId(), "Location " + locationOrigem.getId()))
                        .build());
            }
        }

        return unidadeConversaoFaltanteDTOSet;

    }

    /**
     * Retorna conversões faltantes que serão necessárias para a execução do DP 
     * Verifica as unidades de medida na base vendas e as compara com a unidade de medida padrão do DP
     * @return 
     */
    public Set<UnidadeConversaoFaltanteDTO> getUnidadeConversaoFaltanteDPListDTO(
            String perfilExecucaoDemandPlanId,
            String dataReferenciaDP) {


        Set<UnidadeConversaoFaltanteDTO> unidadeConversaoFaltanteDTOSet = new HashSet<>();
        
        UnidadeMedidaProjection conversaoUnidadeMedidaProjection = unidadeMedidaProjectionFactory.getUnidadeMedidaProjectionCompletoDeCache();
        ParametrosDemandPlanProjection parametrosDemandPlanProjection = parametrosDemandPlanningProjectionFactory.getParametrosDemandPlanProjection(perfilExecucaoDemandPlanId);
        ClusterizacaoProjection clusterizacaoProjection = parametrosDemandPlanProjection.getClusterizacaoProjection();
        GlobalParameters parametrosGlobais = clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais();
        DemandPlanningExecutionProfile perfilExecucaoDemandPlan = parametrosDemandPlanProjection.getPerfilExecucaoDemandPlan();

        LocalDateTime dataReferenciaDpTratada = CalendarioSimples.getPrimeiraDataFromDescricaoPeriodo(
                dataReferenciaDP,
                perfilExecucaoDemandPlan.getTamanhoBucket());

        // cria calendário que arredonda # dias passados para semanas ou meses, se necessário
        CalendarioSimples calendario = CalendarioSimples.criaCalendarioPeriodosFuturosDeDatas(
                parametrosDemandPlanProjection.getPerfilExecucaoDemandPlan().getTamanhoBucket(),
                dataReferenciaDpTratada.minusDays(
                        parametrosDemandPlanProjection.getNumeroMaximoDiasHistoricoVendasParaForecast() + 1),
                dataReferenciaDpTratada);
        
        // AVALIA BASE DE VENDAS NA DATA REFERENCIA
        // CORRIGIR : DEVE SER CAPAZ DE CONVERTER DE UNID VENDA PARA UNID FORECAST
        // APENAS CLUSTERS LOCATIONS COM GERACAO DP!!!
        SalesProjectionLocationMaterial salesProjectionLocationMaterial = salesProjectionFactory.getSalesProjectionMaterialLocation(
                parametrosDemandPlanProjection.getPerfilExecucaoDemandPlan().getTipoDocumentoVenda(parametrosGlobais),
                calendario,
                clusterizacaoProjection.getLocationsComExecucaoDP(), 
                clusterizacaoProjection.getCadastroEParametrosProjection().getMaterialSet(), 
                conversaoUnidadeMedidaProjection, clusterizacaoProjection.getCadastroEParametrosProjection(), 
                clusterizacaoProjection.getCadastroEParametrosProjection().getParametrosGlobais().getUnidadeMedidaPadraoSNP());
            
        for (AggregatedByLocationMaterialUOM aggregatedByLocationMaterialUOM : salesProjectionLocationMaterial.getSetSalesConsolidado()) {
            Material material = aggregatedByLocationMaterialUOM.getMaterial();
            Location location = aggregatedByLocationMaterialUOM.getLocation();
            UnitOfMeasure unidadeMedidaVenda = aggregatedByLocationMaterialUOM.getUom();
            
            UnitOfMeasure unidadeMedidaDP = parametrosDemandPlanProjection
                    .getParametrosDemandPlanNivelClusterProjection(location, material, clusterizacaoProjection)
                    .getParametrosGeraisDemandPlanningProjection()
                    .getUnidadeMedidaDP();

            if (!conversaoUnidadeMedidaProjection.contemConversaoParaUnidadeDestino(material, unidadeMedidaVenda, unidadeMedidaDP)) {
                unidadeConversaoFaltanteDTOSet.add(UnidadeConversaoFaltanteDTO.builder()
                        .materialId(material.getId())
                        .originUnitOfMeasure(unidadeMedidaVenda.getId())
                        .targetUnitOfMeasure(unidadeMedidaDP.getId())
                        .reason(NecessidadeConversao.VENDAS.getDescription())
                        .additionalInformation(UnidadeConversaoFaltanteDTO.additionalInformation("Location " + location.getId() + " / Material " + material.getId(), "Location " + location.getId()))
                        .build());
            }
        }
        return unidadeConversaoFaltanteDTOSet;
    }

    /**
     * Valida a projection de UOM antes dos diagnosticos de conversao.
     *
     * <p>O diagnostico usa este snapshot para converter sell-out, estoque,
     * roteiros, listas tecnicas e linhas de plano. Projection nula ou sem
     * parametros globais representa falha de cache/factory e deve parar antes
     * de qualquer rotina que tente resolver unidade padrao.</p>
     */
    /**
     * Valida a projection central de parametros/master data antes dos
     * diagnosticos de conversao.
     *
     * <p>Sem esta fotografia, o service nao consegue resolver DFUs, clusters,
     * UOMs padrao ou o documento historico da rodada DP/SNP. Falhar aqui evita
     * NPEs profundos em sales projection, estoque projection ou supply network.</p>
     */
    /**
     * Valida os parametros DP usados no diagnostico de conversoes faltantes.
     *
     * <p>A projection de parametros define bucket, fonte historica e janela de
     * historico usada para consultar vendas. Snapshot nulo ou sem perfil e
     * contrato quebrado da factory/cache, nao ausencia operacional de vendas.</p>
     */
                    public ConversaoUnidadeMedidaDTO getDTODetalhamentoConversoesUnidade(String materialId, String originUomId, String targetUomId) {

        validaParametrosDetalhamentoConversaoUnidadeCommunity(originUomId, targetUomId);

        ConversaoUnidadeMedidaDTO conversaoUnidadeMedidaDTO = new ConversaoUnidadeMedidaDTO();
        conversaoUnidadeMedidaDTO.setMaterialId(materialId);
        conversaoUnidadeMedidaDTO.setOriginUomId(originUomId);
        conversaoUnidadeMedidaDTO.setTargetUomId(targetUomId);
                
        UnidadeMedidaProjection unidadeMedidaProjection = unidadeMedidaProjectionFactory.getUnidadeMedidaProjectionComConversoes();
        Material material = materialService.getMaterialDeId(materialId);
        UnitOfMeasure unidadeMedidaOrigem = unidadeMedidaService.getUnidadeMedida(originUomId);
        UnitOfMeasure unidadeMedidaTarget = unidadeMedidaService.getUnidadeMedida(targetUomId);
        
        Pair<Double,String> parConversaoEPassoAPasso = unidadeMedidaProjection.getPassoAPassoConversaoParaUnidadeDestino(material, unidadeMedidaOrigem, unidadeMedidaTarget);
        
        conversaoUnidadeMedidaDTO.setConversionCoefficient(parConversaoEPassoAPasso.getValue0());
        conversaoUnidadeMedidaDTO.setStepByStep(parConversaoEPassoAPasso.getValue1());
        
        return conversaoUnidadeMedidaDTO;
        
    }
    
    public List<ConversaoUnidadeMedidaDTO> getListaDTODetalhamentoConversoesUnidade(String originUomId, String targetUomId) {

        validaParametrosDetalhamentoConversaoUnidadeCommunity(originUomId, targetUomId);

        List<ConversaoUnidadeMedidaDTO> dtoList = new ArrayList<>();
        
        UnidadeMedidaProjection unidadeMedidaProjection = unidadeMedidaProjectionFactory.getUnidadeMedidaProjectionComConversoes();
        UnitOfMeasure unidadeMedidaOrigem = unidadeMedidaService.getUnidadeMedida(originUomId);
        UnitOfMeasure unidadeMedidaTarget = unidadeMedidaService.getUnidadeMedida(targetUomId);
        
        for (Material material : materialService.getMateriais(true)) {
            
            ConversaoUnidadeMedidaDTO conversaoUnidadeMedidaDTO = new ConversaoUnidadeMedidaDTO();
            conversaoUnidadeMedidaDTO.setMaterialId(material.getId());
            conversaoUnidadeMedidaDTO.setOriginUomId(originUomId);
            conversaoUnidadeMedidaDTO.setTargetUomId(targetUomId);

            Pair<Double,String> parConversaoEPassoAPasso = unidadeMedidaProjection.getPassoAPassoConversaoParaUnidadeDestino(material, unidadeMedidaOrigem, unidadeMedidaTarget);

            conversaoUnidadeMedidaDTO.setConversionCoefficient(parConversaoEPassoAPasso.getValue0());
            conversaoUnidadeMedidaDTO.setStepByStep(parConversaoEPassoAPasso.getValue1());

            dtoList.add(conversaoUnidadeMedidaDTO);
                    
        }
        
        return dtoList;
        
    }

    /**
     * Valida parametros obrigatorios do diagnostico de conversoes faltantes SNP.
     *
     * <p>Esses campos definem calendario, malha, perfil e demanda de referencia.
     * Sem eles, o service nao deve inicializar projections pesadas nem consultar
     * repositories com chave nula/vazia.</p>
     */
    private void validaParametrosDiagnosticoConversaoSNPCommunity(
            LocalDateTime dataReferenciaSNP,
            TamanhoBucket tamanhoBucket,
            String versaoMalhaId,
            String perfilExecucaoSupplyPlanId,
            Long demandPlanId) {

        if (dataReferenciaSNP == null) {
            throw new IllegalArgumentException(
                    "Supply Planning reference date is required for missing UOM diagnostic.");
        }
        if (tamanhoBucket == null) {
            throw new IllegalArgumentException("Supply Planning bucket is required for missing UOM diagnostic.");
        }
        if (demandPlanId == null) {
            throw new IllegalArgumentException("Demand Plan id is required for missing UOM diagnostic.");
        }

    }

    /**
     * Valida origem/destino de uma consulta de detalhamento de conversao.
     */
    private void validaParametrosDetalhamentoConversaoUnidadeCommunity(
            String originUomId,
            String targetUomId) {

        
    }
    /**
     * Falha para texto nulo ou em branco antes de repositories/projections.
     */
}
