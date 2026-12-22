package com.opsfactor.community.capability.demandplanning.facade;

import com.opsfactor.community.capability.cluster.domain.location.ClusterLocations;
import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRule;
import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRuleCountryState;
import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRuleLocationType;
import com.opsfactor.community.capability.cluster.domain.produto.MaterialClusterDefinition;
import com.opsfactor.community.capability.cluster.domain.produto.MaterialClusterAssignmentRule;
import com.opsfactor.community.capability.cluster.domain.produto.MaterialClusterAssignmentRuleCharacteristic;
import com.opsfactor.community.capability.cluster.facade.mapper.ClusterLocationsMapper;
import com.opsfactor.community.capability.cluster.facade.mapper.ClusterProdutosMapper;
import com.opsfactor.community.capability.cluster.repository.location.ClusterLocationsRepository;
import com.opsfactor.community.capability.cluster.repository.material.ClusterMateriaisRepository;
import com.opsfactor.community.capability.cluster.repository.material.ClusterProdutosRepository;
import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.Caracteristica;
import com.opsfactor.community.capability.masterdata.classification.characteristic.domain.MaterialCharacteristic;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.platform.database.CommunityJpaConfiguration;
import com.opsfactor.community.platform.utility.Constantes;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reproduz o mapper depois de destacar as entidades carregadas para a previa. */
@DataJpaTest
@ContextConfiguration(classes = CommunityJpaConfiguration.class)
class DemandSimulationClusterFetchJpaTest {

    @Autowired private EntityManager entityManager;
    @Autowired private ClusterMateriaisRepository clusterMateriaisRepository;
    @Autowired private ClusterProdutosRepository clusterProdutosRepository;
    @Autowired private ClusterLocationsRepository clusterLocationsRepository;

    @Test
    void selectedClusterRulesAreMappedAfterDetachmentForEachProfile() {

        ClusteringProfile perfil = new ClusteringProfile("PREVIEW_TEST", "Preview test");
        entityManager.persist(perfil);
        MaterialCharacteristic caracteristica = new MaterialCharacteristic();
        caracteristica.setId("PREVIEW_FAMILY");
        caracteristica.setDescricao("Preview family");
        caracteristica.setTipoCaracteristica(Caracteristica.TipoCaracteristica.CATEGORICO);
        entityManager.persist(caracteristica);

        MaterialClusterDefinition materiais = new MaterialClusterDefinition("Materiais", false, 10);
        materiais.setPerfilClusterizacao(perfil);
        MaterialClusterAssignmentRule status = new MaterialClusterAssignmentRule();
        status.setClusterProdutos(materiais);
        status.setRegraAlocacaoTipo(Constantes.RegraAlocacaoClusterProdutosTipo.STATUS_PRODUTO);
        status.addStatusProduto(Constantes.StatusProduto.REGULAR);
        materiais.getRegrasAlocacaoClusterProdutos().add(status);
        materiais = clusterMateriaisRepository.saveAndFlush(materiais);
        MaterialClusterAssignmentRule regraCaracteristica = new MaterialClusterAssignmentRule();
        regraCaracteristica.setClusterProdutos(materiais);
        regraCaracteristica.setRegraAlocacaoTipo(Constantes.RegraAlocacaoClusterProdutosTipo.CARACTERISTICA);
        regraCaracteristica.addRegraAlocacaoCaracteristica(new MaterialClusterAssignmentRuleCharacteristic(
                new MaterialClusterAssignmentRuleCharacteristic.RegraAlocacaoClusterProdutosCaracteristicaCompositeKey(
                        regraCaracteristica, caracteristica, "Papel")));
        materiais.getRegrasAlocacaoClusterProdutos().add(regraCaracteristica);
        materiais = clusterMateriaisRepository.saveAndFlush(materiais);

        ClusterLocations locations = new ClusterLocations("Locations", false, 20);
        locations.setPerfilClusterizacao(perfil);
        LocationClusterAssignmentRule estado = new LocationClusterAssignmentRule();
        estado.setClusterLocations(locations);
        estado.setRegraAlocacaoTipo(Constantes.RegraAlocacaoClusterLocationsTipo.PAIS_ESTADO);
        estado.addRegraAlocacaoPaisEstado(new LocationClusterAssignmentRuleCountryState(
                new LocationClusterAssignmentRuleCountryState.RegraAlocacaoClusterLocationsPaisEstadoCompositeKey(
                        estado, "BR", "SP")));
        locations.getRegrasAlocacaoClusterLocations().add(estado);
        locations = clusterLocationsRepository.saveAndFlush(locations);
        LocationClusterAssignmentRule tipo = new LocationClusterAssignmentRule();
        tipo.setClusterLocations(locations);
        tipo.setRegraAlocacaoTipo(Constantes.RegraAlocacaoClusterLocationsTipo.TIPO_LOCATION);
        tipo.addRegraAlocacaoTipoLocation(new LocationClusterAssignmentRuleLocationType(
                new LocationClusterAssignmentRuleLocationType.RegraAlocacaoClusterLocationsTipoLocationCompositeKey(
                        tipo, Location.TipoLocation.INTERNA)));
        locations.getRegrasAlocacaoClusterLocations().add(tipo);
        locations = clusterLocationsRepository.saveAndFlush(locations);

        Long materialId = materiais.getId();
        Long locationId = locations.getId();
        entityManager.clear();
        MaterialClusterDefinition materialCarregado = clusterMateriaisRepository.findForSimulation(materialId, perfil.getId()).orElseThrow();
        ClusterLocations locationCarregado = clusterLocationsRepository.findForSimulation(locationId, perfil.getId()).orElseThrow();
        entityManager.clear();

        // A classificacao possui duas regras, mas deve aparecer uma unica vez.
        var baseRoots = clusterProdutosRepository.findAllByPerfilClusterizacaoId(perfil.getId());
        var materialRoots = clusterMateriaisRepository.findAllByPerfilClusterizacaoId(perfil.getId());
        var locationRoots = clusterLocationsRepository.findAllByPerfilClusterizacaoId(perfil.getId());
        assertEquals(1, baseRoots.size());
        assertEquals(1, materialRoots.size());
        assertEquals(1, locationRoots.size());
        entityManager.clear();
        assertEquals(2, baseRoots.getFirst().getRegrasAlocacaoClusterProdutos().size());
        assertEquals(2, materialRoots.getFirst().getRegrasAlocacaoClusterProdutos().size());
        assertEquals(2, locationRoots.getFirst().getRegrasAlocacaoClusterLocations().size());
        assertEquals(2, ClusterProdutosMapper.convertComRegrasAlocacaoDTO(materialCarregado).getRegraAlocacaoClusterDTOList().size());
        assertEquals(2, ClusterLocationsMapper.convertComRegrasAlocacaoDTO(locationCarregado).getRegraAlocacaoClusterDTOList().size());
        assertTrue(clusterMateriaisRepository.findForSimulation(materialId, "OTHER_PROFILE").isEmpty());
        assertTrue(clusterLocationsRepository.findForSimulation(locationId, "OTHER_PROFILE").isEmpty());

    }
}
