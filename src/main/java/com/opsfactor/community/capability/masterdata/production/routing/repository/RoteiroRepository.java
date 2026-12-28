package com.opsfactor.community.capability.masterdata.production.routing.repository;

import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.routing.domain.Routing;
import java.util.Collection;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository JPA de RoteiroRepository.
 */
@Repository
public interface RoteiroRepository extends JpaRepository<Routing,String> {

    /**
     * Carrega a fotografia administrativa dos roteiros com suas dimensoes
     * estruturais necessarias para a listagem Community.
     *
     * <p>O mapper e a validacao da borda acessam location e material de saida
     * de cada roteiro. Os fetch joins unicos impedem uma consulta lazy adicional
     * por roteiro sem alterar o snapshot usado pelas projections de supply.</p>
     */
    @Query("SELECT r FROM Routing r "
            + "LEFT JOIN FETCH r.location "
            + "LEFT JOIN FETCH r.materialOutput")
    List<Routing> customFindAllForFront();

    /**
     * Carrega exclusivamente a fotografia usada pelo diagnóstico legado de
     * inconsistências de roteiros.
     *
     * <p>O diagnóstico navega o material de saída e ordena as operações de
     * cada roteiro. Os dois fetch joins evitam o padrão 1 + 2N sem incluir
     * associações administrativas que não participam da checagem.</p>
     */
    @Query("SELECT DISTINCT r FROM Routing r "
            + "LEFT JOIN FETCH r.materialOutput "
            + "LEFT JOIN FETCH r.operacaoRoteiroSet")
    List<Routing> customFindAllForConsistencyDiagnostic();

    @Query("SELECT DISTINCT r FROM Routing r "
            + "LEFT JOIN FETCH r.location "
            + "LEFT JOIN FETCH r.materialOutput "
            + "LEFT JOIN FETCH r.unidadeMedidaQuantidadeBase "
            + "LEFT JOIN FETCH r.operacaoRoteiroSet opr "
            + "LEFT JOIN FETCH opr.recursoProdutivo "
            + "WHERE r.location IN :locations "
            + "AND r.materialOutput IN :materiais")
    public List<Routing> customFindAllByLocationInAndMaterialOutputInFetchOperacaoRoteiroSet(
            @Param("locations") Collection<Location> locations,
            @Param("materiais") Collection<Material> materiais);

    /**
     * Carrega roteiros de qualquer subtipo. O filtro de outputs fica na
     * factory, após o subtipo múltiplo materializar sua coleção filha.
     */
    @Query("SELECT DISTINCT r FROM Routing r "
            + "LEFT JOIN FETCH r.location "
            + "LEFT JOIN FETCH r.materialOutput "
            + "LEFT JOIN FETCH r.unidadeMedidaQuantidadeBase "
            + "LEFT JOIN FETCH r.operacaoRoteiroSet opr "
            + "LEFT JOIN FETCH opr.recursoProdutivo "
            + "WHERE r.location IN :locations")
    List<Routing> customFindAllByLocationInFetchOperacaoRoteiroSet(
            @Param("locations") Collection<Location> locations);

    /**
     * Localiza, sem materializar os roteiros, os IDs de routing cluster que
     * ainda sao referenciados por roteiros Community.
     *
     * <p>O campo {@code routingClusterId} e escalar para que a tabela de
     * {@link Routing} nao dependa da entidade privada Enterprise. O overlay
     * usa esta leitura em lote antes de remover clusters, preservando a
     * integridade funcional sem criar associacao JPA cross-boundary.</p>
     */
    @Query("SELECT DISTINCT r.routingClusterId FROM Routing r "
            + "WHERE r.routingClusterId IN :routingClusterIds")
    List<String> customFindReferencedRoutingClusterIds(
            @Param("routingClusterIds") Collection<String> routingClusterIds);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva roteiro e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends Routing> S save(S entity);

    /**
     * Salva roteiros em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends Routing> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove roteiro e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(Routing entity);

    /**
     * Remove roteiros em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends Routing> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<Routing> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<Routing> entities);

}
