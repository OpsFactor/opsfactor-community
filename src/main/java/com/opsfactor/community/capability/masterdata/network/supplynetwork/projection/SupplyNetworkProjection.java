package com.opsfactor.community.capability.masterdata.network.supplynetwork.projection;

import com.opsfactor.community.capability.configuration.domain.GlobalParameters;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterials;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.BillOfMaterialsComponent;
import com.opsfactor.community.capability.masterdata.production.operation.domain.RoutingOperation;
import com.opsfactor.community.capability.masterdata.production.productionresource.domain.ProductionResource;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import com.opsfactor.community.capability.supplyplanning.configuration.domain.SupplyPlanExecutionProfile;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLane;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.TransportationLaneMaterial;
import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.domain.UnitOfMeasure;
import com.opsfactor.community.platform.exception.UnitOfMeasureConversionException;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.measurement.unitofmeasure.projection.UnidadeMedidaProjection;
import com.opsfactor.community.platform.calendar.Calendario;
import com.opsfactor.community.platform.calendar.CalendarioSimples;
import com.opsfactor.community.platform.utility.Constantes;
import com.opsfactor.community.platform.utility.FuncoesMap;
import lombok.Builder;
import lombok.Getter;
import org.javatuples.Triplet;

import jakarta.annotation.Nullable;
import java.time.LocalDateTime;
import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Projection em memoria da malha de supply e dos dados produtivos Community.
 *
 * <p>O Community usa esta projection para o heuristico: linhas de transporte,
 * lead time, lote/multiplo, roteiros, listas tecnicas, recursos produtivos e
 * versoes simples de producao. Frotas, custos, rotas last-mile, paralelismo de
 * producao, scheduling e demais capacidades Enterprise devem entrar por
 * projections/overlays privados.</p>
 */
public class SupplyNetworkProjection {

    /** Selected before filtering locations, materials or production alternatives. */
    @Getter
    protected SupplyNetworkVersion supplyNetworkVersion;

    @Getter
    protected ProductionMasterDataProjection productionMasterDataProjection;

    public boolean isLocationAtiva(Location location) {

        return cadastroEParametrosProjection.isLocationAtiva(location);

    }

    public boolean isMaterialAtivo(Material material) {

        return cadastroEParametrosProjection.isMaterialAtivo(material);

    }

    public boolean isDfuAtiva(Material material, Location location) {

        return cadastroEParametrosProjection.isDfuAtiva(material, location);

    }

    public boolean isRecursoProdutivoAtivo(ProductionResource resource) {

        return resource.getAtivo();

    }

    public boolean isRoteiroAtivo(Routing routing) {

        return routing.getAtivo();

    }

    public boolean isListaTecnicaAtiva(BillOfMaterials bill) {

        return bill.getAtivo();

    }

    public boolean isVersaoProducaoAtiva(ProductionVersion version) {

        return version.getAtivo();

    }

    /**
     * Projection de UOM usada para converter lotes, multiplos e quantidades de
     * producao/transporte sem consultar banco durante calculos.
     */
    @Getter
    protected UnidadeMedidaProjection conversaoUnidadeMedidaProjection;

    /**
     * Projection central de materiais, locations, parametros e clusters.
     */
    @Getter
    protected CadastroEParametrosProjection cadastroEParametrosProjection;

    /**
     * Inicializa as projections transversais usadas por toda a malha.
     *
     * <p>A factory Community e extensões Enterprise usam este único ponto de
     * montagem. Assim, uma projection filha não precisa redeclarar estado
     * comum apenas para sua factory preencher os campos herdados.</p>
     */
    public void inicializaProjectionsBase(
            UnidadeMedidaProjection conversaoUnidadeMedidaProjection,
            CadastroEParametrosProjection cadastroEParametrosProjection) {

        this.conversaoUnidadeMedidaProjection = conversaoUnidadeMedidaProjection;
        this.cadastroEParametrosProjection = cadastroEParametrosProjection;

    }
    
    // DADOS DA MALHA (LINHAS DE TRANSPORTE) --------------------------------------------------
    protected Map<String, SupplyNetworkVersion> mapaVersaoMalhaPorId;
    protected Map<SupplyNetworkVersion, Set<TransportationLane>> mapaLinhaTransporteSetPorVersaoMalha; // linhas por versao malha
    protected Map<SupplyNetworkVersion, Map<TransportationLane,Map<Material,TransportationLaneMaterial>>> mapaLinhaTransporteProdutoPorLinhaTransporteEProduto;

    protected Map<SupplyNetworkVersion, Map<Location,Set<TransportationLane>>> mapaLinhaTransporteInboundAtivaSetPorLocation; // linhas inbound por destino
    protected Map<SupplyNetworkVersion, Map<Location,Set<TransportationLane>>> mapaLinhaTransporteOutboundAtivaSetPorLocation; // linhas outbound por origem

    // prioridade em mapa separado pois origem da informação pode ser tanto LinhaTransporte como LinhaTransporteProduto
    // desta forma mesmo com um mapa Map<Location,Map<Produto,List<LinhaTransporte>>> ordenado não se sabe se a origem da informação
    // é linhaTransporte ou linhaTransporteProduto
    // no futuro as prioridades poderão variar periodo a periodo
    @Builder
    @Getter
    public static class ParametrosLinhaTransporte {
        @Builder.Default // considera o valor de inicialização
        protected Integer prioridade = Integer.MAX_VALUE;
        @Builder.Default // considera o valor de inicialização
        protected Integer leadTimeDias = 0;
        protected UnitOfMeasure unidadeMedidaLoteMinimoMultiploTransporte;
        protected Double loteMinimoTransporte;
        protected OptionalDouble multiploTransporte;
        /** Contrato legado, válido somente quando todas as posições têm o mesmo bucket. */
        public Integer getLeadTimeEmPeriodos(CalendarioSimples calendario) {

            return (int) Math.floor(calendario.converteDiasParaPeriodosCalendario(leadTimeDias));

        }

        /** Lead time ancorado na expedição para calendários com posições de durações diferentes. */
        public Integer getLeadTimeEmPeriodos(Calendario calendario, int posicaoPeriodoOrigem) {

            // Preserva a conversão média histórica no uniforme. Na grade mista
            // a mesma quantidade de dias deve ser resolvida a partir da expedição.
            if (calendario instanceof CalendarioSimples uniforme) {
                return (int) Math.floor(uniforme.converteDiasParaPeriodosCalendario(leadTimeDias));
            }
            return calendario.getPosicaoPeriodoAposOffsetDoInicioPeriodoReferencia(
                    posicaoPeriodoOrigem, leadTimeDias, Constantes.TamanhoBucket.DIARIO) - posicaoPeriodoOrigem;

        }

        /**
         * Tipo de operacao fiscal associado ao trecho.
         *
         * <p>Regra fiscal detalhada e ICMS pertencem ao Enterprise. O Community
         * nao importa a entidade privada de tipo de operacao fiscal; por isso o
         * metodo e generico e retorna nulo ate que uma projection Enterprise
         * substitua/complemente estes parametros.</p>
         */
        public <T> T getTipoOperacaoFiscal() {

            return null;

        }
        
    }
    
    // DADOS DE PRODUÇÃO --------------------------------------------------
    protected Map<String, ProductionResource> mapaRecursosProdutivos;
    protected Map<String, Routing> mapaRoteiros;
    protected Map<String, BillOfMaterials> mapaListasTecnicas;
    /** Árvore produtiva consolidada; cálculos não percorrem coleções JPA. */
    protected Map<String, Set<RoutingOperation>> mapaOperacoesPorRoteiroId = new HashMap<>();
    protected Map<String, Set<BillOfMaterialsComponent>> mapaComponentesPorListaTecnicaId =
            new HashMap<>();
    protected Map<String, Set<Material>> mapaMateriaisInputPorListaTecnicaId = new HashMap<>();

    protected Map<Location,Set<ProductionResource>> mapaRecursoProdutivoAtivoSetPorLocation;
    protected Map<ProductionResource,Map<Material,Set<Routing>>> mapaRoteiroSetPorRecursoProdutivoMaterial;
    
    // versão de produção inexistente equivale a um campo de versao de producao nulo por exemplo no production plan linha
    @Getter
    protected ProductionVersion versaoProducaoInexistente;
    protected Map<ProductionResource,Set<ProductionVersion>> mapaVersaoProducaoViavelSetPorRecursoProdutivo;
    protected Map<Location,Map<Material,Set<ProductionVersion>>> mapaVersaoProducaoSetPorLocationMaterial;
    protected Map<Location,Map<Material,Set<ProductionVersion>>> mapaVersaoProducaoViavelSetPorLocationMaterial;
    /** Índice canônico de todas as versões persistidas, inclusive inativas. */
    protected Map<String, ProductionVersion> mapaVersaoProducaoPorId;
    // versão de produção prioritária por location/produto. se não há versão de produção
    // associada a uma lista técnica/roteiro, os métodos desta classe buscam ambos
    // de forma independente, através de suas próprias prioridades
    protected Map<Location,Map<Material,ProductionVersion>> mapaVersaoProducaoViavelPrioritariaPorLocationProduto;

    // inclui tanto roteiros ativos como inativos (inativos necessários para processar ordens antigas)
    protected Map<Location,Map<Material,Set<Routing>>> mapaRoteiroSetPorLocationMaterial;
    protected Map<Location,Map<Material,Set<Routing>>> mapaRoteiroViavelSetPorLocationMaterial;
    
    // inclui tanto listas técnicas ativas como inativas (inativas necessários para processar ordens antigas)
    protected Map<Location,Map<Material,Set<BillOfMaterials>>> mapaListaTecnicaSetPorLocationMaterial;
    protected Map<Location,Map<Material,Set<BillOfMaterials>>> mapaListaTecnicaViavelSetPorLocationMaterial;

    // chamadas muito frequentes e cuja execução via streams é muito ineficiente
    // inclui apenas listas técnicas prioritárias (para respectivos materiais output)
    // usado na definição de low level codes e na restrição do plano de supply
    // populado via método getListaTecnicaViavelPrioritariaSetOndeMaterialEInput
    protected Map<Boolean, Map<Location, Map<Material, Set<BillOfMaterials>>>>
            mapaListaTecnicaViavelPrioritariaSetOndeMaterialEInputPorConsideracaoProducaoMultipla =
            new ConcurrentHashMap<>();

    /**
     * Define se uma versão de produção participa da consulta solicitada.
     *
     * <p>O Community só carrega versões simples. A extensão Enterprise herda
     * o mesmo contrato e identifica produção múltipla pelos mestres associados,
     * sem criar outro tipo de versão de produção.</p>
     */
    protected boolean isVersaoProducaoDisponivel(
            ProductionVersion versaoProducao,
            boolean consideraVersoesProducaoMultiplas) {

        return consideraVersoesProducaoMultiplas || !versaoProducao.isProducaoMultipla();

    }
    
    
    /**
     * Determina se o material na location será ressuprido através de produção, requisição inbound
     * ou se não há como se ressuprir o material
     * Não considera o efeito do lead time
     * @param location
     * @param material
     * @return Constantes.TipoRessuprimento = PRODUCAO, REQUISICAO, SEM_RESSUPRIMENTO
     */
    public Constantes.SNPOrigemReabastecimento getTipoRessuprimento(
            SupplyNetworkVersion versaoMalha,
            Location location, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto, 
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Location> locationsOrigemPossiveis,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        if (verificaSeHaProducao(
                location, material, consideraVersoesProducaoParalelas, possiveisMateriaisInput)) {
            return Constantes.SNPOrigemReabastecimento.PRODUCAO;
        } else if (getLinhaTransporteViavelPrioritariaInbound(
                versaoMalha, location, material, dataReferenciaParaStatusProduto, locationsOrigemPossiveis).isPresent()) {
            return Constantes.SNPOrigemReabastecimento.REQUISICAO;
        }
        return Constantes.SNPOrigemReabastecimento.SEM_RESSUPRIMENTO;
    }
    
    public Set<Routing> getRoteirosDeVersaoProducaoPrioritaria(
            Location location, 
            Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        Optional<ProductionVersion> versaoProducaoPrioritaria = mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                        .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                        .filter(versaoProducao -> possiveisMateriaisInput == null
                                || possiveisMateriaisInput.containsAll(
                                getMateriaisInput(versaoProducao)))
                        .sorted(Comparator.comparing(ProductionVersion::getPrioridade))
                        .findFirst();
        
        return versaoProducaoPrioritaria
                .map(versaoProducao -> Set.of(getRoteiroProjetado(versaoProducao)))
                .orElseGet(HashSet::new);
        
    }
        
    public Set<Routing> getTodosRoteiros(Location location, Material material) {
        
        return mapaRoteiroSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>());
        
    }

    public Set<Routing> getTodosRoteiros(
            Location location,
            @Nullable Collection<Material> possiveisMateriaisOutput) {
        
        return mapaRoteiroSetPorLocationMaterial
            .getOrDefault(location, new HashMap<>()).entrySet().stream()
                .filter(entry -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .collect(Collectors.toSet());
        
    }
    
    public Set<Routing> getTodosRoteiros(
            @Nullable Collection<Location> possiveisLocations,
            @Nullable Collection<Material> possiveisMateriaisOutput) {
    
        if (possiveisLocations == null) {
            return mapaRoteiroSetPorLocationMaterial.entrySet().stream()
                    .filter(entry -> possiveisLocations == null || possiveisLocations.contains(entry.getKey()))
                    .flatMap(entry -> entry.getValue().entrySet().stream())
                    .filter(entry -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(entry.getKey()))
                    .flatMap(entry -> entry.getValue().stream())
                    .collect(Collectors.toSet());
        } else {
            return possiveisLocations.stream()
                    .map(location -> mapaRoteiroSetPorLocationMaterial.getOrDefault(location, new HashMap<>()))
                    .flatMap(subMap -> subMap.entrySet().stream())
                    .filter(entry -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(entry.getKey()))
                    .flatMap(entry -> entry.getValue().stream())
                    .collect(Collectors.toSet());
        }
    }
    
    public Set<BillOfMaterials> getTodasListasTecnicas(
            @Nullable Collection<Material> possiveisMateriaisOutput,
            @Nullable Collection<Material> possiveisMateriaisInput) {

        if (possiveisMateriaisOutput == null && possiveisMateriaisInput == null) {
            return mapaListasTecnicas.entrySet().stream()
                    .map(entry -> entry.getValue())
                    .collect(Collectors.toSet());
        }

        return mapaListaTecnicaSetPorLocationMaterial.entrySet().stream()
                .flatMap(entry -> entry.getValue().entrySet().stream())
                .filter(entry -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .filter(listaTecnica -> possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(getMateriaisInput(listaTecnica)))
                .collect(Collectors.toSet());
    }

    public Set<ProductionResource> getTodosRecursosProdutivos() {
        return mapaRecursosProdutivos.values().stream()
                .collect(Collectors.toSet());
    }

    public Set<Routing> getRoteirosViaveis(Location location, Material material) {
        
        return mapaRoteiroViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>());
        
    }
    
    public Set<Routing> getRoteirosViaveis(
            Location location,
            @Nullable Collection<Material> possiveisMateriaisOutput) {
        
        return mapaRoteiroViavelSetPorLocationMaterial
            .getOrDefault(location, new HashMap<>()).entrySet().stream()
                .filter(entry -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(entry.getKey()))
                .flatMap(x -> x.getValue().stream())
                .collect(Collectors.toSet());
        
    }
    
    public Set<Material> getMateriaisProduzidosNaLocation(
            Location location,
            @Nullable Collection<Material> possiveisMateriaisOutput) {
        
        return getRoteirosViaveis(location, possiveisMateriaisOutput).stream()
                .map(Routing::getMaterialOutput)
                .collect(Collectors.toSet());
        
    }

    public Set<Location> getLocationsOndeHaProducao(
            Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {

        Set<Location> locationsComRoteiro = mapaRoteiroViavelSetPorLocationMaterial.keySet();

        return locationsComRoteiro
                .stream()
                .filter(location -> verificaSeHaProducao(location, material, consideraVersoesProducaoParalelas, possiveisMateriaisInput))
                .collect(Collectors.toSet());

    }
    
    public Set<BillOfMaterials> getListasTecnicasDeVersaoProducaoPrioritaria(
            Location location, 
            Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        Optional<ProductionVersion> versaoProducaoPrioritaria = mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                        .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                        .filter(versaoProducao -> possiveisMateriaisInput == null
                                || possiveisMateriaisInput.containsAll(
                                getMateriaisInput(versaoProducao)))
                        .sorted(Comparator.comparing(ProductionVersion::getPrioridade))
                        .findFirst();
        
        return versaoProducaoPrioritaria
                .map(versaoProducao -> Set.of(getListaTecnicaProjetada(versaoProducao)))
                .orElseGet(HashSet::new);
        
    }
    
    public Set<BillOfMaterials> getTodasListasTecnicas(
            Location location, 
            Material material,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        return mapaListaTecnicaSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                .filter(listaTecnica -> possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(getMateriaisInput(listaTecnica)))
                .collect(Collectors.toSet());
    }

    public Set<BillOfMaterials> getListasTecnicasViaveis(
            Location location, 
            Material material,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        return mapaListaTecnicaViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                .filter(listaTecnica -> possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(getMateriaisInput(listaTecnica)))
                .collect(Collectors.toSet());
    }
    
    public Set<BillOfMaterials> getListasTecnicasDeVersaoProducaoPrioritaria(
            Routing roteiro,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        Material material = roteiro.getMaterialOutput();
        Location location = roteiro.getLocation();
        
        Optional<ProductionVersion> versaoProducaoPrioritaria = mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                        .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                        .filter(x -> getRoteiroProjetado(x).equals(
                                getRoteiroProjetado(roteiro)))
                        .filter(x -> possiveisMateriaisInput == null
                                || possiveisMateriaisInput.containsAll(getMateriaisInput(x)))
                        .sorted(Comparator.comparing(ProductionVersion::getPrioridade))
                        .findFirst();
        
        return versaoProducaoPrioritaria
                .map(versaoProducao -> Set.of(getListaTecnicaProjetada(versaoProducao)))
                .orElseGet(HashSet::new);
        
    }
    
    public Set<Routing> getRoteirosDeVersaoProducaoPrioritaria(
            BillOfMaterials listaTecnica,
            boolean consideraVersoesProducaoParalelas) {
        
        Material material = listaTecnica.getMaterialOutput();
        Location location = listaTecnica.getLocation();
        
        Optional<ProductionVersion> versaoProducaoPrioritaria = mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                        .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                        .filter(x -> getListaTecnicaProjetada(x).equals(
                                getListaTecnicaProjetada(listaTecnica)))
                        .sorted(Comparator.comparing(ProductionVersion::getPrioridade))
                        .findFirst();
        
        return versaoProducaoPrioritaria
                .map(versaoProducao -> Set.of(getRoteiroProjetado(versaoProducao)))
                .orElseGet(HashSet::new);
        
    }
    
    public Optional<Location> getLocationOrigemPrioritaria(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        Optional<TransportationLane> optionalLinhaTransporteInbound = getLinhaTransporteViavelPrioritariaInbound(
                versaoMalha, locationDestino, material, dataReferenciaParaStatusProduto, possiveisLocationsOrigem);
        
        return optionalLinhaTransporteInbound.map(TransportationLane::getLocationOrigem);
        
    }

    public Optional<Location> getLocationOrigemPrioritaria(
            Location.TipoLocation tipoLocationOrigem,
            SupplyNetworkVersion versaoMalha,
            Location locationDestino,
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {

        Optional<TransportationLane> optionalLinhaTransporteInbound = getLinhaTransporteInboundViavelListOrdenadaPorPrioridade(
                versaoMalha, locationDestino, material, dataReferenciaParaStatusProduto, possiveisLocationsOrigem)
                .stream()
                .filter(linhaTransporte -> linhaTransporte.getLocationOrigem().getTipoLocation().equals(tipoLocationOrigem))
                .findFirst();

        return optionalLinhaTransporteInbound.map(TransportationLane::getLocationOrigem);

    }

    public Optional<TransportationLane> getLinhaTransporteEntreOrigemEDestino(SupplyNetworkVersion versaoMalha, Location locationOrigem, Location locationDestino) {
        
        return mapaLinhaTransporteInboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationDestino, new HashSet<>()).stream()
                .filter(x -> x.getLocationOrigem().equals(locationOrigem))
                .findAny();
        
    }
        
    public Optional<ParametrosLinhaTransporte> getParametrosLinhaTransporte(SupplyNetworkVersion versaoMalha, Location locationOrigem, Location locationDestino, Material material, LocalDateTime dataReferenciaParaStatusProduto) {
        return getParametrosLinhaTransporte(
                new TransportationLane(new TransportationLane.LinhaTransporteCompositeKey(versaoMalha, locationOrigem, locationDestino)),
                material,
                dataReferenciaParaStatusProduto);
    }
    
    public Optional<ParametrosLinhaTransporte> getParametrosLinhaTransporte(TransportationLane linhaTransporte, Material material, @Nullable LocalDateTime dataReferenciaParaStatusProduto) {
        
        if (dataReferenciaParaStatusProduto != null && !verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, linhaTransporte, dataReferenciaParaStatusProduto)) return Optional.empty();
        
        Optional<TransportationLaneMaterial> optionalLinhaTransporteProduto = Optional.ofNullable(
                mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                        .getOrDefault(linhaTransporte.getVersaoMalha(), new HashMap<>())
                        .getOrDefault(linhaTransporte, new HashMap<>())
                        .get(material));

        return Optional.of(optionalLinhaTransporteProduto
                .map(linhaTransporteProduto -> ParametrosLinhaTransporte.builder()
                        .prioridade((linhaTransporteProduto.getPrioridadeCadastrada() == null) ? linhaTransporte.getPrioridade() : linhaTransporteProduto.getPrioridadeCadastrada())
                        /*
                         * Usar o getter efetivo evita contornar a validacao do
                         * override por material. O valor cadastrado puro e
                         * mantido apenas para export/data upload.
                         */
                        .leadTimeDias(linhaTransporteProduto.getLeadTimeDias())
                        .unidadeMedidaLoteMinimoMultiploTransporte((linhaTransporteProduto.getUnidadeMedidaLoteMinimoMultiploTransporteCadastrada() == null) ?
                                cadastroEParametrosProjection.getSNPUnidadeMedidaPadrao(material, linhaTransporte.getLocationDestino())
                                : linhaTransporteProduto.getUnidadeMedidaLoteMinimoMultiploTransporteCadastrada())
                        .loteMinimoTransporte((linhaTransporteProduto.getLoteMinimoTransporteCadastrado() == null) ? linhaTransporte.getLoteMinimoTransporte() : linhaTransporteProduto.getLoteMinimoTransporte())
                        .multiploTransporte((linhaTransporteProduto.getMultiploTransporteCadastrado() == null) ? linhaTransporte.getMultiploTransporte() : linhaTransporteProduto.getMultiploTransporte())
                        .build())
                .orElseGet(() -> ParametrosLinhaTransporte.builder()
                        .prioridade(linhaTransporte.getPrioridade())
                        .leadTimeDias(linhaTransporte.getLeadTimeDiasInteiro())
                        .unidadeMedidaLoteMinimoMultiploTransporte((linhaTransporte.getUnidadeMedidaLoteMinimoMultiploTransporteCadastrada() == null) ?
                                cadastroEParametrosProjection.getSNPUnidadeMedidaPadrao(material, linhaTransporte.getLocationDestino())
                                : linhaTransporte.getUnidadeMedidaLoteMinimoMultiploTransporteCadastrada())
                        .loteMinimoTransporte(linhaTransporte.getLoteMinimoTransporte())
                        .multiploTransporte(linhaTransporte.getMultiploTransporte())
                        .build()));
    }

    /**
     * Retorna parâmetros de transporte quando o caller ja restringiu o fluxo a
     * linhas viaveis para o material.
     *
     * <p>Esse helper evita materializacao direta de Optional nos pontos onde a ausencia de
     * parametro nao representa "sem rota", mas sim quebra de uma premissa local:
     * a linha foi filtrada como viavel e, portanto, precisa ter prioridade e
     * lead time calculaveis para ordenar ou projetar o abastecimento.</p>
     */
        public List<TransportationLane> getLinhaTransporteInboundViavelListOrdenadaPorPrioridade(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        return mapaLinhaTransporteInboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationDestino, new HashSet<>()).stream()
                .filter(x -> possiveisLocationsOrigem == null || possiveisLocationsOrigem.contains(x.getLocationOrigem()))
                .filter(x -> verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, x, dataReferenciaParaStatusProduto))
                .sorted(Comparator.comparing(linhaTransporte -> getParametrosLinhaTransporte(linhaTransporte, material, dataReferenciaParaStatusProduto)
                .orElseThrow(() -> new IllegalStateException(
                        "Parametros de transporte obrigatorios ausentes para material "
                                + material
                                + " na linha "
                                + linhaTransporte)).prioridade))
                .collect(Collectors.toList());
        
    }
    
    /**
     * Confronta habilitadoProdutosDescontinuados, habilitadoProdutosNaoLancados e habilitadoProdutosNaoCadastradosLinhaTransporte
     * com produto e verifica se o material pode ser transportado
     * @return
     */
    public boolean verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(
            Material material, TransportationLane linhaTransporte, LocalDateTime dataReferenciaParaStatusProduto) {
        
        if (!isDfuAtiva(material, linhaTransporte.getLocationOrigem())) return false;
        if (!isDfuAtiva(material, linhaTransporte.getLocationDestino())) return false;
        
        Optional<TransportationLaneMaterial> optionalLinhaTransporteProduto = Optional.ofNullable(mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                .getOrDefault(linhaTransporte.getVersaoMalha(), new HashMap<>())
                .getOrDefault(linhaTransporte, new HashMap<>())
                .getOrDefault(material, null));
        
        if (linhaTransporte.aceitaMaterial(material.getId(),
                optionalLinhaTransporteProduto.map(TransportationLaneMaterial::getAtivo).orElse(null))) {
            
            if (linhaTransporte.getHabilitadoProdutosDescontinuados() && linhaTransporte.getHabilitadoProdutosNaoLancados()) {
                return true;
            } else {
                
                Constantes.StatusProduto statusProduto = cadastroEParametrosProjection.getStatusProduto(
                        material, linhaTransporte.getLocationDestino(), dataReferenciaParaStatusProduto);
            
                if (linhaTransporte.getHabilitadoProdutosDescontinuados() || !statusProduto.equals(Constantes.StatusProduto.DESCONTINUADO)) {
                    if (linhaTransporte.getHabilitadoProdutosNaoLancados() || !statusProduto.equals(Constantes.StatusProduto.NAO_LANCADO)) {
                        return true;
                    }
                }
                
            }
        }
        return false;
    }

    public boolean verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(
            Material material, SupplyNetworkVersion versaoMalha, Location locationOrigem, Location locationDestino, LocalDateTime dataReferenciaParaStatusProduto) {
        TransportationLane linhaTransporteTemporaria = new TransportationLane(new TransportationLane.LinhaTransporteCompositeKey(versaoMalha, locationOrigem, locationDestino));
        return verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, linhaTransporteTemporaria, dataReferenciaParaStatusProduto);
    }
    
    public Optional<TransportationLaneMaterial> getLinhaTransporteMaterial(TransportationLane linhaTransporte, Material material) {
        
        return Optional.ofNullable(mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                .getOrDefault(linhaTransporte.getVersaoMalha(), new HashMap<>())
                .getOrDefault(linhaTransporte, new HashMap<>())
                .get(material));
        
    }
    
    /**
     * Retorna materiais que podem trafegar pela linha de transporte
     * Não leva em consideração se material está ativo na origem ou destino
     * @param linhaTransporte
     * @return 
     */
    public Set<Material> getMateriaisHabilitadosEmLinhaTransporte(
            TransportationLane linhaTransporte,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Material> possiveisMateriais) {
        
        Collection<TransportationLaneMaterial> linhasTransporteProduto = mapaLinhaTransporteProdutoPorLinhaTransporteEProduto
                .getOrDefault(linhaTransporte.getVersaoMalha(), new HashMap<>())
                .getOrDefault(linhaTransporte, new HashMap<>())
                .values();
        
        Set<Material> materiaisExplicitamenteDesabilitadosLinhaTransporteProduto = linhasTransporteProduto.stream()
                .filter(linhaTransporteProduto -> {
                    
                    if (!linhaTransporteProduto.getAtivo()) return true;
                    if (linhaTransporte.getHabilitadoProdutosDescontinuados() && linhaTransporte.getHabilitadoProdutosNaoLancados()) return false;
                    
                    Material material = linhaTransporteProduto.getProduto();
                    if (possiveisMateriais != null && !possiveisMateriais.contains(material)) return false;
                    
                    Constantes.StatusProduto statusProduto = cadastroEParametrosProjection.getStatusProduto(
                        material, linhaTransporte.getLocationDestino(), dataReferenciaParaStatusProduto);
                    
                    if (statusProduto.equals(Constantes.StatusProduto.DESCONTINUADO) && !linhaTransporte.getHabilitadoProdutosDescontinuados()) return true;
                    if (statusProduto.equals(Constantes.StatusProduto.NAO_LANCADO) && !linhaTransporte.getHabilitadoProdutosNaoLancados()) return true;
                    
                    return false;
                    
                })
                .map(linhaTransporteProduto -> linhaTransporteProduto.getProduto())
                .collect(Collectors.toSet());
        
        // Reuse the single-material test to avoid divergent permissions between planning algorithms.
        if (linhaTransporte.temPoliticaMaterial()) {
            Collection<Material> candidates = possiveisMateriais == null
                    ? cadastroEParametrosProjection.getMaterialSet() : possiveisMateriais;
            return candidates.stream().filter(candidate -> verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(
                    candidate, linhaTransporte, dataReferenciaParaStatusProduto)).collect(Collectors.toSet());
        }

        Set<Material> conjuntoBaseProdutos = (linhaTransporte.getHabilitadoProdutosNaoCadastradosLinhaTransporte()) ?
                new HashSet((possiveisMateriais == null) ?
                        cadastroEParametrosProjection.getMaterialSet()
                        : possiveisMateriais)
                : linhasTransporteProduto.stream().map(linhaTransporteProduto -> linhaTransporteProduto.getProduto()).collect(Collectors.toSet());

        conjuntoBaseProdutos.removeAll(materiaisExplicitamenteDesabilitadosLinhaTransporteProduto);
        
        return conjuntoBaseProdutos;

    }
    
    public Optional<Integer> getLeadTimeEmPeriodosMaximo(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            Calendario calendario,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        Set<TransportationLane> linhaTransporteSet = getLinhaTransporteInboundViavelSetParaLocationMaterial(
                versaoMalha, locationDestino, material, dataReferenciaParaStatusProduto, possiveisLocationsOrigem);
        
        Integer leadTimeMaximoPeriodos = null;
        for (TransportationLane linhaTransporte : linhaTransporteSet) {
            Optional<Integer> leadTimeEmPeriodos = getLeadTimePeriodosEntreOrigemDestinoParaMaterial(versaoMalha, linhaTransporte.getLocationOrigem(), locationDestino, material,
                    calendario, dataReferenciaParaStatusProduto);
            if (leadTimeEmPeriodos.isPresent()) {
                int leadTimeEmPeriodosAtual = leadTimeEmPeriodos.orElseThrow(() -> new IllegalStateException(
                        "Lead time em períodos presente não pode desaparecer durante soma de lead time máximo"));
                if (leadTimeMaximoPeriodos == null) { 
                    leadTimeMaximoPeriodos = leadTimeEmPeriodosAtual;
                } else {
                    leadTimeMaximoPeriodos += leadTimeEmPeriodosAtual;
                }
            }
        }
        
        return Optional.ofNullable(leadTimeMaximoPeriodos);
        
    }
    
    public Optional<Integer> getLeadTimeEmDiasDeOrigemPrioritaria(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {

        Optional<TransportationLane> optionalLinhaTransporteInboundPrioritaria = getLinhaTransporteViavelPrioritariaInbound(
                versaoMalha, locationDestino, material, dataReferenciaParaStatusProduto, possiveisLocationsOrigem);
        
        if (!optionalLinhaTransporteInboundPrioritaria.isPresent()) {
            return Optional.empty();
        } else {
            return optionalLinhaTransporteInboundPrioritaria
                    .map(linhaTransporte -> getParametrosLinhaTransporte(linhaTransporte, material, dataReferenciaParaStatusProduto)
                .orElseThrow(() -> new IllegalStateException(
                        "Parametros de transporte obrigatorios ausentes para material "
                                + material
                                + " na linha "
                                + linhaTransporte)).leadTimeDias);
        }
        
    }
    
    public Optional<Integer> getLeadTimeEmPeriodosDeOrigemPrioritaria(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            Calendario calendario,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        Optional<Integer> optionalLeadTimeDias = getLeadTimeEmDiasDeOrigemPrioritaria(
                versaoMalha, locationDestino, material, dataReferenciaParaStatusProduto, possiveisLocationsOrigem);
        
        if (!optionalLeadTimeDias.isPresent()) {
            return Optional.empty();
        } else {
            return optionalLeadTimeDias
                    .map(leadTimeDias -> (int) Math.floor(calendario.converteDiasParaPeriodosCalendario(
                            leadTimeDias, calendario.getPosicaoPeriodo(dataReferenciaParaStatusProduto))));
        }
                
    }
    
    public LocalDateTime getDataHorarioFinalProducao(
            LocalDateTime dataHorarioInicial, 
            Routing roteiro,
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade) {
        
        // extrai roteiro com operações prepopuladas (para evitar N+1)
        Routing roteiroConsiderado = getRoteiroFromId(roteiro.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Roteiro " + roteiro.getId() + " não encontrado na SupplyNetworkProjection"));
        
        double horasTotais = getOperacoesRoteiro(roteiroConsiderado).stream()
                .map(operacao -> getHorasTotaisConsumidasDeOperacao(operacao, quantidade, unidadeMedidaQuantidade))
                .reduce(0.0, (horasTotais1, horasTotais2) ->
                        Math.max(horasTotais1, horasTotais2));
        
        long numeroSegundos = (long) Math.ceil(horasTotais * 3600 / quantidade);
        
        return dataHorarioInicial.plusSeconds(numeroSegundos);
        
    }
    
    public double getHorasTotaisConsumidasDeOperacao(
            RoutingOperation operacao,
            double quantidade, UnitOfMeasure unidadeMedidaQuantidade) {
        
        GlobalParameters parametrosGlobais = getCadastroEParametrosProjection().getParametrosGlobais();
        
        Routing roteiro = operacao.getRoteiro();
        double conversaoParaUnidadeRoteiroOperacao = conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                roteiro.getMaterialOutput(),
                unidadeMedidaQuantidade, 
                roteiro.getUnidadeMedidaQuantidadeBase(parametrosGlobais));

        double consumoHoras = quantidade
                * conversaoParaUnidadeRoteiroOperacao
                / roteiro.getQuantidadeBase()
                * operacao.getHorasPorQuantidadeBase()
                / operacao.getRecursoProdutivo().getEficiencia();

        return consumoHoras;
        
    }

    public double getConsumoCapacidadePorRecursoProdutivoEmHorasOuQuantidade(
            Routing roteiro,
            ProductionResource recursoProdutivo,
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            SupplyPlanExecutionProfile.TipoCapacidadeProdutiva tipoCapacidadeProdutiva) {

        Routing roteiroPopulado = getRoteiroFromId(roteiro.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Roteiro " + roteiro.getId() + " não encontrado na SupplyNetworkProjection"));
        Material material = roteiroPopulado.getMaterialOutput();

        GlobalParameters parametrosGlobais = cadastroEParametrosProjection.getParametrosGlobais();

        double consumoCapacidade =  0.0;
        for (RoutingOperation operacao : getOperacoesRoteiro(roteiroPopulado)) {

            ProductionResource recursoProdutivoOperacao = operacao.getRecursoProdutivo();

            if (recursoProdutivoOperacao.equals(recursoProdutivo)) {

                switch (tipoCapacidadeProdutiva) {
                    case QUANTIDADE_POR_UOM:
                        UnitOfMeasure unidadeMedidaCapacidadeRecursoProdutivo = recursoProdutivo.getUnidadeMedidaCapacidadeEmUom(parametrosGlobais);

                        consumoCapacidade += conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                                material,
                                unidadeMedidaQuantidade,
                                unidadeMedidaCapacidadeRecursoProdutivo);
                        break;
                    default:
                        consumoCapacidade += getHorasTotaisConsumidasDeOperacao(operacao,
                                (float) quantidade,
                                unidadeMedidaQuantidade);
                        break;
                }
            }

        }
        return consumoCapacidade;

    }

    /**
     * Retorna o consumo total de horas ou quantidade (sugestões + ordens firmes) consumidas
     * A definição do tipo de consumo é feita no proprio recurso produtivo
     */
    public Map<ProductionResource,Double> getConsumoCapacidadePorRecursoProdutivoEmHorasOuQuantidade(
            Routing roteiro,
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade,
            SupplyPlanExecutionProfile.TipoCapacidadeProdutiva tipoCapacidadeProdutiva) {
        
        Routing roteiroPopulado = getRoteiroFromId(roteiro.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Roteiro " + roteiro.getId() + " não encontrado na SupplyNetworkProjection"));
        Material material = roteiroPopulado.getMaterialOutput();
        
        Map<ProductionResource,Double> mapaConsumoCapacidadePorRecursoProdutivo = new HashMap<>();
        
        GlobalParameters parametrosGlobais = cadastroEParametrosProjection.getParametrosGlobais();
                
        // O roteiro e recarregado a partir da projection para garantir operacoes e recursos produtivos
        // populados antes do calculo de capacidade. Manter esta leitura centralizada evita lazy loading
        // acidental durante a rotina heuristica.
        
        for (RoutingOperation operacao : getOperacoesRoteiro(roteiroPopulado)) {
        
            ProductionResource recursoProdutivo = operacao.getRecursoProdutivo();
            
            switch (tipoCapacidadeProdutiva) {
                case QUANTIDADE_POR_UOM:
                    UnitOfMeasure unidadeMedidaCapacidadeRecursoProdutivo = recursoProdutivo.getUnidadeMedidaCapacidadeEmUom(parametrosGlobais);
                    
                    FuncoesMap.updateElementoNoNestedMap(
                            // valor inicialmente é nulo pois não há valores associados à chave
                            0.0,
                            valor -> valor + conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                                    material, unidadeMedidaQuantidade, unidadeMedidaCapacidadeRecursoProdutivo), 
                            Double.class,
                            mapaConsumoCapacidadePorRecursoProdutivo, 
                            recursoProdutivo);
                    break;
                // tanto capacidade em turnos (convertidos em horas) ou diretamente em horas
                default:
                    FuncoesMap.updateElementoNoNestedMap(
                            // valor inicialmente é nulo pois não há valores associados à chave
                            0.0,
                            valor -> valor + getHorasTotaisConsumidasDeOperacao(operacao, quantidade, unidadeMedidaQuantidade),
                            Double.class,
                            mapaConsumoCapacidadePorRecursoProdutivo, 
                            recursoProdutivo);
                    break;
            }
            
        }
        return mapaConsumoCapacidadePorRecursoProdutivo;
    }  
    
    public Map<ProductionResource,Double> getConsumoCapacidadePorRecursoProdutivoEmHoras(
            Routing roteiro,
            double quantidade,
            UnitOfMeasure unidadeMedidaQuantidade) throws UnitOfMeasureConversionException {
        
        Routing roteiroPopulado = getRoteiroFromId(roteiro.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Roteiro " + roteiro.getId() + " não encontrado na SupplyNetworkProjection"));
        
        Map<ProductionResource,Double> mapaConsumoCapacidadePorRecursoProdutivo = new HashMap<>();
                        
        // O roteiro e recarregado a partir da projection para garantir operacoes e recursos produtivos
        // populados antes do calculo de capacidade. Manter esta leitura centralizada evita lazy loading
        // acidental durante a rotina heuristica.
        
        for (RoutingOperation operacao : getOperacoesRoteiro(roteiroPopulado)) {
        
            ProductionResource recursoProdutivo = operacao.getRecursoProdutivo();

            FuncoesMap.updateElementoNoNestedMap(
                    // valor inicialmente é nulo pois não há valores associados à chave
                    0.0,
                    valor -> valor + getHorasTotaisConsumidasDeOperacao(operacao, quantidade, unidadeMedidaQuantidade),
                    Double.class,
                    mapaConsumoCapacidadePorRecursoProdutivo, 
                    recursoProdutivo);
            
        }
        
        return mapaConsumoCapacidadePorRecursoProdutivo;
        
    }  
        
    public Set<TransportationLane> getLinhaTransportePrioritariaSetOutbound(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem,
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsDestino) {
        
        return mapaLinhaTransporteOutboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationOrigem, new HashSet<>()).stream()
                .filter(x -> possiveisLocationsDestino == null || possiveisLocationsDestino.contains(x.getLocationDestino()))
                .filter(x -> verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, x, dataReferenciaParaStatusProduto))
                .filter(x -> {
                    Optional<TransportationLane> optionalLinhaTransporteInboundPrioritariaParaDestino = getLinhaTransporteViavelPrioritariaInbound(
                            versaoMalha, x.getLocationDestino(), material, dataReferenciaParaStatusProduto, null);
                    return optionalLinhaTransporteInboundPrioritariaParaDestino
                            .map(linhaTransporteInboundPrioritariaParaDestino ->
                                    linhaTransporteInboundPrioritariaParaDestino.equals(x))
                            .orElse(false);
                })
                .collect(Collectors.toSet());
        
    }
    
    public Set<Location> getLocationDestinoPrioritarioSet(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsDestino) {
        return getLinhaTransportePrioritariaSetOutbound(versaoMalha, locationOrigem, material, dataReferenciaParaStatusProduto, possiveisLocationsDestino).stream()
                .map(TransportationLane::getLocationDestino)
                .collect(Collectors.toSet());
    }
    
    public Set<Location> getLocationDestinoViavelSet(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            @Nullable Collection<Location> possiveisLocationsDestino) {
        return mapaLinhaTransporteOutboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationOrigem, new HashSet<>())
                .stream()
                .filter(x -> possiveisLocationsDestino == null || possiveisLocationsDestino.contains(x.getLocationDestino()))
                .map(x -> x.getLocationDestino())
                .collect(Collectors.toSet());
    }
    
    public Set<Location> getLocationDestinoViavelSet(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsDestino) {
        return mapaLinhaTransporteOutboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationOrigem, new HashSet<>()).stream()
                .filter(x -> possiveisLocationsDestino == null || possiveisLocationsDestino.contains(x.getLocationDestino()))
                .filter(x -> verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, x, dataReferenciaParaStatusProduto))
                .map(TransportationLane::getLocationDestino)
                .collect(Collectors.toSet());
    }
    
    public Set<Location> getLocationOrigemViavelSet(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        return mapaLinhaTransporteInboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationDestino, new HashSet<>()).stream()
                .filter(x -> possiveisLocationsOrigem == null || possiveisLocationsOrigem.contains(x.getLocationOrigem()))
                .filter(x -> verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, x, dataReferenciaParaStatusProduto))
                .map(TransportationLane::getLocationOrigem)
                .collect(Collectors.toSet());
    }
    
    public Set<BillOfMaterials> getListaTecnicaViavelPrioritariaSet(
            Location location, 
            boolean consideraVersoesProducaoMultiplas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        return getVersoesProducaoViaveisPrioritarias(
                location,
                consideraVersoesProducaoMultiplas,
                null,
                possiveisMateriaisInput).stream()
                .map(this::getListaTecnicaProjetada)
                .collect(Collectors.toSet());
        
    }
    
    public Set<BillOfMaterials> getListaTecnicaViavelPrioritariaSetOndeMaterialEInput(
            Location location, 
            Material materialInput,
            boolean consideraVersoesProducaoMultiplas,
            @Nullable Collection<Material> possiveisMateriaisOutput) {
        
        Map<Location, Map<Material, Set<BillOfMaterials>>> mapaListaTecnicaViavelPrioritaria =
                getMapaListaTecnicaViavelPrioritariaSetOndeMaterialEInput(
                        consideraVersoesProducaoMultiplas);
        
        // retorna o valor do mapa já pronto
        return mapaListaTecnicaViavelPrioritaria
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(materialInput, new HashSet<>()).stream()
                .filter(listaTecnica -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(listaTecnica.getMaterialOutput()))
                .collect(Collectors.toSet());
        
    }

    public Set<Material> getMateriaisProduzidosNaLocationQueNaoSaoInputListaTecnica(
            Location location,
            @Nullable Collection<Material> possiveisMateriaisOutput) {

        return getMateriaisProduzidosNaLocation(location, possiveisMateriaisOutput)
                .stream()
                .filter(material -> getListaTecnicaViavelPrioritariaSetOndeMaterialEInput(
                        location,
                        material,
                        true,
                        null)
                        .isEmpty())
                .collect(Collectors.toSet());

    }

    public Map<Location,Set<BillOfMaterials>> getListaTecnicaViavelPrioritariaSetOndeMaterialEInputPorLocation(
            Material materialInput,
            boolean consideraVersoesProducaoMultiplas,
            @Nullable Collection<Material> possiveisMateriaisOutput) {
        
        Map<Location, Map<Material, Set<BillOfMaterials>>> mapaListaTecnicaViavelPrioritaria =
                getMapaListaTecnicaViavelPrioritariaSetOndeMaterialEInput(
                        consideraVersoesProducaoMultiplas);
        
        // retorna o valor do mapa já pronto
        return mapaListaTecnicaViavelPrioritaria
                .entrySet()
                .stream()
                .collect(Collectors.toMap(
                        (Entry<Location,Map<Material,Set<BillOfMaterials>>> entry) -> entry.getKey(),
                        (Entry<Location,Map<Material,Set<BillOfMaterials>>> entry) -> entry.getValue().getOrDefault(materialInput, new HashSet<>())
                                .stream()
                                .filter(listaTecnica -> possiveisMateriaisOutput == null || possiveisMateriaisOutput.contains(listaTecnica.getMaterialOutput()))
                                .collect(Collectors.toSet())));
        
    }
    
    /**
     * Materializa separadamente o índice que inclui pacotes múltiplos e o que
     * contém apenas produção simples. Compartilhar um único cache faria o
     * resultado depender da ordem da primeira chamada à projection Enterprise.
     */
    private Map<Location, Map<Material, Set<BillOfMaterials>>>
            getMapaListaTecnicaViavelPrioritariaSetOndeMaterialEInput(
                    boolean consideraVersoesProducaoMultiplas) {

        return mapaListaTecnicaViavelPrioritariaSetOndeMaterialEInputPorConsideracaoProducaoMultipla
                .computeIfAbsent(
                        consideraVersoesProducaoMultiplas,
                        this::criaMapaListaTecnicaViavelPrioritariaSetOndeMaterialEInput);

    }

    private Map<Location, Map<Material, Set<BillOfMaterials>>>
            criaMapaListaTecnicaViavelPrioritariaSetOndeMaterialEInput(
                    boolean consideraVersoesProducaoMultiplas) {

        Map<Location, Map<Material, Set<BillOfMaterials>>> mapaResultado = new HashMap<>();
        for (Location locationIterada : mapaVersaoProducaoViavelSetPorLocationMaterial.keySet()) {
            Map<Material, Set<BillOfMaterials>> listasTecnicasPorMaterialInput = new HashMap<>();
            mapaResultado.put(locationIterada, listasTecnicasPorMaterialInput);

            // O filtro por output ocorre na leitura do índice já materializado.
            for (ProductionVersion versaoProducao : getVersoesProducaoViaveisPrioritarias(
                    locationIterada, consideraVersoesProducaoMultiplas, null, null)) {
                for (BillOfMaterials listaTecnica : Set.of(
                        getListaTecnicaProjetada(versaoProducao))) {
                    BillOfMaterials listaTecnicaPersistidaCompleta = getListaTecnicaFromId(listaTecnica.getId())
                            .orElseThrow(() -> new IllegalStateException(
                                    "Bill of Materials not projected while creating prioritized input index: "
                                            + listaTecnica.getId()));
                    for (Material materialInput : getMateriaisInput(listaTecnicaPersistidaCompleta)) {
                        listasTecnicasPorMaterialInput
                                .computeIfAbsent(materialInput, material -> new HashSet<>())
                                .add(listaTecnicaPersistidaCompleta);
                    }
                }
            }
        }
        return mapaResultado;

    }
    
    public Optional<TransportationLane> getLinhaTransporteViavelPrioritariaInbound(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        return getLinhaTransporteInboundViavelListOrdenadaPorPrioridade(
                versaoMalha, locationDestino, material, dataReferenciaParaStatusProduto, possiveisLocationsOrigem)
                .stream()
                .findFirst();
        
    }
    
    public List<TransportationLane> getLinhasTransporteAtivasInboundOrdenadasPorPrioridade(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        return mapaLinhaTransporteInboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationDestino, new HashSet<>()).stream()
                .filter(linhaTransporte -> possiveisLocationsOrigem == null || possiveisLocationsOrigem.contains(linhaTransporte.getLocationOrigem()))
                .sorted(Comparator.comparing(x -> x.getPrioridade()))
                .collect(Collectors.toList());
        
    }
    
    public Set<Material> getMateriaisProduzidosLocation(Location location) {
        return mapaRoteiroViavelSetPorLocationMaterial.getOrDefault(location, new HashMap<>()).keySet();
    }
    
    public Set<ProductionResource> getRecursoProdutivoAtivoSet(Location location) {
        return mapaRecursoProdutivoAtivoSetPorLocation.getOrDefault(location, new HashSet<>());
    }
    
    /**
     * Retorna o conjunto de materiais com roteiros ativos que façam uso do recurso produtivo indicado
     * @param recursoProdutivo
     * @return 
     */
    public Set<Material> getMaterialSetProduzidoEmRecursoProdutivo(ProductionResource recursoProdutivo) {
        Map<Material, Set<Routing>> roteirosViaveisPorMaterial = mapaRoteiroViavelSetPorLocationMaterial.get(recursoProdutivo.getLocation());

        return roteirosViaveisPorMaterial.entrySet().stream()
                .filter(x -> x.getValue().stream()
                        .anyMatch(roteiro -> getRecursosProdutivos(roteiro)
                                .contains(recursoProdutivo)))
                .map(x -> x.getKey())
                .collect(Collectors.toSet());
        
    }
    
    public List<ProductionVersion> getVersoesProducaoViaveisOrdenadasPorPrioridade(
            Location location, 
            Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        Set<ProductionVersion> versaoProducaoViavelSet = mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>());
        
        return versaoProducaoViavelSet.stream()
                .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                .filter(versaoProducao -> possiveisMateriaisInput == null || possiveisMateriaisInput.containsAll(
                        getMateriaisInput(versaoProducao)))
                .sorted(Comparator.comparing(ProductionVersion::getPrioridade))
                .collect(Collectors.toList());
        
    }

    public boolean verificaSeHaProducao(
            Location location,
            Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {

        Set<ProductionVersion> versaoProducaoViavelSet = mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>());

        return versaoProducaoViavelSet.stream()
                .anyMatch(versaoProducao ->
                        isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas)
                        && (possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(getMateriaisInput(versaoProducao))));

    }
    
    public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
            Routing roteiro,
            BillOfMaterials listaTecnica,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {

        /*
         * Roteiro e lista tecnica formam uma combinacao produtiva somente
         * quando compartilham a mesma location e o mesmo material output. Esse
         * metodo e usado em ajustes manuais, heuristico e projections salvas;
         * portanto uma incompatibilidade deve falhar cedo em vez de retornar
         * Optional.empty() e mascarar cadastro inconsistente como ausencia de
         * versao de producao.
         */
        if (!Objects.equals(roteiro.getLocation(), listaTecnica.getLocation())) {
            throw getIncompatibleRoutingAndBomLocationException(roteiro, listaTecnica);
        }
        if (!Objects.equals(roteiro.getMaterialOutput(), listaTecnica.getMaterialOutput())) {
            throw getIncompatibleRoutingAndBomMaterialOutputException(roteiro, listaTecnica);
        }
        
        Location location = roteiro.getLocation();
        Material materialOutput = roteiro.getMaterialOutput();
        
        return getVersoesProducaoViaveisOrdenadasPorPrioridade(
                location, materialOutput, consideraVersoesProducaoParalelas, possiveisMateriaisInput).stream()
                .filter(versaoProducao -> getRoteiroProjetado(versaoProducao).equals(
                        getRoteiroProjetado(roteiro)))
                .filter(versaoProducao -> getListaTecnicaProjetada(versaoProducao).equals(
                        getListaTecnicaProjetada(listaTecnica)))
                .findFirst();
        
    }    

    private IllegalArgumentException getIncompatibleRoutingAndBomLocationException(
            Routing roteiro,
            BillOfMaterials listaTecnica) {

        return new IllegalArgumentException(
                "SupplyNetworkProjection requires routing and BOM to share the same location; routing "
                        + getId(roteiro)
                        + " uses location "
                        + getId(roteiro.getLocation())
                        + " and BOM "
                        + getId(listaTecnica)
                        + " uses location "
                        + getId(listaTecnica.getLocation())
                        + ".");

    }

    private IllegalArgumentException getIncompatibleRoutingAndBomMaterialOutputException(
            Routing roteiro,
            BillOfMaterials listaTecnica) {

        return new IllegalArgumentException(
                "SupplyNetworkProjection requires routing and BOM to share the same output material; routing "
                        + getId(roteiro)
                        + " outputs material "
                        + getId(roteiro.getMaterialOutput())
                        + " and BOM "
                        + getId(listaTecnica)
                        + " outputs material "
                        + getId(listaTecnica.getMaterialOutput())
                        + ".");

    }

    private static String getId(Object objetoDominio) {

        if (objetoDominio == null) {
            return "null";
        }
        if (objetoDominio instanceof Location location) {
            return location.getId();
        }
        if (objetoDominio instanceof Material material) {
            return material.getId();
        }
        if (objetoDominio instanceof Routing roteiro) {
            return roteiro.getId();
        }
        if (objetoDominio instanceof BillOfMaterials listaTecnica) {
            return listaTecnica.getId();
        }
        return objetoDominio.toString();

    }
    
    public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
            Location location, 
            Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        return getVersoesProducaoViaveisOrdenadasPorPrioridade(
                location, material, consideraVersoesProducaoParalelas, possiveisMateriaisInput).stream().findFirst();
        
    }
    
    public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
            Location location,
            Material material,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        return mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>()).stream()
                .filter(x -> possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(getMateriaisInput(x)))
                .sorted(Comparator.comparing(x -> x.getPrioridade()))
                .findFirst();
        
    }
        
    public Set<ProductionVersion> getVersoesProducaoViaveisPrioritarias(
            Location location, 
            boolean consideraVersoesProducaoMultiplas,
            @Nullable Collection<Material> possiveisMateriaisOutput,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        return mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>()).entrySet().stream()
                .filter(entry -> possiveisMateriaisOutput == null
                        || possiveisMateriaisOutput.contains(entry.getKey()))
                .map(entry -> entry.getValue().stream()
                        .filter(versaoProducao -> isVersaoProducaoDisponivel(
                                versaoProducao, consideraVersoesProducaoMultiplas))
                        .filter(versaoProducao -> possiveisMateriaisOutput == null
                                || possiveisMateriaisOutput.containsAll(
                                getMateriaisOutput(versaoProducao)))
                        .filter(versaoProducao -> possiveisMateriaisInput == null
                                || possiveisMateriaisInput.containsAll(
                                getMateriaisInput(versaoProducao)))
                        .min(Comparator.comparing(ProductionVersion::getPrioridade)))
                .flatMap(Optional::stream)
                .collect(Collectors.toSet());
        
    }
    
    public Optional<ProductionVersion> getVersaoProducaoViavelPrioritaria(
            Routing roteiro,
            BillOfMaterials listaTecnica) {
        
        if (!Objects.equals(roteiro.getLocation(), listaTecnica.getLocation())) {
            throw getIncompatibleRoutingAndBomLocationException(roteiro, listaTecnica);
        }
        if (!roteiro.getMateriaisOutput().equals(listaTecnica.getMateriaisOutput())) {
            throw getIncompatibleRoutingAndBomMaterialOutputException(roteiro, listaTecnica);
        }

        Location location = roteiro.getLocation();

        return mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .values().stream()
                .flatMap(Set::stream)
                .filter(x -> x.getRoteiro().equals(roteiro) && x.getListaTecnica().equals(listaTecnica))
                .sorted(Comparator.comparing(x -> x.getPrioridade()))
                .findFirst();
                        
    }    
    
    public Optional<ProductionVersion> getVersaoProducaoPrioritaria(
            Routing roteiro,
            BillOfMaterials listaTecnica) {
        
        if (!Objects.equals(roteiro.getLocation(), listaTecnica.getLocation())) {
            throw getIncompatibleRoutingAndBomLocationException(roteiro, listaTecnica);
        }
        if (!roteiro.getMateriaisOutput().equals(listaTecnica.getMateriaisOutput())) {
            throw getIncompatibleRoutingAndBomMaterialOutputException(roteiro, listaTecnica);
        }

        Location location = roteiro.getLocation();

        return mapaVersaoProducaoSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .values().stream()
                .flatMap(Set::stream)
                .filter(x -> x.getRoteiro().equals(roteiro) && x.getListaTecnica().equals(listaTecnica))
                .sorted(Comparator.comparing(x -> x.getPrioridade()))
                .findFirst();
                        
    }
    
    public Set<TransportationLane> getLinhaTransporteInboundViavelSetParaLocationMaterial(
            SupplyNetworkVersion versaoMalha,
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto,
            @Nullable Collection<Location> possiveisLocationsOrigem) {
        
        return mapaLinhaTransporteInboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .getOrDefault(locationDestino, new HashSet<>()).stream()
                        .filter(linhaTransporte -> possiveisLocationsOrigem == null || possiveisLocationsOrigem.contains(linhaTransporte.getLocationOrigem()))
                        .filter(linhaTransporte -> verificaSeMaterialPodeSerTransferidoNaLinhaTransporte(material, linhaTransporte, dataReferenciaParaStatusProduto))
                        .collect(Collectors.toSet());
                
    }
    /**
     * Usado para extrair roteiro deste projection, que já vem pré-populado com operações
     * e recursos produtivos
     */
    public Set<Routing> getRoteiroSetByRecursoProdutivoEMaterial(ProductionResource recursoProdutivo, Material material) {
        return mapaRoteiroSetPorRecursoProdutivoMaterial
                .getOrDefault(recursoProdutivo, new HashMap<>())
                .getOrDefault(material, new HashSet<>());
    }
    
    public Set<Routing> getRoteiroSetByRecursoProdutivo(ProductionResource recursoProdutivo) {
        return mapaRoteiroSetPorRecursoProdutivoMaterial
                .getOrDefault(recursoProdutivo, new HashMap<>()).values().stream()
                .flatMap(x -> x.stream())
                .collect(Collectors.toSet());
    }
    
    public Set<ProductionVersion> getVersoesProducaoViaveis(Location location, boolean consideraVersoesProducaoParalelas) {
        return mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .entrySet().stream()
                .flatMap(x -> x.getValue().stream())
                .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                .collect(Collectors.toSet());
    }
    
    public Set<ProductionVersion> getVersoesProducaoViaveis(ProductionResource recursoProdutivo, boolean consideraVersoesProducaoParalelas) {
        return mapaVersaoProducaoViavelSetPorRecursoProdutivo
                .getOrDefault(recursoProdutivo, new HashSet<>())
                .stream()
                .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                .collect(Collectors.toSet());
    }
    
    public Set<ProductionVersion> getVersoesProducaoViaveis(boolean consideraVersoesProducaoParalelas) {
        return mapaVersaoProducaoViavelSetPorLocationMaterial
                .values().stream()
                .flatMap(x -> x.values().stream())
                .flatMap(x -> x.stream())
                .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                .collect(Collectors.toSet());
    }
    
    public Optional<ProductionVersion> getVersaoProducaoFromId(
            String versaoProducaoId,
            boolean consideraVersoesProducaoMultiplas) {

        if (versaoProducaoId == null) {
            return getVersoesProducaoViaveis(consideraVersoesProducaoMultiplas).stream()
                    .filter(versaoProducao -> versaoProducao.getId() == null)
                    .findAny();
        }

        ProductionVersion versaoProducao = mapaVersaoProducaoPorId.get(versaoProducaoId);
        if (versaoProducao == null
                || !isVersaoProducaoDisponivel(
                versaoProducao, consideraVersoesProducaoMultiplas)) {
            return Optional.empty();
        }
        return Optional.of(versaoProducao);
        
    }
        
    public Optional<Routing> getRoteiroFromId(String roteiroId) {
        return Optional.ofNullable(mapaRoteiros.get(roteiroId));
    }
    
    public Optional<BillOfMaterials> getListaTecnicaFromId(String listaTecnicaId) {
        return Optional.ofNullable(mapaListasTecnicas.get(listaTecnicaId));
    }

    /** Retorna o roteiro materializado; o argumento pode ser um proxy JPA. */
    public Routing getRoteiroProjetado(Routing roteiro) {

        if (roteiro == null || roteiro.getId() == null) {
            throw new IllegalStateException("Projected routing requires a persistent id");
        }
        return getRoteiroFromId(roteiro.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Routing not projected: " + roteiro.getId()));

    }

    /** Retorna a lista técnica materializada; o argumento pode ser proxy JPA. */
    public BillOfMaterials getListaTecnicaProjetada(BillOfMaterials listaTecnica) {

        if (listaTecnica == null || listaTecnica.getId() == null) {
            throw new IllegalStateException("Projected BOM requires a persistent id");
        }
        return getListaTecnicaFromId(listaTecnica.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "BOM not projected: " + listaTecnica.getId()));

    }

    /** Operações resolvidas pelo índice da projection. */
    public Set<RoutingOperation> getOperacoesRoteiro(Routing roteiro) {

        Routing roteiroProjetado = getRoteiroProjetado(roteiro);
        Set<RoutingOperation> operacoes = mapaOperacoesPorRoteiroId.get(roteiroProjetado.getId());
        if (operacoes == null) {
            throw new IllegalStateException(
                    "Projected routing operations not indexed: " + roteiroProjetado.getId());
        }
        return operacoes;

    }

    /** Recursos derivados do índice de operações. */
    public Set<ProductionResource> getRecursosProdutivos(Routing roteiro) {

        return getOperacoesRoteiro(roteiro).stream()
                .map(RoutingOperation::getRecursoProdutivo)
                .collect(Collectors.toUnmodifiableSet());

    }

    /** Recursos da versão derivados do roteiro canônico da projection. */
    public Set<ProductionResource> getRecursosProdutivos(ProductionVersion versaoProducao) {

        return getRecursosProdutivos(getRoteiroProjetado(versaoProducao));

    }

    /** Inputs obtidos exclusivamente do vetor canônico materializado. */
    public Set<Material> getMateriaisInput(BillOfMaterials listaTecnica) {

        BillOfMaterials listaTecnicaProjetada = getListaTecnicaProjetada(listaTecnica);
        Set<Material> materiaisInput =
                mapaMateriaisInputPorListaTecnicaId.get(listaTecnicaProjetada.getId());
        if (materiaisInput == null) {
            throw new IllegalStateException(
                    "Projected BOM inputs not indexed: " + listaTecnicaProjetada.getId());
        }
        return materiaisInput;

    }

    /**
     * Outputs da lista técnica resolvidos pelo cabeçalho canônico.
     *
     * <p>O Community materializa somente a variante de output único. O método
     * permanece no contrato genérico para que consumidores não naveguem a
     * entidade nem precisem conhecer a implementação concreta.</p>
     */
    public Set<Material> getMateriaisOutput(BillOfMaterials listaTecnica) {

        return getListaTecnicaProjetada(listaTecnica).getMateriaisOutput();

    }

    /** Componentes resolvidos pelo índice da projection. */
    public Set<BillOfMaterialsComponent> getComponentesListaTecnica(BillOfMaterials listaTecnica) {

        BillOfMaterials listaTecnicaProjetada = getListaTecnicaProjetada(listaTecnica);
        Set<BillOfMaterialsComponent> componentes =
                mapaComponentesPorListaTecnicaId.get(listaTecnicaProjetada.getId());
        if (componentes == null) {
            throw new IllegalStateException(
                    "Projected BOM components not indexed: " + listaTecnicaProjetada.getId());
        }
        return componentes;

    }

    /**
     * Unidade do input resolvida no vetor de componentes já materializado.
     * O cálculo operacional não navega pela coleção lazy da entidade.
     */
    public UnitOfMeasure getUnidadeMedidaMaterialInput(
            BillOfMaterials listaTecnica,
            Material materialInput) {

        GlobalParameters parametrosGlobais = conversaoUnidadeMedidaProjection.getParametrosGlobais();
        return getComponentesListaTecnica(listaTecnica).stream()
                .filter(componente -> componente.getMaterialComponente().equals(materialInput))
                .findFirst()
                .map(componente -> componente.getUnidadeMedidaMaterialComponente(parametrosGlobais))
                .orElseThrow(() -> new IllegalStateException(
                        "Projected BOM input not found: " + listaTecnica.getId()
                                + " / " + materialInput.getId()));

    }

    /**
     * Converte uma quantidade de output em consumo de input usando somente o
     * cabeçalho canônico e o índice de componentes da projection.
     */
    public OptionalDouble getQuantidadeInputDeQuantidadeOutput(
            BillOfMaterials listaTecnica,
            Material materialInput,
            UnitOfMeasure unidadeMedidaOutput,
            double quantidadeOutput,
            UnitOfMeasure unidadeMedidaInput) {

        BillOfMaterials listaTecnicaProjetada = getListaTecnicaProjetada(listaTecnica);
        GlobalParameters parametrosGlobais = conversaoUnidadeMedidaProjection.getParametrosGlobais();
        Set<Material> materiaisOutput = getMateriaisOutput(listaTecnicaProjetada);
        if (materiaisOutput.size() != 1) {
            throw new IllegalStateException(
                    "Output material must be explicit when consuming a multiple BOM: "
                            + listaTecnicaProjetada.getId());
        }
        Material materialOutput = materiaisOutput.iterator().next();
        double quantidadeBaseOutput = listaTecnicaProjetada.getQuantidadeBaseOutput(materialOutput)
                * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                        materialOutput,
                        listaTecnicaProjetada.getUnidadeMedidaMaterialOutput(materialOutput, parametrosGlobais),
                        unidadeMedidaOutput);
        if (quantidadeBaseOutput <= 0d) {
            throw new IllegalStateException(
                    "Projected BOM output base quantity must be positive: "
                            + listaTecnicaProjetada.getId());
        }

        double quantidadeInput = getComponentesListaTecnica(listaTecnicaProjetada).stream()
                .filter(componente -> componente.getMaterialComponente().equals(materialInput))
                .mapToDouble(componente -> componente.getQuantidade()
                        * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                                materialInput,
                                componente.getUnidadeMedidaMaterialComponente(parametrosGlobais),
                                unidadeMedidaInput)
                        / quantidadeBaseOutput
                        * quantidadeOutput)
                .sum();
        return quantidadeInput == 0d && quantidadeOutput != 0d
                ? OptionalDouble.empty()
                : OptionalDouble.of(quantidadeInput);

    }

    /** Roteiro da versão resolvido pelo índice canônico. */
    public Routing getRoteiroProjetado(ProductionVersion versaoProducao) {

        return getRoteiroProjetado(versaoProducao.getRoteiro());

    }

    /** Lista técnica da versão resolvida pelo índice canônico. */
    public BillOfMaterials getListaTecnicaProjetada(ProductionVersion versaoProducao) {

        return getListaTecnicaProjetada(versaoProducao.getListaTecnica());

    }

    /** Inputs da versão resolvidos pela lista técnica indexada. */
    public Set<Material> getMateriaisInput(ProductionVersion versaoProducao) {

        return getMateriaisInput(getListaTecnicaProjetada(versaoProducao));

    }

    /** Output simples da versão resolvido pelos dois mestres canônicos. */
    public Set<Material> getMateriaisOutput(ProductionVersion versaoProducao) {

        return getMateriaisOutput(getListaTecnicaProjetada(versaoProducao));

    }

    /**
     * Quantidade-base de um output na unidade solicitada, obtida somente do
     * vetor canônico da lista técnica.
     */
    public double getQuantidadeBaseOutputNaUnidade(
            ProductionVersion versaoProducao,
            Material materialOutput,
            UnitOfMeasure unidadeMedidaTarget) {

        BillOfMaterials listaTecnica = getListaTecnicaProjetada(versaoProducao);
        if (!getMateriaisOutput(listaTecnica).contains(materialOutput)) {
            throw new IllegalStateException(
                    "Output material not projected in BOM: " + materialOutput.getId());
        }
        GlobalParameters parametrosGlobais = conversaoUnidadeMedidaProjection.getParametrosGlobais();
        double quantidadeBaseOutput = listaTecnica.getQuantidadeBaseOutput(materialOutput)
                * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                        materialOutput,
                        listaTecnica.getUnidadeMedidaMaterialOutput(materialOutput, parametrosGlobais),
                        unidadeMedidaTarget);
        if (!Double.isFinite(quantidadeBaseOutput) || quantidadeBaseOutput <= 0d) {
            throw new IllegalStateException(
                    "Projected BOM output base quantity must be finite and positive: "
                            + listaTecnica.getId());
        }
        return quantidadeBaseOutput;

    }

    /**
     * Escala física compartilhada pelo pacote, calculada a partir de um de
     * seus outputs. Todos os filhos devem resolver para a mesma escala.
     */
    public double getEscalaPacote(
            ProductionVersion versaoProducao,
            Material materialOutput,
            UnitOfMeasure unidadeMedidaMaterialOutput,
            double quantidadeMaterialOutput) {

        return quantidadeMaterialOutput / getQuantidadeBaseOutputNaUnidade(
                versaoProducao,
                materialOutput,
                unidadeMedidaMaterialOutput);

    }

    /**
     * Âncora determinística usada exclusivamente nos cálculos compartilhados
     * do pacote. Ela não elimina nem seleciona os demais outputs persistidos.
     */
    public Material getMaterialOutputReferencia(
            ProductionVersion versaoProducao,
            Routing roteiro,
            BillOfMaterials listaTecnica) {

        Set<Material> materiaisOutput;
        if (versaoProducao == null || versaoProducao.isVersaoProducaoInexistente()) {
            // A execução pode combinar roteiro/BOM sem versão cadastrada. Ao
            // persistir a linha, a versão temporária vira ausência/sentinela,
            // mas os dois mestres efetivamente usados permanecem na chave.
            // A sentinela não possui BOM. Resolver pelos índices estes mestres
            // preserva o plano salvo sem buscar uma versão prioritária atual,
            // persistir versão virtual ou navegar associações JPA sob demanda.
            Routing roteiroProjetado = getRoteiroProjetado(roteiro);
            BillOfMaterials listaTecnicaProjetada = getListaTecnicaProjetada(listaTecnica);
            if (!Objects.equals(roteiroProjetado.getLocation(), listaTecnicaProjetada.getLocation())) {
                throw getIncompatibleRoutingAndBomLocationException(roteiroProjetado, listaTecnicaProjetada);
            }
            materiaisOutput = getMateriaisOutput(listaTecnicaProjetada);
            if (!roteiroProjetado.getMateriaisOutput().equals(materiaisOutput)) {
                throw getIncompatibleRoutingAndBomMaterialOutputException(roteiroProjetado, listaTecnicaProjetada);
            }
        } else {
            materiaisOutput = getMateriaisOutput(versaoProducao);
        }
        return materiaisOutput.stream()
                .min(Comparator.comparing(Material::getId))
                .orElseThrow(() -> new IllegalStateException(
                        "Production version has no projected output material"));

    }

    /** Detalhe da versão obtido exclusivamente dos cabeçalhos canônicos. */
    public List<Triplet<Routing, BillOfMaterials, Double>> getDetalhePorVersaoProducao(
            ProductionVersion versaoProducao,
            Material materialReferencia,
            UnitOfMeasure unidadeMedidaMaterialReferencia,
            double quantidadeMaterialReferencia) {

        if (!getMateriaisOutput(versaoProducao).contains(materialReferencia)) {
            throw new IllegalStateException(
                    "Production version does not contain requested output material: "
                            + materialReferencia.getId());
        }
        return List.of(Triplet.with(
                getRoteiroProjetado(versaoProducao),
                getListaTecnicaProjetada(versaoProducao),
                1d));

    }

    /**
     * Consumo de input calculado sobre os componentes indexados. Este método
     * substitui o cálculo didático da entidade nos fluxos operacionais.
     */
    public double getQuantidadeMaterialInputConsumido(
            ProductionVersion versaoProducao,
            Material materialInput,
            UnitOfMeasure unidadeMedidaTargetMaterialInput,
            Material materialOutput,
            UnitOfMeasure unidadeMedidaMaterialOutput,
            double quantidadeMaterialOutput) {

        BillOfMaterials listaTecnica = getListaTecnicaProjetada(versaoProducao);
        GlobalParameters parametrosGlobais = conversaoUnidadeMedidaProjection.getParametrosGlobais();
        double quantidadeBaseOutput = listaTecnica.getQuantidadeBaseOutput(materialOutput)
                * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                        materialOutput,
                        listaTecnica.getUnidadeMedidaMaterialOutput(materialOutput, parametrosGlobais),
                        unidadeMedidaMaterialOutput);
        if (quantidadeBaseOutput <= 0d) {
            throw new IllegalStateException(
                    "Projected BOM output base quantity must be positive: "
                            + listaTecnica.getId());
        }

        return getComponentesListaTecnica(listaTecnica).stream()
                .filter(componente -> componente.getMaterialComponente().equals(materialInput))
                .mapToDouble(componente -> componente.getQuantidade()
                        * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                                materialInput,
                                componente.getUnidadeMedidaMaterialComponente(parametrosGlobais),
                                unidadeMedidaTargetMaterialInput)
                        / quantidadeBaseOutput
                        * quantidadeMaterialOutput)
                .sum();

    }

    /**
     * Calcula capacidade por pacote. Para múltiplos outputs a quantidade de
     * qualquer filho é convertida primeiro na escala única da execução, para
     * que capacidade não seja repetida por linha material.
     */
    public Map<ProductionResource, Double> getConsumoCapacidadePorVersaoProducao(
            ProductionVersion versaoProducao,
            Routing roteiro,
            BillOfMaterials listaTecnica,
            Material materialOutput,
            UnitOfMeasure unidadeMedidaMaterialOutput,
            double quantidadeMaterialOutput,
            SupplyPlanExecutionProfile.TipoCapacidadeProdutiva tipoCapacidadeProdutiva) {

        Routing roteiroProjetado = getRoteiroProjetado(roteiro);
        if (!versaoProducao.isProducaoMultipla()) {
            return getConsumoCapacidadePorRecursoProdutivoEmHorasOuQuantidade(
                    roteiroProjetado,
                    quantidadeMaterialOutput,
                    unidadeMedidaMaterialOutput,
                    tipoCapacidadeProdutiva);
        }

        double escalaPacote = getEscalaPacote(
                versaoProducao,
                materialOutput,
                unidadeMedidaMaterialOutput,
                quantidadeMaterialOutput);
        Map<ProductionResource, Double> consumoPorRecurso = new HashMap<>();
        for (RoutingOperation operacao : getOperacoesRoteiro(roteiroProjetado)) {
            ProductionResource recursoProdutivo = operacao.getRecursoProdutivo();
            double consumo = tipoCapacidadeProdutiva
                    == SupplyPlanExecutionProfile.TipoCapacidadeProdutiva.QUANTIDADE_POR_UOM
                    ? escalaPacote * roteiroProjetado.getQuantidadeBase()
                    : escalaPacote * operacao.getHorasPorQuantidadeBase()
                            / recursoProdutivo.getEficiencia();
            consumoPorRecurso.merge(recursoProdutivo, consumo, Double::sum);
        }
        return consumoPorRecurso;

    }

    /** Output singular validado entre os dois mestres canônicos. */
    public Material getMaterialOutputProjetado(Routing roteiro, BillOfMaterials listaTecnica) {

        Routing roteiroProjetado = getRoteiroProjetado(roteiro);
        BillOfMaterials listaTecnicaProjetada = getListaTecnicaProjetada(listaTecnica);
        if (!roteiroProjetado.getMaterialOutput().equals(
                listaTecnicaProjetada.getMaterialOutput())) {
            throw new IllegalStateException(
                    "Routing " + roteiroProjetado.getId()
                            + " and BOM " + listaTecnicaProjetada.getId()
                            + " have different output materials");
        }
        return roteiroProjetado.getMaterialOutput();

    }

    /**
     * Recupera roteiro populado por id quando o caller ja sabe que ele deve
     * existir na projection.
     *
     * <p>Os calculos de capacidade usam esta rota para evitar lazy loading e
     * precisam falhar com mensagem clara se a projection foi montada sem o
     * roteiro solicitado.</p>
     */
    /**
     * Recupera lista técnica populada por id para caches internos de input.
     */
        public Set<TransportationLane> getLinhasTransporte(SupplyNetworkVersion versaoMalha) {
        return mapaLinhaTransporteSetPorVersaoMalha
                .getOrDefault(versaoMalha, new HashSet<>());
    }
    public Set<TransportationLane> getLinhasTransporte(
            SupplyNetworkVersion versaoMalha,
            @Nullable Collection<Location> possiveisLocationsOrigem,
            @Nullable Collection<Location> possiveisLocationsDestino) {

        return mapaLinhaTransporteSetPorVersaoMalha
                .getOrDefault(versaoMalha, new HashSet<>())
                .stream()
                .filter(linhaTransporte -> possiveisLocationsDestino == null || possiveisLocationsDestino.contains(linhaTransporte.getLocationDestino()))
                .filter(linhaTransporte -> possiveisLocationsOrigem == null || possiveisLocationsOrigem.contains(linhaTransporte.getLocationOrigem()))
                .collect(Collectors.toSet());

    }

    public Set<TransportationLane> getLinhasTransporteAtivas(
            SupplyNetworkVersion versaoMalha,
            @Nullable Collection<Location> possiveisLocationsOrigem,
            @Nullable Collection<Location> possiveisLocationsDestino) {

        return mapaLinhaTransporteInboundAtivaSetPorLocation
                .getOrDefault(versaoMalha, new HashMap<>())
                .entrySet().stream()
                .filter(entry -> possiveisLocationsDestino == null || possiveisLocationsDestino.contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .filter(linhaTransporte -> possiveisLocationsOrigem == null || possiveisLocationsOrigem.contains(linhaTransporte.getLocationOrigem()))
                .collect(Collectors.toSet());

    }
    public Optional<Integer> getLeadTimeDiasEntreOrigemDestinoParaMaterial(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto) {
        
        Optional<TransportationLane> optionalLinhaTransporte = getLinhaTransporteEntreOrigemEDestino(versaoMalha, locationOrigem, locationDestino);
        
        return optionalLinhaTransporte
                .flatMap(linhaTransporte -> getParametrosLinhaTransporte(
                        linhaTransporte, material, dataReferenciaParaStatusProduto))
                .map(parametrosLinhaTransporte -> parametrosLinhaTransporte.leadTimeDias);
        
    }
    public Optional<Integer> getLeadTimePeriodosEntreOrigemDestinoParaMaterial(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            Calendario calendario,
            LocalDateTime dataReferenciaParaStatusProduto) {
        
        Optional<Integer> optionalLeadTimeDias = getLeadTimeDiasEntreOrigemDestinoParaMaterial(versaoMalha, locationOrigem, locationDestino, material, dataReferenciaParaStatusProduto);
        
        return optionalLeadTimeDias
                .map(leadTimeDias -> (int) Math.floor(calendario.converteDiasParaPeriodosCalendario(
                        leadTimeDias, calendario.getPosicaoPeriodo(dataReferenciaParaStatusProduto))));
        
    }

    public UnitOfMeasure getUnidadeMedidaLoteMinimoMultiploTransporte(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            @Nullable LocalDateTime dataReferenciaParaStatusProduto) {

        Optional<TransportationLane> optionalLinhaTransporte = getLinhaTransporteEntreOrigemEDestino(versaoMalha, locationOrigem, locationDestino);
        
        return optionalLinhaTransporte
                .map(linhaTransporte -> getParametrosLinhaTransporte(
                        linhaTransporte, material, dataReferenciaParaStatusProduto)
                        .map(parametrosLinhaTransporte -> parametrosLinhaTransporte.unidadeMedidaLoteMinimoMultiploTransporte)
                        .orElseGet(() -> getCadastroEParametrosProjection().getSNPUnidadeMedidaPadrao(
                                material, locationDestino)))
                .orElse(null);
        
    }
    
    public OptionalDouble getLoteMinimoTransporte(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto) {
        
        Optional<TransportationLane> optionalLinhaTransporte = getLinhaTransporteEntreOrigemEDestino(versaoMalha, locationOrigem, locationDestino);
        
        return optionalLinhaTransporte
                .flatMap(linhaTransporte -> getParametrosLinhaTransporte(
                        linhaTransporte, material, dataReferenciaParaStatusProduto))
                .stream()
                .mapToDouble(parametrosLinhaTransporte -> parametrosLinhaTransporte.loteMinimoTransporte)
                .findAny();

    }

    public OptionalDouble getMultiploTransporte(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto) {
        
        Optional<TransportationLane> optionalLinhaTransporte = getLinhaTransporteEntreOrigemEDestino(versaoMalha, locationOrigem, locationDestino);
        
        return optionalLinhaTransporte
                .flatMap(linhaTransporte -> getParametrosLinhaTransporte(
                        linhaTransporte, material, dataReferenciaParaStatusProduto))
                .map(parametrosLinhaTransporte -> parametrosLinhaTransporte.multiploTransporte)
                .orElse(OptionalDouble.empty());

    }
    
    public OptionalDouble getMultiploTransporteNaUnidadeTarget(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            UnitOfMeasure unidadeMedidaTarget,
            LocalDateTime dataReferenciaParaStatusProduto) throws UnitOfMeasureConversionException {
        
        OptionalDouble multiploNaUnidadeOriginal = getMultiploTransporte(versaoMalha, locationOrigem, locationDestino, material, dataReferenciaParaStatusProduto);
        
        if (!multiploNaUnidadeOriginal.isPresent()) return OptionalDouble.empty();
        
        UnitOfMeasure unidadeMedidaOriginal = getUnidadeMedidaLoteMinimoMultiploTransporte(versaoMalha, locationOrigem, locationDestino, material, dataReferenciaParaStatusProduto);
        
        return OptionalDouble.of(multiploNaUnidadeOriginal.getAsDouble() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(material, unidadeMedidaOriginal, unidadeMedidaTarget));
        
    }
    
    public OptionalDouble getLoteMinimoTransporteNaUnidadeTarget(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            UnitOfMeasure unidadeMedidaTarget,
            LocalDateTime dataReferenciaParaStatusProduto) throws UnitOfMeasureConversionException {
        
        OptionalDouble loteMinimoNaUnidadeOriginal = getLoteMinimoTransporte(versaoMalha, locationOrigem, locationDestino, material, dataReferenciaParaStatusProduto);
        
        if (!loteMinimoNaUnidadeOriginal.isPresent()) return OptionalDouble.empty();
        
        UnitOfMeasure unidadeMedidaOriginal = getUnidadeMedidaLoteMinimoMultiploTransporte(versaoMalha, locationOrigem, locationDestino, material, dataReferenciaParaStatusProduto);
        
        return OptionalDouble.of(loteMinimoNaUnidadeOriginal.getAsDouble() * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(material, unidadeMedidaOriginal, unidadeMedidaTarget));
        
    }
    
    public Optional<Integer> getPrioridadeLinhaTransporteEntreOrigemDestinoParaMaterial(
            SupplyNetworkVersion versaoMalha,
            Location locationOrigem, 
            Location locationDestino, 
            Material material,
            LocalDateTime dataReferenciaParaStatusProduto) {
        
        Optional<TransportationLane> optionalLinhaTransporte = getLinhaTransporteEntreOrigemEDestino(versaoMalha, locationOrigem, locationDestino);
        
        return optionalLinhaTransporte
                .flatMap(linhaTransporte -> getParametrosLinhaTransporte(
                        linhaTransporte, material, dataReferenciaParaStatusProduto))
                .map(parametrosLinhaTransporte -> parametrosLinhaTransporte.prioridade);
        
    }
    
    /**
     * varre todas as operações do roteiro e retorna o menor throughput
     * @param calendario
     * @param roteiro
     * @return quantidade produzida / periodo
     */
    public double getQuantidadeMinimaRoteiroPorPeriodo(Calendario calendario, int posicaoPeriodo, Routing roteiro) {
        
        GlobalParameters parametrosGlobais = getCadastroEParametrosProjection().getParametrosGlobais();
        UnitOfMeasure unidadeMedidaPadrao = getCadastroEParametrosProjection().getSNPUnidadeMedidaPadrao(
                roteiro.getMaterialOutput(), roteiro.getLocation());
        
        double quantidadePorHoraMinimo = getOperacoesRoteiro(roteiro).stream()
                .mapToDouble(operacao -> roteiro.getQuantidadeBase()
                        * getConversaoUnidadeMedidaProjection().getConversaoParaUnidadeDestino(
                                roteiro.getMaterialOutput(), 
                                roteiro.getUnidadeMedidaQuantidadeBase(parametrosGlobais),
                                unidadeMedidaPadrao)
                        / operacao.getHorasPorQuantidadeBase())
                .min()
                .orElse(0D);
        
        double numeroHorasPorPeriodo = calendario.getNumeroPeriodosNoBucketReferencia(posicaoPeriodo, Constantes.TamanhoBucket.HORARIO);
        
        return quantidadePorHoraMinimo * numeroHorasPorPeriodo;
        
    }

    /**
     * Materializa a produção de todos os outputs de uma versão para o período.
     *
     * <p>Para a versão simples preserva exatamente a fórmula histórica. Para
     * um pacote múltiplo, a capacidade define o número de execuções do
     * roteiro, e a lista técnica converte cada execução na quantidade-base de
     * cada material filho. Assim, não se soma capacidade por output.</p>
     */
    public Map<Material, Double> getQuantidadeOutputVersaoProducaoPorPeriodo(
            Calendario calendario,
            int posicaoPeriodo,
            ProductionVersion versaoProducao) {

        Routing roteiro = getRoteiroProjetado(versaoProducao);
        BillOfMaterials listaTecnica = getListaTecnicaProjetada(versaoProducao);
        Set<Material> materiaisOutput = getMateriaisOutput(versaoProducao);
        if (materiaisOutput.size() == 1) {
            Material materialOutput = materiaisOutput.iterator().next();
            return Map.of(materialOutput, getQuantidadeMinimaRoteiroPorPeriodo(
                    calendario,
                    posicaoPeriodo,
                    roteiro));
        }

        double horasNoPeriodo = calendario.getNumeroPeriodosNoBucketReferencia(
                posicaoPeriodo,
                Constantes.TamanhoBucket.HORARIO);
        double numeroExecucoes = getOperacoesRoteiro(roteiro).stream()
                .mapToDouble(operacao -> horasNoPeriodo / operacao.getHorasPorQuantidadeBase())
                .min()
                .orElse(0d);
        GlobalParameters parametrosGlobais = getCadastroEParametrosProjection().getParametrosGlobais();
        Map<Material, Double> quantidadePorOutput = new HashMap<>();
        for (Material materialOutput : materiaisOutput) {
            UnitOfMeasure unidadeMedidaOutput = listaTecnica.getUnidadeMedidaMaterialOutput(
                    materialOutput,
                    parametrosGlobais);
            UnitOfMeasure unidadeMedidaPlano = getCadastroEParametrosProjection()
                    .getSNPUnidadeMedidaPadrao(materialOutput, roteiro.getLocation());
            double quantidade = numeroExecucoes
                    * listaTecnica.getQuantidadeBaseOutput(materialOutput)
                    * conversaoUnidadeMedidaProjection.getConversaoParaUnidadeDestino(
                            materialOutput,
                            unidadeMedidaOutput,
                            unidadeMedidaPlano);
            quantidadePorOutput.put(materialOutput, quantidade);
        }
        return quantidadePorOutput;

    }
    public List<ProductionVersion> getVersoesProducaoSimplesViaveis(
            Location location, 
            Material material,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        return mapaVersaoProducaoViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>())
                .stream()
                .filter(versaoProducao -> !versaoProducao.isProducaoMultipla())
                .filter(x -> possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(getMateriaisInput(x)))
                .collect(Collectors.toList());
                
    }
    
    public ProductionResource getRecursoProdutivoPersistido(String recursoProdutivoId) {
        return mapaRecursosProdutivos.get(recursoProdutivoId);
    }
    
    public Set<ProductionVersion> getTodasVersoesProducao(
            Location location, Material material,
            boolean consideraVersoesProducaoParalelas,
            @Nullable Collection<Material> possiveisMateriaisInput) {
        
        return mapaVersaoProducaoSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>())
                .stream()
                .filter(versaoProducao -> isVersaoProducaoDisponivel(versaoProducao, consideraVersoesProducaoParalelas))
                .filter(versaoProducao -> possiveisMateriaisInput == null
                        || possiveisMateriaisInput.containsAll(
                        getMateriaisInput(versaoProducao)))
                .collect(Collectors.toSet());
        
    }
    
    public boolean verificaSeRoteiroEViavel(Routing roteiro) {
        
        Location location = roteiro.getLocation();

        return roteiro.getMateriaisOutput().stream().allMatch(material -> mapaRoteiroViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>())
                .contains(roteiro));
        
    }
    
    public boolean verificaSeListaTecnicaEViavel(BillOfMaterials listaTecnica) {
        Location location = listaTecnica.getLocation();

        return listaTecnica.getMateriaisOutput().stream().allMatch(material -> mapaListaTecnicaViavelSetPorLocationMaterial
                .getOrDefault(location, new HashMap<>())
                .getOrDefault(material, new HashSet<>())
                .contains(listaTecnica));
        
    }
    
    public Optional<SupplyNetworkVersion> getVersaoMalhaDeId(String versaoMalhaId) {
        return Optional.ofNullable(mapaVersaoMalhaPorId.get(versaoMalhaId));
    }
    
    public Set<Location> getLocationsDestinoFinaisAPartirDeMaterialLocation(SupplyNetworkVersion versaoMalha, Location location, Material material, LocalDateTime dataReferenciaParaStatusMaterial) {
        
        Set<Location> locationsDestinoImediatos = getLocationDestinoPrioritarioSet(versaoMalha, location, material, dataReferenciaParaStatusMaterial, null);
        if (locationsDestinoImediatos.isEmpty()) return Set.of(location);
        
        Set<Location> locationSet = new HashSet<>();
        for (Location locationDestino : locationsDestinoImediatos) {
            locationSet.addAll(getLocationsDestinoFinaisAPartirDeMaterialLocation(versaoMalha, locationDestino, material, dataReferenciaParaStatusMaterial));
        }
        
        return locationSet;
        
    }

    public Set<SupplyNetworkVersion> getTodasVersoesMalha() {
        return new HashSet<>(mapaVersaoMalhaPorId.values());
    }

    public Set<TransportationLaneMaterial> getLinhasTransporteProdutoAtivasInbound(SupplyNetworkVersion versaoMalha, Location locationDestino, @Nullable Collection<Location> possiveisLocationsOrigem) {
        List<TransportationLane> linhasTransporteInbound = getLinhasTransporteAtivasInboundOrdenadasPorPrioridade(versaoMalha, locationDestino, possiveisLocationsOrigem);
        Map<TransportationLane, Map<Material, TransportationLaneMaterial>> subMapa = mapaLinhaTransporteProdutoPorLinhaTransporteEProduto.get(versaoMalha);
        return linhasTransporteInbound
                .parallelStream()
                .flatMap(linhaTransporteInbound -> subMapa
                        .getOrDefault(linhaTransporteInbound, new HashMap<>())
                        .values()
                        .stream())
                .collect(Collectors.toSet());
    }

    public Optional<TransportationLaneMaterial> getLinhaTransporteProduto(SupplyNetworkVersion versaoMalha, TransportationLane linhaTransporte, Material material) {
        return FuncoesMap.getElementoDeNestedMap(
                mapaLinhaTransporteProdutoPorLinhaTransporteEProduto,
                TransportationLaneMaterial.class,
                versaoMalha, linhaTransporte, material);
    }
    

    /**
     * Build the available alternatives for this network. A persisted routing/BOM
     * pair owns the combination even when the version is disabled, preventing
     * accidental reactivation through an anonymous production alternative.
     */
    void indexProductionVersions(Set<Location> eligibleLocations) {

        Set<ProductionVersion> versaoProducaoAbstractSet = new LinkedHashSet<>(productionMasterDataProjection.versions);
        record Combination(Location location, Routing routing, BillOfMaterials bill) {}
        Set<Combination> persisted = new HashSet<>();
        for (ProductionVersion version : versaoProducaoAbstractSet) {
            persisted.add(new Combination(version.getLocation(), version.getRoteiro(), version.getListaTecnica()));
        }

        mapaVersaoProducaoViavelSetPorLocationMaterial = new HashMap<>();
        mapaVersaoProducaoSetPorLocationMaterial = new HashMap<>();
        mapaVersaoProducaoViavelPrioritariaPorLocationProduto = new HashMap<>();
        mapaVersaoProducaoViavelSetPorRecursoProdutivo = new HashMap<>();

        // VERSOES PRODUCAO TEMPORARIAS (COMBINACOES ROTEIRO/LT VALIDAS MAS SEM VERSAO DEFINIDA. 1 ROTEIRO + 1 LT) -------------------
        Set<ProductionVersion> versaoProducaoTemporariaSet = new HashSet<>();
        for (Location location : eligibleLocations) {
            // Traverse existing routing outputs instead of the entire location x material product.
            for (Material material : mapaRoteiroViavelSetPorLocationMaterial.getOrDefault(location, Map.of()).keySet()) {
                Set<Routing> roteiros = mapaRoteiroViavelSetPorLocationMaterial.get(location).get(material);
                Set<BillOfMaterials> listasTecnicas = mapaListaTecnicaViavelSetPorLocationMaterial
                        .getOrDefault(location, Map.of()).getOrDefault(material, Set.of());
                for (Routing roteiro : roteiros) {
                    if (!roteiro.getHabilitadoParaUsoSemVersaoProducao()) continue;
                    for (BillOfMaterials listaTecnica : listasTecnicas) {
                        if (!listaTecnica.getHabilitadoParaUsoSemVersaoProducao()) continue;
                        // somente se adiciona um roteiro temporário se não houver uma versão de produção com a combinação roteiro / LT
                        if (!persisted.contains(new Combination(location, roteiro, listaTecnica))) {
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
            Set<Material> materiaisOutput = getMateriaisOutput(versaoProducaoAbstract);
            for (Material materialOutput : materiaisOutput) {
                FuncoesMap.getOrAddElementoDeNestedMap(
                        mapaVersaoProducaoSetPorLocationMaterial,
                        Set.class,
                        () -> new HashSet<>(),
                        location, materialOutput)
                        .add(versaoProducaoAbstract);
            }

            // insere as versões de produção viáveis nos respectivos mapas
            if (!eligibleLocations.contains(location) || !isVersaoProducaoAtiva(versaoProducaoAbstract)) continue;

            /*
             * O Community valida seus mestres simples pelas referências
             * canônicas. Especializações de múltiplos outputs pertencem ao
             * Enterprise e não alteram este contrato base.
             */
            Routing roteiro = getRoteiroProjetado(
                    versaoProducaoAbstract);
            BillOfMaterials listaTecnica = getListaTecnicaProjetada(
                    versaoProducaoAbstract);
            boolean possuiRoteiroInviavel =
                    !verificaSeRoteiroEViavel(roteiro);
            boolean possuiListaTecnicaInviavel =
                    !verificaSeListaTecnicaEViavel(listaTecnica);

            if (possuiRoteiroInviavel || possuiListaTecnicaInviavel) continue;

            for (Material materialOutput : materiaisOutput) {
                FuncoesMap.getOrAddElementoDeNestedMap(
                        mapaVersaoProducaoViavelSetPorLocationMaterial,
                        Set.class,
                        () -> new HashSet<>(),
                        location, materialOutput)
                        .add(versaoProducaoAbstract);
            }

            for (ProductionResource recursoProdutivo :
                    getRecursosProdutivos(roteiro)) {
                mapaVersaoProducaoViavelSetPorRecursoProdutivo
                        .computeIfAbsent(recursoProdutivo, x -> new HashSet<>())
                        .add(versaoProducaoAbstract);
            }

        }

        // MAPA COM VERSAO PRODUCAO MAIS PRIORITARIA
        FuncoesMap.flattenMapToKeyListAndValueStream(mapaVersaoProducaoViavelSetPorLocationMaterial)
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
                            mapaVersaoProducaoViavelPrioritariaPorLocationProduto,
                            location, produto);
                });

    }

}
