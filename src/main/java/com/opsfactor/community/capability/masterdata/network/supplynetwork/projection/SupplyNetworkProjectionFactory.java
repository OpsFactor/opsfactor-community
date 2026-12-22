package com.opsfactor.community.capability.masterdata.network.supplynetwork.projection;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.location.domain.LocationAbstract;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.MultiOutputBillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.repository.ListaTecnicaMultiploRepository;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.repository.ListaTecnicaRepository;
import com.opsfactor.community.capability.masterdata.production.operation.domain.RoutingOperation;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.productionresource.repository.RecursoProdutivoRepository;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.production.productionversion.repository.VersaoProducaoRepository;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.masterdata.production.routing.domain.MultiMaterialRouting;
import com.opsfactor.community.capability.masterdata.production.routing.repository.RoteiroMultiploRepository;
import com.opsfactor.community.capability.masterdata.production.routing.repository.RoteiroRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLane;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLaneMaterial;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjectionFactory;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjectionFactory;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.LinhaTransporteProdutoRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.LinhaTransporteRepository;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.repository.VersaoMalhaRepository;
import com.opsfactor.community.capability.masterdata.production.productionversion.service.VersaoProducaoService;
import com.opsfactor.community.platform.utility.FuncoesMap;
import jakarta.annotation.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Factory da projection de malha e dados produtivos do Supply Planning.
 *
 * <p>O Community materializa somente a malha operacional necessaria ao
 * heuristico: transporte, BOM, roteiro, recursos produtivos e versoes simples
 * de producao. Recursos privados como frotas, line scheduling, paralelismo de
 * producao e custos ficam fora desta factory.</p>
 */
@Component
public class SupplyNetworkProjectionFactory {

    /**
     * Factory da projection central de parametros e master data basico.
     */
    @Autowired
    private CadastroEParametrosProjectionFactory cadastroEParametrosProjectionFactory;

    /**
     * Factory de conversoes de unidade.
     */
    @Autowired
    private UnidadeMedidaProjectionFactory unidadeMedidaProjectionFactory;

    /**
     * Repository de linhas de transporte.
     */
    @Autowired
    private LinhaTransporteRepository linhaTransporteRepository;

    /**
     * Repository de parametros material/linha de transporte.
     */
    @Autowired
    private LinhaTransporteProdutoRepository linhaTransporteProdutoRepository;

    /**
     * Repository de roteiros com operacoes.
     */
    @Autowired
    private RoteiroRepository roteiroRepository;

    /** Repository de roteiros com multiplos materiais de entrada. */
    @Autowired
    private RoteiroMultiploRepository roteiroMultiploRepository;

    /**
     * Repository de listas tecnicas com componentes.
     */
    @Autowired
    private ListaTecnicaRepository listaTecnicaRepository;

    /** Repository de listas tecnicas com multiplos materiais de saida. */
    @Autowired
    private ListaTecnicaMultiploRepository listaTecnicaMultiploRepository;

    /**
     * Service que fornece a versao de producao inexistente usada como sentinel.
     */
    @Autowired
    private VersaoProducaoService versaoProducaoService;

    /**
     * Repository das versoes simples de producao permitidas no Community.
     */
    @Autowired
    private VersaoProducaoRepository versaoProducaoRepository;

    /**
     * Repository de recursos produtivos.
     */
    @Autowired
    private RecursoProdutivoRepository recursoProdutivoRepository;

    /**
     * Repository das versoes de malha.
     */
    @Autowired
    private VersaoMalhaRepository versaoMalhaRepository;

    public SupplyNetworkProjection getSupplyNetworkProjectionVazio(
            UnidadeMedidaProjection conversaoUnidadeMedidaProjection,
            CadastroEParametrosProjection cadastroEParametrosProjection) {

        SupplyNetworkProjection supplyNetworkProjection = new SupplyNetworkProjection();
        supplyNetworkProjection.inicializaProjectionsBase(
                conversaoUnidadeMedidaProjection,
                cadastroEParametrosProjection);

        return supplyNetworkProjection;

    }

    public void populaSupplyNetworkProjectionComLinhasTransporte(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyNetworkVersion versaoMalha) {

        populaSupplyNetworkProjectionComLinhasTransporte(
                supplyNetworkProjection, versaoMalha, null, null);

    }

    /**
     * Popula projection com as linhas de transporte e seus parâmetros : prioridades,
     * lead times, lotes mínimos e múltiplos.
     * São selecionadas todas as LTs onde location origem pertence a locationsOrigemFiltradas
     * OU destino pertence a locationsDestinoFiltradas (desta forma se apenas filtramos uma location origem
     * todas as possibilidades de inbound e outbound ligadas a esta location serão extraídas)
     * @param supplyNetworkProjection
     * @param versaoMalha
     * @param locationsOrigemFiltradas se nulo, não realiza filtro (usa locations de cadastroEParametrosProjection
     * @param locationsDestinoFiltradas se nulo, não realiza filtro (usa locations de cadastroEParametrosProjection
     */
    public void populaSupplyNetworkProjectionComLinhasTransporte(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyNetworkVersion versaoMalha,
            Set<Location> locationsOrigemFiltradas,
            Set<Location> locationsDestinoFiltradas) {

        populaSupplyNetworkProjectionComLinhasTransporte(
                supplyNetworkProjection, versaoMalha, locationsOrigemFiltradas, locationsDestinoFiltradas, null);

    }

    /**
     * Monta a malha de transporte para um subconjunto de materiais, incluindo
     * os bloqueios explícitos e as origens padrão de clientes.
     */
    public void populaSupplyNetworkProjectionComLinhasTransporte(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyNetworkVersion versaoMalha,
            Set<Location> locationsOrigemFiltradas,
            Set<Location> locationsDestinoFiltradas,
            @Nullable Set<Material> materiaisFiltrados) {

        if (supplyNetworkProjection.mapaVersaoMalhaPorId == null) {
            supplyNetworkProjection.mapaVersaoMalhaPorId = new HashMap<>();
        }
        supplyNetworkProjection.mapaVersaoMalhaPorId.putIfAbsent(versaoMalha.getId(), versaoMalha);
        if (supplyNetworkProjection.mapaLinhaTransporteSetPorVersaoMalha == null) supplyNetworkProjection.mapaLinhaTransporteSetPorVersaoMalha = new HashMap<>();
        if (supplyNetworkProjection.mapaLinhaTransporteInboundAtivaSetPorLocation == null) supplyNetworkProjection.mapaLinhaTransporteInboundAtivaSetPorLocation = new HashMap<>();
        if (supplyNetworkProjection.mapaLinhaTransporteOutboundAtivaSetPorLocation == null) supplyNetworkProjection.mapaLinhaTransporteOutboundAtivaSetPorLocation = new HashMap<>();
        if (supplyNetworkProjection.mapaLinhaTransporteProdutoPorLinhaTransporteEProduto == null) supplyNetworkProjection.mapaLinhaTransporteProdutoPorLinhaTransporteEProduto = new HashMap<>();

        Set<Location> locationsAtivasSet = supplyNetworkProjection.cadastroEParametrosProjection.getLocationsAtivas();
        Set<Material> materiaisAtivosSet = supplyNetworkProjection.cadastroEParametrosProjection.getMateriaisAtivos();

        Set<Location> locationsOrigemFiltradasCopia = new HashSet(locationsAtivasSet);
        if ((locationsOrigemFiltradas != null && !locationsOrigemFiltradas.isEmpty())) {
            locationsOrigemFiltradasCopia.retainAll(locationsOrigemFiltradas);
        }
        Set<Location> locationsDestinoFiltradasCopia = new HashSet(locationsAtivasSet);
        if ((locationsDestinoFiltradas != null && !locationsDestinoFiltradas.isEmpty())) {
            locationsDestinoFiltradasCopia.retainAll(locationsDestinoFiltradas);
        }

        List<TransportationLane> linhaTransporteList =
                linhaTransporteRepository.findByLinhaTransporteCompositeKeyVersaoAndLinhaTransporteCompositeKeyLocationOrigemInAndLinhaTransporteCompositeKeyLocationDestinoIn(
                                versaoMalha,
                                locationsOrigemFiltradasCopia,
                                locationsDestinoFiltradasCopia);
        validaLinhasTransporte(linhaTransporteList);

        List<TransportationLaneMaterial> linhaTransporteProdutoSet =
                materiaisFiltrados == null
                        ? linhaTransporteProdutoRepository.customFindAll()
                        : linhaTransporteProdutoRepository
                                .findByLinhaTransporteProdutoCompositeKeyVersaoIdInAndLinhaTransporteProdutoCompositeKeyProdutoIdInAndLinhaTransporteProdutoCompositeKeyLocationOrigemIdInAndLinhaTransporteProdutoCompositeKeyLocationDestinoIdIn(
                                        List.of(versaoMalha.getId()),
                                        materiaisFiltrados.stream().map(Material::getId).toList(),
                                        locationsOrigemFiltradasCopia.stream().map(Location::getId).toList(),
                                        locationsDestinoFiltradasCopia.stream().map(Location::getId).toList());
        adicionaLinhasTransporteAosMapas(
                supplyNetworkProjection,
                versaoMalha,
                linhaTransporteList,
                linhaTransporteProdutoSet);
        // verifica se há origem padrão para clientes e preenche com linhas de transporte temporárias onde não há
        // rota para abastecimento
        populaSupplyNetworkProjectionComLocationOrigemPadraoClientes(supplyNetworkProjection);

    }

    private void adicionaLinhasTransporteAosMapas(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyNetworkVersion versaoMalha,
            Collection<TransportationLane> linhaTransporteSetAAdicionar,
            Collection<TransportationLaneMaterial> linhaTransporteProdutoSetAAdicionar) {

        // adiciona linhas transporte ativas ou não
        supplyNetworkProjection.mapaLinhaTransporteSetPorVersaoMalha
                .computeIfAbsent(versaoMalha, vm -> new HashSet<>())
                .addAll(linhaTransporteSetAAdicionar);

        Set<TransportationLane> linhaTransporteAtivaSetAAdicionar = linhaTransporteSetAAdicionar
                .stream()
                .filter(linhaTransporte -> linhaTransporte.getAtivo())
                .collect(Collectors.toSet());

        for (TransportationLane linhaTransporte : linhaTransporteAtivaSetAAdicionar) {
            supplyNetworkProjection.mapaLinhaTransporteInboundAtivaSetPorLocation
                    .computeIfAbsent(versaoMalha, vm -> new HashMap<>())
                    .computeIfAbsent(linhaTransporte.getLocationDestino(), loc -> new HashSet<>())
                    .add(linhaTransporte);
        }

        for (TransportationLane linhaTransporte : linhaTransporteAtivaSetAAdicionar) {
            supplyNetworkProjection.mapaLinhaTransporteOutboundAtivaSetPorLocation
                    .computeIfAbsent(versaoMalha, vm -> new HashMap<>())
                    .computeIfAbsent(linhaTransporte.getLocationOrigem(), loc -> new HashSet<>())
                    .add(linhaTransporte);
        }

        Set<Material> materiaisAtivosSet = supplyNetworkProjection.cadastroEParametrosProjection.getMateriaisAtivos();
        Set<TransportationLaneMaterial> linhaTransporteProdutoAtivasEmLinhasTransporteAtivasSet = linhaTransporteProdutoSetAAdicionar
                .stream()
                .filter(x -> linhaTransporteAtivaSetAAdicionar == null || linhaTransporteAtivaSetAAdicionar.contains(x.getLinhaTransporte()))
                .filter(x -> materiaisAtivosSet == null || materiaisAtivosSet.contains(x.getProduto()))
                .collect(Collectors.toSet());

        for (TransportationLaneMaterial linhaTransporteProdutoAtiva : linhaTransporteProdutoAtivasEmLinhasTransporteAtivasSet) {
            supplyNetworkProjection.mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                    .computeIfAbsent(versaoMalha, vm -> new HashMap<>())
                    .computeIfAbsent(linhaTransporteProdutoAtiva.getLinhaTransporte(), loc -> new HashMap<>())
                    .put(linhaTransporteProdutoAtiva.getProduto(), linhaTransporteProdutoAtiva); // substitui
        }

    }

        public void populaSupplyNetworkProjectionComDadosMestresProducao(
            SupplyNetworkProjection supplyNetworkProjection) {

        populaSupplyNetworkProjectionComDadosMestresProducao(
                supplyNetworkProjection,
                supplyNetworkProjection.getCadastroEParametrosProjection().getLocationsAtivas());

    }

    public void populaSupplyNetworkProjectionComDadosMestresProducao(
            SupplyNetworkProjection supplyNetworkProjection,
            Set<Location> locationsFiltradas) {

        Set<Location> locationsAtivasSet = supplyNetworkProjection.cadastroEParametrosProjection.getLocationsAtivas();
        Set<Material> materiaisAtivosSet = supplyNetworkProjection.cadastroEParametrosProjection.getMateriaisAtivos();

        Set<Location> locationsFiltradasCopia = new HashSet(locationsAtivasSet);
        if ((locationsFiltradas != null && !locationsFiltradas.isEmpty())) {
            locationsFiltradasCopia.retainAll(locationsFiltradas);
        }

        List<ProductionResource> recursoProdutivoList = recursoProdutivoRepository.customFindByLocationIn(locationsFiltradasCopia);
        validaEntidadesComId(
                recursoProdutivoList,
                ProductionResource::getId,
                "Production resource repository",
                "production resource");

        Set<ProductionResource> recursoProdutivoAtivoSet = recursoProdutivoList
                .stream()
                .filter(x -> x.getAtivo())
                .collect(Collectors.toSet());

        supplyNetworkProjection.mapaRecursosProdutivos = recursoProdutivoAtivoSet.stream()
                .collect(Collectors.toMap(ProductionResource::getId, x -> x));
        supplyNetworkProjection.mapaRecursoProdutivoAtivoSetPorLocation = recursoProdutivoAtivoSet.stream()
                .collect(Collectors.groupingBy(ProductionResource::getLocation, Collectors.toSet()));

        // LISTAS TECNICAS -------------------
        Map<String, MultiOutputBillOfMaterials> listaTecnicaMultiploPorId = listaTecnicaMultiploRepository
                .customFindAllByLocationInFetchOutputs(locationsFiltradasCopia)
                .stream()
                .collect(Collectors.toMap(MultiOutputBillOfMaterials::getId, Function.identity()));
        List<BillOfMaterials> listaTecnicaList = listaTecnicaRepository
                .customFindAllByLocationInFetchListaTecnicaComponente(locationsFiltradasCopia)
                .stream()
                .map(listaTecnica -> {
                    MultiOutputBillOfMaterials listaTecnicaMultiplo = listaTecnicaMultiploPorId.get(listaTecnica.getId());
                    return listaTecnicaMultiplo == null ? listaTecnica : listaTecnicaMultiplo;
                })
                // Preserva co-outputs inativos para diagnóstico; a viabilidade continua exigindo todos ativos.
                .filter(listaTecnica -> listaTecnica.getMateriaisOutput().stream().anyMatch(materiaisAtivosSet::contains))
                .toList();
        validaEntidadesComId(
                listaTecnicaList,
                BillOfMaterials::getId,
                "BOM repository",
                "bill of materials");
        supplyNetworkProjection.mapaListasTecnicas = listaTecnicaList.stream()
                .collect(Collectors.toMap(BillOfMaterials::getId, x -> x));
        supplyNetworkProjection.mapaComponentesPorListaTecnicaId = listaTecnicaList.stream()
                .collect(Collectors.toMap(
                        BillOfMaterials::getId,
                        listaTecnica -> Set.copyOf(
                                listaTecnica.getListaTecnicaComponenteSet())));
        supplyNetworkProjection.mapaMateriaisInputPorListaTecnicaId = listaTecnicaList.stream()
                .collect(Collectors.toMap(
                        BillOfMaterials::getId,
                        listaTecnica -> listaTecnica.getListaTecnicaComponenteSet().stream()
                                .map(componente -> componente.getMaterialComponente())
                                .collect(Collectors.toUnmodifiableSet())));

        Set<BillOfMaterials> listasTecnicasViaveisSet = listaTecnicaList.stream()
                .filter(x -> x.getAtivo())
                .filter(x -> x.getMateriaisOutput().stream().allMatch(materialOutput ->
                        supplyNetworkProjection.cadastroEParametrosProjection.isDfuAtiva(
                                materialOutput,
                                x.getLocation())))
                // todos os componentes da lista técnica devem ser ativos
                .filter(x -> x.getMateriaisInput().size() ==
                        x.getMateriaisInput().stream().filter(y ->
                                supplyNetworkProjection.cadastroEParametrosProjection.isDfuAtiva(y, x.getLocation())).count())
                .collect(Collectors.toSet());
        // Map<Location,Map<Produto,Set<ListaTecnica>>>
        supplyNetworkProjection.mapaListaTecnicaSetPorLocationMaterial = getListaTecnicaPorLocationEMaterial(
                listaTecnicaList);
        supplyNetworkProjection.mapaListaTecnicaViavelSetPorLocationMaterial = getListaTecnicaPorLocationEMaterial(
                listasTecnicasViaveisSet);

        // ROTEIROS ------------------------------
        Map<String, MultiMaterialRouting> roteiroMultiploPorId = roteiroMultiploRepository
                .customFindAllByLocationInFetchMateriaisOutput(locationsFiltradasCopia)
                .stream()
                .collect(Collectors.toMap(MultiMaterialRouting::getId, Function.identity()));
        List<Routing> roteiroList = roteiroRepository
                .customFindAllByLocationInFetchOperacaoRoteiroSet(locationsFiltradasCopia)
                .stream()
                .map(roteiro -> {
                    MultiMaterialRouting roteiroMultiplo = roteiroMultiploPorId.get(roteiro.getId());
                    return roteiroMultiplo == null ? roteiro : roteiroMultiplo;
                })
                // Um output ativo mantém o mestre completo no snapshot, inclusive seus bloqueios.
                .filter(roteiro -> roteiro.getMateriaisOutput().stream().anyMatch(materiaisAtivosSet::contains))
                .toList();
        validaEntidadesComId(
                roteiroList,
                Routing::getId,
                "Routing repository",
                "routing");
        supplyNetworkProjection.mapaRoteiros = roteiroList.stream()
                .collect(Collectors.toMap(Routing::getId, x -> x));
        supplyNetworkProjection.mapaOperacoesPorRoteiroId = roteiroList.stream()
                .collect(Collectors.toMap(
                        Routing::getId,
                        roteiro -> Set.copyOf(roteiro.getOperacaoRoteiroSet())));
        Set<Routing> roteirosViaveisSet = roteiroList.stream()
                .filter(x -> x.getAtivo())
                .filter(x -> x.getMateriaisOutput().stream().allMatch(materialOutput ->
                        !supplyNetworkProjection.getListasTecnicasViaveis(
                                x.getLocation(),
                                materialOutput,
                                null).isEmpty()))
                .filter(x -> !x.getOperacaoRoteiroSet().stream()
                        .anyMatch(y -> !recursoProdutivoAtivoSet.contains(y.getRecursoProdutivo())))
                .filter(x -> x.getMateriaisOutput().stream().allMatch(materialOutput ->
                        supplyNetworkProjection.cadastroEParametrosProjection.isDfuAtiva(
                                materialOutput,
                                x.getLocation())))
                .collect(Collectors.toSet());
        supplyNetworkProjection.mapaRoteiroSetPorRecursoProdutivoMaterial = getRoteiroPorRecursoEMaterial(
                roteiroList);
        // Map<Location,Map<Produto,Set<Roteiro>>>
        supplyNetworkProjection.mapaRoteiroSetPorLocationMaterial = getRoteiroPorLocationEMaterial(roteiroList);
        supplyNetworkProjection.mapaRoteiroViavelSetPorLocationMaterial = getRoteiroPorLocationEMaterial(
                roteirosViaveisSet);
        // VERSAO PRODUCAO INEXISTENTE
        supplyNetworkProjection.versaoProducaoInexistente = versaoProducaoService.getOuPersisteVersaoProducaoInexistente();

        // VERSOES PRODUCAO ----------------------------------------------------
        Set<ProductionVersion> versaoProducaoAbstractSet = new HashSet<>();

        // VERSOES PRODUCAO PERSISTIDAS ---------------------------------------
        List<ProductionVersion> versaoProducaoList = versaoProducaoRepository
                .customFindAllByLocationIn(locationsFiltradasCopia)
                .stream()
                // Não confundir versão com co-output inativo com ausência de cadastro produtivo.
                .filter(versaoProducao -> versaoProducao.getMateriaisOutput().stream().anyMatch(materiaisAtivosSet::contains))
                .toList();
        validaEntidadesComId(
                versaoProducaoList,
                ProductionVersion::getId,
                "Production version repository",
                "production version");

        /*
         * Roteiros e listas tecnicas foram carregados acima, cada agregado em
         * sua consulta batch com uma unica colecao filha. Reassociamos aqui as
         * referencias canonicas da projection para evitar tanto N+1 quanto o
         * produto cartesiano que surgiria ao buscar operacoes e componentes
         * na mesma consulta da versao.
         */
        for (ProductionVersion versaoProducao : versaoProducaoList) {
            Routing roteiroCanonico = supplyNetworkProjection.mapaRoteiros.get(
                    versaoProducao.getRoteiro().getId());
            if (roteiroCanonico == null) {
                throw new IllegalStateException(
                        "Production version "
                                + versaoProducao.getId()
                                + " references routing outside the production master-data snapshot: "
                                + versaoProducao.getRoteiro().getId());
            }

            BillOfMaterials listaTecnicaCanonica = supplyNetworkProjection.mapaListasTecnicas.get(
                    versaoProducao.getListaTecnica().getId());
            if (listaTecnicaCanonica == null) {
                throw new IllegalStateException(
                        "Production version "
                                + versaoProducao.getId()
                                + " references Bill of Materials outside the production master-data snapshot: "
                                + versaoProducao.getListaTecnica().getId());
            }

            versaoProducao.setRoteiro(roteiroCanonico);
            versaoProducao.setListaTecnica(listaTecnicaCanonica);
            versaoProducao.geraErroSeDadosInconsistentes();
        }

        versaoProducaoAbstractSet.addAll(versaoProducaoList);

        // No Community, os mestres referenciados por estas versões são simples.

        /*
         * O índice por id contém todas as versões persistidas do snapshot,
         * inclusive inativas. Relatórios e linhas históricas do plano não
         * podem depender de uma varredura restrita às versões hoje viáveis.
         */
        supplyNetworkProjection.mapaVersaoProducaoPorId = versaoProducaoList.stream()
                .collect(Collectors.toMap(ProductionVersion::getId, versaoProducao -> versaoProducao));
        supplyNetworkProjection.mapaVersaoProducaoPorId.put(
                supplyNetworkProjection.versaoProducaoInexistente.getId(),
                supplyNetworkProjection.versaoProducaoInexistente);

        // INICIALIZA MAPAS DE VERSOES PRODUCAO (VIAVEIS + PRIORITARIAS)
        supplyNetworkProjection.mapaVersaoProducaoViavelSetPorLocationMaterial = new HashMap<>();
        supplyNetworkProjection.mapaVersaoProducaoSetPorLocationMaterial = new HashMap<>();
        supplyNetworkProjection.mapaVersaoProducaoViavelPrioritariaPorLocationProduto = new HashMap<>();
        supplyNetworkProjection.mapaVersaoProducaoViavelSetPorRecursoProdutivo = new HashMap<>();

        // VERSOES PRODUCAO TEMPORARIAS (COMBINACOES ROTEIRO/LT VALIDAS MAS SEM VERSAO DEFINIDA. 1 ROTEIRO + 1 LT) -------------------
        Set<ProductionVersion> versaoProducaoTemporariaSet = new HashSet<>();
        for (Location location : locationsFiltradasCopia) {
            for (Material material : materiaisAtivosSet) {
                List<ProductionVersion> versoesProducao = supplyNetworkProjection.getVersoesProducaoSimplesViaveis(location, material, null);

                // se consideram todos os roteiros/listas técnicas para que também se criem versões de produção inviáveis (usado por relatórios de inspeção de viabilidade de abastecimento)
                Set<Routing> roteiros = FuncoesMap.getElementoDeNestedMap(supplyNetworkProjection.mapaRoteiroSetPorLocationMaterial, Set.class, location, material).orElse(new HashSet<>());
                Set<BillOfMaterials> listasTecnicas = FuncoesMap.getElementoDeNestedMap(supplyNetworkProjection.mapaListaTecnicaSetPorLocationMaterial, Set.class, location, material).orElse(new HashSet<>());

                for (Routing roteiro : roteiros) {
                    if (!roteiro.getHabilitadoParaUsoSemVersaoProducao()) continue;
                    for (BillOfMaterials listaTecnica : listasTecnicas) {
                        if (!listaTecnica.getHabilitadoParaUsoSemVersaoProducao()) continue;
                        // somente se adiciona um roteiro temporário se não houver uma versão de produção com a combinação roteiro / LT
                        if (!versoesProducao.stream().anyMatch(x -> x.getRoteiro().equals(roteiro) && x.getListaTecnica().equals(listaTecnica))) {
                            ProductionVersion versaoProducaoTemporaria = new ProductionVersion(
                                    null, location,
                                    Math.max(roteiro.getPrioridade(), listaTecnica.getPrioridade()), // prioridade
                                    roteiro, listaTecnica);

                            versaoProducaoTemporariaSet.add(versaoProducaoTemporaria);
                        }
                    }
                }
            }
        }
        versaoProducaoAbstractSet.addAll(versaoProducaoTemporariaSet);

        // MAPAS COM VERSOES PRODUCAO PRODUCAO VIAVEIS
        for (ProductionVersion versaoProducaoAbstract : versaoProducaoAbstractSet) {

            Location location = versaoProducaoAbstract.getLocation();

            // sempre adiciona versoes de producao ao mapaVersaoProducaoSetPorLocationMaterial,
            // mesmo que inativas ou inviáveis
            Set<Material> materiaisOutput = supplyNetworkProjection.getMateriaisOutput(versaoProducaoAbstract);
            for (Material materialOutput : materiaisOutput) {
                FuncoesMap.getOrAddElementoDeNestedMap(
                        supplyNetworkProjection.mapaVersaoProducaoSetPorLocationMaterial,
                        Set.class,
                        () -> new HashSet<>(),
                        location, materialOutput)
                        .add(versaoProducaoAbstract);
            }

            // insere as versões de produção viáveis nos respectivos mapas
            if (!versaoProducaoAbstract.getAtivo()) continue;

            /*
             * O Community valida seus mestres simples pelas referências
             * canônicas. Especializações de múltiplos outputs pertencem ao
             * Enterprise e não alteram este contrato base.
             */
            Routing roteiro = supplyNetworkProjection.getRoteiroProjetado(
                    versaoProducaoAbstract);
            BillOfMaterials listaTecnica = supplyNetworkProjection.getListaTecnicaProjetada(
                    versaoProducaoAbstract);
            boolean possuiRoteiroInviavel =
                    !supplyNetworkProjection.verificaSeRoteiroEViavel(roteiro);
            boolean possuiListaTecnicaInviavel =
                    !supplyNetworkProjection.verificaSeListaTecnicaEViavel(listaTecnica);

            if (possuiRoteiroInviavel || possuiListaTecnicaInviavel) continue;

            for (Material materialOutput : materiaisOutput) {
                FuncoesMap.getOrAddElementoDeNestedMap(
                        supplyNetworkProjection.mapaVersaoProducaoViavelSetPorLocationMaterial,
                        Set.class,
                        () -> new HashSet<>(),
                        location, materialOutput)
                        .add(versaoProducaoAbstract);
            }

            for (ProductionResource recursoProdutivo :
                    supplyNetworkProjection.getRecursosProdutivos(roteiro)) {
                supplyNetworkProjection.mapaVersaoProducaoViavelSetPorRecursoProdutivo
                        .computeIfAbsent(recursoProdutivo, x -> new HashSet<>())
                        .add(versaoProducaoAbstract);
            }

        }

        // MAPA COM VERSAO PRODUCAO MAIS PRIORITARIA
        FuncoesMap.flattenMapToKeyListAndValueStream(supplyNetworkProjection.mapaVersaoProducaoViavelSetPorLocationMaterial)
                .forEach(x -> {
                    Location location = (Location) x.getValue0().get(0);
                    Material produto = (Material) x.getValue0().get(1);

                    Set<ProductionVersion> versaoProducaoAbstractSetMaterialLocation = (Set<ProductionVersion>) x.getValue1();

                    ProductionVersion versaoProducaoAbstractPrioritario = versaoProducaoAbstractSetMaterialLocation.stream()
                            .sorted(Comparator.comparing(y -> y.getPrioridade()))
                            .findFirst()
                            .orElseThrow(() -> new IllegalStateException(
                                    "Nenhuma versão de produção viável encontrada para "
                                            + location
                                            + " / "
                                            + produto));

                    FuncoesMap.adicionaElementoAoNestedMap(
                            versaoProducaoAbstractPrioritario,
                            supplyNetworkProjection.mapaVersaoProducaoViavelPrioritariaPorLocationProduto,
                            location, produto);
                });

    }

    /**
     * Retorna o snapshot completo de malha de suprimentos materializado em cache.
     *
     * <p>Essa projection combina unidades de medida, parametros, linhas de
     * transporte, versoes de malha e dados mestres de producao. O cache evita
     * reconstrucoes repetidas do grafo de supply network dentro de calculos que
     * compartilham a mesma base validada.</p>
     */
    @Cacheable(value = "supplyNetworkProjection", sync = true)
    public SupplyNetworkProjection getSupplyNetworkProjectionCompletoDeCache() {

        return getSupplyNetworkProjectionCompletoSemCache();

    }

    /**
     * Monta a fotografia comum sem aplicar cache.
     *
     * <p>Extensões Enterprise reutilizam esta sequência para preservar a
     * mesma malha Community e acrescentar apenas seus índices privados sob
     * um cache separado.</p>
     */
    protected SupplyNetworkProjection getSupplyNetworkProjectionCompletoSemCache() {

        UnidadeMedidaProjection unidadeMedidaProjection = unidadeMedidaProjectionFactory.getUnidadeMedidaProjectionCompletoDeCache();
        CadastroEParametrosProjection cadastroEParametrosProjection = cadastroEParametrosProjectionFactory.getParametrosProjectionCompletoDeCache();

        SupplyNetworkProjection supplyNetworkProjection = getSupplyNetworkProjectionVazio(
                unidadeMedidaProjection,
                cadastroEParametrosProjection);

        // popula linhas de transporte para cada versão malha disponível
        List<SupplyNetworkVersion> versaoMalhaList = versaoMalhaRepository.customFindAll();
        validaVersaoMalhaList(versaoMalhaList);

        supplyNetworkProjection.mapaVersaoMalhaPorId = versaoMalhaList.stream()
                .collect(Collectors.toMap(x -> x.getId(), Function.identity()));

        versaoMalhaList.stream()
                .forEach(versaoMalha -> {
                    populaSupplyNetworkProjectionComLinhasTransporte(supplyNetworkProjection, versaoMalha);
                });

        populaSupplyNetworkProjectionComDadosMestresProducao(supplyNetworkProjection);
        populaSupplyNetworkProjectionComLocationOrigemPadraoMateriasPrimas(supplyNetworkProjection);

        return supplyNetworkProjection;

    }

    /**
     * Valida colecoes retornadas por repositories antes de streams/collectors.
     *
     * <p>A projection de malha e base para heuristico, plano restrito e
     * Planning Book. Um repository/stub que retorna colecao nula ou item nulo
     * deve falhar como contrato de snapshot, em vez de aparecer como NPE
     * tardio no meio da indexacao de malha.</p>
     */
    

    /**
     * Valida a identidade funcional das versoes de malha antes do mapa por id.
     *
     * <p>A lista vazia e uma fotografia operacional valida para tenants sem
     * malha cadastrada. Ja uma versao sem id ou duas instancias para o mesmo id
     * tornam ambigua a selecao de linhas de transporte e precisam falhar antes
     * do `Collectors.toMap(...)` emitir uma mensagem generica.</p>
     */
    private void validaVersaoMalhaList(List<SupplyNetworkVersion> versaoMalhaList) {

        Set<String> versaoMalhaIds = new HashSet<>();
        for (int indice = 0; indice < versaoMalhaList.size(); indice++) {
            SupplyNetworkVersion versaoMalha = versaoMalhaList.get(indice);

            if (versaoMalha.getId() == null || versaoMalha.getId().isBlank()) {
                throw new IllegalStateException(
                        "Network version repository returned network version without id at index "
                                + indice
                                + " for Supply Network Projection.");
            }
            if (!versaoMalhaIds.add(versaoMalha.getId())) {
                throw new IllegalStateException(
                        "Network version repository returned duplicate network version id "
                                + versaoMalha.getId()
                                + " for Supply Network Projection.");
            }
        }

    }

    /**
     * Valida a chave composta das linhas de transporte antes de montar os
     * mapas de inbound, outbound e parametros por material.
     *
     * <p>O repository preserva cardinalidade em `List` para que duas entidades
     * com a mesma versao de malha, origem e destino nao sejam colapsadas por
     * `Set` antes de a factory acusar a fotografia ambigua.</p>
     */
    private void validaLinhasTransporte(Collection<TransportationLane> linhaTransporteCollection) {

        Set<TransportationLane.LinhaTransporteCompositeKey> chavesLinhaTransporte =
                new HashSet<>();
        int indice = 0;
        for (TransportationLane linhaTransporte : linhaTransporteCollection) {
            if (linhaTransporte.getLinhaTransporteCompositeKey() == null
                    || linhaTransporte.getVersaoMalha() == null
                    || linhaTransporte.getLocationOrigem() == null
                    || linhaTransporte.getLocationDestino() == null) {
                throw new IllegalStateException(
                        "Transportation line repository returned transportation line without network version, origin or destination at index "
                                + indice
                                + " for Supply Network Projection.");
            }
            if (linhaTransporte.getVersaoMalha().getId() == null
                    || linhaTransporte.getVersaoMalha().getId().isBlank()
                    || linhaTransporte.getLocationOrigem().getId() == null
                    || linhaTransporte.getLocationOrigem().getId().isBlank()
                    || linhaTransporte.getLocationDestino().getId() == null
                    || linhaTransporte.getLocationDestino().getId().isBlank()) {
                throw new IllegalStateException(
                        "Transportation line repository returned transportation line without network version, origin or destination id at index "
                                + indice
                                + " for Supply Network Projection.");
            }

            TransportationLane.LinhaTransporteCompositeKey chaveLinhaTransporte =
                    linhaTransporte.getLinhaTransporteCompositeKey();
            if (!chavesLinhaTransporte.add(chaveLinhaTransporte)) {
                throw new IllegalStateException(
                        "Transportation line repository returned duplicate transportation line for network version "
                                + linhaTransporte.getVersaoMalha().getId()
                                + ", origin "
                                + linhaTransporte.getLocationOrigem().getId()
                                + " and destination "
                                + linhaTransporte.getLocationDestino().getId()
                                + " for Supply Network Projection.");
            }
            indice++;
        }

    }

    /**
     * Valida ids funcionais antes de montar mapas por id de snapshots JPA.
     *
     * <p>A colecao ja foi validada contra nulo/item nulo por
     * {@link #getRepositoryCollectionObrigatoria(Collection, String)}. Esta
     * segunda camada fecha a chave funcional usada por mapas como
     * `mapaRecursosProdutivos`, evitando que id ausente ou repetido vire
     * resultado dependente de ordem de repository.</p>
     */
    private <T> void validaEntidadesComId(
            Collection<T> entityCollection,
            Function<T, String> idFunction,
            String repositoryDescription,
            String entityDescription) {

        Set<String> entityIds = new HashSet<>();
        int indice = 0;
        for (T entity : entityCollection) {
            String entityId = idFunction.apply(entity);
            if (entityId == null || entityId.isBlank()) {
                throw new IllegalStateException(
                        repositoryDescription
                                + " returned "
                                + entityDescription
                                + " without id at index "
                                + indice
                                + " for Supply Network Projection.");
            }
            if (!entityIds.add(entityId)) {
                throw new IllegalStateException(
                        repositoryDescription
                                + " returned duplicate "
                                + entityDescription
                                + " id "
                                + entityId
                                + " for Supply Network Projection.");
            }
            indice++;
        }

    }

    /**
     * Valida a projection de UOM usada como base da malha cacheada.
     *
     * <p>A Supply Network Projection e consumida por heuristico, Planning Book
     * e plano restrito. Se a factory de UOM retornar snapshot nulo ou sem
     * parametros globais, a falha precisa ocorrer antes de carregar repositories
     * de malha/producao, evitando uma projection parcialmente materializada.</p>
     */
    /**
     * Valida a projection central de parametros/master data usada para indexar
     * locations, materiais e defaults da malha.
     */
    public void populaSupplyNetworkProjectionComLocationOrigemPadraoClientes(
            SupplyNetworkProjection supplyNetworkProjection) {

        CadastroEParametrosProjection cadastroEParametrosProjection = supplyNetworkProjection.getCadastroEParametrosProjection();
        Set<Location> locationsClienteERegiaoComercialAtivas = cadastroEParametrosProjection.getLocationsAtivas()
                .parallelStream()
                .filter(location -> location.getTipoLocation().equals(LocationAbstract.TipoLocation.CLIENTE_FINAL)
                        || location.getTipoLocation().equals(LocationAbstract.TipoLocation.REGIAO_COMERCIAL))
                .collect(Collectors.toSet());

        for (SupplyNetworkVersion versaoMalha : supplyNetworkProjection.getTodasVersoesMalha()) {
            if (versaoMalha.getLocationOrigemPadraoClientes() == null) continue;

            List<TransportationLane> linhasTransporteAAdicionar = new ArrayList<>();
            List<TransportationLaneMaterial> linhasTransporteProdutoAAdicionar = new ArrayList<>();

            Location locationOrigemPadraoClientes = cadastroEParametrosProjection.getLocationPersistida(versaoMalha.getLocationOrigemPadraoClientes().getId());
            boolean locationOrigemPadraoClientesIsInterna = locationOrigemPadraoClientes.getTipoLocation().equals(LocationAbstract.TipoLocation.INTERNA);

            for (Location locationClienteOuRegiaoComercial : locationsClienteERegiaoComercialAtivas) {
                List<TransportationLane> linhasTransporteInbound = supplyNetworkProjection.getLinhasTransporteAtivasInboundOrdenadasPorPrioridade(versaoMalha, locationClienteOuRegiaoComercial, null);
                boolean regiaoComercialSemLinhaInboundInterna = locationClienteOuRegiaoComercial.getTipoLocation().equals(LocationAbstract.TipoLocation.REGIAO_COMERCIAL)
                        && locationOrigemPadraoClientesIsInterna
                        && linhasTransporteInbound.stream().noneMatch(linhaTransporte -> linhaTransporte.getLocationOrigem().getTipoLocation().equals(LocationAbstract.TipoLocation.INTERNA));

                // 1a hipotese : não há nenhuma linha de transporte : criar uma habilitada para todos os materiais
                if (linhasTransporteInbound.isEmpty()) {
                    TransportationLane linhaTransporteTemporaria = new TransportationLane(new TransportationLane.LinhaTransporteCompositeKey(
                            versaoMalha,
                            locationOrigemPadraoClientes,
                            locationClienteOuRegiaoComercial));
                    linhaTransporteTemporaria.setHabilitadoProdutosNaoCadastradosLinhaTransporte(true);
                    linhasTransporteAAdicionar.add(linhaTransporteTemporaria);
                }

                // 2a hipotese : já temos 1 linha de transporte inbound habilitada para todos os SKUs. não temos problema de atendimento no cliente/regiao comercial
                boolean contemAoMenosUmaLinhaInboundHabilitadaTodosMateriais = linhasTransporteInbound
                        .stream()
                        .anyMatch(linhaTransporteInbound -> linhaTransporteInbound.getHabilitadoProdutosNaoCadastradosLinhaTransporte());
                boolean naoHaProdutosDesativadosEmLinhasInbound = supplyNetworkProjection
                        .getLinhasTransporteProdutoAtivasInbound(versaoMalha, locationClienteOuRegiaoComercial, null)
                        .stream()
                        .allMatch(linhaTransporteProduto -> linhaTransporteProduto.getAtivo());
                if (contemAoMenosUmaLinhaInboundHabilitadaTodosMateriais
                        && naoHaProdutosDesativadosEmLinhasInbound
                        && !regiaoComercialSemLinhaInboundInterna) continue;

                // 3a hipotese : temos linhas de transporte ativas para apenas alguns produtos.
                // 1 : criar linha de transporte da origem primaria (se não houver)
                // 2 : habilitar produtos que não estejam mapeados em outras linhas de transporte
                TransportationLane linhaTransporteDeOrigemPadraoClientes = linhasTransporteInbound
                        .stream()
                        .filter(linhaTransporte -> linhaTransporte.getLocationOrigem().equals(locationOrigemPadraoClientes))
                        .findFirst()
                        .orElseGet(() -> {
                            TransportationLane linhaTransporteTemporaria = new TransportationLane(new TransportationLane.LinhaTransporteCompositeKey(
                                    versaoMalha,
                                    locationOrigemPadraoClientes,
                                    locationClienteOuRegiaoComercial));
                            linhaTransporteTemporaria.setHabilitadoProdutosNaoCadastradosLinhaTransporte(false); // só se habilitarão alguns materiais
                            linhaTransporteTemporaria.setAtivo(true);
                            linhasTransporteAAdicionar.add(linhaTransporteTemporaria);
                            return linhaTransporteTemporaria;
                        });

                Map<Material, Boolean> produtoTemAlgumaLinhaTransporteProdutoAtivaInbound =
                        supplyNetworkProjection
                                .getLinhasTransporteProdutoAtivasInbound(versaoMalha, locationClienteOuRegiaoComercial, null)
                                .stream()
                                .filter(TransportationLaneMaterial::getAtivo)
                                .collect(Collectors.toMap(
                                        TransportationLaneMaterial::getProduto,
                                        ltp -> ltp.getAtivo(),
                                        (a, b) -> a || b // merge: se ao menos 1 produto ativo em linha transporte produto, mantém true
                                ));
                /*
                 * A linha padrao para clientes deve cobrir os produtos ainda
                 * sem nenhum inbound ativo, mas representar isso criando um
                 * LinhaTransporteProduto por material/location explode a malha
                 * para dezenas de milhoes de pares em bases grandes.
                 *
                 * Usamos a propria semantica da linha de transporte:
                 * produtos nao cadastrados ficam habilitados na linha padrao,
                 * e produtos que ja possuem outro inbound ativo recebem uma
                 * excecao explicita inativa nessa linha. Assim preservamos a
                 * regra "somente nao mapeados" sem materializar todos os nao
                 * mapeados.
                 */
                linhaTransporteDeOrigemPadraoClientes.setHabilitadoProdutosNaoCadastradosLinhaTransporte(true);

                Map<Material, TransportationLaneMaterial> linhaTransporteProdutoPorProdutoNaOrigemPadrao =
                        supplyNetworkProjection.mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                                .getOrDefault(versaoMalha, new HashMap<>())
                                .getOrDefault(linhaTransporteDeOrigemPadraoClientes, new HashMap<>());

                linhaTransporteProdutoPorProdutoNaOrigemPadrao
                        .values()
                        .stream()
                        .filter(linhaTransporteProduto -> !produtoTemAlgumaLinhaTransporteProdutoAtivaInbound
                                .containsKey(linhaTransporteProduto.getProduto()))
                        .forEach(linhaTransporteProduto -> linhaTransporteProduto.setAtivo(true));

                for (Material produtoJaMapeadoEmAlgumaLinhaInbound : produtoTemAlgumaLinhaTransporteProdutoAtivaInbound.keySet()) {
                    if (linhaTransporteProdutoPorProdutoNaOrigemPadrao.containsKey(produtoJaMapeadoEmAlgumaLinhaInbound)) {
                        continue;
                    }

                    TransportationLaneMaterial linhaTransporteProdutoBloqueioOrigemPadrao = new TransportationLaneMaterial(
                            new TransportationLaneMaterial.LinhaTransporteProdutoCompositeKey(
                                    linhaTransporteDeOrigemPadraoClientes,
                                    produtoJaMapeadoEmAlgumaLinhaInbound));
                    linhaTransporteProdutoBloqueioOrigemPadrao.setAtivo(false);
                    linhasTransporteProdutoAAdicionar.add(linhaTransporteProdutoBloqueioOrigemPadrao);
                }
            }

            // adiciona as linhas transporte temporárias aos mapas do projection
            adicionaLinhasTransporteAosMapas(
                    supplyNetworkProjection,
                    versaoMalha,
                    linhasTransporteAAdicionar,
                    linhasTransporteProdutoAAdicionar);
        }
    }

    public void populaSupplyNetworkProjectionComLocationOrigemPadraoMateriasPrimas(
            SupplyNetworkProjection supplyNetworkProjection) {

        CadastroEParametrosProjection cadastroEParametrosProjection = supplyNetworkProjection.getCadastroEParametrosProjection();
        Set<Location> locationsInternasAtivas = cadastroEParametrosProjection.getLocationsAtivas()
                .stream()
                .filter(location -> location.getTipoLocation().equals(LocationAbstract.TipoLocation.INTERNA))
                .collect(Collectors.toSet());
        Set<Material> materiaisComCadastroProdutivoEmLocationsInternas =
                getMateriaisComCadastroProdutivoEmLocationsInternas(
                        supplyNetworkProjection,
                        locationsInternasAtivas);

        for (SupplyNetworkVersion versaoMalha : supplyNetworkProjection.getTodasVersoesMalha()) {
            if (versaoMalha.getLocationOrigemPadraoMateriasPrimas() == null) continue;

            List<TransportationLane> linhasTransporteAAdicionar = new ArrayList<>();
            List<TransportationLaneMaterial> linhasTransporteProdutoAAdicionar = new ArrayList<>();
            Map<Location, TransportationLane> linhaTransporteOrigemPadraoPorLocationInterna = new HashMap<>();

            Location locationOrigemPadraoMateriasPrimas = cadastroEParametrosProjection.getLocationPersistida(
                    versaoMalha.getLocationOrigemPadraoMateriasPrimas().getId());

            for (Location locationInterna : locationsInternasAtivas) {
                Set<Material> materiasPrimasSemOrigem = cadastroEParametrosProjection
                        .getMateriaisAtivosEmLocation(locationInterna)
                        .stream()
                        .filter(material -> !materiaisComCadastroProdutivoEmLocationsInternas.contains(material))
                        .filter(material -> supplyNetworkProjection
                                .getLinhaTransporteInboundViavelListOrdenadaPorPrioridade(
                                        versaoMalha, locationInterna, material, null, null)
                                .isEmpty())
                        .collect(Collectors.toSet());

                if (materiasPrimasSemOrigem.isEmpty()) continue;

                TransportationLane linhaTransporteOrigemPadraoMateriasPrimas =
                        linhaTransporteOrigemPadraoPorLocationInterna.computeIfAbsent(
                                locationInterna,
                                location -> getOuCriaLinhaTransporteOrigemPadraoMateriasPrimas(
                                        supplyNetworkProjection,
                                        versaoMalha,
                                        locationOrigemPadraoMateriasPrimas,
                                        location,
                                        linhasTransporteAAdicionar));

                for (Material materiaPrimaSemOrigem : materiasPrimasSemOrigem) {
                    TransportationLaneMaterial linhaTransporteProduto = supplyNetworkProjection
                            .getLinhaTransporteMaterial(
                                    linhaTransporteOrigemPadraoMateriasPrimas,
                                    materiaPrimaSemOrigem)
                            .orElseGet(() -> {
                                TransportationLaneMaterial linhaTransporteProdutoNova = new TransportationLaneMaterial(
                                        new TransportationLaneMaterial.LinhaTransporteProdutoCompositeKey(
                                                linhaTransporteOrigemPadraoMateriasPrimas,
                                                materiaPrimaSemOrigem));
                                linhasTransporteProdutoAAdicionar.add(linhaTransporteProdutoNova);
                                return linhaTransporteProdutoNova;
                            });

                    linhaTransporteProduto.setAtivo(true);

                    Integer leadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas =
                            getLeadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas(versaoMalha);
                    if (leadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas != null) {
                        linhaTransporteProduto.setLeadTimeDias(leadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas);
                    }
                }
            }

            adicionaLinhasTransporteAosMapas(
                    supplyNetworkProjection,
                    versaoMalha,
                    linhasTransporteAAdicionar,
                    linhasTransporteProdutoAAdicionar);
        }
    }

    private TransportationLane getOuCriaLinhaTransporteOrigemPadraoMateriasPrimas(
            SupplyNetworkProjection supplyNetworkProjection,
            SupplyNetworkVersion versaoMalha,
            Location locationOrigemPadraoMateriasPrimas,
            Location locationInterna,
            List<TransportationLane> linhasTransporteAAdicionar) {

        Optional<TransportationLane> linhaTransporteExistente = supplyNetworkProjection
                .getLinhaTransporteEntreOrigemEDestino(
                        versaoMalha,
                        locationOrigemPadraoMateriasPrimas,
                        locationInterna);

        return linhaTransporteExistente
                .map(linhaTransporte -> {

                    linhasTransporteAAdicionar.add(linhaTransporte);
                    return linhaTransporte;

                })
                .orElseGet(() -> {

                    TransportationLane linhaTransporteTemporaria = new TransportationLane(
                            new TransportationLane.LinhaTransporteCompositeKey(
                                    versaoMalha,
                                    locationOrigemPadraoMateriasPrimas,
                                    locationInterna));
                    linhaTransporteTemporaria.setAtivo(true);
                    linhaTransporteTemporaria.setHabilitadoProdutosNaoCadastradosLinhaTransporte(false);
                    linhaTransporteTemporaria.setLeadTimeDias(
                            versaoMalha.getLeadTimeDiasLocationOrigemPadraoMateriasPrimas());
                    linhasTransporteAAdicionar.add(linhaTransporteTemporaria);
                    return linhaTransporteTemporaria;

                });
    }

    private Set<Material> getMateriaisComCadastroProdutivoEmLocationsInternas(
            SupplyNetworkProjection supplyNetworkProjection,
            Set<Location> locationsInternasAtivas) {

        Set<Material> materiaisComCadastroProdutivoEmLocationsInternas = new HashSet<>();

        for (Location locationInterna : locationsInternasAtivas) {
            materiaisComCadastroProdutivoEmLocationsInternas.addAll(
                    supplyNetworkProjection.mapaRoteiroSetPorLocationMaterial
                            .getOrDefault(locationInterna, new HashMap<>())
                            .keySet());
            materiaisComCadastroProdutivoEmLocationsInternas.addAll(
                    supplyNetworkProjection.mapaListaTecnicaSetPorLocationMaterial
                            .getOrDefault(locationInterna, new HashMap<>())
                            .keySet());
            materiaisComCadastroProdutivoEmLocationsInternas.addAll(
                    supplyNetworkProjection.mapaVersaoProducaoSetPorLocationMaterial
                            .getOrDefault(locationInterna, new HashMap<>())
                            .keySet());
        }

        return materiaisComCadastroProdutivoEmLocationsInternas;
    }

    @Nullable
    private Integer getLeadTimeDiasInteiroLocationOrigemPadraoMateriasPrimas(SupplyNetworkVersion versaoMalha) {

        Double leadTimeDiasLocationOrigemPadraoMateriasPrimas =
                versaoMalha.getLeadTimeDiasLocationOrigemPadraoMateriasPrimas();
        if (leadTimeDiasLocationOrigemPadraoMateriasPrimas == null) return null;
        if (!Double.isFinite(leadTimeDiasLocationOrigemPadraoMateriasPrimas)
                || leadTimeDiasLocationOrigemPadraoMateriasPrimas < 0.0d) {
            throw new IllegalStateException(
                    "Default raw material source lead time must be finite and non-negative for network version "
                            + versaoMalha.getId()
                            + ": "
                            + leadTimeDiasLocationOrigemPadraoMateriasPrimas
                            + ".");
        }

        return (int) Math.ceil(leadTimeDiasLocationOrigemPadraoMateriasPrimas);
    }

    /** Indexa uma lista técnica em cada um dos outputs físicos do pacote. */
    private Map<Location, Map<Material, Set<BillOfMaterials>>> getListaTecnicaPorLocationEMaterial(
            Collection<BillOfMaterials> listaTecnicaCollection) {

        Map<Location, Map<Material, Set<BillOfMaterials>>> resultado = new HashMap<>();
        for (BillOfMaterials listaTecnica : listaTecnicaCollection) {
            for (Material materialOutput : listaTecnica.getMateriaisOutput()) {
                resultado
                        .computeIfAbsent(listaTecnica.getLocation(), location -> new HashMap<>())
                        .computeIfAbsent(materialOutput, material -> new HashSet<>())
                        .add(listaTecnica);
            }
        }
        return resultado;

    }

    /** Indexa um roteiro em cada material produzido e em todos os seus recursos. */
    private Map<Location, Map<Material, Set<Routing>>> getRoteiroPorLocationEMaterial(
            Collection<Routing> roteiroCollection) {

        Map<Location, Map<Material, Set<Routing>>> resultado = new HashMap<>();
        for (Routing roteiro : roteiroCollection) {
            for (Material materialOutput : roteiro.getMateriaisOutput()) {
                resultado
                        .computeIfAbsent(roteiro.getLocation(), location -> new HashMap<>())
                        .computeIfAbsent(materialOutput, material -> new HashSet<>())
                        .add(roteiro);
            }
        }
        return resultado;

    }

    /** Indexa o mesmo pacote em todos os recursos/operações e outputs associados. */
    private Map<ProductionResource, Map<Material, Set<Routing>>> getRoteiroPorRecursoEMaterial(
            Collection<Routing> roteiroCollection) {

        Map<ProductionResource, Map<Material, Set<Routing>>> resultado = new HashMap<>();
        for (Routing roteiro : roteiroCollection) {
            for (RoutingOperation operacaoRoteiro : roteiro.getOperacaoRoteiroSet()) {
                for (Material materialOutput : roteiro.getMateriaisOutput()) {
                    resultado
                            .computeIfAbsent(operacaoRoteiro.getRecursoProdutivo(), recurso -> new HashMap<>())
                            .computeIfAbsent(materialOutput, material -> new HashSet<>())
                            .add(roteiro);
                }
            }
        }
        return resultado;

    }

}
