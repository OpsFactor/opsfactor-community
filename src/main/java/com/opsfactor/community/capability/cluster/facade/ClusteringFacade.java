package com.opsfactor.community.capability.cluster.facade;

import com.opsfactor.community.capability.cluster.facade.dto.*;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;
import com.opsfactor.community.capability.masterdata.classification.characteristic.facade.dto.CaracteristicaProdutoDTO;
import com.opsfactor.community.capability.cluster.facade.dto.allocation.AlocacaoClusterLocationDTO;
import com.opsfactor.community.capability.cluster.facade.dto.allocation.AlocacaoClusterMaterialDTO;
import com.opsfactor.community.capability.cluster.facade.mapper.ClusterLocationsMapper;
import com.opsfactor.community.capability.cluster.facade.mapper.ClusterProdutosMapper;
import com.opsfactor.community.capability.cluster.domain.location.*;
import com.opsfactor.community.capability.cluster.domain.produto.*;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjection;
import com.opsfactor.community.capability.configuration.projection.cluster.ClusterizacaoProjectionFactory;
import com.opsfactor.community.capability.cluster.repository.location.ClusterLocationsRepository;
import com.opsfactor.community.capability.cluster.repository.material.ClusterMateriaisRepository;
import com.opsfactor.community.capability.cluster.repository.material.ClusterProdutosRepository;
import com.opsfactor.community.capability.configuration.repository.cluster.location.RegraAlocacaoClusterLocationsRepository;
import com.opsfactor.community.capability.configuration.repository.cluster.produto.RegraAlocacaoClusterProdutosRepository;
import com.opsfactor.community.capability.masterdata.classification.characteristic.repository.CaracteristicaMaterialRepository;
import com.opsfactor.community.capability.cluster.facade.dto.ClusterRuleDTO;
import com.opsfactor.community.capability.masterdata.demand.dfu.facade.dto.DFUDTO;
import com.opsfactor.community.platform.exception.RequiresEnterpriseVersionException;
import com.opsfactor.community.platform.utility.Constantes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.opsfactor.community.capability.configuration.service.cluster.PerfilClusterizacaoService;
import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service front de clusterizacao Community.
 *
 * <p>Clusters fazem parte do Community porque os fluxos de planejamento usam
 * a abertura por material e location. O recorte publico mantem um esquema
 * unico de clusters e aceita apenas as regras cadastradas no catalogo
 * Community.</p>
 */
@Service
public class ClusteringFacade {

    @Autowired
    private PerfilClusterizacaoService clusteringProfileService;
    @Autowired
    private EntityManager entityManager;

    /** Extensões de edição limpam suas próprias entidades antes do cluster. */
    @Autowired(required = false)
    private List<ClusterDeletionExtension> clusterDeletionExtensions = List.of();

    /**
     * Repository das regras de alocacao de clusters de materiais. No Community
     * ele persiste regras por status e por caracteristica publica para Demand
     * Planning.
     */
    @Autowired
    private RegraAlocacaoClusterProdutosRepository regraAlocacaoClusterProdutosRepository;

    /** Catalogo Community de caracteristicas reais dos materiais, carregado sem N+1 para validar regras. */
    @Autowired
    private CaracteristicaMaterialRepository caracteristicaMaterialRepository;

    /**
     * Repository dos clusters de locations usados por Demand Planning e
     * Planning Book.
     */
    @Autowired
    private ClusterLocationsRepository clusterLocationsRepository;

    /**
     * Repository da definicao unica de clusters de materiais.
     */
    @Autowired
    private ClusterMateriaisRepository clusterMateriaisDemandPlanningRepository;

    /**
     * Repository base de clusters de materiais, usado apenas em delecoes por id
     * quando a entidade concreta ja foi validada como cluster Community.
     */
    @Autowired
    private ClusterProdutosRepository clusterProdutosRepository;

    /**
     * Repository das regras de alocacao de clusters de locations. No Community
     * aceita pais/estado e tipo de location; caracteristicas dinamicas sao
     * Enterprise.
     */
    @Autowired
    private RegraAlocacaoClusterLocationsRepository regraAlocacaoClusterLocationsRepository;

    /**
     * Factory da projection central usada para calcular alocacoes atuais de
     * materiais/locations em clusters sem reimplementar a regra de prioridade.
     */
    @Autowired
    private ClusterizacaoProjectionFactory clusterizacaoProjectionFactory;


    public void alocaRegrasAoClusterProdutos(ClusterProdutosDTO clusterProdutosDTO, MaterialCluster clusterProdutos) {

        validaRegrasAlocacaoClusterProdutosCommunity(clusterProdutosDTO);

        for (RegraAlocaoClusterProdutosDTO regraAlocacaoClusterDTO : clusterProdutosDTO.getRegraAlocacaoClusterDTOList()) {
            MaterialClusterAssignmentRule regraAlocacaoClusterProdutos;

            Optional<MaterialClusterAssignmentRule> optionalRegraAlocacaoClusterProdutos = clusterProdutos.getRegrasAlocacaoClusterProdutos().stream()
                    .filter(regraAlocacaoClusterProdutosExistente ->
                            Objects.equals(
                                    regraAlocacaoClusterProdutosExistente.getId(),
                                    regraAlocacaoClusterDTO.getId()))
                    .findAny();
            if (!optionalRegraAlocacaoClusterProdutos.isPresent()) {
                regraAlocacaoClusterProdutos = new MaterialClusterAssignmentRule();
            } else {
                /*
                 * Regra ja existe no cluster. A UI envia a lista completa, mas
                 * atualizacao de regra existente neste fluxo nao altera o tipo
                 * nem os filhos; remocao ja foi tratada antes pelo diff de ids.
                 */
                continue;
            }

            regraAlocacaoClusterProdutos.setClusterProdutos(clusterProdutos);
            regraAlocacaoClusterProdutos.setPrioridade(clusterProdutosDTO.getPriority());
            regraAlocacaoClusterProdutos.setRegraAlocacaoTipo(regraAlocacaoClusterDTO.getCriterio());
            /*
             * O primeiro save materializa o id usado pelos filhos de status.
             * A regra so entra no agregado depois dessa fotografia salva para
             * evitar hash mutavel em Set e para falhar cedo se o repository
             * devolver snapshot nulo ou sem chave.
             */
            regraAlocacaoClusterProdutos =
                    regraAlocacaoClusterProdutosRepository.save(regraAlocacaoClusterProdutos);
            validaRegraAlocacaoClusterProdutosSalvaCommunity(regraAlocacaoClusterProdutos);
            clusterProdutos.getRegrasAlocacaoClusterProdutos().add(regraAlocacaoClusterProdutos);

            CaracteristicaProdutoDTO caracteristicaDTO = regraAlocacaoClusterDTO.getCaracteristicaDTO();

            switch (regraAlocacaoClusterDTO.getCriterio()) {
                case STATUS_PRODUTO:
                    regraAlocacaoClusterProdutos.addStatusProduto(
                            resolveStatusClusterMaterialCommunity(caracteristicaDTO.getDescricao()));
                    break;
                case CARACTERISTICA:
                    MaterialCharacteristic caracteristicaProduto = getCaracteristicaProdutoCommunity(
                            regraAlocacaoClusterDTO.getCaracteristicaDTO().getCaracteristicaId());
                    for (String atributoCaracteristica : regraAlocacaoClusterDTO.getCaracteristicaDTO().getListaAtributos()) {
                        if (!caracteristicaProduto.getValoresCaracteristica().contains(atributoCaracteristica)) {
                            throw new IllegalArgumentException(
                                    "Material characteristic value is not published by the Community catalog: "
                                            + atributoCaracteristica);
                        }
                        MaterialClusterAssignmentRuleCharacteristic regraCaracteristica =
                                new MaterialClusterAssignmentRuleCharacteristic(
                                        new MaterialClusterAssignmentRuleCharacteristic
                                                .RegraAlocacaoClusterProdutosCaracteristicaCompositeKey(
                                                        regraAlocacaoClusterProdutos,
                                                        caracteristicaProduto,
                                                        atributoCaracteristica));
                        regraAlocacaoClusterProdutos.addRegraAlocacaoCaracteristica(regraCaracteristica);
                    }
                    break;
            }
        }
    }

    public void alocaRegrasAoClusterLocations(ClusterLocationsDTO clusterLocationsDTO, ClusterLocations clusterLocations) {

        validaRegrasAlocacaoClusterLocationsCommunity(clusterLocationsDTO);

        for (RegraAlocaoClusterLocationsDTO regraAlocacaoClusterDTO : clusterLocationsDTO.getRegraAlocacaoClusterDTOList()) {
            LocationClusterAssignmentRule regraAlocacaoClusterLocations;

            Optional<LocationClusterAssignmentRule> optionalRegraAlocacaoClusterLocations = clusterLocations.getRegrasAlocacaoClusterLocations().stream()
                    .filter(regraAlocacaoClusterLocationsExistente ->
                            Objects.equals(
                                    regraAlocacaoClusterLocationsExistente.getId(),
                                    regraAlocacaoClusterDTO.getId()))
                    .findAny();
            if (!optionalRegraAlocacaoClusterLocations.isPresent()) {
                regraAlocacaoClusterLocations = new LocationClusterAssignmentRule();
            } else {
                /*
                 * Regra ja existe no cluster. Alteracoes estruturais ficam fora
                 * deste fluxo Community; removidas ja foram sincronizadas pelo
                 * diff de ids antes de incluir novas regras.
                 */
                continue;
            }

            regraAlocacaoClusterLocations.setClusterLocations(clusterLocations);
            regraAlocacaoClusterLocations.setPrioridade(clusterLocationsDTO.getPriority());
            regraAlocacaoClusterLocations.setRegraAlocacaoTipo(regraAlocacaoClusterDTO.getCriterio());
            /*
             * Mesmo contrato dos clusters de material: o id da regra e
             * necessario antes de criar filhos pais/estado ou tipo de
             * location, e a fotografia salva precisa estar integra.
             */
            regraAlocacaoClusterLocations =
                    regraAlocacaoClusterLocationsRepository.save(regraAlocacaoClusterLocations);
            validaRegraAlocacaoClusterLocationsSalvaCommunity(regraAlocacaoClusterLocations);
            clusterLocations.getRegrasAlocacaoClusterLocations().add(regraAlocacaoClusterLocations);

            switch (regraAlocacaoClusterDTO.getCriterio()) {
                case TIPO_LOCATION:
                    Location.TipoLocation tipoLocation = ((RegraAlocaoClusterLocationsTipoLocationDTO) regraAlocacaoClusterDTO).getLocationType();
                    LocationClusterAssignmentRuleLocationType regraAlocacaoClusterLocationsTipoLocation = new LocationClusterAssignmentRuleLocationType(
                            new LocationClusterAssignmentRuleLocationType.RegraAlocacaoClusterLocationsTipoLocationCompositeKey(
                                    regraAlocacaoClusterLocations, tipoLocation));
                    regraAlocacaoClusterLocations.addRegraAlocacaoTipoLocation(regraAlocacaoClusterLocationsTipoLocation);
                    break;
                case PAIS_ESTADO:
                    String pais = ((RegraAlocaoClusterLocationsPaisEstadoDTO) regraAlocacaoClusterDTO).getPais();
                    String estado = ((RegraAlocaoClusterLocationsPaisEstadoDTO) regraAlocacaoClusterDTO).getEstado();
                    LocationClusterAssignmentRuleCountryState regraAlocacaoClusterLocationsPaisEstado = new LocationClusterAssignmentRuleCountryState(
                            new LocationClusterAssignmentRuleCountryState.RegraAlocacaoClusterLocationsPaisEstadoCompositeKey(
                                    regraAlocacaoClusterLocations, pais, estado));
                    regraAlocacaoClusterLocations.addRegraAlocacaoPaisEstado(regraAlocacaoClusterLocationsPaisEstado);
                    break;
                case CARACTERISTICA:
                    throw new RequiresEnterpriseVersionException("Location characteristic cluster allocation");
            }
        }
    }

    /**
     * Community permite regras de cluster de material por status e por
     * caracteristicas cadastradas no catalogo publico.
     *
     * <p>Mesmo dentro das regras por status, o status NEW e Enterprise porque
     * depende da janela funcional de new materials. O Community preserva o enum
     * por compatibilidade de schema/DTO, mas nao permite criar regras que
     * dependam dessa classificacao.</p>
     *
     */
    void validaRegrasAlocacaoClusterProdutosCommunity(ClusterProdutosDTO clusterProdutosDTO) {

        if (clusterProdutosDTO == null) {
            throw new IllegalArgumentException("Material cluster payload is required");
        }
        for (RegraAlocaoClusterProdutosDTO regraAlocacaoClusterDTO : Optional.ofNullable(clusterProdutosDTO.getRegraAlocacaoClusterDTOList())
                .orElseGet(Collections::emptyList)) {
            if (regraAlocacaoClusterDTO == null) {
                throw new IllegalArgumentException("Material cluster allocation rule cannot be null");
            }
            if (regraAlocacaoClusterDTO.getCriterio() == null) {
                throw new IllegalArgumentException("Material cluster allocation rule criterion is required");
            }
            if (isRegraAlocacaoClusterProdutosStatusNovo(regraAlocacaoClusterDTO)) {
                throw new RequiresEnterpriseVersionException("New material cluster allocation");
            }
            if (Constantes.RegraAlocacaoClusterProdutosTipo.STATUS_PRODUTO.equals(regraAlocacaoClusterDTO.getCriterio())) {
                validaRegraStatusMaterialCommunity(regraAlocacaoClusterDTO);
            }
            if (Constantes.RegraAlocacaoClusterProdutosTipo.CARACTERISTICA.equals(regraAlocacaoClusterDTO.getCriterio())) {
                validaRegraCaracteristicaMaterialCommunity(regraAlocacaoClusterDTO);
            }
        }

    }

    /**
     * Valida o valor de status selecionado na regra de cluster de material.
     *
     * <p>O DTO historico carrega o status dentro de `CaracteristicaProdutoDTO`.
     * A regra Community aceita apenas status explicitos conhecidos; payload
     * parcial deve falhar antes de criar entidade filha ou salvar uma regra que
     * depois quebraria durante a alocacao em memoria.</p>
     */
    private void validaRegraStatusMaterialCommunity(
            RegraAlocaoClusterProdutosDTO regraAlocacaoClusterDTO) {

        CaracteristicaProdutoDTO caracteristicaProdutoDTO =
                regraAlocacaoClusterDTO.getCaracteristicaDTO();
        if (caracteristicaProdutoDTO == null) {
            throw new IllegalArgumentException("Material cluster status allocation value is required");
        }
        if (caracteristicaProdutoDTO.getDescricao() == null
                || caracteristicaProdutoDTO.getDescricao().isBlank()) {
            throw new IllegalArgumentException(
                    "Material cluster status allocation description is required");
        }
        resolveStatusClusterMaterialCommunity(caracteristicaProdutoDTO.getDescricao());

    }

    /** Resolve o status pelo mesmo catálogo usado na validação e na persistência. */
    private Constantes.StatusProduto resolveStatusClusterMaterialCommunity(String status) {

        return switch (status.toUpperCase(Locale.ROOT)) {
            case "NOT RELEASED" -> Constantes.StatusProduto.NAO_LANCADO;
            case "REGULAR" -> Constantes.StatusProduto.REGULAR;
            case "DISCONTINUED" -> Constantes.StatusProduto.DESCONTINUADO;
            default -> throw new IllegalArgumentException("Invalid material cluster status: " + status);
        };

    }

    /**
     * Validates the public wire shape before resolving the catalog entity.
     *
     * <p>Every characteristic rule is deliberately limited to one
     * characteristic and one-or-more values. Values are OR alternatives within
     * that characteristic; separate rules remain AND conditions of a cluster.</p>
     */
    private void validaRegraCaracteristicaMaterialCommunity(
            RegraAlocaoClusterProdutosDTO regraAlocacaoClusterDTO) {

        CaracteristicaProdutoDTO caracteristicaProdutoDTO = regraAlocacaoClusterDTO.getCaracteristicaDTO();
        if (caracteristicaProdutoDTO == null || caracteristicaProdutoDTO.getCaracteristicaId() == null
                || caracteristicaProdutoDTO.getCaracteristicaId().isBlank()) {
            throw new IllegalArgumentException("Material cluster characteristic is required");
        }
        List<String> atributoList = Optional.ofNullable(caracteristicaProdutoDTO.getListaAtributos())
                .orElseGet(Collections::emptyList);
        if (atributoList.isEmpty() || atributoList.stream().anyMatch(atributo -> atributo == null || atributo.isBlank())) {
            throw new IllegalArgumentException("At least one material characteristic value is required");
        }
        Set<String> atributosDistintos = new HashSet<>();
        for (String atributo : atributoList) {
            if (!atributosDistintos.add(atributo)) {
                throw new IllegalArgumentException("Duplicate material characteristic value: " + atributo);
            }
        }
    }

    /** Resolves and validates one characteristic against the preloaded Community catalog. */
    private MaterialCharacteristic getCaracteristicaProdutoCommunity(String caracteristicaId) {

        return caracteristicaMaterialRepository.findAllWithValues().stream()
                .filter(caracteristicaProduto -> caracteristicaId.equals(caracteristicaProduto.getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Material characteristic not found in the Community catalog: " + caracteristicaId));
    }

    /**
     * Identifica a opcao visual NEW enviada pela tela compartilhada.
     *
     * <p>O DTO historico reaproveita `CaracteristicaProdutoDTO` para carregar o
     * valor selecionado do status. Mantemos a verificacao local e explicita para
     * nao espalhar esse detalhe de tela pelo dominio de clusterizacao.</p>
     */
    private boolean isRegraAlocacaoClusterProdutosStatusNovo(RegraAlocaoClusterProdutosDTO regraAlocacaoClusterDTO) {

        if (!Constantes.RegraAlocacaoClusterProdutosTipo.STATUS_PRODUTO.equals(regraAlocacaoClusterDTO.getCriterio())) {
            return false;
        }
        if (regraAlocacaoClusterDTO.getCaracteristicaDTO() == null
                || regraAlocacaoClusterDTO.getCaracteristicaDTO().getDescricao() == null) {
            return false;
        }
        return "NEW".equalsIgnoreCase(regraAlocacaoClusterDTO.getCaracteristicaDTO().getDescricao().trim());

    }

    /**
     * Community permite clusters de location por pais/estado e tipo de
     * location. Regras por caracteristica pertencem ao Enterprise.
     */
    void validaRegrasAlocacaoClusterLocationsCommunity(ClusterLocationsDTO clusterLocationsDTO) {

        if (clusterLocationsDTO == null) {
            throw new IllegalArgumentException("Location cluster payload is required");
        }
        for (RegraAlocaoClusterLocationsDTO regraAlocacaoClusterDTO : Optional.ofNullable(clusterLocationsDTO.getRegraAlocacaoClusterDTOList())
                .orElseGet(Collections::emptyList)) {
            if (regraAlocacaoClusterDTO == null) {
                throw new IllegalArgumentException("Location cluster allocation rule cannot be null");
            }
            if (regraAlocacaoClusterDTO.getCriterio() == null) {
                throw new IllegalArgumentException("Location cluster allocation rule criterion is required");
            }
            if (Constantes.RegraAlocacaoClusterLocationsTipo.CARACTERISTICA.equals(regraAlocacaoClusterDTO.getCriterio())) {
                throw new RequiresEnterpriseVersionException("Location characteristic cluster allocation");
            }
            validaDetalheRegraClusterLocationsCommunity(regraAlocacaoClusterDTO);
        }

    }

    /**
     * Valida os campos especificos de cada criterio Community de location.
     *
     * <p>O Jackson normalmente materializa o subtipo correto pelo campo
     * `criterio`, mas payloads manuais ou incompletos ainda podem chegar aqui.
     * Validar antes do cast evita `ClassCastException` e impede persistir regra
     * pais/estado ou tipo de location sem valor funcional.</p>
     */
    private void validaDetalheRegraClusterLocationsCommunity(
            RegraAlocaoClusterLocationsDTO regraAlocacaoClusterDTO) {

        switch (regraAlocacaoClusterDTO.getCriterio()) {
            case TIPO_LOCATION:
                if (!(regraAlocacaoClusterDTO instanceof RegraAlocaoClusterLocationsTipoLocationDTO regraTipoLocationDTO)) {
                    throw new IllegalArgumentException(
                            "Location cluster type allocation payload must use Location Type fields");
                }
                if (regraTipoLocationDTO.getLocationType() == null) {
                    throw new IllegalArgumentException("Location cluster type allocation value is required");
                }
                break;
            case PAIS_ESTADO:
                if (!(regraAlocacaoClusterDTO instanceof RegraAlocaoClusterLocationsPaisEstadoDTO regraPaisEstadoDTO)) {
                    throw new IllegalArgumentException(
                            "Location cluster country/state allocation payload must use Country / State fields");
                }
                break;
            case CARACTERISTICA:
                /*
                 * CARACTERISTICA ja foi bloqueado acima como Enterprise. Este
                 * case existe apenas para manter o switch exaustivo e claro.
                 */
                break;
        }

    }

    public ClusterProdutosDTO getClusterProdutosDTO(String id) { return getClusterProdutosDTO(id, ClusteringProfile.ID_LEGADO); }

    @Transactional(readOnly = true)
    public ClusterProdutosDTO getClusterProdutosDTO(String id, String clusteringProfileId) {

        clusteringProfileId = clusteringProfileService.resolveProfileId(clusteringProfileId);

        clusteringProfileService.initializeDefinition(clusteringProfileId);
        return ClusterProdutosMapper.convertComRegrasAlocacaoDTO(clusterProdutosRepository.findByPerfilClusterizacaoIdAndId(clusteringProfileId, Long.parseLong(id)).orElseThrow(
                () -> new IllegalArgumentException("Cluster inexistente no perfil informado.")));

    }

    public ClusterLocationsDTO getClusterLocationsDTO(String id) { return getClusterLocationsDTO(id, ClusteringProfile.ID_LEGADO); }

    @Transactional(readOnly = true)
    public ClusterLocationsDTO getClusterLocationsDTO(String id, String clusteringProfileId) {

        clusteringProfileId = clusteringProfileService.resolveProfileId(clusteringProfileId);

        clusteringProfileService.initializeDefinition(clusteringProfileId);
        return ClusterLocationsMapper.convertComRegrasAlocacaoDTO(clusterLocationsRepository.findByPerfilClusterizacaoIdAndId(clusteringProfileId, Long.parseLong(id)).orElseThrow(
                () -> new IllegalArgumentException("Cluster inexistente no perfil informado.")));

    }

    /**
     * Converte ids de path/query vindos como texto em chaves Long funcionais.
     *
     * <p>Controllers legados ainda recebem alguns ids como `String`. Validar
     * aqui impede que `Long.parseLong(...)` vaze `NumberFormatException` sem
     * contexto ou que uma chamada interna chegue ao repository com chave
     * incompleta.</p>
     */
    private Long parseLongIdObrigatorioCommunity(
            String id,
            String nomeCampo) {

        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(nomeCampo + " is required");
        }

        try {
            return Long.parseLong(id);
        } catch (NumberFormatException numberFormatException) {
            throw new IllegalArgumentException(
                    nomeCampo + " must be numeric: " + id,
                    numberFormatException);
        }

    }

    public List<ClusterProdutosDTO> getListaTodosClusterProdutosDTOExcetoPadrao() { return getListaTodosClusterProdutosDTOExcetoPadrao(ClusteringProfile.ID_LEGADO); }

    @Transactional(readOnly = true)
    public List<ClusterProdutosDTO> getListaTodosClusterProdutosDTOExcetoPadrao(String clusteringProfileId) {

        clusteringProfileId = clusteringProfileService.resolveProfileId(clusteringProfileId);

        clusteringProfileService.initializeDefinition(clusteringProfileId);
        return clusterProdutosRepository.findAllByPerfilClusterizacaoId(clusteringProfileId).stream()
                .filter(c -> !Boolean.TRUE.equals(c.getPadrao())).map(ClusterProdutosMapper::convertComRegrasAlocacaoDTO).toList();

    }

    public List<ClusterLocationsDTO> getListaTodosClusterLocationsDTOExcetoPadrao() { return getListaTodosClusterLocationsDTOExcetoPadrao(ClusteringProfile.ID_LEGADO); }

    @Transactional(readOnly = true)
    public List<ClusterLocationsDTO> getListaTodosClusterLocationsDTOExcetoPadrao(String clusteringProfileId) {

        clusteringProfileId = clusteringProfileService.resolveProfileId(clusteringProfileId);

        clusteringProfileService.initializeDefinition(clusteringProfileId);
        return clusterLocationsRepository.findAllByPerfilClusterizacaoId(clusteringProfileId).stream()
                .filter(c -> !Boolean.TRUE.equals(c.getPadrao())).map(ClusterLocationsMapper::convertComRegrasAlocacaoDTO).toList();

    }

    public List<ClusterProdutosDTO> getListaClusterMateriaisDTO() {
        List<ClusterProdutosDTO> clusterRuleDTOList = new ArrayList<>();
        List<MaterialClusterDefinition> clusterMateriaisList =
                clusterMateriaisDemandPlanningRepository
                        .customFindAllComRegrasAlocacaoEStatusProduto();
        validaClusterMateriaisListCarregadaCommunity(
                clusterMateriaisList,
                "material cluster listing");
        clusterMateriaisList.stream()
                .map(ClusterProdutosMapper::convertComRegrasAlocacaoDTO).forEach(clusterRuleDTOList::add);
        return clusterRuleDTOList;
    }

    /**
     * Valida o snapshot de clusters de materiais antes dos mappers.
     *
     * <p>Lista vazia e valida. Cada cluster precisa de id, flag padrao e set
     * de regras materializado, pois os mappers Community usam esses campos para
     * montar seletores e configuracoes de cluster sem acessar capacidades
     * Enterprise de caracteristicas dinamicas.</p>
     */
    private void validaClusterMateriaisListCarregadaCommunity(
            List<MaterialClusterDefinition> clusterMateriaisList,
            String contextoListagem) {

        if (clusterMateriaisList == null) {
            throw new IllegalStateException("Material cluster snapshot is required for " + contextoListagem + ".");
        }

        for (int index = 0; index < clusterMateriaisList.size(); index++) {
            MaterialClusterDefinition clusterMateriais = clusterMateriaisList.get(index);

            if (clusterMateriais == null) {
                throw new IllegalStateException(
                        "Material cluster at index " + index + " is required for " + contextoListagem + ".");
            }
            if (clusterMateriais.getId() == null) {
                throw new IllegalStateException(
                        "Material cluster at index " + index + " has no id for " + contextoListagem + ".");
            }
            if (clusterMateriais.getPadrao() == null) {
                throw new IllegalStateException(
                        "Material cluster at index " + index + " has no default flag for " + contextoListagem + ".");
            }
            if (clusterMateriais.getRegrasAlocacaoClusterProdutos() == null) {
                throw new IllegalStateException(
                        "Material cluster at index " + index + " has no allocation rules snapshot for " + contextoListagem + ".");
            }
        }

    }

    /**
     * Valida o snapshot de clusters de locations antes dos mappers.
     */
    private void validaClusterLocationsListCarregadaCommunity(
            Collection<ClusterLocations> clusterLocationsList,
            String contextoListagem) {

        if (clusterLocationsList == null) {
            throw new IllegalStateException("Location cluster snapshot is required for " + contextoListagem + ".");
        }

        int index = 0;
        for (ClusterLocations clusterLocations : clusterLocationsList) {
            if (clusterLocations == null) {
                throw new IllegalStateException(
                        "Location cluster at index " + index + " is required for " + contextoListagem + ".");
            }
            if (clusterLocations.getId() == null) {
                throw new IllegalStateException(
                        "Location cluster at index " + index + " has no id for " + contextoListagem + ".");
            }
            if (clusterLocations.getPadrao() == null) {
                throw new IllegalStateException(
                        "Location cluster at index " + index + " has no default flag for " + contextoListagem + ".");
            }
            if (clusterLocations.getRegrasAlocacaoClusterLocations() == null) {
                throw new IllegalStateException(
                        "Location cluster at index " + index + " has no allocation rules snapshot for " + contextoListagem + ".");
            }
            index++;
        }

    }

    /**
     * Remove uma regra de alocacao de cluster de materiais e invalida o snapshot de parametros.
     *
     * <p>A exclusao altera o conjunto de regras usado pela
     * `ClusterizacaoProjection`, por isso a entrada compartilhada de cache
     * precisa ser descartada junto com a remocao persistida.</p>
     */
    @CacheEvict(value = "clusterizacaoProjection", allEntries = true)
    @Transactional
    public void deleteRegraAlocacaoClusterProdutosBy(Long id) {

        var ruleOwner = regraAlocacaoClusterProdutosRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Regra inexistente.")).getClusterProdutos();
        clusteringProfileService.requireEditable(ruleOwner.getPerfilClusterizacao().getId());

        regraAlocacaoClusterProdutosRepository.deleteById(id);

    }

    /**
     * Remove uma regra de alocacao de cluster de locations e invalida o snapshot de parametros.
     *
     * <p>A exclusao muda a regra funcional usada para classificar locations no
     * snapshot de clusters e parametros. O cache e limpo para impedir reuso da
     * projection anterior ao delete.</p>
     */
    @CacheEvict(value = "clusterizacaoProjection", allEntries = true)
    @Transactional
    public void deleteRegraAlocacaoClusterLocationsBy(Long id) {

        var ruleOwner = regraAlocacaoClusterLocationsRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Regra inexistente.")).getClusterLocations();
        clusteringProfileService.requireEditable(ruleOwner.getPerfilClusterizacao().getId());

        regraAlocacaoClusterLocationsRepository.deleteById(id);

    }

    /**
     * Remove do agregado do cluster de materiais todas as regras persistidas que nao vieram no payload editado.
     * A UI compartilhada remove a linha localmente antes do save; sem esta sincronizacao, o JPA mantem as
     * regras antigas no agregado e a exclusao nunca chega ao banco.
     */
    private void removeRegrasAlocacaoClusterProdutosAusentes(MaterialCluster clusterProdutos, ClusterProdutosDTO clusterProdutosDTO) {
        List<RegraAlocaoClusterProdutosDTO> regraAlocacaoClusterDTOList = Optional.ofNullable(clusterProdutosDTO.getRegraAlocacaoClusterDTOList())
                .orElseGet(Collections::emptyList);

        Set<Long> regraAlocacaoMantidaIdSet = regraAlocacaoClusterDTOList.stream()
                .map(RegraAlocaoClusterProdutosDTO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        // Regras sem id no DTO ainda nao foram persistidas; so removemos orfaos que ja existem no banco.
        clusterProdutos.getRegrasAlocacaoClusterProdutos().removeIf(regraAlocacaoClusterProdutos ->
                regraAlocacaoClusterProdutos.getId() != null
                        && !regraAlocacaoMantidaIdSet.contains(regraAlocacaoClusterProdutos.getId()));
    }

    /**
     * Aplica a mesma sincronizacao de orfaos para clusters de location.
     * Isso garante que a ausencia da regra no payload represente remocao explicita no cadastro.
     */
    private void removeRegrasAlocacaoClusterLocationsAusentes(ClusterLocations clusterLocations, ClusterLocationsDTO clusterLocationsDTO) {
        List<RegraAlocaoClusterLocationsDTO> regraAlocacaoClusterDTOList = Optional.ofNullable(clusterLocationsDTO.getRegraAlocacaoClusterDTOList())
                .orElseGet(Collections::emptyList);

        Set<Long> regraAlocacaoMantidaIdSet = regraAlocacaoClusterDTOList.stream()
                .map(RegraAlocaoClusterLocationsDTO::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        // A colecao da entidade e dona da remocao via orphanRemoval, entao a exclusao precisa acontecer aqui.
        clusterLocations.getRegrasAlocacaoClusterLocations().removeIf(regraAlocacaoClusterLocations ->
                regraAlocacaoClusterLocations.getId() != null
                        && !regraAlocacaoMantidaIdSet.contains(regraAlocacaoClusterLocations.getId()));
    }

    /**
     * Salva a definicao unica de cluster de materiais e invalida a projection de parametros.
     *
     * <p>O metodo sincroniza descricao, prioridade e regras filhas recebidas do
     * DTO compartilhado. Como esse cadastro alimenta diretamente
     * `ClusterizacaoProjection`, qualquer save precisa limpar o cache
     * compartilhado antes do proximo calculo/listagem.</p>
     */
    @CacheEvict(value = "clusterizacaoProjection", allEntries = true)
    @Transactional
    public void saveClusterProdutosDTO(ClusterProdutosDTO clusterProdutosDTO) {

        if (clusterProdutosDTO == null) throw new IllegalArgumentException("Cluster payload is required.");
        clusterProdutosDTO.setClusteringProfileId(clusteringProfileService.resolveProfileId(clusterProdutosDTO.getClusteringProfileId()));
        clusteringProfileService.requireEditable(clusterProdutosDTO.getClusteringProfileId());

        validaPayloadClusterMateriaisCommunity(clusterProdutosDTO);

        MaterialClusterDefinition clusterMateriais;
        if (clusterProdutosDTO.getId() == null) {
            clusterProdutosDTO.setId(-1L); // para não gerar erro na linha abaixo ao jogar null
        }
        Optional<MaterialClusterDefinition> optionalClusterMateriais =
                clusterMateriaisDemandPlanningRepository.findByPerfilClusterizacaoIdAndId(clusterProdutosDTO.getClusteringProfileId(), clusterProdutosDTO.getId());
        if (clusterProdutosDTO.getId() != null && clusterProdutosDTO.getId() > 0 && optionalClusterMateriais != null && optionalClusterMateriais.isEmpty())
            throw new IllegalArgumentException("Cluster inexistente no perfil informado; recarregue o cadastro.");

        /*
         * Cluster ausente representa criacao funcional de novo cluster.
         * Optional nulo deve falhar antes do save inicial, para nao esconder
         * repository quebrado como criacao normal.
         */
        if (optionalClusterMateriais == null) {
            throw new IllegalStateException(
                    "Material cluster repository returned null Optional for Community save id "
                            + clusterProdutosDTO.getId()
                            + ".");
        }

        clusterMateriais = optionalClusterMateriais
                .orElseGet(() -> {
                    /*
                     * Id nulo/nao encontrado representa criacao de cluster.
                     * O save inicial materializa o id antes de sincronizar
                     * regras filhas e orphanRemoval.
                     */
                    MaterialClusterDefinition novoClusterMateriais =
                            new MaterialClusterDefinition(null, false, null);
                    novoClusterMateriais.setPerfilClusterizacao(entityManager.getReference(ClusteringProfile.class, clusterProdutosDTO.getClusteringProfileId()));
                    MaterialClusterDefinition clusterMateriaisSalvo =
                            clusterMateriaisDemandPlanningRepository.save(novoClusterMateriais);
                    validaClusterMateriaisSalvoCommunity(clusterMateriaisSalvo);
                    return clusterMateriaisSalvo;
                });
        mapClusterProdutos(clusterMateriais, clusterProdutosDTO);
        clusterMateriais.setPrioridade(clusterProdutosDTO.getPriority());
        clusterMateriais.setDescricao(clusterProdutosDTO.getDescription());
        removeRegrasAlocacaoClusterProdutosAusentes(clusterMateriais, clusterProdutosDTO);
        alocaRegrasAoClusterProdutos(clusterProdutosDTO, clusterMateriais);
        MaterialClusterDefinition clusterMateriaisSalvo =
                clusterMateriaisDemandPlanningRepository.save(clusterMateriais);
        validaClusterMateriaisSalvoCommunity(clusterMateriaisSalvo);

    }

    /**
     * Salva o cluster Community de locations e invalida a projection de parametros.
     *
     * <p>A alteracao de cluster, prioridade ou regras filhas altera a forma
     * como locations sao classificadas nas projections compartilhadas. A
     * invalidacao garante que o proximo consumidor reconstrua o snapshot.</p>
     */
    @CacheEvict(value = "clusterizacaoProjection", allEntries = true)
    @Transactional
    public void saveClusterLocationsDTO(ClusterLocationsDTO clusterLocationsDTO) {

        if (clusterLocationsDTO == null) throw new IllegalArgumentException("Cluster payload is required.");
        clusterLocationsDTO.setClusteringProfileId(clusteringProfileService.resolveProfileId(clusterLocationsDTO.getClusteringProfileId()));
        clusteringProfileService.requireEditable(clusterLocationsDTO.getClusteringProfileId());

        validaPayloadClusterLocationsCommunity(clusterLocationsDTO);
        ClusterLocations clusterLocations;
        if (clusterLocationsDTO.getId() == null) clusterLocationsDTO.setId(-1L); // para não gerar erro na linha abaixo ao jogar null
        Optional<ClusterLocations> optionalClusterLocations =
                clusterLocationsRepository.findByPerfilClusterizacaoIdAndId(clusterLocationsDTO.getClusteringProfileId(), clusterLocationsDTO.getId());
        if (clusterLocationsDTO.getId() != null && clusterLocationsDTO.getId() > 0 && optionalClusterLocations != null && optionalClusterLocations.isEmpty())
            throw new IllegalArgumentException("Cluster inexistente no perfil informado; recarregue o cadastro.");

        /*
         * Cluster de location ausente cria novo cadastro. Optional nulo indica
         * repository quebrado e deve falhar antes do save inicial.
         */
        if (optionalClusterLocations == null) {
            throw new IllegalStateException(
                    "Location cluster repository returned null Optional for Community save id "
                            + clusterLocationsDTO.getId()
                            + ".");
        }

        clusterLocations = optionalClusterLocations
                .orElseGet(() -> {
                    /*
                     * Id nulo/nao encontrado representa criacao de cluster de
                     * locations. O cluster Community nasce nao-padrao porque
                     * clusters padrao pertencem ao bootstrap/configuracao base.
                     */
                    ClusterLocations novoClusterLocations = new ClusterLocations();
                    novoClusterLocations.setPadrao(false);
                    novoClusterLocations.setPerfilClusterizacao(entityManager.getReference(ClusteringProfile.class, clusterLocationsDTO.getClusteringProfileId()));
                    ClusterLocations clusterLocationsSalvo =
                            clusterLocationsRepository.save(novoClusterLocations);
                    validaClusterLocationsSalvoCommunity(clusterLocationsSalvo);
                    return clusterLocationsSalvo;
                });
        mapClusterLocations(clusterLocations, clusterLocationsDTO);
        clusterLocations.setPrioridade(clusterLocationsDTO.getPriority());
        clusterLocations.setDescricao(clusterLocationsDTO.getDescription());
        removeRegrasAlocacaoClusterLocationsAusentes(clusterLocations, clusterLocationsDTO);
        alocaRegrasAoClusterLocations(clusterLocationsDTO, clusterLocations);
        ClusterLocations clusterLocationsSalvo = clusterLocationsRepository.save(clusterLocations);
        validaClusterLocationsSalvoCommunity(clusterLocationsSalvo);
    }

    /**
     * Remove um cluster Community de materiais DP com suas regras e invalida a projection de parametros.
     *
     * <p>A operacao e transacional porque remove primeiro as regras de
     * alocacao e depois o cluster. O cache de parametros e limpo para que a
     * proxima projection nao enxergue a classificacao removida.</p>
     */
    @CacheEvict(value = "clusterizacaoProjection", allEntries = true)
    @Transactional
    public void deleteClusterProdutos(ClusterRuleDTO clusterRuleDTO) {

        if (clusterRuleDTO == null || clusterRuleDTO.getId() == null) throw new IllegalArgumentException("Informe a identidade do cluster.");
        clusterRuleDTO.setClusteringProfileId(clusteringProfileService.resolveProfileId(clusterRuleDTO.getClusteringProfileId()));
        clusteringProfileService.requireEditable(clusterRuleDTO.getClusteringProfileId());
        var cluster = clusterProdutosRepository.findByPerfilClusterizacaoIdAndId(clusterRuleDTO.getClusteringProfileId(), clusterRuleDTO.getId())
                .orElseThrow(() -> new IllegalArgumentException("Cluster inexistente no perfil informado."));
        if (Boolean.TRUE.equals(cluster.getPadrao())) throw new IllegalArgumentException("O cluster padrão não pode ser removido.");
        removeClusterDependencies(clusterRuleDTO.getClusteringProfileId(), clusterRuleDTO.getId(), false);
        clusterProdutosRepository.delete(cluster);

    }

    /**
     * Remove um cluster Community de locations com suas regras e invalida a projection de parametros.
     *
     * <p>A operacao preserva a ordem explicita de exclusao das regras antes do
     * cluster e descarta o cache compartilhado de parametros para reconstruir o
     * snapshot sem o cadastro removido.</p>
     */
    @CacheEvict(value = "clusterizacaoProjection", allEntries = true)
    @Transactional
    public void deleteClusterLocations(ClusterRuleDTO clusterRuleDTO) {

        if (clusterRuleDTO == null || clusterRuleDTO.getId() == null) throw new IllegalArgumentException("Informe a identidade do cluster.");
        clusterRuleDTO.setClusteringProfileId(clusteringProfileService.resolveProfileId(clusterRuleDTO.getClusteringProfileId()));
        clusteringProfileService.requireEditable(clusterRuleDTO.getClusteringProfileId());
        var cluster = clusterLocationsRepository.findByPerfilClusterizacaoIdAndId(clusterRuleDTO.getClusteringProfileId(), clusterRuleDTO.getId())
                .orElseThrow(() -> new IllegalArgumentException("Cluster inexistente no perfil informado."));
        if (Boolean.TRUE.equals(cluster.getPadrao())) throw new IllegalArgumentException("O cluster padrão não pode ser removido.");
        removeClusterDependencies(clusterRuleDTO.getClusteringProfileId(), clusterRuleDTO.getId(), true);
        clusterLocationsRepository.delete(cluster);

    }

    /** Limita a limpeza à identidade composta de perfil e cluster. */
    private void removeClusterDependencies(String profileId, long clusterId, boolean location) {

        clusterDeletionExtensions.forEach(extension -> extension.removeDependencies(profileId, clusterId, location));
        String association = location ? "clusterLocations" : "clusterMateriais";
        String clusterPath = "p.parametrosDemandPlanNivelClusterCompositeKey." + association;
        entityManager.createQuery("delete from DemandPlanClusterParameters p where " + clusterPath
                        + ".id = :clusterId and " + clusterPath + ".perfilClusterizacao.id = :profileId")
                .setParameter("clusterId", clusterId).setParameter("profileId", profileId).executeUpdate();

    }

    public void mapClusterProdutos(MaterialCluster clusterProdutos, ClusterProdutosDTO clusterProdutosDTO) {
        clusterProdutos.setDescricao(clusterProdutosDTO.getDescription());
        clusterProdutos.setPrioridade(clusterProdutosDTO.getPriority());
    }

    public void mapClusterLocations(ClusterLocations clusterLocations, ClusterLocationsDTO clusterLocationsDTO) {
        clusterLocations.setDescricao(clusterLocationsDTO.getDescription());
        clusterLocations.setPrioridade(clusterLocationsDTO.getPriority());
    }

    /**
     * Valida a fotografia salva do cluster de materiais.
     *
     * <p>O id do cluster e usado logo depois para regras de alocacao e
     * parametros nivel cluster. Um repository que devolve snapshot nulo ou sem
     * id nao pode ser tratado como sucesso de configuracao Community.</p>
     */
    private void validaClusterMateriaisSalvoCommunity(
            MaterialClusterDefinition clusterMateriaisSalvo) {

        if (clusterMateriaisSalvo == null) {
            throw new IllegalStateException("Saved material cluster snapshot is required.");
        }
        if (clusterMateriaisSalvo.getId() == null) {
            throw new IllegalStateException("Saved material cluster id is required.");
        }

    }

    /**
     * Valida a fotografia salva do cluster de locations.
     *
     * <p>Clusters de location alimentam `ClusterizacaoProjection` e
     * filtros de Planning Book. A borda front precisa falhar antes de devolver
     * sucesso quando o repository nao confirma uma chave persistida.</p>
     */
    private void validaClusterLocationsSalvoCommunity(
            ClusterLocations clusterLocationsSalvo) {

        if (clusterLocationsSalvo == null) {
            throw new IllegalStateException("Saved location cluster snapshot is required.");
        }
        if (clusterLocationsSalvo.getId() == null) {
            throw new IllegalStateException("Saved location cluster id is required.");
        }

    }

    /**
     * Valida a regra de alocacao de material retornada pelo repository.
     *
     * <p>O save da regra acontece antes dos filhos por status justamente para
     * materializar o id usado pelas chaves compostas filhas. Por isso a regra
     * salva precisa carregar id proprio e cluster material com id.</p>
     */
    private void validaRegraAlocacaoClusterProdutosSalvaCommunity(
            MaterialClusterAssignmentRule regraAlocacaoClusterProdutosSalva) {

        if (regraAlocacaoClusterProdutosSalva == null) {
            throw new IllegalStateException("Saved material cluster allocation rule snapshot is required.");
        }
        if (regraAlocacaoClusterProdutosSalva.getId() == null) {
            throw new IllegalStateException("Saved material cluster allocation rule id is required.");
        }
        if (regraAlocacaoClusterProdutosSalva.getClusterProdutos() == null
                || regraAlocacaoClusterProdutosSalva.getClusterProdutos().getId() == null) {
            throw new IllegalStateException(
                    "Saved material cluster allocation rule material cluster id is required.");
        }

    }

    /**
     * Valida a regra de alocacao de location retornada pelo repository.
     *
     * <p>A mesma regra de chave vale para filhos por tipo de location e
     * pais/estado: sem id da regra e sem id do cluster, a configuracao salva
     * nao forma snapshot consistente.</p>
     */
    private void validaRegraAlocacaoClusterLocationsSalvaCommunity(
            LocationClusterAssignmentRule regraAlocacaoClusterLocationsSalva) {

        if (regraAlocacaoClusterLocationsSalva == null) {
            throw new IllegalStateException("Saved location cluster allocation rule snapshot is required.");
        }
        if (regraAlocacaoClusterLocationsSalva.getId() == null) {
            throw new IllegalStateException("Saved location cluster allocation rule id is required.");
        }
        if (regraAlocacaoClusterLocationsSalva.getClusterLocations() == null
                || regraAlocacaoClusterLocationsSalva.getClusterLocations().getId() == null) {
            throw new IllegalStateException(
                    "Saved location cluster allocation rule location cluster id is required.");
        }

    }

    /**
     * Valida o payload minimo de save de cluster de materiais.
     *
     * <p>Id continua opcional porque ausencia de id representa criacao. O
     * contrato nao recebe processo: ha uma unica definicao de clusters de
     * materiais.</p>
     */
    private void validaPayloadClusterMateriaisCommunity(
            ClusterProdutosDTO clusterProdutosDTO) {

        if (clusterProdutosDTO == null) {
            throw new IllegalArgumentException("Material cluster payload is required");
        }
        validaRegrasAlocacaoClusterProdutosCommunity(clusterProdutosDTO);

    }

    /**
     * Valida o payload minimo de save de cluster de locations.
     *
     * <p>Id nulo permanece criacao de cluster nao-padrao. As regras filhas sao
     * validadas separadamente para bloquear caracteristicas Enterprise e campos
     * incompletos antes da sincronizacao com o agregado JPA.</p>
     */
    private void validaPayloadClusterLocationsCommunity(
            ClusterLocationsDTO clusterLocationsDTO) {

        if (clusterLocationsDTO == null) {
            throw new IllegalArgumentException("Location cluster payload is required");
        }
        validaRegrasAlocacaoClusterLocationsCommunity(clusterLocationsDTO);

    }

    /**
     * Valida o envelope historico usado pelos endpoints de delete de cluster.
     */
    private void validaClusterRuleDTOParaDeleteCommunity(
            ClusterRuleDTO clusterRuleDTO,
            String mensagemIdObrigatorio) {

        if (clusterRuleDTO == null) {
            throw new IllegalArgumentException("Cluster delete payload is required");
        }
        if (clusterRuleDTO.getId() == null) {
            throw new IllegalArgumentException(mensagemIdObrigatorio);
        }

    }

    /**
     * Valida ids de regras removidas diretamente pela tela de clusterizacao.
     */
    /**
     * Falha para textos obrigatorios nulos ou em branco.
     */
    public List<DFUDTO> getDFUsDeClusterProdutosEmClusterLocations(Long clusterProdutosId, Long clusterLocationsId, LocalDateTime dataReferencia) {
        ClusterizacaoProjection clusterizacaoProjection = clusterizacaoProjectionFactory.getClusterizacaoProjectionDeCache(ClusteringProfile.ID_LEGADO);

        ClusterLocations clusterLocations = clusterizacaoProjection.getClusterLocationsDeId(clusterLocationsId);
        MaterialCluster clusterProdutos = clusterizacaoProjection.getClusterProdutosDeId(clusterProdutosId);

        List<DFUDTO> listaDFUDTOs = new ArrayList<>();

        for (Location location : clusterizacaoProjection.getLocationsAtivasDeClusterLocations(clusterLocations)) {
            for (Material produto : clusterizacaoProjection.getMateriaisDeClusterProdutosAtivosNaLocation(clusterProdutos, location)) {
                DFUDTO dfuDTO = DFUDTO.builder()
                        .materialId(produto.getId())
                        .locationId(location.getId())
                        .build();
                listaDFUDTOs.add(dfuDTO);
            }
        }
        return listaDFUDTOs;
    }

    /**
     * Retorna a alocacao de materiais para os clusters de Demand Planning.
     * A alocacao e obtida pela mesma logica usada no projection em memoria (regras + prioridades).
     *
     * <p>No Community a tela compartilhada de alocacao de materiais nao deve expor
     * clusters de Pricing. A entidade transicional ainda pode existir no modelo
     * durante a migracao, mas a superficie funcional aberta permanece restrita a
     * Demand Planning.</p>
     */
    public List<AlocacaoClusterMaterialDTO> getAlocacaoMateriaisEmClusters() { return getAlocacaoMateriaisEmClusters(ClusteringProfile.ID_LEGADO); }

    public List<AlocacaoClusterMaterialDTO> getAlocacaoMateriaisEmClusters(String clusteringProfileId) {

        clusteringProfileId = clusteringProfileService.resolveProfileId(clusteringProfileId);
        ClusterizacaoProjection clusterizacaoProjection = clusterizacaoProjectionFactory.getClusterizacaoProjectionDeCache(clusteringProfileId);

        Comparator<AlocacaoClusterMaterialDTO> comparadorAlocacao = Comparator
                .comparing(AlocacaoClusterMaterialDTO::getClusterId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(AlocacaoClusterMaterialDTO::getMaterialId, Comparator.nullsLast(String::compareTo));

        List<AlocacaoClusterMaterialDTO> alocacaoDemandPlanning = clusterizacaoProjection.getCadastroEParametrosProjection().getMateriaisAtivos().stream()
                .map(material -> {
                    MaterialClusterDefinition clusterMateriais = clusterizacaoProjection.getClusterProdutosDemandPlanning(material);
                    return AlocacaoClusterMaterialDTO.builder()
                            .clusterId(clusterMateriais.getId())
                            .clusterDescription(clusterMateriais.getDescricao())
                            .materialId(material.getId())
                            .materialDescription(material.getDescricao())
                            .build();
                })
                .sorted(comparadorAlocacao)
                .collect(Collectors.toList());

        List<AlocacaoClusterMaterialDTO> alocacaoTotal = new ArrayList<>(alocacaoDemandPlanning.size());
        alocacaoTotal.addAll(alocacaoDemandPlanning);
        return alocacaoTotal;
    }

    /**
     * Retorna a alocacao de locations ativas em clusters de location.
     * A alocacao segue regras e prioridades do projection em memoria.
     */
    public List<AlocacaoClusterLocationDTO> getAlocacaoLocationsEmClusters() { return getAlocacaoLocationsEmClusters(ClusteringProfile.ID_LEGADO); }

    public List<AlocacaoClusterLocationDTO> getAlocacaoLocationsEmClusters(String clusteringProfileId) {

        clusteringProfileId = clusteringProfileService.resolveProfileId(clusteringProfileId);
        ClusterizacaoProjection clusterizacaoProjection = clusterizacaoProjectionFactory.getClusterizacaoProjectionDeCache(clusteringProfileId);

        return clusterizacaoProjection.getCadastroEParametrosProjection().getLocationsAtivas().stream()
                .map(location -> {
                    ClusterLocations clusterLocations = clusterizacaoProjection.getClusterLocationsDeLocation(location);
                    return AlocacaoClusterLocationDTO.builder()
                            .clusterId(clusterLocations.getId())
                            .clusterDescription(clusterLocations.getDescricao())
                            .locationId(location.getId())
                            .locationDescription(location.getDescricao())
                            .build();
                })
                .sorted(Comparator
                        .comparing(AlocacaoClusterLocationDTO::getClusterId, Comparator.nullsLast(Long::compareTo))
                        .thenComparing(AlocacaoClusterLocationDTO::getLocationId, Comparator.nullsLast(String::compareTo)))
                .collect(Collectors.toList());
    }
}
