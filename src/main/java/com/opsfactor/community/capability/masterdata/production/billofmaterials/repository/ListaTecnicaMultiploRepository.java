package com.opsfactor.community.capability.masterdata.production.billofmaterials.repository;

import org.springframework.cache.annotation.CacheEvict;
import com.opsfactor.community.capability.masterdata.network.location.domain.Location;
import com.opsfactor.community.capability.masterdata.production.billofmaterials.domain.MultiOutputBillOfMaterials;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Fetch em lote dos outputs e unidades das listas técnicas múltiplas. */
@Repository
public interface ListaTecnicaMultiploRepository extends JpaRepository<MultiOutputBillOfMaterials, String> {

    @Query("SELECT DISTINCT lt FROM MultiOutputBillOfMaterials lt "
            + "LEFT JOIN FETCH lt.location "
            + "LEFT JOIN FETCH lt.listaTecnicaMultiploOutputSet output "
            + "LEFT JOIN FETCH output.listaTecnicaMultiploOutputCompositeKey.materialOutput "
            + "LEFT JOIN FETCH output.unidadeMedida "
            + "WHERE lt.location IN :locations")
    List<MultiOutputBillOfMaterials> customFindAllByLocationInFetchOutputs(
            @Param("locations") Collection<Location> locations);

    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends MultiOutputBillOfMaterials> S save(S entity);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends MultiOutputBillOfMaterials> List<S> saveAll(Iterable<S> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void delete(MultiOutputBillOfMaterials entity);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends MultiOutputBillOfMaterials> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<MultiOutputBillOfMaterials> entities);


    @Override
    @CacheEvict(value = {"supplyNetworkProjection", "productionMasterDataProjection"}, allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<MultiOutputBillOfMaterials> entities);

}
