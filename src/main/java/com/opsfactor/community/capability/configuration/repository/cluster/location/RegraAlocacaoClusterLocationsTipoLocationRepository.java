package com.opsfactor.community.capability.configuration.repository.cluster.location;

import com.opsfactor.community.capability.cluster.domain.location.LocationClusterAssignmentRuleLocationType;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository JPA de RegraAlocacaoClusterLocationsTipoLocationRepository.
 */
@Repository
public interface RegraAlocacaoClusterLocationsTipoLocationRepository extends JpaRepository<LocationClusterAssignmentRuleLocationType, LocationClusterAssignmentRuleLocationType.RegraAlocacaoClusterLocationsTipoLocationCompositeKey> {
    /** Carrega somente o perfil solicitado, com a regra em lote, sem N+1. */
    @Query("SELECT v FROM LocationClusterAssignmentRuleLocationType v JOIN FETCH v.regraAlocacaoClusterLocationsTipoLocationCompositeKey.regraAlocacaoClusterLocations r JOIN FETCH r.clusterLocations c WHERE c.perfilClusterizacao.id = :perfilId")
    List<LocationClusterAssignmentRuleLocationType> findAllForClusteringProfile(@Param("perfilId") String perfilId);


    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva regra por tipo de location de cluster de locations e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public <S extends LocationClusterAssignmentRuleLocationType> S save(S entity);

    /**
     * Salva regras por tipo de location de cluster de locations em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    <S extends LocationClusterAssignmentRuleLocationType> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove regra por tipo de location de cluster de locations e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    public void delete(LocationClusterAssignmentRuleLocationType entity);

    /**
     * Remove regras por tipo de location de cluster de locations em lote e invalida snapshots de parametros/cluster e malha.
     */
    @Override
    @CacheEvict(value = {"cadastroEParametrosProjection", "clusterizacaoProjection", "supplyNetworkProjection"}, allEntries = true)
    void deleteAll(Iterable<? extends LocationClusterAssignmentRuleLocationType> entities);

}
