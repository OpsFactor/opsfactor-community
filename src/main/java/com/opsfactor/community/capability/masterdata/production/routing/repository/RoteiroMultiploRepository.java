package com.opsfactor.community.capability.masterdata.production.routing.repository;

import org.springframework.cache.annotation.CacheEvict;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.routing.domain.MultiMaterialRouting;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Fetch em lote dos outputs dos roteiros múltiplos, sem N+1 na projection. */
@Repository
public interface RoteiroMultiploRepository extends JpaRepository<MultiMaterialRouting, String> {

    @Query("SELECT DISTINCT r FROM MultiMaterialRouting r "
            + "LEFT JOIN FETCH r.location "
            + "LEFT JOIN FETCH r.roteiroMultiploMaterialSet rm "
            + "LEFT JOIN FETCH rm.roteiroMultiploMaterialCompositeKey.material "
            + "WHERE r.location IN :locations")
    List<MultiMaterialRouting> customFindAllByLocationInFetchMateriaisOutput(
            @Param("locations") Collection<Location> locations);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends MultiMaterialRouting> S save(S entity);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends MultiMaterialRouting> List<S> saveAll(Iterable<S> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void delete(MultiMaterialRouting entity);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends MultiMaterialRouting> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<MultiMaterialRouting> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<MultiMaterialRouting> entities);

}
