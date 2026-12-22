package com.opsfactor.community.capability.configuration.repository.cluster.location;

import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRuleCountryState;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository JPA de RegraAlocacaoClusterLocationsPaisEstadoRepository.
 */
@Repository
public interface RegraAlocacaoClusterLocationsPaisEstadoRepository extends JpaRepository<LocationClusterAssignmentRuleCountryState, LocationClusterAssignmentRuleCountryState.RegraAlocacaoClusterLocationsPaisEstadoCompositeKey> {
    /** Carrega somente o perfil solicitado, com a regra em lote, sem N+1. */
    @Query("SELECT v FROM LocationClusterAssignmentRuleCountryState v JOIN FETCH v.regraAlocacaoClusterLocationsPaisEstadoCompositeKey.regraAlocacaoClusterLocations r JOIN FETCH r.clusterLocations c WHERE c.perfilClusterizacao.id = :perfilId")
    List<LocationClusterAssignmentRuleCountryState> findAllForClusteringProfile(@Param("perfilId") String perfilId);


    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva regra pais/estado de cluster de locations e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public <S extends LocationClusterAssignmentRuleCountryState> S save(S entity);

    /**
     * Salva regras pais/estado de cluster de locations em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    <S extends LocationClusterAssignmentRuleCountryState> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove regra pais/estado de cluster de locations e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public void delete(LocationClusterAssignmentRuleCountryState entity);

    /**
     * Remove regras pais/estado de cluster de locations em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    void deleteAll(Iterable<? extends LocationClusterAssignmentRuleCountryState> entities);

}
