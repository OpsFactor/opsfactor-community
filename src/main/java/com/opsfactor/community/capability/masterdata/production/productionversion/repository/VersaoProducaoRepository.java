package com.opsfactor.community.capability.masterdata.production.productionversion.repository;

import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.product.material.domain.Material;
import com.opsfactor.community.capability.masterdata.production.productionversion.domain.ProductionVersion;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/** Repository da entidade única de versão de produção. */
@Repository
public interface VersaoProducaoRepository extends JpaRepository<ProductionVersion, String> {

    @Query("SELECT DISTINCT vp FROM ProductionVersion vp "
            + "JOIN FETCH vp.location "
            + "JOIN FETCH vp.roteiro rt "
            + "JOIN FETCH rt.materialOutput "
            + "JOIN FETCH vp.listaTecnica lt "
            + "JOIN FETCH lt.materialOutput "
            + "WHERE vp.location IN :locations AND rt.materialOutput IN :produtos")
    List<ProductionVersion> customFindAllByLocationInAndMaterialOutputIn(
            @Param("locations") Collection<Location> locations,
            @Param("produtos") Collection<Material> produtos);

    /**
     * Carrega versões pelo escopo de location sem supor output singular. A
     * factory reassocia os mestres às instâncias canônicas já fetchadas.
     */
    @Query("SELECT DISTINCT vp FROM ProductionVersion vp "
            + "JOIN FETCH vp.location "
            + "JOIN FETCH vp.roteiro "
            + "JOIN FETCH vp.listaTecnica "
            + "WHERE vp.location IN :locations")
    List<ProductionVersion> customFindAllByLocationIn(@Param("locations") Collection<Location> locations);

    @Query("SELECT DISTINCT vp FROM ProductionVersion vp "
            + "JOIN FETCH vp.location "
            + "JOIN FETCH vp.roteiro rt "
            + "JOIN FETCH rt.materialOutput "
            + "JOIN FETCH vp.listaTecnica lt "
            + "JOIN FETCH lt.materialOutput")
    List<ProductionVersion> customFindAllForIntegrationExport();

    @Query("SELECT vp FROM ProductionVersion vp "
            + "JOIN FETCH vp.location JOIN FETCH vp.roteiro JOIN FETCH vp.listaTecnica lt "
            + "LEFT JOIN FETCH lt.materialOutput WHERE vp.id IN :ids")
    List<ProductionVersion> findAllForSupplyPlanImport(@Param("ids") Collection<String> ids);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends ProductionVersion> S save(S entity);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends ProductionVersion> List<S> saveAll(Iterable<S> entities);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void delete(ProductionVersion entity);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends ProductionVersion> entities);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<ProductionVersion> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<ProductionVersion> entities);

}
