package com.opsfactor.community.capability.cluster.repository.location;

import com.opsfactor.community.capability.cluster.domain.location.ClusterLocations;
import com.opsfactor.community.capability.configuration.domain.cluster.ClusteringProfile;
import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRule;
import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRuleCountryState;
import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRuleLocationType;
import com.opsfactor.community.capability.configuration.domain.cluster.location.LocationClusterParameters;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.cluster.facade.mapper.ClusterLocationsMapper;
import com.opsfactor.community.platform.database.CommunityJpaConfiguration;
import com.opsfactor.community.platform.utility.Constantes;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import jakarta.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Teste JPA basico do relacionamento entre cluster de locations e seus
 * parametros Community.
 */
//@RunWith(SpringRunner.class) // deprecated, junit4
@ExtendWith(SpringExtension.class)
@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.globally_quoted_identifiers=true",
        "spring.jpa.properties.hibernate.globally_quoted_identifiers_skip_column_definitions=true",
        "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true"
})
@ContextConfiguration(classes = CommunityJpaConfiguration.class)
public class ClusterLocationsRepositoryTest {

    /** Repository JPA sob teste. */
    @Autowired
    ClusterLocationsRepository clusterLocationsRepository;

    /** Entity manager usado para reproduzir a listagem com entidades desacopladas do cache de primeiro nivel. */
    @Autowired
    EntityManager entityManager;


    /** The cluster key references the profile also present in upgraded installations. */
    @BeforeEach
    void persistDefaultProfile() {

        entityManager.persist(ClusteringProfile.referenciaLegada());
        entityManager.flush();

    }

    @Test
    public void testFindByClusterProdutosAndClusterLocations() {

        ClusterLocations clusterLocationsM = new ClusterLocations();
        ClusterLocations clusterLocationsN = new ClusterLocations();

        /*
         * ClusterLocations usa @GeneratedValue. O teste deixa o banco gerar o
         * id para validar o ciclo real de persistencia; setar id manualmente
         * faria o Spring Data chamar merge e trataria a entidade como detached.
         */
        clusterLocationsM.setDescricao("M");
        clusterLocationsN.setDescricao("N");

        clusterLocationsRepository.save(clusterLocationsM);
        clusterLocationsRepository.save(clusterLocationsN);

        LocationClusterParameters parametrosClusterLocationsM = new LocationClusterParameters(
                new LocationClusterParameters.ParametrosClusterLocationsCompositeKey(clusterLocationsM));
        LocationClusterParameters parametrosClusterLocationsN = new LocationClusterParameters(
                new LocationClusterParameters.ParametrosClusterLocationsCompositeKey(clusterLocationsN));

//        parametrosClusterLocationsM.setTamanhoBucketDp(Constantes.TamanhoBucket.SEMANAL);
//        parametrosClusterLocationsN.setTamanhoBucketDp(Constantes.TamanhoBucket.MENSAL);

        clusterLocationsM.setParametrosClusterLocations(parametrosClusterLocationsM);
        clusterLocationsN.setParametrosClusterLocations(parametrosClusterLocationsN);

        clusterLocationsRepository.save(clusterLocationsM);
        clusterLocationsRepository.save(clusterLocationsN);
        clusterLocationsRepository.flush();
        
        long numeroClustersLocations = 0;
        for (ClusterLocations clusterLocations : clusterLocationsRepository.findAll()) {
            assertNotNull(clusterLocations.getDescricao());
            assertNotNull(clusterLocations.getParametrosClusterLocations());
//            if (clusterLocations.getDescricao().equals("M")) {
//                assertEquals(clusterLocations.getParametrosClusterLocations().getTamanhoBucketDp(null), Constantes.TamanhoBucket.SEMANAL);
//            } else if (clusterLocations.getDescricao().equals("N")) {
//                assertEquals(clusterLocations.getParametrosClusterLocations().getTamanhoBucketDp(null), Constantes.TamanhoBucket.MENSAL);
//            }
            numeroClustersLocations++;
        }

        assertEquals(numeroClustersLocations, 2);

    }

    /**
     * A listagem administrativa mapeia as regras de alocacao e seus valores
     * filhos. A consulta deve trazer toda essa arvore de uma vez para nao
     * executar uma consulta adicional por regra durante o mapper.
     */
    @Test
    public void customFindAllShouldFetchCountryStateAndLocationTypeRulesBeforeMapping() {

        ClusterLocations clusterLocations = new ClusterLocations("Regional", false, 1);
        clusterLocations = clusterLocationsRepository.saveAndFlush(clusterLocations);

        LocationClusterAssignmentRule regraPaisEstado = new LocationClusterAssignmentRule();
        regraPaisEstado.setClusterLocations(clusterLocations);
        regraPaisEstado.setRegraAlocacaoTipo(Constantes.RegraAlocacaoClusterLocationsTipo.PAIS_ESTADO);
        regraPaisEstado.addRegraAlocacaoPaisEstado(new LocationClusterAssignmentRuleCountryState(
                new LocationClusterAssignmentRuleCountryState.RegraAlocacaoClusterLocationsPaisEstadoCompositeKey(
                        regraPaisEstado,
                        "BR",
                        "SP")));

        clusterLocations.getRegrasAlocacaoClusterLocations().add(regraPaisEstado);
        clusterLocationsRepository.saveAndFlush(clusterLocations);

        LocationClusterAssignmentRule regraTipoLocation = new LocationClusterAssignmentRule();
        regraTipoLocation.setClusterLocations(clusterLocations);
        regraTipoLocation.setRegraAlocacaoTipo(Constantes.RegraAlocacaoClusterLocationsTipo.TIPO_LOCATION);
        regraTipoLocation.addRegraAlocacaoTipoLocation(new LocationClusterAssignmentRuleLocationType(
                new LocationClusterAssignmentRuleLocationType.RegraAlocacaoClusterLocationsTipoLocationCompositeKey(
                        regraTipoLocation,
                        Location.TipoLocation.INTERNA)));

        clusterLocations.getRegrasAlocacaoClusterLocations().add(regraTipoLocation);
        clusterLocationsRepository.saveAndFlush(clusterLocations);
        entityManager.clear();

        ClusterLocations clusterCarregado = clusterLocationsRepository.customFindAll().stream()
                .filter(cluster -> cluster.getDescricao().equals("Regional"))
                .findFirst()
                .orElseThrow();

        assertTrue(Hibernate.isInitialized(clusterCarregado.getRegrasAlocacaoClusterLocations()));
        assertEquals(2, clusterCarregado.getRegrasAlocacaoClusterLocations().size());

        LocationClusterAssignmentRule regraCarregadaPaisEstado = clusterCarregado
                .getRegrasAlocacaoClusterLocations()
                .stream()
                .filter(regra -> regra.getRegraAlocacaoTipo()
                        == Constantes.RegraAlocacaoClusterLocationsTipo.PAIS_ESTADO)
                .findFirst()
                .orElseThrow();
        LocationClusterAssignmentRule regraCarregadaTipoLocation = clusterCarregado
                .getRegrasAlocacaoClusterLocations()
                .stream()
                .filter(regra -> regra.getRegraAlocacaoTipo()
                        == Constantes.RegraAlocacaoClusterLocationsTipo.TIPO_LOCATION)
                .findFirst()
                .orElseThrow();

        assertTrue(Hibernate.isInitialized(regraCarregadaPaisEstado
                .getRegrasAlocacaoClusterLocationsPaisEstadoSet()));
        assertTrue(Hibernate.isInitialized(regraCarregadaTipoLocation
                .getRegrasAlocacaoClusterLocationsTipoLocationSet()));
        assertFalse(regraCarregadaPaisEstado.getRegrasAlocacaoClusterLocationsPaisEstadoSet().isEmpty());
        assertFalse(regraCarregadaTipoLocation.getRegrasAlocacaoClusterLocationsTipoLocationSet().isEmpty());
        assertEquals(2, ClusterLocationsMapper.convertComRegrasAlocacaoDTO(clusterCarregado)
                .getRegraAlocacaoClusterDTOList()
                .size());

    }




}
