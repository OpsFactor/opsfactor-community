package com.opsfactor.community.capability.configuration.user.projection;

import com.opsfactor.community.capability.configuration.user.domain.ConfiguredView;
import com.opsfactor.community.capability.configuration.user.domain.ConfiguredViewCharacteristicFilter;
import com.opsfactor.community.capability.configuration.user.domain.ConfiguredView.TipoView;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.parametros.CadastroEParametrosProjection;
import com.opsfactor.community.capability.masterdata.demand.dfu.projection.FiltroDFUProjection;
import com.opsfactor.community.capability.planningbook.domain.PlanningBookDfuScope;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureInterface;
import com.opsfactor.community.capability.planningbook.keyfigure.domain.KeyFigureStandardEnum;
import com.opsfactor.community.capability.configuration.user.repository.ConfiguredViewRepository;
import com.opsfactor.community.capability.planningbook.keyfigure.service.KeyFigureService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.Nullable;
import jakarta.persistence.NoResultException;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

/**
 * Factory da projection de User View usada pelo Planning Book Community.
 *
 * <p>O Community sempre trabalha no nivel material/location. Por isso esta
 * factory nao materializa filtros, colunas ou agrupamentos por caracteristicas
 * dinamicas. A selecao persistida de key figures standard e carregada depois,
 * uma vez por abertura, pela KeyFigureProjectionFactory; key figures
 * privadas/customizadas continuam pertencendo ao Enterprise.</p>
 *
 * <p>Filtros ad-hoc de DFU continuam permitidos porque sao criados pelo proprio
 * fluxo Community, por exemplo para esconder combinacoes sem venda historica.
 * Esses filtros nao sao configuracoes persistidas pelo usuario e nao dependem
 * de estruturas Enterprise.</p>
 */
@Slf4j
@Component
public class ConfiguredViewProjectionFactory {

    /**
     * Repository de views persistidas por usuario/nome/tipo. A factory usa a
     * entidade como envelope de compatibilidade; filtros e agrupamentos
     * permanecem bloqueados no Community. A selecao de key figures standard
     * e resolvida em lote na abertura do Planning Book, fora desta factory.
     */
    @Autowired
    private ConfiguredViewRepository configuredViewRepository;

    /**
     * Monta a projection de uma view ja carregada, sem filtro ad-hoc de DFU.
     */
    public ConfiguredViewProjection getConfiguredViewProjection(
            ConfiguredView configuredView, 
            CadastroEParametrosProjection cadastroEParametrosProjection) {
        
        return getConfiguredViewProjection(
                configuredView,
                cadastroEParametrosProjection,
                null);
        
    }
    
    /**
     * Resolve a view persistida por chave e monta a projection aplicando um
     * filtro ad-hoc de DFU criado pelo proprio fluxo Community.
     */
    public ConfiguredViewProjection getConfiguredViewProjection(
            String userId, String nomeView, TipoView tipoView, 
            CadastroEParametrosProjection cadastroEParametrosProjection,
            BiFunction<Material,Location,Boolean> filtrosAdicionaisDfus) {

        ConfiguredView configuredView = resolveConfiguredViewObrigatoria(
                userId,
                nomeView,
                tipoView);
        
        return getConfiguredViewProjection(
                configuredView,
                cadastroEParametrosProjection,
                filtrosAdicionaisDfus);
        
    }
    
    /**
     * Resolve a view persistida por chave e monta a projection sem filtros
     * ad-hoc adicionais.
     */
    public ConfiguredViewProjection getConfiguredViewProjection(
            String userId, String nomeView, TipoView tipoView, 
            CadastroEParametrosProjection cadastroEParametrosProjection) {

        ConfiguredView configuredView = resolveConfiguredViewObrigatoria(
                userId,
                nomeView,
                tipoView);
        
        return getConfiguredViewProjection(
                configuredView,
                cadastroEParametrosProjection,
                null);
        
    }
    
    /**
     * Monta a projection operacional da view para o Planning Book Community.
     */
    public ConfiguredViewProjection getConfiguredViewProjection(
            ConfiguredView configuredView,
            CadastroEParametrosProjection cadastroEParametrosProjection,
            @Nullable BiFunction<Material,Location,Boolean> filtrosAdicionaisDfus) {

        validaConfiguredViewProjectionInputsCommunity(
                configuredView,
                cadastroEParametrosProjection);
        
        ConfiguredViewProjection configuredViewProjection = new ConfiguredViewProjection();
        configuredViewProjection.setConfiguredView(configuredView);
        configuredViewProjection.setCadastroEParametrosProjection(cadastroEParametrosProjection);

        /*
         * MATERIAIS E LOCATIONS FILTRADOS
         *
         * A view parte dos materiais e locations ativos da projection central.
         * Filtros por atributos públicos são avaliados nessa fotografia em
         * memória; não há consulta por linha nem estrutura de agrupamento.
         */
        Set<Material> materiaisFiltrados = new HashSet<>(cadastroEParametrosProjection.getMateriaisAtivos());

        Set<Location> locationsFiltradas = new HashSet<>(cadastroEParametrosProjection.getLocationsAtivas());

        /*
         * A edição Community permite restringir a view diretamente pelas
         * chaves funcionais de material e location. Lista vazia mantém todo o
         * conjunto ativo; características, agrupamentos e filtros DFU
         * dinâmicos continuam fora deste caminho.
         */
        aplicaFiltrosIdCommunity(
                configuredView,
                materiaisFiltrados,
                locationsFiltradas);
        aplicaFiltrosCaracteristicasCommunity(
                configuredView,
                materiaisFiltrados,
                locationsFiltradas,
                cadastroEParametrosProjection);
        
        // Aplica apenas filtros ad-hoc de DFU criados pelo proprio fluxo
        // Community, como esconder DFUs sem faturamento historico. Filtros
        // diretos por caracteristica material-location/DFU sao Enterprise e
        // nao entram na ConfiguredViewProjection Community.
        aplicaFiltrosMaterialLocationEmMateriaisFiltradosELocationsFiltradasECriaDFUProjection(
                materiaisFiltrados,
                locationsFiltradas,
                configuredViewProjection,
                cadastroEParametrosProjection,
                filtrosAdicionaisDfus);
                
        /*
         * O Planning Book Community sempre abre a view no menor nivel
         * material/location. Portanto a projection carrega um unico escopo com
         * todos os materiais e locations filtrados; a abertura em linhas DFU e
         * feita depois pelo PlanningBookService.
         */
        configuredViewProjection.setPlanningBookDfuScopes(new HashSet<>());
        configuredViewProjection.getPlanningBookDfuScopes().add(PlanningBookDfuScope.deMateriaisELocations(
                materiaisFiltrados,
                locationsFiltradas));
        
        // A selecao/ordenacao persistida e carregada em lote na abertura pela
        // KeyFigureProjectionFactory. Esta lista inicialmente vazia aciona o
        // catalogo padrao caso a view nao possua uma fotografia persistida.
        configuredViewProjection.keyFiguresOrdenadasParaExibicao = new ArrayList<>();

        // ESPECÍFICO PARA DEMAND PLANNING ------------------------------------------------------------
        if (configuredView.getTipoView().equals(TipoView.DEMANDPLANNINGBOOK)) {
            configuraDemandPlanningBookProjection(configuredViewProjection);
        }
         
        return configuredViewProjection;
    }

    /**
     * Configura a Key Figure que recebe ajustes no Planning Book de Demand
     * Planning.
     *
     * <p>O Community fixa {@code Demand Adjustment}. O hook permite que o
     * overlay Enterprise resolva uma etapa de workflow a partir dos escalares
     * compartilhados da ConfiguredView, sem copiar a montagem integral da
     * projection nem criar relacao JPA para entidades privadas.</p>
     */
    protected void configuraDemandPlanningBookProjection(
            ConfiguredViewProjection configuredViewProjection) {

        KeyFigureInterface keyFigureAjusteDemandaTotal =
                KeyFigureService.getKeyFigureStandardDeKeyFigureStandardEnum(KeyFigureStandardEnum.AJUSTE_DEMANDA);
        configuredViewProjection.setKeyFigureAjusteDemandaTotal(keyFigureAjusteDemandaTotal);

    }

    /**
     * Resolve a entidade persistida de view por chave funcional.
     *
     * <p>View inexistente segue erro funcional (`NoResultException`). Retorno
     * nulo do repository no lugar de `Optional` indica contrato quebrado e deve
     * falhar antes de montar projection material/location ou aplicar filtros
     * ad-hoc.</p>
     */
    private ConfiguredView resolveConfiguredViewObrigatoria(
            String userId,
            String nomeView,
            TipoView tipoView) {

        if (tipoView == null) {
            throw new IllegalArgumentException(
                    "Configured view type is required for Planning Book projection.");
        }

        Optional<ConfiguredView> configuredViewOptional =
                configuredViewRepository.findByConfiguredViewCompositeKeyUserIdAndConfiguredViewCompositeKeyNomeViewAndConfiguredViewCompositeKeyTipoView(
                        userId,
                        nomeView,
                        tipoView);
        if (configuredViewOptional == null) {
            throw new IllegalStateException(
                    "Configured View repository returned null Optional for user "
                            + userId
                            + ", view "
                            + nomeView
                            + " and type "
                            + tipoView
                            + ".");
        }

        return configuredViewOptional.orElseThrow(() -> new NoResultException(
                "No configured view found for user "
                        + userId
                        + ", view "
                        + nomeView
                        + " for "
                        + tipoView));

    }

    /**
     * Valida os snapshots usados na materializacao da view Community.
     *
     * <p>A factory parte da projection central de parametros/master data para
     * abrir o Planning Book em material/location. Se `ConfiguredView` ou
     * `CadastroEParametrosProjection` vierem incompletos, falhamos antes de
     * acessar sets ativos, tipo da view ou key figures padrao.</p>
     */
    private void validaConfiguredViewProjectionInputsCommunity(
            ConfiguredView configuredView,
            CadastroEParametrosProjection cadastroEParametrosProjection) {

        if (configuredView == null) {
            throw new IllegalArgumentException(
                    "Configured view is required for Planning Book projection.");
        }
        if (configuredView.getConfiguredViewCompositeKey() == null) {
            throw new IllegalArgumentException(
                    "Configured view primary key is required for Planning Book projection.");
        }
        if (configuredView.getTipoView() == null) {
            throw new IllegalArgumentException(
                    "Configured view type is required for Planning Book projection.");
        }
        if (cadastroEParametrosProjection == null) {
            throw new IllegalArgumentException(
                    "Cluster and parameters projection is required for Planning Book projection.");
        }
        if (cadastroEParametrosProjection.getMaterialSet() == null) {
            throw new IllegalArgumentException(
                    "Material snapshot is required in cluster and parameters projection for Planning Book projection.");
        }
        if (cadastroEParametrosProjection.getLocationSet() == null) {
            throw new IllegalArgumentException(
                    "Location snapshot is required in cluster and parameters projection for Planning Book projection.");
        }
        validaMaterialSnapshotPlanningBookCommunity(cadastroEParametrosProjection.getMaterialSet());
        validaLocationSnapshotPlanningBookCommunity(cadastroEParametrosProjection.getLocationSet());

    }

    /**
     * Valida a fotografia de materiais antes de aplicar filtros de ativo.
     *
     * <p>A projection central normalmente ja vem da
     * `CadastroEParametrosProjectionFactory`, que valida ids e duplicidades. A
     * factory de view, entretanto, tambem possui entry point direto para testes,
     * overlays e callers que ja tenham uma projection em maos. Esta guarda
     * evita NPE em `Produto.filtraMaterialSetAtivos(...)` e impede escopo de
     * Planning Book com chave funcional ambigua.</p>
     */
    private void validaMaterialSnapshotPlanningBookCommunity(
            Set<Material> materiais) {

        Set<String> materialIds = new HashSet<>();
        int index = 0;
        for (Material material : materiais) {
            if (material == null) {
                throw new IllegalArgumentException(
                        "Material at index " + index + " is required in cluster and parameters projection for Planning Book projection.");
            }
            if (material.getId() == null || material.getId().isBlank()) {
                throw new IllegalArgumentException(
                        "Material id is required in cluster and parameters projection for Planning Book projection.");
            }
            if (!materialIds.add(material.getId())) {
                throw new IllegalArgumentException(
                        "Duplicate material id " + material.getId() + " found in cluster and parameters projection for Planning Book projection.");
            }
            index++;
        }

    }

    /**
     * Valida a fotografia de locations antes de aplicar filtros de ativo.
     */
    private void validaLocationSnapshotPlanningBookCommunity(
            Set<Location> locations) {

        Set<String> locationIds = new HashSet<>();
        int index = 0;
        for (Location location : locations) {
            if (location == null) {
                throw new IllegalArgumentException(
                        "Location at index " + index + " is required in cluster and parameters projection for Planning Book projection.");
            }
            if (location.getId() == null || location.getId().isBlank()) {
                throw new IllegalArgumentException(
                        "Location id is required in cluster and parameters projection for Planning Book projection.");
            }
            if (!locationIds.add(location.getId())) {
                throw new IllegalArgumentException(
                        "Duplicate location id " + location.getId() + " found in cluster and parameters projection for Planning Book projection.");
            }
            index++;
        }

    }

    /** Aplica os filtros persistidos sem criar consultas nem estruturas Enterprise. */
    private void aplicaFiltrosIdCommunity(
            ConfiguredView configuredView,
            Set<Material> materiaisFiltrados,
            Set<Location> locationsFiltradas) {

        Set<String> materialIdFilterSet = getIdFilterSet(
                configuredView.getMaterialIdFilterSet(),
                "material");
        Set<String> locationIdFilterSet = getIdFilterSet(
                configuredView.getLocationIdFilterSet(),
                "location");

        if (!materialIdFilterSet.isEmpty()) {
            materiaisFiltrados.removeIf(material -> !materialIdFilterSet.contains(material.getId()));
        }
        if (!locationIdFilterSet.isEmpty()) {
            locationsFiltradas.removeIf(location -> !locationIdFilterSet.contains(location.getId()));
        }

    }

    /**
     * Aplica filtros públicos com OR entre valores e AND entre características.
     *
     * <p>Todo o cálculo usa os sets já carregados pela projection central. O
     * número de round-trips ao banco permanece inalterado.</p>
     */
    private void aplicaFiltrosCaracteristicasCommunity(
            ConfiguredView configuredView,
            Set<Material> materiaisFiltrados,
            Set<Location> locationsFiltradas,
            CadastroEParametrosProjection cadastroEParametrosProjection) {

        Map<String, Set<String>> materialFilters = groupCharacteristicFilters(
                configuredView.getMaterialCharacteristicFilterSet(),
                "material");
        Map<String, Set<String>> locationFilters = groupCharacteristicFilters(
                configuredView.getLocationCharacteristicFilterSet(),
                "location");

        LocalDateTime referenceDate = LocalDateTime.now();
        materiaisFiltrados.removeIf(material -> !matchesAllCharacteristicFilters(
                materialFilters,
                characteristicId -> switch (characteristicId) {
                    case "MATERIAL_STATUS" -> material
                            .getStatusProduto(referenceDate, cadastroEParametrosProjection.getParametrosGlobais())
                            .toString();
                    case "MATERIAL_ACTIVE" -> Boolean.toString(material.getAtivo());
                    default -> throw new IllegalStateException(
                            "Unsupported persisted Community material filter characteristic "
                                    + characteristicId + ".");
                }));

        locationsFiltradas.removeIf(location -> !matchesAllCharacteristicFilters(
                locationFilters,
                characteristicId -> switch (characteristicId) {
                    case "LOCATION_TYPE" -> getLocationTypePublicValue(location);
                    case "LOCATION_ACTIVE" -> Boolean.toString(location.getAtivo());
                    case "COUNTRY" -> location.getPais();
                    case "STATE" -> location.getEstado();
                    case "CITY" -> location.getCidade();
                    default -> throw new IllegalStateException(
                            "Unsupported persisted Community location filter characteristic "
                                    + characteristicId + ".");
                }));

    }

    /** Agrupa o snapshot e falha se a persistência contiver entradas parciais. */
    private Map<String, Set<String>> groupCharacteristicFilters(
            Set<ConfiguredViewCharacteristicFilter> configuredViewCharacteristicFilters,
            String dimensionName) {

        if (configuredViewCharacteristicFilters == null) {
            throw new IllegalStateException(
                    "Configured View " + dimensionName + " characteristic filter snapshot is required.");
        }
        for (ConfiguredViewCharacteristicFilter characteristicFilter : configuredViewCharacteristicFilters) {
            if (characteristicFilter == null
                    || characteristicFilter.getCharacteristicId() == null
                    || characteristicFilter.getCharacteristicId().isBlank()
                    || characteristicFilter.getFilteredValue() == null
                    || characteristicFilter.getFilteredValue().isBlank()) {
                throw new IllegalStateException(
                        "Configured View " + dimensionName + " characteristic filter contains an incomplete entry.");
            }
        }
        return configuredViewCharacteristicFilters.stream().collect(Collectors.groupingBy(
                ConfiguredViewCharacteristicFilter::getCharacteristicId,
                LinkedHashMap::new,
                Collectors.mapping(
                        ConfiguredViewCharacteristicFilter::getFilteredValue,
                        Collectors.toCollection(LinkedHashSet::new))));

    }

    /** Avalia a interseção das características configuradas. */
    private boolean matchesAllCharacteristicFilters(
            Map<String, Set<String>> filters,
            Function<String, String> valueResolver) {

        for (Map.Entry<String, Set<String>> filter : filters.entrySet()) {
            String actualValue = valueResolver.apply(filter.getKey());
            if (actualValue == null || !filter.getValue().contains(actualValue)) {
                return false;
            }
        }
        return true;

    }

    /** Mantém no runtime os mesmos labels JSON publicados pelo DTO de location. */
    private String getLocationTypePublicValue(Location location) {

        if (location.getTipoLocation() == null) {
            return null;
        }
        return switch (location.getTipoLocation()) {
            case INTERNA -> "Internal";
            case CLIENTE_FINAL -> "End Client";
            case DISTRIBUIDOR -> "Distributor";
            case FORNECEDOR -> "Supplier";
            case REGIAO_COMERCIAL -> "Commercial Region";
            case PONTO_TRANSBORDO -> "Transshipment Point";
        };

    }

    /** Valida a fotografia persistida antes de filtrar os sets ativos. */
    private Set<String> getIdFilterSet(Set<String> idFilterSet, String dimensionName) {

        if (idFilterSet == null) {
            throw new IllegalStateException(
                    "Configured View " + dimensionName + " id filter snapshot is required.");
        }
        for (String id : idFilterSet) {
            if (id == null || id.isBlank()) {
                throw new IllegalStateException(
                        "Configured View " + dimensionName + " id filter contains an empty id.");
            }
        }
        return idFilterSet;

    }

    /**
     * Falha para texto nulo ou em branco antes de repository/projection.
     */
        
    private void aplicaFiltrosMaterialLocationEmMateriaisFiltradosELocationsFiltradasECriaDFUProjection(
            Set<Material> materiaisAFiltrar,
            Set<Location> locationsAFiltrar,
            ConfiguredViewProjection configuredViewProjection,
            CadastroEParametrosProjection cadastroEParametrosProjection,
            @Nullable BiFunction<Material,Location,Boolean> filtrosAdicionaisDfus) {
        
        // Sem filtro ad-hoc, a projection pode representar todas as
        // combinacoes material/location e deixar a propria FiltroDFUProjection
        // aplicar a regra de DFU ativa quando os dados forem iterados.
        if (filtrosAdicionaisDfus == null) {
            FiltroDFUProjection dfuProjection = new FiltroDFUProjection(locationsAFiltrar, materiaisAFiltrar, cadastroEParametrosProjection);
            configuredViewProjection.dfuProjectionFiltrado = dfuProjection;
            
        } else {
            FiltroDFUProjection dfuProjection = new FiltroDFUProjection(false, cadastroEParametrosProjection);
            
            Set<Material> materiaisRemanescentes = new HashSet<>();
            Set<Location> locationsRemanescentes = new HashSet<>();

            for (Material material : materiaisAFiltrar) {
                for (Location location : locationsAFiltrar) {
                    boolean passouNosFiltros = filtrosAdicionaisDfus.apply(material, location);
                    
                    if (passouNosFiltros) {
                        materiaisRemanescentes.add(material);
                        locationsRemanescentes.add(location);
                        dfuProjection.addDFU(location, material);
                    }
                    
                    
                }
            }

            /*
             * Os sets recebidos tambem sao usados logo depois para montar os
             * agrupamentos tecnicos do Planning Book. Portanto a atualizacao
             * precisa ser feita in-place, nao apenas na variavel local, para
             * que a projection inteira reflita o filtro ad-hoc de DFU.
             */
            materiaisAFiltrar.clear();
            materiaisAFiltrar.addAll(materiaisRemanescentes);
            locationsAFiltrar.clear();
            locationsAFiltrar.addAll(locationsRemanescentes);
            configuredViewProjection.dfuProjectionFiltrado = dfuProjection;
            
        }
        
    }
        
}
