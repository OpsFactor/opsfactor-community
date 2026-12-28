package com.opsfactor.community.capability.masterdata.network.supplynetwork.repository;

import com.opsfactor.community.capability.masterdata.network.supplynetwork.domain.SupplyNetworkVersion;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository JPA de VersaoMalhaRepository.
 */
@Repository
public interface VersaoMalhaRepository extends JpaRepository<SupplyNetworkVersion,String> {

    @Query("SELECT vm FROM SupplyNetworkVersion vm "
            + "LEFT JOIN FETCH vm.locationOrigemPadraoClientes lopc "
            + "LEFT JOIN FETCH vm.locationOrigemPadraoMateriasPrimas lopmp")
    List<SupplyNetworkVersion> customFindAll();

    /** Resolve just the selected header, including both default origins. */
    @Query("select vm from SupplyNetworkVersion vm "
            + "left join fetch vm.locationOrigemPadraoClientes "
            + "left join fetch vm.locationOrigemPadraoMateriasPrimas where vm.id = ?1")
    java.util.Optional<SupplyNetworkVersion> findNetworkVersion(String id);

    // OVERRIDES SAVE E DELETE PARA @CACHEEVICT -------------------------------------------------------------------------------------------
    // limpa caches dependentes em chamadas de saveAll e deleteAll (cacheEvict nao funciona em metodos @Override dos serviços de integração)
    /**
     * Salva versao de malha e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = "supplyNetworkProjection", allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public <S extends SupplyNetworkVersion> S save(S entity);

    /**
     * Salva versoes de malha em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = "supplyNetworkProjection", allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    <S extends SupplyNetworkVersion> List<S> saveAll(Iterable<S> entities);

    /**
     * Remove versao de malha e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = "supplyNetworkProjection", allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    public void delete(SupplyNetworkVersion entity);

    /**
     * Remove versoes de malha em lote e invalida snapshot da malha de suprimentos.
     */
    @Override
    @CacheEvict(value = "supplyNetworkProjection", allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAll(Iterable<? extends SupplyNetworkVersion> entities);


    @Override
    @CacheEvict(value = "supplyNetworkProjection", allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteAllInBatch(Iterable<SupplyNetworkVersion> entities);


    @Override
    @CacheEvict(value = "supplyNetworkProjection", allEntries = true, cacheResolver = "supplyNetworkCacheInvalidation")
    void deleteInBatch(Iterable<SupplyNetworkVersion> entities);

}
